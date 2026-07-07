package com.vocablearn.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.WordRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeckWithProgress(
    val deck: DeckEntity,
    val wordCount: Int,
    val learnedCount: Int,
)

data class ExploreUiState(
    val loading: Boolean = true,
    val query: String = "",
    val searchResults: List<WordEntity> = emptyList(),
    val decks: List<DeckEntity> = emptyList(),
    val decksWithProgress: List<DeckWithProgress> = emptyList(),
    val selectedDeckId: Long? = null,
    val wordOfTheDay: WordEntity? = null,
)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val wordRepo: WordRepository,
    private val reviewRepo: ReviewRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ExploreUiState())
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()

    fun load(userId: Long) {
        viewModelScope.launch {
            wordRepo.observeDecks().collect { decks ->
                val withProgress = decks.map { deck ->
                    val total = wordRepo.deckWordCount(deck.id)
                    val learned = reviewRepo.learnedCount(userId) // ponytail: per-deck learned count needs a JOIN query; for v1 use global count
                    DeckWithProgress(deck, total, learned.coerceAtMost(total))
                }
                val wotd = wordRepo.wordOfTheDay()
                _state.value = _state.value.copy(
                    loading = false, decks = decks, decksWithProgress = withProgress,
                    wordOfTheDay = wotd,
                    searchResults = if (_state.value.query.isBlank()) wordRepo.search("", 50) else _state.value.searchResults
                )
            }
        }
    }

    fun setQuery(q: String) {
        _state.value = _state.value.copy(query = q)
        viewModelScope.launch {
            val results = wordRepo.search(q.ifBlank { "" }, 50)
            _state.value = _state.value.copy(searchResults = results)
        }
    }

    fun selectDeck(deckId: Long?) {
        _state.value = _state.value.copy(selectedDeckId = deckId)
        viewModelScope.launch {
            val results = if (deckId != null) {
                wordRepo.search("", 50).filter { it.deckId == deckId }
            } else {
                wordRepo.search(_state.value.query.ifBlank { "" }, 50)
            }
            _state.value = _state.value.copy(searchResults = results)
        }
    }
}
