package com.vocablearn.ui.review

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.R
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.data.repository.toCard
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.Xp
import com.vocablearn.domain.practice.AnswerCheck
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeGrading
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeModeSelector
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeQuestionFactory
import com.vocablearn.domain.practice.SpeechMatch
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.domain.reward.RewardEconomy
import com.vocablearn.ui.components.WordListener
import com.vocablearn.ui.i18n.badgeLabel
import com.vocablearn.ui.i18n.questTitle
import com.vocablearn.ui.i18n.speechCoachingLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ReviewPhase { QUESTION, GRADED, DONE }

private data class ReviewSession(
    val userId: Long,
    val generation: Long,
)

data class ReviewUiState(
    val loading: Boolean = true,
    val phase: ReviewPhase = ReviewPhase.QUESTION,
    val index: Int = 0,
    val total: Int = 0,
    val question: PracticeQuestion? = null,
    val lastGrade: ReviewGrade? = null,
    val lastCorrect: Boolean = false,
    val correctAnswer: String = "",
    val lastXp: Long = 0,
    val lastStars: Int = 0,
    val lastHint: String = "",
    /** Short SPEAK-mode coaching for the last miss/near-miss (null otherwise). See ASR coaching. */
    val speechCoaching: String? = null,
    val xpThisSession: Long = 0,
    val sessionStars: Int = 0,
    val sessionBonus: Long = 0,
    val finishedMessage: String = "",
    val answering: Boolean = false,
    val finishing: Boolean = false,
    val xpBoostOfferPending: Boolean = false,
    val xpBoostConsuming: Boolean = false,
    val xpBoostError: String? = null,
    val xpBoostActive: Boolean = false,
    val hintAvailable: Boolean = false,
    val hintRevealed: String? = null,
    val hintPending: Boolean = false,
    val sessionChestLoot: ChestLoot? = null,
)

/**
 * Spaced-repetition review session: see a due word, recall it, reveal the answer, then grade
 * yourself Again/Hard/Good/Easy. Each grade feeds the SM-2 scheduler (see [com.vocablearn.domain.Sm2]).
 */
