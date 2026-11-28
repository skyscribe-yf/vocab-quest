package com.vocablearn.ui.learn

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.R
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.RewardRepository
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.data.repository.toCard
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeModeSelector
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeQuestionFactory
import com.vocablearn.domain.practice.WordCard
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.ui.components.WordListener
import com.vocablearn.ui.i18n.speechCoachingLabel
import com.vocablearn.ui.practice.AnswerAttempt
import com.vocablearn.ui.practice.CompletionCopy
import com.vocablearn.ui.practice.PracticeSessionId
import com.vocablearn.ui.practice.PracticeSessionRunner
import com.vocablearn.ui.practice.SessionSettlement
import com.vocablearn.ui.practice.sessionCompletionMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

enum class LearnPhase { INTRO, QUIZ, RESULT, DONE }

data class LearnUiState(
    val loading: Boolean = true,
    val phase: LearnPhase = LearnPhase.INTRO,
    val index: Int = 0,
    val total: Int = 0,
    val word: WordWithProgress? = null,
    val question: PracticeQuestion? = null,
    val correct: Boolean = false,
    val correctAnswer: String = "",
    /** Short SPEAK-mode coaching for the last miss/near-miss (null otherwise). See ASR coaching. */
    val speechCoaching: String? = null,
    val xpThisSession: Long = 0,
    val correctCount: Int = 0,
    val lastStars: Int = 0,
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
    val emptyUnit: Boolean = false,
)

/**
 * Gamified "learn new words" session: see the word, then a 4-choice quiz. Correct -> GOOD grade +
 * big XP; wrong -> AGAIN grade + tiny XP. The reward loop that pulls children back.
 *
 * Bookkeeping (queue, session identity, answer de-duplication, boost/hint spend, reward
 * settlement) lives in [PracticeSessionRunner]; this class owns the unit-scoped queue, the
 * first-exposure Chinese mode rotation, and the mapping onto [LearnUiState].
 */
