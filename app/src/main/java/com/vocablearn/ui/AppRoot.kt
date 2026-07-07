package com.vocablearn.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.vocablearn.ui.navigation.Route
import com.vocablearn.ui.navigation.TopDestination

/**
 * The single composition root. If no learner is signed in, shows the login/user-picker screen;
 * otherwise shows the adaptive app scaffold hosting the NavGraph.
 */
@Composable
fun AppRoot(
    windowSizeClass: WindowSizeClass,
    rootViewModel: RootViewModel = hiltViewModel(),
) {
    val currentUserId by rootViewModel.currentUserId.collectAsStateWithLifecycle(null)
    val navController = rememberNavController()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (currentUserId) {
            null -> com.vocablearn.ui.login.LoginScreen()
            else -> AdaptiveScaffold(
                windowSizeClass = windowSizeClass,
                navController = navController,
                onNavigate = { dest -> rootViewModel.navigateTop(navController, dest) },
            ) { padding ->
                NavGraph(
                    navController = navController,
                    userId = currentUserId!!,
                    contentPadding = padding,
                    onSignOut = { rootViewModel.signOut() },
                )
            }
        }
    }
}