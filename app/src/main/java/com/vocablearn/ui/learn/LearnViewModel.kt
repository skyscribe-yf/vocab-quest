package com.vocablearn.ui.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.data.repository.toCard
import com.vocablearn.domain.practice.AnswerCheck
import com.vocablearn.domain.practice.PracticeGrading
import com.vocablearn.domain.practice.PracticeModeSelector
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.practice.PracticeQuestionFactory
import com.vocablearn.domain.ReviewGrade
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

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
    val xpThisSession: Long = 0,
    val correctCount: Int = 0,
    val sessionBonus: Long = 0,
    val finishedMessage: String = "",
)

/**
 * Gamified "learn new words" session: see the word, then a 4-choice quiz. Correct -> GOOD grade +
 * big XP; wrong -> AGAIN grade + tiny XP. The reward loop that pulls children back.
 */
@HiltViewModel
class LearnViewModel @Inject constructor(
    private val reviewRepo: ReviewRepository,
    private val wordRepo: WordRepository,
    private val settings: SettingsManager,
) : ViewModel() {

    private val _state = MutableStateFlow(LearnUiState())
    val state: StateFlow<LearnUiState> = _state.asStateFlow()
    private val queue = mutableListOf<WordWithProgress>()
    private var userId: Long = 0
    private var allCorrect = true

    fun start(userId: Long) {
        this.userId = userId
        viewModelScope.launch {
            queue.clear(); queue.addAll(reviewRepo.newQueue(userId, 10))
            if (queue.isEmpty()) {
                _state.value = LearnUiState(loading = false, phase = LearnPhase.DONE, finishedMessage = "No new words right now — explore or import some!")
                return@launch
            }
            showCard(0)
        }
    }

    private suspend fun showCard(i: Int) {
        val card = queue[i]
        val style = settings.practiceStyleNow(userId)
        val hasCloze = card.example.contains(card.text, ignoreCase = true)
        val mode = PracticeModeSelector.select(style, card.repetitions, hasCloze)
        val pool = wordRepo.distractorPool(card.wordId, 40)
        val question = PracticeQuestionFactory.build(card.toCard(), pool, mode)
        _state.value = LearnUiState(
            loading = false,
            phase = LearnPhase.INTRO,
            index = i,
            total = queue.size,
            word = card,
            question = question,
            xpThisSession = _state.value.xpThisSession,
            correctCount = _state.value.correctCount,
        )
    }

    fun beginQuiz() { _state.value = _state.value.copy(phase = LearnPhase.QUIZ) }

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
        if (!grade.correct) allCorrect = false
        viewModelScope.launch {
            val result = reviewRepo.submitReview(userId, card, grade)
            _state.value = _state.value.copy(
                phase = LearnPhase.RESULT,
                correct = correct,
                correctAnswer = answer,
                xpThisSession = _state.value.xpThisSession + result.xpEarned,
                correctCount = _state.value.correctCount + if (correct) 1 else 0,
            )
        }
    }

    fun next() {
        val nextIdx = _state.value.index + 1
        if (nextIdx >= queue.size) finishAll() else viewModelScope.launch { showCard(nextIdx) }
    }

    private fun finishAll() {
        viewModelScope.launch {
            val result = reviewRepo.finishSession(userId, allCorrect)
            val msg = buildString {
                append("Session complete! ⭐ ${_state.value.xpThisSession + result.bonusXp} XP earned.")
                result.unlockedBadge?.let { append("\n🏆 Badge: ${it.label}!") }
                if (result.dailyGoalMet) append("\n🎯 Daily goal complete! +${com.vocablearn.domain.Xp.DAILY_GOAL_BONUS} XP")
            }
            _state.value = _state.value.copy(
                phase = LearnPhase.DONE,
                sessionBonus = result.bonusXp,
                finishedMessage = msg,
            )
        }
    }
}