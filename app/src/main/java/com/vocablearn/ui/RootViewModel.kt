package com.vocablearn.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.vocablearn.data.SessionManager
import com.vocablearn.ui.navigation.TopDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(
    private val sessionManager: SessionManager,
) : ViewModel() {

    val currentUserId = sessionManager.currentUserId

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