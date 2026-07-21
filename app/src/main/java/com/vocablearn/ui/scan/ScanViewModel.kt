package com.vocablearn.ui.scan

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.R
import com.vocablearn.data.csv.CsvImporter
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.repository.CustomWordDraft
import com.vocablearn.data.repository.CustomWordWriteOutcome
import com.vocablearn.data.repository.CustomWordsSaveResult
import com.vocablearn.data.repository.WordRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

enum class ScanPhase {
    CAPTURE,
    REVIEW,
    SAVING,
    RESULT,
}

data class ScanUiState(
    val phase: ScanPhase = ScanPhase.CAPTURE,
    val loading: Boolean = false,
    val cameraPermissionGranted: Boolean = false,
    val detectedWords: List<String> = emptyList(),
    val selectedWords: Set<String> = emptySet(),
    val drafts: List<CustomWordDraft> = emptyList(),
    val ownedDecks: List<DeckEntity> = emptyList(),
    val selectedDeckId: Long? = null,
    val newDeckName: String = "",
    val resultMessage: String? = null,
    val csvResultMessage: String? = null,
    val error: String? = null,
)

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val wordRepo: WordRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    // Accumulated set for dedup across frames
    private val accumulated = mutableSetOf<String>()
    private var activeUserId: Long? = null
    private var deckLoadJob: Job? = null
    private var writeJob: Job? = null

    fun onPermissionResult(granted: Boolean) {
        _state.value = _state.value.copy(cameraPermissionGranted = granted)
    }

    fun loadDecks(userId: Long) {
        if (activeUserId == userId && deckLoadJob?.isActive == true) return
        val profileChanged = activeUserId != null && activeUserId != userId
        activeUserId = userId
        deckLoadJob?.cancel()
        if (profileChanged) {
            writeJob?.cancel()
            accumulated.clear()
            _state.update {
                ScanUiState(cameraPermissionGranted = it.cameraPermissionGranted)
            }
        }
        deckLoadJob = viewModelScope.launch {
            val decks = wordRepo.ownedDecks(userId)
            if (activeUserId == userId) {
                _state.update { it.copy(ownedDecks = decks) }
            }
        }
    }

    fun addDetected(text: String) {
        if (_state.value.phase != ScanPhase.CAPTURE) return
        val tokens = text.split(Regex("[\\s\\n\\r]+"))
            .map { it.trim() }
            .filter { it.matches(Regex("[A-Za-z][A-Za-z'-]*")) && it.length >= 2 }
            .map { if (it.first().isLowerCase() && it.all { c -> c.isLowerCase() || c == '-' || c == '\'' }) it.replaceFirstChar { c -> c.uppercaseChar() } else it }
            .filter { it !in accumulated }
        if (tokens.isEmpty()) return
        accumulated.addAll(tokens)
        // Keep at most ~20
        val capped = accumulated.take(20)
        _state.value = _state.value.copy(detectedWords = capped.toList())
    }

    fun toggleSelected(word: String) {
        val current = _state.value.selectedWords
        _state.value = _state.value.copy(
            selectedWords = if (word in current) current - word else current + word,
            resultMessage = null,
            csvResultMessage = null,
            error = null,
        )
    }

    fun reviewSelected() {
        val selected = _state.value.detectedWords.filter { it in _state.value.selectedWords }
        if (selected.isEmpty()) return
        _state.value = _state.value.copy(
            phase = ScanPhase.REVIEW,
            drafts = selected.map { CustomWordDraft(text = it, definition = "") },
            error = null,
            resultMessage = null,
        )
    }

    fun updateDraft(index: Int, draft: CustomWordDraft) {
        val drafts = _state.value.drafts
        if (index !in drafts.indices) return
        _state.value = _state.value.copy(
            drafts = drafts.toMutableList().also { it[index] = draft },
            error = null,
        )
    }

    fun selectDeck(deckId: Long?) {
        _state.value = _state.value.copy(
            selectedDeckId = deckId,
            newDeckName = "",
            error = null,
        )
    }

    fun updateNewDeckName(name: String) {
        _state.value = _state.value.copy(newDeckName = name, selectedDeckId = null, error = null)
    }

    fun backToCapture() {
        _state.value = _state.value.copy(
            phase = ScanPhase.CAPTURE,
            drafts = emptyList(),
            error = null,
        )
    }

    fun saveDrafts(userId: Long) {
        val current = _state.value
        if (current.drafts.isEmpty()) return
        if (current.drafts.any { it.definition.isBlank() }) {
            _state.value = current.copy(
                error = appContext.getString(R.string.err_add_definition_every),
            )
            return
        }
        writeJob?.cancel()
        writeJob = viewModelScope.launch {
            _state.value = _state.value.copy(phase = ScanPhase.SAVING, loading = true, error = null)
            val result = wordRepo.saveCustomWords(
                userId = userId,
                drafts = current.drafts,
                existingDeckId = current.selectedDeckId,
                newDeckName = current.newDeckName.ifBlank {
                    appContext.getString(R.string.default_scan_deck)
                },
                source = "scan",
            )
            if (activeUserId != null && activeUserId != userId) return@launch
            accumulated.clear()
            _state.value = _state.value.copy(
                phase = ScanPhase.RESULT,
                loading = false,
                detectedWords = emptyList(),
                selectedWords = emptySet(),
                drafts = emptyList(),
                selectedDeckId = result.deckId,
                resultMessage = result.summary(
                    appContext,
                    verbRes = R.string.save_summary,
                ),
                csvResultMessage = null,
            )
        }
    }

    fun resetAfterResult() {
        _state.value = _state.value.copy(
            phase = ScanPhase.CAPTURE,
            resultMessage = null,
            csvResultMessage = null,
            error = null,
        )
    }

    fun importCsv(userId: Long, uri: Uri, context: Context) {
        writeJob?.cancel()
        writeJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val deckName = appContext.getString(
                    R.string.imported_deck_name,
                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()),
                )
                val result = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { reader ->
                        CsvImporter.parse(reader, deckId = 0L, source = "csv")
                    }
                    ?: throw IllegalStateException(appContext.getString(R.string.err_cannot_open_file))
                if (result.words.isNotEmpty()) {
                    val saved = wordRepo.saveCustomWords(
                        userId = userId,
                        drafts = result.words.map { word ->
                            CustomWordDraft(
                                text = word.text,
                                definition = word.definition,
                                phonetic = word.phonetic,
                                partOfSpeech = word.partOfSpeech,
                                example = word.example,
                                exampleTranslation = word.exampleTranslation,
                                difficulty = word.difficulty,
                                tags = word.tags,
                            )
                        },
                        newDeckName = deckName,
                        source = "csv",
                    )
                    if (activeUserId != null && activeUserId != userId) return@launch
                    val base = saved.summary(appContext, verbRes = R.string.import_summary)
                    val into = appContext.getString(R.string.import_into_deck, deckName)
                    val skipped = if (result.skipped > 0) {
                        " " + appContext.getString(R.string.csv_rows_skipped, result.skipped)
                    } else {
                        ""
                    }
                    _state.value = _state.value.copy(
                        csvResultMessage = "$base $into$skipped",
                        error = null,
                    )
                } else {
                    _state.value = _state.value.copy(
                        csvResultMessage = null,
                        error = result.errors.map { appContext.localizeCsvError(it) }
                            .joinToString("; ")
                            .ifEmpty { appContext.getString(R.string.err_no_words_in_file) },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    error = appContext.getString(R.string.err_import_failed, e.message.orEmpty()),
                )
            }
        }
    }
}

private fun Context.localizeCsvError(raw: String): String = when {
    raw == "Empty file" -> getString(R.string.csv_err_empty_file)
    raw.startsWith("Missing required column: ") -> getString(
        R.string.csv_err_missing_column,
        raw.removePrefix("Missing required column: "),
    )
    else -> raw
}

private fun CustomWordsSaveResult.summary(context: Context, verbRes: Int): String {
    val created = outcomes.count { it is CustomWordWriteOutcome.Created }
    val reused = outcomes.count { it is CustomWordWriteOutcome.Reused }
    val invalid = outcomes.count {
        it is CustomWordWriteOutcome.Invalid || it is CustomWordWriteOutcome.Forbidden
    }
    return buildString {
        append(context.getString(verbRes, created))
        if (reused > 0) {
            append(" ")
            append(context.getString(R.string.save_summary_reused, reused))
        }
        if (invalid > 0) {
            append(" ")
            append(context.getString(R.string.save_summary_skipped, invalid))
        }
    }
}
