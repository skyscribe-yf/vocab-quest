package com.vocablearn.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.data.local.AchievementEntity
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.components.StreakFlame
import com.vocablearn.ui.components.StatCard
import com.vocablearn.ui.components.XpBar
import com.vocablearn.ui.theme.RewardPalette

/** Friendly names for known achievement keys; unknown keys fall back to 🏅. */
private val AchievementLabels: Map<String, Pair<String, String>> = mapOf(
    "perfect_session" to ("🎯" to "Perfect Session"),
    "streak_2" to ("🔥" to "2-Day Streak"),
    "streak_3" to ("🔥" to "3-Day Streak"),
    "streak_5" to ("🔥" to "5-Day Streak"),
    "streak_7" to ("🔥" to "7-Day Streak"),
    "streak_10" to ("🔥" to "10-Day Streak"),
    "streak_14" to ("🔥" to "14-Day Streak"),
    "streak_30" to ("🔥" to "30-Day Streak"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onSignOut: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId) { viewModel.load(userId) }

    val user = state.user

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = contentPadding.calculateTopPadding(), start = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header: avatar, name, XP bar, streak
        item {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    UserRepository.avatarFor(user?.avatarSeed ?: ""),
                    style = MaterialTheme.typography.displayLarge,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    user?.name ?: "",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                XpBar(user?.totalXp ?: 0L, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                if (user != null) StreakFlame(user.streakDays)
            }
        }

        // Stat row
        item {
            Row(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatCard("Learned", state.learned.toString(), RewardPalette.sky, Modifier.weight(1f))
                StatCard("Mastered", state.mastered.toString(), RewardPalette.grass, Modifier.weight(1f))
                StatCard("Due now", state.dueToday.toString(), RewardPalette.coral, Modifier.weight(1f))
            }
        }

        // Today accuracy
        item {
            StatCard(
                "Today",
                "${state.todayCorrect}/${state.todayReviews}",
                RewardPalette.grape,
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            )
        }

        // Switch user info
        val otherUsers = state.allUsers.filter { it.id != userId }
        if (otherUsers.isNotEmpty()) {
            item {
                Card(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Other learners", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Sign out, then pick another learner.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        otherUsers.forEach { other ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(UserRepository.avatarFor(other.avatarSeed), style = MaterialTheme.typography.titleMedium)
                                Text("  ${other.name}", style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }

        // Achievements
        item {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Text("Achievements", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if (state.achievements.isEmpty()) {
                    EmptyState(
                        title = "No badges yet",
                        subtitle = "Review some words to earn your first!",
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.achievements.forEach { badge ->
                            AchievementBadge(badge)
                        }
                    }
                }
            }
        }

        // Sign out
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RewardPalette.coral),
                shape = RoundedCornerShape(20.dp),
            ) {
                Text("Sign out", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AchievementBadge(achievement: AchievementEntity) {
    val (emoji, name) = AchievementLabels[achievement.key] ?: ("🏅" to achievement.key.replace('_', ' '))
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(emoji, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(name, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
        }
    }
}
