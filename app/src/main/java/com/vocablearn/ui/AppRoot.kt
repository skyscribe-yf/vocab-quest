package com.vocablearn.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.vocablearn.MainActivity
import com.vocablearn.data.p2p.PeerCoordinator
import com.vocablearn.ui.navigation.Route
import com.vocablearn.ui.theme.AppThemePalette
import com.vocablearn.ui.theme.LocalAppThemePalette
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PeerCoordinatorEntryPoint {
    fun peerCoordinator(): PeerCoordinator
}

/**
 * The single composition root. If no learner is signed in, shows the login/user-picker screen;
 * otherwise shows the adaptive app scaffold hosting the NavGraph.
 */
@Composable
fun AppRoot(
    windowSizeClass: WindowSizeClass,
    pendingOpenDestination: String? = null,
    onPendingOpenConsumed: () -> Unit = {},
    rootViewModel: RootViewModel = hiltViewModel(),
) {
    val currentUserId by rootViewModel.currentUserId.collectAsStateWithLifecycle(null)
    val equippedTheme by rootViewModel.equippedTheme.collectAsStateWithLifecycle()
    val themePalette = AppThemePalette.forId(equippedTheme)
    val navController = rememberNavController()
    val lifecycleOwner = LocalLifecycleOwner.current
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext

    CompositionLocalProvider(LocalAppThemePalette provides themePalette) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when (currentUserId) {
                null -> {
                    DisposableEffect(lifecycleOwner) {
                        val coordinator = EntryPointAccessors.fromApplication(
                            appContext,
                            PeerCoordinatorEntryPoint::class.java,
                        ).peerCoordinator()
                        coordinator.stop()
                        onDispose { }
                    }
                    com.vocablearn.ui.login.LoginScreen()
                }
                else -> {
                    DisposableEffect(currentUserId, lifecycleOwner) {
                        val coordinator = EntryPointAccessors.fromApplication(
                            appContext,
                            PeerCoordinatorEntryPoint::class.java,
                        ).peerCoordinator()
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_START -> coordinator.start(currentUserId!!)
                                Lifecycle.Event.ON_STOP -> coordinator.stop()
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                            coordinator.stop()
                        }
                    }
                    LaunchedEffect(pendingOpenDestination) {
                        if (pendingOpenDestination == MainActivity.DEST_REVIEW) {
                            navController.navigate(Route.Review.path) {
                                launchSingleTop = true
                            }
                        }
                        if (pendingOpenDestination != null) {
                            onPendingOpenConsumed()
                        }
                    }
                    AdaptiveScaffold(
                        windowSizeClass = windowSizeClass,
                        navController = navController,
                        onNavigate = { dest -> rootViewModel.navigateTop(navController, dest) },
                    ) { padding ->
                        NavGraph(
                            navController = navController,
                            userId = currentUserId!!,
                            contentPadding = padding,
                            onSignOut = { rootViewModel.signOut() },
                            onSwitchUser = { id -> rootViewModel.signIn(id) },
                        )
                    }
                }
            }
        }
    }
}
