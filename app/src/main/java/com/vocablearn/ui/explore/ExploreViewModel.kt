package com.vocablearn.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.WordRepository
import com.vocablearn.domain.curriculum.CurriculumUnit
import com.vocablearn.domain.curriculum.UnitCatalog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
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
    val currentUnitId: String = UnitCatalog.DEFAULT_ID,
    val units: List<CurriculumUnit> = UnitCatalog.all,
)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val wordRepo: WordRepository,
    private val reviewRepo: ReviewRepository,
    private val settings: SettingsManager,
) : ViewModel() {

    private val _state = MutableStateFlow(ExploreUiState())
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()
    private var activeUserId: Long? = null
    private var loadJob: Job? = null
    private var searchJob: Job? = null

    fun load(userId: Long) {
        if (activeUserId == userId && loadJob?.isActive == true) return
        activeUserId = userId
        loadJob?.cancel()
        searchJob?.cancel()
        _state.update {
            it.copy(
                loading = true,
                decks = emptyList(),
                decksWithProgress = emptyList(),
                searchResults = emptyList(),
                wordOfTheDay = null,
                selectedDeckId = null,
            )
        }
        loadJob = viewModelScope.launch {
            wordRepo.observeDecks(userId).collectLatest { decks ->
                val withProgress = decks.map { deck ->
                    val total = wordRepo.deckWordCount(userId, deck.id)
                    val learned = reviewRepo.learnedCount(userId) // ponytail: per-deck learned count needs a JOIN query; for v1 use global count
                    DeckWithProgress(deck, total, learned.coerceAtMost(total))
                }
                val wotd = wordRepo.wordOfTheDay(userId)
                val query = _state.value.query
                val selectedDeckId = _state.value.selectedDeckId
                val results = if (selectedDeckId != null) {
                    wordRepo.search(userId, "", 50).filter { it.deckId == selectedDeckId }
                } else {
                    wordRepo.search(userId, query.ifBlank { "" }, 50)
                }
                val currentUnitId = settings.currentUnitIdNow(userId)
                if (activeUserId == userId) {
                    _state.update {
                        it.copy(
                            loading = false,
                            decks = decks,
                            decksWithProgress = withProgress,
                            wordOfTheDay = wotd,
                            currentUnitId = currentUnitId,
                            searchResults = if (
                                it.query == query &&
                                it.selectedDeckId == selectedDeckId
                            ) {
                                results
                            } else {
                                it.searchResults
                            },
                        )
                    }
                }
            }
        }
    }

    fun setQuery(q: String) {
        _state.value = _state.value.copy(query = q)
        val userId = activeUserId ?: return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val results = wordRepo.search(userId, q.ifBlank { "" }, 50)
            if (activeUserId == userId && _state.value.query == q) {
                _state.update { it.copy(searchResults = results) }
            }
        }
    }

    fun selectUnit(unitId: String) {
        val userId = activeUserId ?: return
        viewModelScope.launch {
            settings.setCurrentUnitId(userId, unitId)
            if (activeUserId == userId) {
                _state.update { it.copy(currentUnitId = settings.currentUnitIdNow(userId)) }
            }
        }
    }

    fun selectDeck(deckId: Long?) {
        _state.value = _state.value.copy(selectedDeckId = deckId)
        val userId = activeUserId ?: return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val results = if (deckId != null) {
                wordRepo.search(userId, "", 50).filter { it.deckId == deckId }
            } else {
                wordRepo.search(userId, _state.value.query.ifBlank { "" }, 50)
            }
            if (activeUserId == userId && _state.value.selectedDeckId == deckId) {
                _state.update { it.copy(searchResults = results) }
            }
        }
    }
}
