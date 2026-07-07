package com.vocablearn.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.WordRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WordDetailUiState(
    val loading: Boolean = true,
    val word: WordEntity? = null,
)

@HiltViewModel
class WordDetailViewModel @Inject constructor(
    private val wordRepo: WordRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(WordDetailUiState())
    val state: StateFlow<WordDetailUiState> = _state.asStateFlow()

    fun load(userId: Long, wordId: Long) {
        viewModelScope.launch {
            wordRepo.observeWord(wordId).collect { word ->
                _state.value = WordDetailUiState(loading = false, word = word)
            }
        }
    }
}
