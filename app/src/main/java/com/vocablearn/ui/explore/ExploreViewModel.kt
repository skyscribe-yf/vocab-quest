package com.vocablearn.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.WordRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExploreUiState(
    val loading: Boolean = true,
    val query: String = "",
    val searchResults: List<WordEntity> = emptyList(),
    val decks: List<DeckEntity> = emptyList(),
    val wordOfTheDay: WordEntity? = null,
)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val wordRepo: WordRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ExploreUiState())
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()

    fun load(userId: Long) {
        viewModelScope.launch {
            wordRepo.observeDecks().collect { decks ->
                val wotd = wordRepo.wordOfTheDay()
                val results = if (_state.value.query.isBlank()) wordRepo.search("", 50) else _state.value.searchResults
                _state.value = _state.value.copy(loading = false, decks = decks, wordOfTheDay = wotd, searchResults = results)
            }
        }
        // Initial search with empty query
        viewModelScope.launch {
            val results = wordRepo.search("", 50)
            val wotd = wordRepo.wordOfTheDay()
            _state.value = _state.value.copy(loading = false, searchResults = results, wordOfTheDay = wotd)
        }
    }

    fun setQuery(q: String) {
        _state.value = _state.value.copy(query = q)
        viewModelScope.launch {
            val results = wordRepo.search(q.ifBlank { "" }, 50)
            _state.value = _state.value.copy(searchResults = results)
        }
    }
}
