package com.vocablearn.ui.practice

import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.practice.AnswerCheck
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeGrading
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.SpeechCoachingHint
import com.vocablearn.domain.practice.SpeechMatch
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.domain.reward.RewardEconomy
import java.util.UUID

/** Identity of one practice session. Every async continuation checks it before touching state. */
data class PracticeSessionId(
    val userId: Long,
    val generation: Long,
)

/** Result of grading one card. */
data class GradedAnswer(
    val correct: Boolean,
    val xpEarned: Long,
    val starsEarned: Int,
    val grade: ReviewGrade,
    val card: WordWithProgress,
)

/** Result of settling a finished session. */
data class FinishedSession(
    val result: SessionResult,
    val chestLoot: ChestLoot?,
    /** Session-bonus stars only; the per-answer stars already sit in the caller's UI state. */
    val finalStars: Int,
)

/**
 * One answer as the learner gave it: the SM-2 grade it earns, whether it counts as correct, the
 * answer to show on a miss, and any SPEAK coaching key the screen should localize.
 */
data class AnswerAttempt(
    val correct: Boolean,
    val grade: ReviewGrade,
    val answer: String,
    val coaching: SpeechCoachingHint? = null,
)

/**
 * Settlement inputs frozen at the final tap. A profile switch that lands before the settle
 * coroutine starts must not retarget the old session onto the new session's key or perfect flag.
 */
data class SessionSettlement(
    val id: PracticeSessionId,
    val completionKey: String,
    val allCorrect: Boolean,
    val answeredCount: Int,
)

/**
 * Session bookkeeping shared by every quiz flow (Learn, Review, and callers that mirror them).
 *
 * Both screens previously carried a near-identical copy of this logic — queue ownership, the
 * session-generation guard against profile switches, answer-submission de-duplication, boost and
 * hint consumption, and reward settlement. Keeping one copy means a reward-accounting fix lands
 * in every flow at once instead of drifting apart (they had already diverged: Learn treated a
 * HARD grade as a non-perfect answer while Review compared against AGAIN, which disagrees for
 * HARD because SM-2 counts quality 3 as correct).
 *
 * This class holds no Compose state and no `Context`; it emits plain results and each ViewModel
 * maps them into its own UI state.
 */