@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val reviewRepo: ReviewRepository,
    private val wordRepo: WordRepository,
    private val settings: SettingsManager,
    private val rewardRepo: RewardRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(ReviewUiState())
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()
    private val questComboCelebrationChannel = Channel<Long>(capacity = Channel.BUFFERED)
    val questComboCelebration: Flow<Long> = questComboCelebrationChannel.receiveAsFlow()
    private val queue = mutableListOf<WordWithProgress>()
    private var startedUserId: Long? = null
    private var userId: Long = 0
    private var sessionGeneration = 0L
    private var allCorrect = true
    private var answerSubmitted = false
    private var finishRequested = false
    private var sessionKey: String = ""
    private var hintTokensRemaining = 0
    private var hintUsedForCurrentCard = false

    fun start(userId: Long) {
        if (startedUserId == userId) return
        sessionGeneration += 1
        startedUserId = userId
        this.userId = userId
        val session = currentSession()
        sessionKey = UUID.randomUUID().toString()
        drainQuestComboCelebrations()
        queue.clear()
        allCorrect = true
        answerSubmitted = false
        finishRequested = false
        hintTokensRemaining = 0
        hintUsedForCurrentCard = false
        _state.value = ReviewUiState()
        viewModelScope.launch {
            val loaded = reviewRepo.reviewQueue(userId, 30)
            if (!isCurrent(session)) return@launch
            queue.addAll(loaded)
            if (queue.isEmpty()) {
                _state.value = ReviewUiState(
                    loading = false,
                    phase = ReviewPhase.DONE,
                    finishedMessage = appContext.getString(R.string.review_empty),
                )
                return@launch
            }
            val xpBoostCount = rewardRepo.boostCount(userId, BoostType.XP_BOOST)
            val hintCount = rewardRepo.boostCount(userId, BoostType.HINT_TOKEN)
            if (!isCurrent(session)) return@launch
            hintTokensRemaining = hintCount
            _state.value = _state.value.copy(xpBoostOfferPending = xpBoostCount > 0)
            show(0, session)
        }
    }

    private suspend fun show(i: Int, session: ReviewSession) {
        if (!isCurrent(session)) return
        val card = queue.getOrNull(i) ?: return
        val style = settings.practiceStyleNow(session.userId)
        val showPhonetic = settings.phoneticHintEnabledNow(session.userId)
        if (!isCurrent(session)) return
        val hasCloze = card.example.contains(card.text, ignoreCase = true)
        var mode = PracticeModeSelector.select(style, card.repetitions, hasCloze)
        if (mode == PracticeMode.SPEAK && !WordListener.isRecognitionAvailable(appContext)) {
            mode = PracticeMode.TYPED_RECALL
        }
        val pool = wordRepo.distractorPool(userId, card.wordId, 40)
        if (!isCurrent(session)) return
        val question = PracticeQuestionFactory.build(card.toCard(), pool, mode, showPhonetic = showPhonetic)
        answerSubmitted = false
        hintUsedForCurrentCard = false
        _state.value = _state.value.copy(
            loading = false,
            phase = ReviewPhase.QUESTION,
            index = i,
            total = queue.size,
            question = question,
            answering = false,
            hintAvailable = hintTokensRemaining > 0,
            hintRevealed = null,
            hintPending = false,
            speechCoaching = null,
        )
    }

    fun answerChoice(option: String) {
        val question = _state.value.question ?: return
        val correct = option == question.answer
        val grade = PracticeGrading.gradeForChoice(correct)
        gradeAnswer(correct, grade, question.answer)
    }

    fun answerText(text: String) {
        val question = _state.value.question ?: return
        val match = AnswerCheck.match(text, question.answer)
        val grade = PracticeGrading.gradeFor(match)
        gradeAnswer(match != AnswerCheck.Match.WRONG, grade, question.answer)
    }

    fun answerSpeech(hypotheses: List<String>) {
        val question = _state.value.question ?: return
        val match = SpeechMatch.match(hypotheses, question.answer)
        val grade = PracticeGrading.gradeFor(match)
        val coaching = SpeechMatch.coachingHintFor(match)?.let { appContext.speechCoachingLabel(it) }
        gradeAnswer(match != AnswerCheck.Match.WRONG, grade, question.answer, coaching)
    }

    private fun gradeAnswer(correct: Boolean, grade: ReviewGrade, answer: String, speechCoaching: String? = null) {
        val session = currentSession()
        if (!isCurrent(session) || answerSubmitted) return
        val card = queue.getOrNull(_state.value.index) ?: return
        val mode = _state.value.question?.mode
        answerSubmitted = true
        _state.value = _state.value.copy(answering = true)
        if (grade == ReviewGrade.AGAIN) allCorrect = false
        viewModelScope.launch {
            try {
                val result = reviewRepo.submitReview(session.userId, card, grade, xpBoostActive = _state.value.xpBoostActive, mode = mode)
                if (!isCurrent(session)) return@launch
                val starsEarned = if (correct) RewardEconomy.starsForCorrectAnswer() else 0
                _state.value = _state.value.copy(
                    phase = ReviewPhase.GRADED,
                    lastGrade = grade,
                    lastCorrect = correct,
                    correctAnswer = answer,
                    lastXp = result.xpEarned,
                    lastStars = starsEarned,
                    lastHint = hintFor(grade, card),
                    speechCoaching = speechCoaching,
                    xpThisSession = _state.value.xpThisSession + result.xpEarned,
                    sessionStars = _state.value.sessionStars + starsEarned,
                    answering = false,
                )
            } catch (cancelled: CancellationException) {
                if (isCurrent(session)) {
                    answerSubmitted = false
                    _state.value = _state.value.copy(answering = false)
                }
                throw cancelled
            } catch (_: Exception) {
                if (isCurrent(session)) {
                    answerSubmitted = false
                    _state.value = _state.value.copy(answering = false)
                }
            }
        }
    }

    fun next() {
        val current = _state.value
        if (finishRequested || current.phase == ReviewPhase.DONE) return
        val session = currentSession()
        if (!isCurrent(session)) return
        val nextIdx = current.index + 1
        if (nextIdx >= queue.size) {
            finishRequested = true
            _state.value = current.copy(finishing = true)
            finishAll(session, allCorrect)
        } else {
            viewModelScope.launch { show(nextIdx, session) }
        }
    }

    private fun finishAll(session: ReviewSession, sessionAllCorrect: Boolean) {
        val answeredCount = queue.size
        val key = sessionKey
        viewModelScope.launch {
            try {
                val result = reviewRepo.finishSession(session.userId, sessionAllCorrect, completionKey = key)
                // Claim the chest for the completing userId even if the learner has already
                // switched profiles — only the *UI update* below is guarded by isCurrent.
                val chestLoot = rewardRepo.openSessionChest(session.userId, key, answeredCount)
                if (!isCurrent(session)) return@launch
                // finishSession(completionKey = key) always grants the session-bonus stars.
                val finalStars = _state.value.sessionStars + RewardEconomy.starsForSessionBonus()
                val msg = buildString {
                    append(
                        appContext.getString(
                            R.string.review_done,
                            _state.value.xpThisSession + result.bonusXp,
                        ),
                    )
                    append('\n')
                    append(appContext.getString(R.string.session_stars_earned, finalStars))
                    result.unlockedBadge?.let { badge ->
                        append('\n')
                        append(
                            appContext.getString(
                                R.string.session_badge_unlocked,
                                appContext.badgeLabel(badge),
                            ),
                        )
                    }
                    if (result.dailyGoalMet) {
                        append('\n')
                        append(appContext.getString(R.string.session_daily_goal, Xp.DAILY_GOAL_BONUS))
                    }
                    result.completedQuests.forEach { quest ->
                        append('\n')
                        append(
                            appContext.getString(
                                R.string.session_quest_done,
                                appContext.questTitle(quest),
                                quest.xpReward,
                            ),
                        )
                    }
                    if (result.questComboMet) {
                        append('\n')
                        append(appContext.getString(R.string.session_all_quests, Xp.QUEST_COMBO))
                    }
                }
                _state.value = _state.value.copy(
                    phase = ReviewPhase.DONE,
                    sessionBonus = result.bonusXp,
                    sessionStars = finalStars,
                    finishedMessage = msg,
                    finishing = false,
                    sessionChestLoot = chestLoot,
                )
                if (result.questComboMet) {
                    questComboCelebrationChannel.trySend(session.userId)
                }
            } catch (cancelled: CancellationException) {
                if (isCurrent(session)) {
                    finishRequested = false
                    _state.value = _state.value.copy(finishing = false)
                }
                throw cancelled
            } catch (_: Exception) {
                if (!isCurrent(session)) return@launch
                _state.value = _state.value.copy(
                    phase = ReviewPhase.DONE,
                    finishedMessage = appContext.getString(R.string.session_bonus_save_failed),
                    finishing = false,
                )
            }
        }
    }

    /** Consumes one XP Boost and doubles XP on subsequent [submitReview] calls for this session. */
    fun useXpBoost() {
        val session = currentSession()
        if (!isCurrent(session) || _state.value.xpBoostConsuming) return
        // Keep the offer (and its blocking dialog) up until consume resolves — clearing
        // xpBoostOfferPending early would let a failed consume slip through unnoticed.
        _state.value = _state.value.copy(xpBoostConsuming = true, xpBoostError = null)
        viewModelScope.launch {
            val consumed = rewardRepo.tryConsumeBoost(session.userId, BoostType.XP_BOOST)
            if (!isCurrent(session)) return@launch
            _state.value = if (consumed) {
                _state.value.copy(xpBoostActive = true, xpBoostOfferPending = false, xpBoostConsuming = false)
            } else {
                _state.value.copy(
                    xpBoostConsuming = false,
                    xpBoostError = appContext.getString(R.string.boost_apply_failed),
                )
            }
        }
    }

    fun declineXpBoost() {
        if (_state.value.xpBoostConsuming) return
        _state.value = _state.value.copy(xpBoostOfferPending = false, xpBoostError = null)
    }

    /** Dismisses the session-chest loot dialog after the learner has seen it. */
    fun dismissSessionChest() {
        _state.value = _state.value.copy(sessionChestLoot = null)
    }

    /**
     * Consumes one Hint Token and reveals a hint for the current question. Never grades the
     * answer — the learner must still tap/type it themselves.
     */
    fun useHint() {
        val session = currentSession()
        if (!isCurrent(session)) return
        val question = _state.value.question ?: return
        if (hintUsedForCurrentCard || hintTokensRemaining <= 0) return
        hintUsedForCurrentCard = true
        val requestedWordId = question.wordId
        _state.value = _state.value.copy(hintPending = true)
        viewModelScope.launch {
            val consumed = rewardRepo.tryConsumeBoost(session.userId, BoostType.HINT_TOKEN)
            if (!isCurrent(session)) return@launch
            if (_state.value.question?.wordId != requestedWordId) return@launch
            if (consumed) hintTokensRemaining -= 1 else hintTokensRemaining = 0
            _state.value = if (consumed) {
                _state.value.copy(
                    hintRevealed = questionHintFor(question),
                    hintAvailable = hintTokensRemaining > 0,
                    hintPending = false,
                )
            } else {
                _state.value.copy(hintAvailable = false, hintPending = false)
            }
        }
    }

    /** MC/cloze reveal the full answer; typed/speak only gets the first letter (ponytail). */
    private fun questionHintFor(question: PracticeQuestion): String = when {
        question.inputKind == InputKind.CHOICE -> question.answer
        question.mode == PracticeMode.TYPED_RECALL || question.mode == PracticeMode.SPEAK ->
            question.answer.take(1)
        else -> question.answer
    }

    private fun currentSession(): ReviewSession = ReviewSession(
        userId = userId,
        generation = sessionGeneration,
    )

    private fun isCurrent(session: ReviewSession): Boolean =
        startedUserId == session.userId && sessionGeneration == session.generation

    private fun drainQuestComboCelebrations() {
        while (questComboCelebrationChannel.tryReceive().isSuccess) {
            // Drop transient events belonging to the previous user's session.
        }
    }

    private fun hintFor(grade: ReviewGrade, card: WordWithProgress): String = when (grade) {
        ReviewGrade.AGAIN -> appContext.getString(R.string.review_hint_again)
        ReviewGrade.HARD -> appContext.getString(R.string.review_hint_hard)
        ReviewGrade.GOOD -> if (card.intervalDays == 0) {
            appContext.getString(R.string.review_hint_good_tomorrow)
        } else {
            appContext.getString(R.string.review_hint_good_days, card.intervalDays)
        }
        ReviewGrade.EASY -> appContext.getString(R.string.review_hint_easy)
    }
}