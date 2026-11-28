package com.vocablearn.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.vocablearn.data.SessionManager
import com.vocablearn.data.repository.ThemeRepository
import com.vocablearn.domain.theme.AppThemeId
import com.vocablearn.ui.navigation.TopDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RootViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val themeRepository: ThemeRepository,
) : ViewModel() {

    val currentUserId = sessionManager.currentUserId

    val equippedTheme: StateFlow<AppThemeId> = currentUserId
        .flatMapLatest { userId ->
            if (userId == null) flowOf(AppThemeId.SUNRISE)
            else themeRepository.observeEquipped(userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppThemeId.SUNRISE)

    fun signIn(userId: Long) = viewModelScope.launch { sessionManager.setCurrentUser(userId) }

    fun signOut() = viewModelScope.launch { sessionManager.clear() }

    /** Switch top-level destinations without growing the back stack. */
    fun navigateTop(navController: NavController, dest: TopDestination) {
        navController.navigate(dest.route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
}
