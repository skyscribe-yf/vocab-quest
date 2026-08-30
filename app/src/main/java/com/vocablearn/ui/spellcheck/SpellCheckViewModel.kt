package com.vocablearn.ui.spellcheck

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.R
import com.vocablearn.data.ocr.OcrResult
import com.vocablearn.data.ocr.OcrService
import com.vocablearn.data.repository.CustomWordDraft
import com.vocablearn.data.repository.CustomWordWriteOutcome
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.ReviewGrade
import com.vocablearn.domain.curriculum.CurriculumUnit
import com.vocablearn.domain.practice.AnswerCheck
import com.vocablearn.domain.practice.WordCard
import com.vocablearn.domain.spellcheck.SpellCheckSession
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SpellCheckPhase { SETUP, SCAN, UNIT_PICK, EDIT, QUIZ, GRADED, SUMMARY }

data class SpellCheckUiState(
    val phase: SpellCheckPhase = SpellCheckPhase.SETUP,
    val loading: Boolean = false,
    val cameraPermissionGranted: Boolean = false,
    val scanning: Boolean = false,
    val ocrError: String? = null,
    val detectedWords: List<String> = emptyList(),
    val selectedWords: Set<String> = emptySet(),
    val drafts: List<CustomWordDraft> = emptyList(),
    // Quiz
    val total: Int = 0,
    val answered: Int = 0,
    val remaining: Int = 0,
    val round: Int = 1,
    val input: String = "",
    val current: WordCard? = null,
    // Graded feedback
    val lastCorrect: Boolean? = null,
    val lastNote: String? = null,
    // Summary
    val correctFirstTry: Int = 0,
    val wrongCount: Int = 0,
    val savedNote: String? = null,
    val error: String? = null,
)

