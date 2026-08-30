package com.vocablearn.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.vocablearn.ui.backup.BackupScreen
import com.vocablearn.ui.explore.ExploreScreen
import com.vocablearn.ui.familyplay.FamilyPlayScreen
import com.vocablearn.ui.familyprogress.FamilyProgressScreen
import com.vocablearn.ui.home.HomeScreen
import com.vocablearn.ui.learn.LearnScreen
import com.vocablearn.ui.navigation.Route
import com.vocablearn.ui.profile.ProfileScreen
import com.vocablearn.ui.review.ReviewScreen
import com.vocablearn.ui.rewards.RewardsScreen
import com.vocablearn.ui.scan.ScanScreen
import com.vocablearn.ui.wordisles.WordIslesScreen

@Composable
fun NavGraph(
    navController: NavHostController,
    userId: Long,
    contentPadding: PaddingValues,
    onSignOut: () -> Unit,
    onSwitchUser: (Long) -> Unit = {},
) {
    NavHost(navController = navController, startDestination = Route.Home.path) {
        composable(Route.Home.path) {
            HomeScreen(
                userId = userId,
                contentPadding = contentPadding,
                onLearn = { navController.navigate(Route.Learn.path) },
                onReview = { navController.navigate(Route.Review.path) },
                onWordIsles = { navController.navigate(Route.WordIsles.path) },
                onSpellCheck = { navController.navigate(Route.SpellCheck.path) },
                onFamilyPlay = { navController.navigate(Route.FamilyPlay.path) },
                onExplore = { navController.navigate(Route.Explore.path) },
                onOpenWord = { id -> navController.navigate("word/$id") },
            )
        }
        composable(Route.Learn.path) {
            LearnScreen(
                userId = userId,
                contentPadding = contentPadding,
                onDone = { navController.popBackStack() },
                onChangeUnit = {
                    navController.popBackStack()
                    navController.navigate(Route.Explore.path)
                },
            )
        }
        composable(Route.Review.path) { ReviewScreen(userId = userId, contentPadding = contentPadding, onDone = { navController.popBackStack() }) }
        composable(Route.WordIsles.path) {
            WordIslesScreen(
                userId = userId,
                contentPadding = contentPadding,
                onBackHome = { navController.popBackStack() },
                onLearn = { navController.navigate(Route.Learn.path) },
                onReview = { navController.navigate(Route.Review.path) },
            )
        }
        composable(Route.Explore.path) {
            ExploreScreen(
                userId = userId,
                contentPadding = contentPadding,
                onOpenWord = { id -> navController.navigate("word/$id") },
                onScan = { navController.navigate(Route.Scan.path) },
                onReading = { navController.navigate(Route.Reading.path) },
            )
        }
        composable(Route.Reading.path) {
            com.vocablearn.ui.reading.ReadingScreen(
                userId = userId,
                contentPadding = contentPadding,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Route.Scan.path) { ScanScreen(userId = userId, contentPadding = contentPadding, onDone = { navController.popBackStack() }) }
        composable(Route.SpellCheck.path) {
            com.vocablearn.ui.spellcheck.SpellCheckScreen(
                userId = userId,
                contentPadding = contentPadding,
                onDone = { navController.popBackStack() },
            )
        }
        composable(Route.Backup.path) { BackupScreen(userId = userId, contentPadding = contentPadding) }
        composable(Route.Profile.path) {
            ProfileScreen(
                userId = userId,
                contentPadding = contentPadding,
                onSignOut = onSignOut,
                onOpenRewards = { navController.navigate(Route.Rewards.path) },
                onFamilyProgress = { navController.navigate(Route.FamilyProgress.path) },
                onFamilyPlay = { navController.navigate(Route.FamilyPlay.path) },
                // ponytail: back stack is kept across a switch; screens reload via userId.
                onSwitchUser = onSwitchUser,
            )
        }
        composable(Route.Rewards.path) {
            RewardsScreen(
                userId = userId,
                contentPadding = contentPadding,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Route.FamilyPlay.path) {
            FamilyPlayScreen(
                contentPadding = contentPadding,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Route.FamilyProgress.path) {
            FamilyProgressScreen(
                contentPadding = contentPadding,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Route.WordDetail.PATTERN) { backStackEntry ->
            val wordId = backStackEntry.arguments?.getString(Route.WordDetail.ARG)?.toLongOrNull() ?: return@composable
            com.vocablearn.ui.explore.WordDetailScreen(
                userId = userId,
                wordId = wordId,
                contentPadding = contentPadding,
                onBack = { navController.popBackStack() },
            )
        }
    }
}