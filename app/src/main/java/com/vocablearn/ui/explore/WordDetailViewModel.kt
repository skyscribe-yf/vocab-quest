package com.vocablearn.ui.explore

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.R
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.CustomWordDraft
import com.vocablearn.data.repository.CustomWordWriteOutcome
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.ui.i18n.customWordInvalidMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WordDetailUiState(
    val loading: Boolean = true,
    val word: WordEntity? = null,
    val canEdit: Boolean = false,
    val editing: Boolean = false,
    val draft: CustomWordDraft? = null,
    val ownedDecks: List<DeckEntity> = emptyList(),
    val selectedDeckId: Long? = null,
    val saving: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val deleted: Boolean = false,
)

@HiltViewModel
class WordDetailViewModel @Inject constructor(
    private val wordRepo: WordRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(WordDetailUiState())
    val state: StateFlow<WordDetailUiState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var mutationJob: Job? = null
    private var loadedUserId: Long? = null
    private var loadedWordId: Long? = null
    private var loadGeneration: Int = 0

    fun load(userId: Long, wordId: Long) {
        if (
            loadedUserId == userId &&
            loadedWordId == wordId &&
            loadJob?.isActive == true
        ) {
            return
        }
        loadedUserId = userId
        loadedWordId = wordId
        loadGeneration += 1
        loadJob?.cancel()
        mutationJob?.cancel()
        _state.value = WordDetailUiState()
        loadJob = viewModelScope.launch {
            val decks = wordRepo.ownedDecks(userId)
            wordRepo.observeWord(userId, wordId).collect { word ->
                _state.update { current ->
                    current.copy(
                        loading = false,
                        word = word,
                        canEdit = word?.ownerUserId == userId,
                        ownedDecks = decks,
                    )
                }
            }
        }
    }

    fun beginEdit() {
        val current = _state.value
        val word = current.word ?: return
        if (!current.canEdit) return
        _state.update {
            it.copy(
                editing = true,
                draft = word.toDraft(),
                selectedDeckId = word.deckId,
                message = null,
                error = null,
            )
        }
    }

    fun updateDraft(draft: CustomWordDraft) {
        if (!_state.value.editing) return
        _state.update { it.copy(draft = draft, error = null) }
    }

    fun selectDeck(deckId: Long) {
        if (!_state.value.editing) return
        _state.update { it.copy(selectedDeckId = deckId, error = null) }
    }

    fun cancelEdit() {
        _state.update {
            it.copy(
                editing = false,
                draft = null,
                selectedDeckId = null,
                error = null,
            )
        }
    }

    fun saveEdit(userId: Long) {
        val current = _state.value
        val word = current.word ?: return
        val draft = current.draft ?: return
        val deckId = current.selectedDeckId
        if (!current.canEdit || word.ownerUserId != userId) return
        if (draft.definition.isBlank()) {
            _state.update { it.copy(error = appContext.getString(R.string.err_definition_required)) }
            return
        }
        if (deckId == null) {
            _state.update { it.copy(error = appContext.getString(R.string.err_choose_deck)) }
            return
        }
        mutationJob?.cancel()
        val generation = loadGeneration
        mutationJob = viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null, message = null) }
            val outcome = wordRepo.updateCustomWord(userId, word.id, deckId, draft)
            if (!isCurrent(generation, userId, word.id)) return@launch
            when (outcome) {
                is CustomWordWriteOutcome.Updated -> _state.update {
                    it.copy(
                        editing = false,
                        draft = null,
                        selectedDeckId = null,
                        saving = false,
                        message = appContext.getString(R.string.msg_word_updated),
                    )
                }
                is CustomWordWriteOutcome.Reused -> _state.update {
                    it.copy(
                        saving = false,
                        error = appContext.getString(R.string.err_word_already_library),
                    )
                }
                is CustomWordWriteOutcome.Invalid -> _state.update {
                    it.copy(
                        saving = false,
                        error = appContext.customWordInvalidMessage(outcome.reason),
                    )
                }
                is CustomWordWriteOutcome.Forbidden -> _state.update {
                    it.copy(
                        saving = false,
                        error = appContext.getString(R.string.err_shared_readonly),
                    )
                }
                else -> _state.update {
                    it.copy(
                        saving = false,
                        error = appContext.getString(R.string.err_could_not_update),
                    )
                }
            }
        }
    }

    fun deleteWord(userId: Long) {
        val word = _state.value.word ?: return
        if (!_state.value.canEdit || word.ownerUserId != userId) return
        mutationJob?.cancel()
        val generation = loadGeneration
        mutationJob = viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null, message = null) }
            val outcome = wordRepo.deleteCustomWord(userId, word.id)
            if (!isCurrent(generation, userId, word.id)) return@launch
            when (outcome) {
                is CustomWordWriteOutcome.Deleted -> _state.update {
                    it.copy(
                        saving = false,
                        deleted = true,
                        message = appContext.getString(R.string.msg_word_deleted),
                    )
                }
                else -> _state.update {
                    it.copy(
                        saving = false,
                        error = appContext.getString(R.string.err_could_not_delete),
                    )
                }
            }
        }
    }

    private fun isCurrent(generation: Int, userId: Long, wordId: Long): Boolean =
        loadGeneration == generation &&
            loadedUserId == userId &&
            loadedWordId == wordId
}

private fun WordEntity.toDraft(): CustomWordDraft = CustomWordDraft(
    text = text,
    definition = definition,
    phonetic = phonetic,
    partOfSpeech = partOfSpeech,
    example = example,
    exampleTranslation = exampleTranslation,
    difficulty = difficulty,
    tags = tags,
)
