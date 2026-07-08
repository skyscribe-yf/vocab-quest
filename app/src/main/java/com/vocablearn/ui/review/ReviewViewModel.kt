package com.vocablearn.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.data.repository.toCard
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.practice.AnswerCheck
import com.vocablearn.domain.practice.PracticeGrading
import com.vocablearn.domain.practice.PracticeModeSelector
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeQuestionFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ReviewPhase { QUESTION, GRADED, DONE }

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
    val lastHint: String = "",
    val xpThisSession: Long = 0,
    val sessionBonus: Long = 0,
    val finishedMessage: String = "",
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
) : ViewModel() {

    private val _state = MutableStateFlow(ReviewUiState())
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()
    private val queue = mutableListOf<WordWithProgress>()
    private var userId: Long = 0
    private var allCorrect = true

    fun start(userId: Long) {
        this.userId = userId
        viewModelScope.launch {
            queue.clear(); queue.addAll(reviewRepo.reviewQueue(userId, 30))
            if (queue.isEmpty()) {
                _state.value = ReviewUiState(loading = false, phase = ReviewPhase.DONE, finishedMessage = "Nothing due right now — you're all caught up! 🎉")
                return@launch
            }
            show(0)
        }
    }

    private suspend fun show(i: Int) {
        val card = queue[i]
        val style = settings.practiceStyleNow(userId)
        val hasCloze = card.example.contains(card.text, ignoreCase = true)
        val mode = PracticeModeSelector.select(style, card.repetitions, hasCloze)
        val pool = wordRepo.distractorPool(card.wordId, 40)
        val question = PracticeQuestionFactory.build(card.toCard(), pool, mode)
        _state.value = _state.value.copy(
            loading = false,
            phase = ReviewPhase.QUESTION,
            index = i,
            total = queue.size,
            question = question,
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

    private fun gradeAnswer(correct: Boolean, grade: ReviewGrade, answer: String) {
        val card = queue[_state.value.index]
        if (grade == ReviewGrade.AGAIN) allCorrect = false
        viewModelScope.launch {
            val result = reviewRepo.submitReview(userId, card, grade)
            _state.value = _state.value.copy(
                phase = ReviewPhase.GRADED,
                lastGrade = grade,
                lastCorrect = correct,
                correctAnswer = answer,
                lastXp = result.xpEarned,
                lastHint = hintFor(grade, card),
                xpThisSession = _state.value.xpThisSession + result.xpEarned,
            )
        }
    }

    fun next() {
        val nextIdx = _state.value.index + 1
        if (nextIdx >= queue.size) {
            finishAll()
        } else {
            viewModelScope.launch { show(nextIdx) }
        }
    }

    private fun finishAll() {
        viewModelScope.launch {
            val result = reviewRepo.finishSession(userId, allCorrect)
            val msg = buildString {
                append("Review done! ⭐ ${_state.value.xpThisSession + result.bonusXp} XP earned.")
                result.unlockedBadge?.let { append("\n🏆 Badge unlocked: ${it.label}!") }
                if (result.dailyGoalMet) append("\n🎯 Daily goal complete! +${com.vocablearn.domain.Xp.DAILY_GOAL_BONUS} XP")
            }
            _state.value = _state.value.copy(
                phase = ReviewPhase.DONE,
                sessionBonus = result.bonusXp,
                finishedMessage = msg,
            )
        }
    }

    private fun hintFor(grade: ReviewGrade, card: WordWithProgress): String = when (grade) {
        ReviewGrade.AGAIN -> "See it again in a moment"
        ReviewGrade.HARD -> "Back in ~1 day"
        ReviewGrade.GOOD -> if (card.intervalDays == 0) "Back tomorrow" else "Back in ~${card.intervalDays} days"
        ReviewGrade.EASY -> "Spaced out — nice work!"
    }
}