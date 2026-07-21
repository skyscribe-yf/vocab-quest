package com.vocablearn.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.navigation.TopDestination
import com.vocablearn.ui.theme.LocalAppThemePalette

/**
 * Adaptive shell. Phones get a bottom NavigationBar; tablets/expanded widths get a side
 * NavigationRail — both driven by the same [TopDestination] list so behavior stays consistent.
 * This is the "runs well on pad and phone" requirement (#1).
 */
@Composable
fun AdaptiveScaffold(
    windowSizeClass: WindowSizeClass,
    navController: NavHostController,
    onNavigate: (TopDestination) -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val dests = TopDestination.entries
    val showRail = windowSizeClass.widthSizeClass == WindowWidthSizeClass.Expanded
    val accent = LocalAppThemePalette.current.accent

    if (showRail) {
        Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                NavigationRail {
                    dests.forEach { dest ->
                        val label = dest.labelText()
                        NavigationRailItem(
                            selected = currentRoute == dest.route,
                            onClick = { onNavigate(dest) },
                            icon = { Icon(dest.icon, contentDescription = label) },
                            label = { Text(label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = accent,
                                selectedTextColor = accent,
                                indicatorColor = accent.copy(alpha = 0.18f),
                            ),
                        )
                    }
                }
                content(PaddingValues(0.dp))
            }
        }
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                NavigationBar {
                    dests.forEach { dest ->
                        val label = dest.labelText()
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = { onNavigate(dest) },
                            icon = { Icon(dest.icon, contentDescription = label) },
                            label = { Text(label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = accent,
                                selectedTextColor = accent,
                                indicatorColor = accent.copy(alpha = 0.18f),
                            ),
                        )
                    }
                }
            },
            content = content,
        )
    }
}