@HiltViewModel
class LearnViewModel @Inject constructor(
    private val reviewRepo: ReviewRepository,
    private val wordRepo: WordRepository,
    private val settings: SettingsManager,
    private val rewardRepo: RewardRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val runner = PracticeSessionRunner(reviewRepo, rewardRepo)

    private val _state = MutableStateFlow(LearnUiState())
    val state: StateFlow<LearnUiState> = _state.asStateFlow()
    private val questComboCelebrationChannel = Channel<Long>(capacity = Channel.BUFFERED)
    val questComboCelebration: Flow<Long> = questComboCelebrationChannel.receiveAsFlow()
    private var startedUserId: Long? = null
    private var userId: Long = 0
    private var sessionGeneration = 0L
    private var finishRequested = false
    private var chineseChoiceModeCount = 0

    fun start(userId: Long) {
        if (startedUserId == userId) return
        sessionGeneration += 1
        startedUserId = userId
        this.userId = userId
        val session = currentSession()
        runner.begin(userId, sessionGeneration)
        drainQuestComboCelebrations()
        finishRequested = false
        chineseChoiceModeCount = 0
        _state.value = LearnUiState()
        viewModelScope.launch {
            val unit = UnitCatalog.resolve(settings.currentUnitIdNow(session.userId))
            val loaded = reviewRepo.newQueue(session.userId, 10, UnitCatalog.scopeFor(unit))
            if (!isCurrent(session)) return@launch
            runner.setQueue(loaded)
            if (loaded.isEmpty()) {
                _state.value = LearnUiState(
                    loading = false,
                    phase = LearnPhase.DONE,
                    finishedMessage = appContext.getString(R.string.learn_empty),
                    emptyUnit = true,
                )
                return@launch
            }
            val inventory = runner.loadInventory(session) ?: return@launch
            _state.value = _state.value.copy(xpBoostOfferPending = inventory.xpBoosts > 0)
            showCard(0, session)
        }
    }

    private suspend fun showCard(i: Int, session: PracticeSessionId) {
        if (!isCurrent(session)) return
        val card = runner.cardAt(i) ?: return
        val style = settings.practiceStyleNow(session.userId)
        val showPhonetic = settings.phoneticHintEnabledNow(session.userId)
        if (!isCurrent(session)) return
        val pool = wordRepo.distractorPool(session.userId, card.wordId, 40)
        if (!isCurrent(session)) return
        val hasCloze = card.example.contains(card.text, ignoreCase = true)
        var mode = chineseLearnMode(card.repetitions, card.toCard(), pool)
            ?: PracticeModeSelector.select(style, card.repetitions, hasCloze)
        // Fall back when on-device ASR is missing so sessions never hard-block.
        if (mode == PracticeMode.SPEAK && !WordListener.isRecognitionAvailable(appContext)) {
            mode = PracticeMode.TYPED_RECALL
        }
        val question = PracticeQuestionFactory.build(card.toCard(), pool, mode, showPhonetic = showPhonetic)
        runner.clearAnswerState()
        _state.value = LearnUiState(
            loading = false,
            phase = LearnPhase.INTRO,
            index = i,
            total = runner.queue.size,
            word = card,
            question = question,
            xpThisSession = _state.value.xpThisSession,
            correctCount = _state.value.correctCount,
            xpBoostOfferPending = _state.value.xpBoostOfferPending,
            xpBoostActive = _state.value.xpBoostActive,
            hintAvailable = runner.hintTokensRemaining > 0,
        )
    }

    /** Learn-only first-exposure variety; Review and Trails stay with PracticeModeSelector. */
    private fun chineseLearnMode(
        repetitions: Int,
        target: WordCard,
        pool: List<WordCard>,
    ): PracticeMode? {
        if (repetitions != 0 ||
            target.exampleTranslation.isBlank() ||
            !PracticeQuestionFactory.canBuildChineseChoice(target, pool)
        ) {
            return null
        }
        val mode = if (chineseChoiceModeCount % 2 == 0) {
            PracticeMode.CHINESE_MEANING_CHOICE
        } else {
            PracticeMode.CHINESE_REVERSE_CHOICE
        }
        chineseChoiceModeCount += 1
        return mode
    }

    fun beginQuiz() { _state.value = _state.value.copy(phase = LearnPhase.QUIZ) }

    fun answerChoice(option: String) {
        val question = _state.value.question ?: return
        gradeAnswer(runner.choiceAnswer(question, option))
    }

    fun answerText(text: String) {
        val question = _state.value.question ?: return
        gradeAnswer(runner.textAnswer(question, text))
    }

    fun answerSpeech(hypotheses: List<String>) {
        val question = _state.value.question ?: return
        gradeAnswer(runner.speechAnswer(question, hypotheses))
    }

    private fun gradeAnswer(attempt: AnswerAttempt) {
        val question = _state.value.question ?: return
        val session = currentSession()
        if (!isCurrent(session)) return
        val card = runner.cardAt(_state.value.index) ?: return
        if (!runner.claimAnswer(session, attempt.grade)) return
        val coaching = attempt.coaching?.let { appContext.speechCoachingLabel(it) }
        _state.value = _state.value.copy(answering = true)
        viewModelScope.launch {
            try {
                val graded = runner.submitGrade(session, card, attempt, question.mode) ?: return@launch
                if (!isCurrent(session)) return@launch
                _state.value = _state.value.copy(
                    phase = LearnPhase.RESULT,
                    correct = graded.correct,
                    correctAnswer = attempt.answer,
                    speechCoaching = coaching,
                    xpThisSession = _state.value.xpThisSession + graded.xpEarned,
                    correctCount = _state.value.correctCount + if (graded.correct) 1 else 0,
                    lastStars = graded.starsEarned,
                    sessionStars = _state.value.sessionStars + graded.starsEarned,
                    answering = false,
                )
            } catch (cancelled: CancellationException) {
                if (isCurrent(session)) {
                    runner.rollbackAnswerSubmission()
                    _state.value = _state.value.copy(answering = false)
                }
                throw cancelled
            } catch (_: Exception) {
                if (isCurrent(session)) {
                    runner.rollbackAnswerSubmission()
                    _state.value = _state.value.copy(answering = false)
                }
            }
        }
    }

    fun next() {
        val current = _state.value
        if (finishRequested || current.phase == LearnPhase.DONE) return
        val session = currentSession()
        if (!isCurrent(session)) return
        val nextIdx = current.index + 1
        if (nextIdx >= runner.queue.size) {
            finishRequested = true
            _state.value = current.copy(finishing = true)
            finishAll(runner.settlement(session, runner.queue.size))
        } else {
            viewModelScope.launch { showCard(nextIdx, session) }
        }
    }

    private fun finishAll(settlement: SessionSettlement) {
        val session = settlement.id
        viewModelScope.launch {
            try {
                val finished = runner.finish(settlement)
                if (!isCurrent(session)) return@launch
                // finishSession(completionKey = …) always grants the session-bonus stars.
                val finalStars = _state.value.sessionStars + finished.finalStars
                _state.value = _state.value.copy(
                    phase = LearnPhase.DONE,
                    sessionBonus = finished.result.bonusXp,
                    sessionStars = finalStars,
                    finishedMessage = completionMessage(finished.result, finalStars),
                    finishing = false,
                    sessionChestLoot = finished.chestLoot,
                )
                if (finished.result.questComboMet) {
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
                    phase = LearnPhase.DONE,
                    finishedMessage = appContext.getString(R.string.session_bonus_save_failed),
                    finishing = false,
                )
            }
        }
    }

    private fun completionMessage(result: SessionResult, sessionStars: Int): String =
        appContext.sessionCompletionMessage(
            result = result,
            copy = LEARN_COMPLETION,
            xpThisSession = _state.value.xpThisSession,
            sessionStars = sessionStars,
        )

    /** Consumes one XP Boost and doubles XP on subsequent [ReviewRepository.submitReview] calls. */
    fun useXpBoost() {
        val session = currentSession()
        if (!isCurrent(session) || _state.value.xpBoostConsuming) return
        // Keep the offer (and its blocking dialog) up until consume resolves — clearing
        // xpBoostOfferPending early would let a failed consume slip through unnoticed.
        _state.value = _state.value.copy(xpBoostConsuming = true, xpBoostError = null)
        viewModelScope.launch {
            val consumed = runner.consumeXpBoost(session)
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
        runner.declineXpBoost()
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
        if (!runner.claimHint()) return
        val requestedWordId = question.wordId
        _state.value = _state.value.copy(hintPending = true)
        viewModelScope.launch {
            val remaining = runner.consumeHintToken(session)
            if (!isCurrent(session)) return@launch
            if (_state.value.question?.wordId != requestedWordId) return@launch
            _state.value = if (remaining != null) {
                _state.value.copy(
                    hintRevealed = runner.hintFor(question),
                    hintAvailable = remaining > 0,
                    hintPending = false,
                )
            } else {
                _state.value.copy(hintAvailable = false, hintPending = false)
            }
        }
    }

    private fun currentSession(): PracticeSessionId = PracticeSessionId(
        userId = userId,
        generation = sessionGeneration,
    )

    private fun isCurrent(session: PracticeSessionId): Boolean =
        startedUserId == session.userId &&
            sessionGeneration == session.generation &&
            runner.isCurrent(session)

    private fun drainQuestComboCelebrations() {
        while (questComboCelebrationChannel.tryReceive().isSuccess) {
            // Drop transient events belonging to the previous user's session.
        }
    }

    private companion object {
        val LEARN_COMPLETION = CompletionCopy(
            headline = R.string.learn_session_complete,
            badgeLine = R.string.session_badge,
        )
    }
}
