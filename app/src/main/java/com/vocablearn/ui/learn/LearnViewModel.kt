package com.vocablearn.ui.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.ReviewGrade
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

enum class LearnPhase { INTRO, QUIZ, RESULT, DONE }

data class LearnUiState(
    val loading: Boolean = true,
    val phase: LearnPhase = LearnPhase.INTRO,
    val index: Int = 0,
    val total: Int = 0,
    val word: WordWithProgress? = null,
    val options: List<String> = emptyList(),
    val selectedOption: String? = null,
    val correct: Boolean = false,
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
        val distractors = wordRepo.search("", 40)
            .map { it.definition }.filter { it.isNotBlank() && it != card.definition }
            .distinct().shuffled(Random).take(3)
        val options = (distractors + card.definition).shuffled(Random)
        _state.value = LearnUiState(loading = false, phase = LearnPhase.INTRO, index = i, total = queue.size, word = card, options = options)
    }

    fun beginQuiz() { _state.value = _state.value.copy(phase = LearnPhase.QUIZ) }

    fun answer(option: String) {
        val card = queue[_state.value.index]
        val correct = option == card.definition
        if (!correct) allCorrect = false
        viewModelScope.launch {
            val result = reviewRepo.submitReview(userId, card, if (correct) ReviewGrade.GOOD else ReviewGrade.AGAIN)
            _state.value = _state.value.copy(
                phase = LearnPhase.RESULT,
                selectedOption = option,
                correct = correct,
                xpThisSession = _state.value.xpThisSession + result.xpEarned,
                correctCount = _state.value.correctCount + (if (correct) 1 else 0),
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