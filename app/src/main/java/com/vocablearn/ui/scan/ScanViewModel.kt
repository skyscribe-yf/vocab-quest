package com.vocablearn.ui.scan

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.csv.CsvImporter
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.WordRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class ScanUiState(
    val loading: Boolean = false,
    val cameraPermissionGranted: Boolean = false,
    val detectedWords: List<String> = emptyList(),
    val selectedWords: Set<String> = emptySet(),
    val csvResultMessage: String? = null,
    val error: String? = null,
)

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val wordRepo: WordRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    // Accumulated set for dedup across frames
    private val accumulated = mutableSetOf<String>()

    fun onPermissionResult(granted: Boolean) {
        _state.value = _state.value.copy(cameraPermissionGranted = granted)
    }

    fun addDetected(text: String) {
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
            csvResultMessage = null,
            error = null,
        )
    }

    fun importSelected(userId: Long) {
        val selected = _state.value.selectedWords
        if (selected.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            selected.forEach { word ->
                val id = wordRepo.addWord(
                    WordEntity(
                        text = word,
                        definition = "(tap to add a meaning)",
                        source = "scan",
                        deckId = 0L,
                    )
                )
                if (id > 0) count++
            }
            _state.value = _state.value.copy(
                csvResultMessage = "Imported $count word${if (count != 1) "s" else ""}",
                selectedWords = emptySet(),
            )
        }
    }

    fun importCsv(uri: Uri, context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val deckName = "Imported ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())}"
                val deckId = wordRepo.createDeck(deckName, builtIn = false)
                val reader = context.contentResolver.openInputStream(uri)?.let { InputStreamReader(it) }?.let { java.io.BufferedReader(it) }
                    ?: throw IllegalStateException("Cannot open file")
                val result = CsvImporter.parse(reader, deckId, "csv")
                if (result.words.isNotEmpty()) {
                    val withDeckId = result.words.map { it.copy(deckId = deckId) }
                    val added = wordRepo.addWords(withDeckId)
                    _state.value = _state.value.copy(
                        csvResultMessage = "Imported $added word${if (added != 1) "s" else ""} into \"$deckName\"${if (result.skipped > 0) " (${result.skipped} skipped)" else ""}",
                        error = null,
                    )
                } else {
                    _state.value = _state.value.copy(
                        csvResultMessage = null,
                        error = result.errors.joinToString("; ").ifEmpty { "No words found in file" },
                    )
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Import failed: ${e.message}")
            }
        }
    }
}