class PracticeSessionRunner(
    private val reviewRepo: ReviewRepository,
    private val rewardRepo: RewardRepository,
) {
    var session: PracticeSessionId? = null
        private set
    var queue: List<WordWithProgress> = emptyList()
        private set
    var answerSubmitted: Boolean = false
        private set
    var allCorrect: Boolean = true
        private set
    var xpBoostActive: Boolean = false
        private set
    var hintTokensRemaining: Int = 0
        private set
    var hintUsedForCurrentCard: Boolean = false
        private set
    var sessionKey: String = ""
        private set

    /**
     * Resets the bookkeeping and installs a fresh session identity for [userId], minting the one
     * [sessionKey] the whole session is settled under. A caller that loads its cards afterwards
     * installs them with [setQueue].
     */
    fun begin(userId: Long, generation: Long, cards: List<WordWithProgress> = emptyList()) {
        session = PracticeSessionId(userId = userId, generation = generation)
        queue = cards
        sessionKey = UUID.randomUUID().toString()
        answerSubmitted = false
        allCorrect = true
        xpBoostActive = false
        hintTokensRemaining = 0
        hintUsedForCurrentCard = false
    }

    /** Installs the cards loaded for the session [begin] started. */
    fun setQueue(cards: List<WordWithProgress>) {
        queue = cards
    }

    fun isCurrent(id: PracticeSessionId): Boolean = session == id

    fun cardAt(index: Int): WordWithProgress? = queue.getOrNull(index)

    fun clearAnswerState() {
        answerSubmitted = false
        hintUsedForCurrentCard = false
    }

    /**
     * Claims the answer slot synchronously, so two taps in one frame cannot grade a card twice.
     * Returns false when the session moved on or an answer is already in flight.
     *
     * Only a SM-2-incorrect grade breaks the perfect session, so HARD (quality 3) counts as
     * correct here. Learn and Review used to disagree about exactly this (Review compared against
     * AGAIN); both screens now settle through this one rule.
     */
    fun claimAnswer(id: PracticeSessionId, grade: ReviewGrade): Boolean {
        if (!isCurrent(id) || answerSubmitted) return false
        answerSubmitted = true
        if (!grade.correct) allCorrect = false
        return true
    }

    fun rollbackAnswerSubmission() {
        answerSubmitted = false
    }

    /**
     * Reads the learner's boost/hint inventory into the session. Returns null when the session
     * moved on mid-read, so a late read never overwrites the next profile's hint count.
     */
    suspend fun loadInventory(id: PracticeSessionId): SessionInventory? {
        val inventory = SessionInventory(
            xpBoosts = rewardRepo.boostCount(id.userId, BoostType.XP_BOOST),
            hintTokens = rewardRepo.boostCount(id.userId, BoostType.HINT_TOKEN),
        )
        if (!isCurrent(id)) return null
        hintTokensRemaining = inventory.hintTokens
        return inventory
    }

    /** Consumes one XP Boost, enabling boosted XP for the rest of the session. */
    suspend fun consumeXpBoost(id: PracticeSessionId): Boolean {
        val consumed = rewardRepo.tryConsumeBoost(id.userId, BoostType.XP_BOOST)
        if (consumed && isCurrent(id)) xpBoostActive = true
        return consumed
    }

    fun declineXpBoost() {
        xpBoostActive = false
    }

    /**
     * Claims the hint slot for the current card, so a double tap cannot spend two tokens. False
     * when the card already had its hint or the learner has none left.
     */
    fun claimHint(): Boolean {
        if (hintUsedForCurrentCard || hintTokensRemaining <= 0) return false
        hintUsedForCurrentCard = true
        return true
    }

    /**
     * Spends the token claimed by [claimHint]. Returns the tokens left, or null when the token
     * could not be consumed or the session moved on (the caller then hides the affordance).
     */
    suspend fun consumeHintToken(id: PracticeSessionId): Int? {
        val consumed = rewardRepo.tryConsumeBoost(id.userId, BoostType.HINT_TOKEN)
        if (!isCurrent(id)) return null
        hintTokensRemaining = if (consumed) (hintTokensRemaining - 1).coerceAtLeast(0) else 0
        return hintTokensRemaining.takeIf { consumed }
    }

    /** MC/cloze reveal the full answer; typed recall only gets the first letter (ponytail). */
    fun hintFor(question: PracticeQuestion): String = when {
        question.inputKind == InputKind.CHOICE -> question.answer
        question.mode == PracticeMode.TYPED_RECALL || question.mode == PracticeMode.SPEAK ->
            question.answer.take(1)
        else -> question.answer
    }

    /** Grades a tapped option. */
    fun choiceAnswer(question: PracticeQuestion, option: String): AnswerAttempt {
        val correct = option == question.answer
        return AnswerAttempt(correct, PracticeGrading.gradeForChoice(correct), question.answer)
    }

    /** Grades typed recall, keeping a one-edit near-miss (HARD) distinct from a miss (AGAIN). */
    fun textAnswer(question: PracticeQuestion, text: String): AnswerAttempt {
        val match = AnswerCheck.match(text, question.answer)
        return AnswerAttempt(
            correct = match != AnswerCheck.Match.WRONG,
            grade = PracticeGrading.gradeFor(match),
            answer = question.answer,
        )
    }

    /** Grades a spoken attempt, attaching the coaching key the screen localizes on a miss. */
    fun speechAnswer(question: PracticeQuestion, hypotheses: List<String>): AnswerAttempt {
        val match = SpeechMatch.match(hypotheses, question.answer)
        return AnswerAttempt(
            correct = match != AnswerCheck.Match.WRONG,
            grade = PracticeGrading.gradeFor(match),
            answer = question.answer,
            coaching = SpeechMatch.coachingHintFor(match),
        )
    }

    /**
     * Submits the grade claimed by [claimAnswer] for [card]. Returns null when the session moved
     * on before the submission started, so a stale grade never awards XP into the next profile.
     */
    suspend fun submitGrade(
        id: PracticeSessionId,
        card: WordWithProgress,
        attempt: AnswerAttempt,
        mode: PracticeMode? = null,
    ): GradedAnswer? {
        if (!isCurrent(id)) return null
        val result = reviewRepo.submitReview(
            userId = id.userId,
            word = card,
            grade = attempt.grade,
            xpBoostActive = xpBoostActive,
            mode = mode,
        )
        return GradedAnswer(
            correct = attempt.correct,
            xpEarned = result.xpEarned,
            starsEarned = if (attempt.correct) RewardEconomy.starsForCorrectAnswer() else 0,
            grade = attempt.grade,
            card = card,
        )
    }

    /** Freezes the settle inputs; call it synchronously at the final tap, before any launch. */
    fun settlement(id: PracticeSessionId, answeredCount: Int): SessionSettlement = SessionSettlement(
        id = id,
        completionKey = sessionKey,
        allCorrect = allCorrect,
        answeredCount = answeredCount,
    )

    /**
     * Settles a finished session. The keyed completion makes reward claims idempotent across
     * process death, and the chest is claimed for the *completing* learner even if they already
     * switched profiles — only the caller's UI update is identity-guarded, so a switch mid-settle
     * never drops a reward.
     */
    suspend fun finish(settlement: SessionSettlement): FinishedSession {
        val result = reviewRepo.finishSession(
            userId = settlement.id.userId,
            allCorrect = settlement.allCorrect,
            completionKey = settlement.completionKey,
        )
        val chestLoot = rewardRepo.openSessionChest(
            settlement.id.userId,
            settlement.completionKey,
            settlement.answeredCount,
        )
        return FinishedSession(
            result = result,
            chestLoot = chestLoot,
            finalStars = RewardEconomy.starsForSessionBonus(),
        )
    }

    data class SessionInventory(
        val xpBoosts: Int,
        val hintTokens: Int,
    )
}
