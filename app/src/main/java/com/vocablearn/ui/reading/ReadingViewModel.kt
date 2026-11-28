package com.vocablearn.ui.reading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.local.WordWithProgress
import com.vocablearn.data.repository.PassageListItem
import com.vocablearn.data.repository.ReadingRepository
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.domain.practice.AnswerCheck
import com.vocablearn.domain.practice.PracticeGrading
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.domain.reading.Passage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ReadingPhase { LIST, READ, QUESTION, GRADED, DONE }

data class ReadingUiState(
    val loading: Boolean = true,
    val phase: ReadingPhase = ReadingPhase.LIST,
    val passages: List<PassageListItem> = emptyList(),
    val passage: Passage? = null,
    val questions: List<PracticeQuestion> = emptyList(),
    val targets: List<WordWithProgress> = emptyList(),
    val index: Int = 0,
    val question: PracticeQuestion? = null,
    val lastCorrect: Boolean = false,
    val correctAnswer: String = "",
    val xpThisSession: Long = 0,
    val answering: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class ReadingViewModel @Inject constructor(
    private val readingRepo: ReadingRepository,
    private val reviewRepo: ReviewRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ReadingUiState())
    val state: StateFlow<ReadingUiState> = _state.asStateFlow()

    private var userId: Long = 0L

    fun load(userId: Long) {
        this.userId = userId
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, errorMessage = null)
            val passages = readingRepo.listPassages(userId)
            _state.value = ReadingUiState(
                loading = false,
                phase = ReadingPhase.LIST,
                passages = passages,
            )
        }
    }

    fun openPassage(passageId: String) {
        viewModelScope.launch {
            val session = readingRepo.startSession(userId, passageId)
            if (session == null) {
                _state.value = _state.value.copy(errorMessage = "missing_targets")
                return@launch
            }
            _state.value = _state.value.copy(
                phase = ReadingPhase.READ,
                passage = session.passage,
                questions = session.questions,
                targets = session.targets,
                index = 0,
                question = null,
                xpThisSession = 0,
                errorMessage = null,
            )
        }
    }

    fun beginQuestions() {
        val current = _state.value
        val first = current.questions.firstOrNull() ?: return
        _state.value = current.copy(phase = ReadingPhase.QUESTION, index = 0, question = first)
    }

    fun answerChoice(option: String) {
        val question = _state.value.question ?: return
        val correct = option == question.answer
        grade(correct, PracticeGrading.gradeForChoice(correct), question)
    }

    fun answerText(text: String) {
        val question = _state.value.question ?: return
        val match = AnswerCheck.match(text, question.answer)
        grade(match != AnswerCheck.Match.WRONG, PracticeGrading.gradeFor(match), question)
    }

    private fun grade(
        correct: Boolean,
        grade: com.vocablearn.domain.ReviewGrade,
        question: PracticeQuestion,
    ) {
        if (_state.value.answering) return
        val target = _state.value.targets.firstOrNull { it.wordId == question.wordId } ?: return
        _state.value = _state.value.copy(answering = true)
        viewModelScope.launch {
            val result = reviewRepo.submitReview(userId, target, grade, mode = question.mode)
            _state.value = _state.value.copy(
                phase = ReadingPhase.GRADED,
                lastCorrect = correct,
                correctAnswer = question.answer,
                xpThisSession = _state.value.xpThisSession + result.xpEarned,
                answering = false,
            )
        }
    }

    fun next() {
        val current = _state.value
        val nextIndex = current.index + 1
        if (nextIndex >= current.questions.size) {
            viewModelScope.launch {
                current.passage?.let { readingRepo.markCompleted(userId, it.id) }
                val passages = readingRepo.listPassages(userId)
                _state.value = current.copy(
                    phase = ReadingPhase.DONE,
                    passages = passages,
                )
            }
        } else {
            _state.value = current.copy(
                phase = ReadingPhase.QUESTION,
                index = nextIndex,
                question = current.questions[nextIndex],
            )
        }
    }

    fun backToList() {
        load(userId)
    }
}
