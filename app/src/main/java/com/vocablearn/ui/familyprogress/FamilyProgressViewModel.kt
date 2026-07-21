package com.vocablearn.ui.familyprogress

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.R
import com.vocablearn.data.repository.FamilyProgressRepository
import com.vocablearn.data.repository.FamilyProgressSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FamilyProgressUiState(
    val loading: Boolean = true,
    val snapshot: FamilyProgressSnapshot? = null,
    val error: String? = null,
)

@HiltViewModel
class FamilyProgressViewModel @Inject constructor(
    private val familyProgressRepository: FamilyProgressRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(FamilyProgressUiState())
    val state: StateFlow<FamilyProgressUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val snapshot = familyProgressRepository.snapshot()
                _state.value = FamilyProgressUiState(
                    loading = false,
                    snapshot = snapshot,
                    error = null,
                )
            } catch (_: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = appContext.getString(R.string.err_family_load),
                    )
                }
            }
        }
    }
}
