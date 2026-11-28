package com.vocablearn.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.ui.graphics.vector.ImageVector

/** Single source of truth for navigation destinations + argument keys. */
sealed interface Route {
    val path: String

    data object Login : Route { override val path: String = "login" }
    data object Home : Route { override val path: String = "home" }

    data object Learn : Route { override val path: String = "learn" }
    data object Review : Route { override val path: String = "review" }
    data object WordIsles : Route { override val path: String = "word-isles" }
    data object Explore : Route { override val path: String = "explore" }
    data object Reading : Route { override val path: String = "reading" }
    data object Scan : Route { override val path: String = "scan" }
    data object SpellCheck : Route { override val path: String = "spell-check" }
    data object Backup : Route { override val path: String = "backup" }
    data object Profile : Route { override val path: String = "profile" }
    data object Rewards : Route { override val path: String = "rewards" }
    data object FamilyPlay : Route { override val path: String = "family-play" }
    data object FamilyProgress : Route { override val path: String = "family-progress" }

    data class WordDetail(val wordId: Long) : Route {
        override val path: String = "word/$wordId"
        companion object { const val PATTERN = "word/{wordId}"; const val ARG = "wordId" }
    }
}

enum class TopDestination(
    val route: String,
    val icon: ImageVector,
) {
    HOME("home", Icons.Filled.Home),
    REVIEW("review", Icons.Filled.Queue),
    EXPLORE("explore", Icons.Filled.Explore),
    BACKUP("backup", Icons.Filled.SettingsBackupRestore),
    PROFILE("profile", Icons.Filled.Person),
}