@HiltViewModel
class SpellCheckViewModel @Inject constructor(
    private val wordRepo: WordRepository,
    private val reviewRepo: ReviewRepository,
    private val ocrService: OcrService,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(SpellCheckUiState())
    val state: StateFlow<SpellCheckUiState> = _state.asStateFlow()

    private var activeUserId: Long? = null
    private var session: SpellCheckSession? = null
    // Synthetic ids for scanned words that don't exist in the library yet.
    private var nextSyntheticId = -1L
    private val draftSyntheticIds = mutableMapOf<Int, Long>()

    fun start(userId: Long) {
        if (activeUserId == userId) return
        activeUserId = userId
        session = null
        nextSyntheticId = -1L
        draftSyntheticIds.clear()
        _state.value = SpellCheckUiState(cameraPermissionGranted = _state.value.cameraPermissionGranted)
    }

    fun onPermissionResult(granted: Boolean) {
        _state.update { it.copy(cameraPermissionGranted = granted) }
    }

    fun openScan() {
        _state.update { it.copy(phase = SpellCheckPhase.SCAN, error = null) }
    }

    fun openUnitPicker() {
        _state.update { it.copy(phase = SpellCheckPhase.UNIT_PICK, error = null) }
    }

    fun recognize(jpegBytes: ByteArray) {
        if (_state.value.scanning) return
        _state.update { it.copy(scanning = true, ocrError = null) }
        viewModelScope.launch {
            when (val result = ocrService.extractWords(jpegBytes)) {
                is OcrResult.Success -> _state.update {
                    if (result.words.isEmpty()) {
                        it.copy(
                            scanning = false,
                            ocrError = appContext.getString(R.string.spell_check_no_words),
                        )
                    } else {
                        it.copy(
                            scanning = false,
                            ocrError = null,
                            detectedWords = result.words,
                            // Select everything by default; kids deselect what they don't need.
                            selectedWords = result.words.toSet(),
                        )
                    }
                }
                OcrResult.Disabled -> _state.update {
                    it.copy(
                        scanning = false,
                        ocrError = appContext.getString(R.string.spell_check_ocr_disabled),
                    )
                }
                is OcrResult.Failure -> _state.update {
                    it.copy(
                        scanning = false,
                        ocrError = appContext.getString(R.string.spell_check_scan_failed),
                    )
                }
            }
        }
    }

    fun toggleSelected(word: String) {
        _state.update {
            it.copy(
                selectedWords = if (word in it.selectedWords) it.selectedWords - word else it.selectedWords + word,
                ocrError = null,
                error = null,
            )
        }
    }

    fun backToSetup() {
        _state.update {
            it.copy(
                phase = SpellCheckPhase.SETUP,
                loading = false,
                ocrError = null,
                detectedWords = emptyList(),
                selectedWords = emptySet(),
                drafts = emptyList(),
                error = null,
            )
        }
    }

    fun proceedToEdit() {
        val selected = _state.value.detectedWords.filter { it in _state.value.selectedWords }
        if (selected.isEmpty()) return
        val drafts = selected.map { CustomWordDraft(text = it, definition = "") }
        draftSyntheticIds.clear()
        _state.update {
            it.copy(
                phase = SpellCheckPhase.EDIT,
                detectedWords = emptyList(),
                selectedWords = emptySet(),
                drafts = drafts,
                ocrError = null,
                error = null,
            )
        }
    }

    fun pickUnit(userId: Long, unit: CurriculumUnit) {
        val tags = unit.seedTags ?: return
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val words = wordRepo.wordsByTags(userId, tags)
            val drafts = words.map {
                CustomWordDraft(
                    text = it.text,
                    definition = it.definition,
                    phonetic = it.phonetic,
                    partOfSpeech = it.partOfSpeech,
                    difficulty = it.difficulty,
                    tags = it.tags.ifBlank { tags },
                )
            }
            if (activeUserId != userId) return@launch
            _state.update {
                it.copy(
                    phase = SpellCheckPhase.EDIT,
                    loading = false,
                    drafts = drafts,
                    error = if (drafts.isEmpty()) {
                        appContext.getString(R.string.spell_check_no_unit_words)
                    } else {
                        null
                    },
                )
            }
        }
    }

    fun updateDraft(index: Int, draft: CustomWordDraft) {
        val drafts = _state.value.drafts
        if (index !in drafts.indices) return
        _state.update {
            it.copy(
                drafts = drafts.toMutableList().also { list -> list[index] = draft },
                error = null,
            )
        }
    }

    fun addDraft() {
        draftSyntheticIds[(_state.value.drafts.size)] = nextSyntheticId--
        _state.update { it.copy(drafts = it.drafts + CustomWordDraft(text = "", definition = ""), error = null) }
    }

    fun removeDraft(index: Int) {
        val drafts = _state.value.drafts
        if (index !in drafts.indices) return
        draftSyntheticIds.remove(index)
        _state.update {
            it.copy(
                drafts = drafts.toMutableList().also { list -> list.removeAt(index) },
                error = null,
            )
        }
    }

    fun startCheck() {
        val drafts = _state.value.drafts
        if (drafts.isEmpty()) return
        if (drafts.any { it.text.isBlank() || it.definition.isBlank() }) {
            _state.update { it.copy(error = appContext.getString(R.string.spell_check_err_definition)) }
            return
        }
        val cards = drafts.mapIndexed { index, draft ->
            val id = draftSyntheticIds.getOrPut(index) { nextSyntheticId-- }
            WordCard(
                id = id,
                text = draft.text.trim(),
                definition = draft.definition.trim(),
                phonetic = draft.phonetic.trim(),
                partOfSpeech = draft.partOfSpeech.trim(),
            )
        }
        session = SpellCheckSession(cards)
        _state.update {
            it.copy(
                phase = SpellCheckPhase.QUIZ,
                total = cards.size,
                answered = 0,
                remaining = cards.size,
                round = 1,
                input = "",
                current = cards.firstOrNull(),
                lastCorrect = null,
                lastNote = null,
                error = null,
            )
        }
    }

    fun updateInput(text: String) {
        _state.update { it.copy(input = text) }
    }

    fun submitAnswer(userId: Long) {
        val s = session ?: return
        val card = s.current ?: return
        val match = AnswerCheck.match(_state.value.input, card.text)
        val hit = match != AnswerCheck.Match.WRONG
        val firstWrong = !hit && card.id !in s.wrongOnceIds
        if (firstWrong) {
            persistWrong(userId, card)
        }
        s.answer(hit)
        val note = when {
            hit && match == AnswerCheck.Match.CLOSE ->
                appContext.getString(R.string.spell_check_close_hint, card.text)
            !hit -> appContext.getString(R.string.spell_check_wrong_hint, card.text)
            else -> null
        }
        val base = _state.value.copy(
            answered = s.answered,
            remaining = s.remaining,
            round = s.round,
            input = "",
            lastCorrect = hit,
            lastNote = note,
        )
        if (s.isDone) {
            _state.value = base.copy(
                phase = SpellCheckPhase.SUMMARY,
                current = null,
                correctFirstTry = s.correctOnFirstTry,
                wrongCount = s.wrongOnceIds.size,
                savedNote = if (s.wrongOnceIds.isNotEmpty()) {
                    appContext.getString(R.string.spell_check_saved_note)
                } else {
                    null
                },
            )
        } else {
            _state.value = base.copy(phase = SpellCheckPhase.GRADED)
        }
    }

    fun nextQuestion() {
        val s = session ?: return
        _state.update {
            it.copy(
                phase = SpellCheckPhase.QUIZ,
                input = "",
                current = s.current,
                lastCorrect = null,
                lastNote = null,
            )
        }
    }

    fun restart() {
        _state.update { it.copy(error = null) }
        startCheck()
    }

    /** Records one wrong word into the library and schedules it via SM-2 (AGAIN), exact once. */
    private fun persistWrong(userId: Long, card: WordCard) {
        viewModelScope.launch {
            runCatching {
                val existing = wordRepo.findVisibleByText(userId, card.text)
                val wordId = existing?.id ?: saveAsWrongWord(userId, card)
                val progress = wordId?.let { wordRepo.wordWithProgress(userId, it) }
                if (progress != null) {
                    reviewRepo.submitReview(userId, progress, ReviewGrade.AGAIN)
                }
            }
        }
    }

    private suspend fun saveAsWrongWord(userId: Long, card: WordCard): Long? {
        val result = wordRepo.saveCustomWords(
            userId = userId,
            drafts = listOf(
                CustomWordDraft(
                    text = card.text,
                    definition = card.definition,
                    phonetic = card.phonetic,
                    partOfSpeech = card.partOfSpeech,
                    difficulty = 3,
                ),
            ),
            newDeckName = appContext.getString(R.string.wrong_words_deck),
            source = "check",
        )
        return result.outcomes.firstNotNullOfOrNull { outcome ->
            when (outcome) {
                is CustomWordWriteOutcome.Created -> outcome.wordId
                is CustomWordWriteOutcome.Reused -> outcome.wordId
                else -> null
            }
        }
    }
}
