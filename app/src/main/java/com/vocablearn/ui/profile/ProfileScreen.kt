package com.vocablearn.ui.profile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import com.vocablearn.R
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.domain.Badge
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.theme.AppThemeCatalog
import com.vocablearn.domain.theme.AppThemeId
import com.vocablearn.ui.components.BadgeCard
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.components.StreakFlame
import com.vocablearn.ui.components.StatCard
import com.vocablearn.ui.components.XpBar
import com.vocablearn.ui.i18n.AppLanguage
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.theme.LocalAppThemePalette
import com.vocablearn.ui.theme.RewardPalette


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onSignOut: () -> Unit,
    onOpenRewards: () -> Unit,
    onFamilyProgress: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId) { viewModel.load(userId) }
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.setReminderEnabled(true, state.reminderHour)
    }

    val user = state.user
    var selectedLanguage by remember { mutableStateOf(AppLanguage.current()) }
    val openFamilyProgressCd = stringResource(R.string.cd_open_family_progress)
    val rewardsShopBlurb = stringResource(R.string.rewards_shop_blurb)
    val streakStart = stringResource(R.string.streak_start)
    val noBadgesTitle = stringResource(R.string.no_badges_title)
    val noBadgesSubtitle = stringResource(R.string.no_badges_subtitle)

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

        // Rewards shop entry point
        item {
            Card(
                onClick = onOpenRewards,
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("⭐", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.rewards_shop),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        val flair = listOfNotNull(state.equippedFrameEmoji, state.equippedTitleLabel)
                        Text(
                            if (flair.isEmpty()) rewardsShopBlurb else flair.joinToString("  ·  "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }

        // Streak timeline
        item {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StreakTimelineStep(day = 1, achieved = (user?.streakDays ?: 0) >= 1, label = streakStart)
                    StreakTimelineStep(day = 3, achieved = (user?.streakDays ?: 0) >= 3, label = "3")
                    StreakTimelineStep(day = 7, achieved = (user?.streakDays ?: 0) >= 7, label = "7")
                    StreakTimelineStep(day = 30, achieved = (user?.streakDays ?: 0) >= 30, label = "30")
                }
            }
        }

        // Stat row
        item {
            Row(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatCard(stringResource(R.string.stat_learned), state.learned.toString(), RewardPalette.sky, Modifier.weight(1f))
                StatCard(stringResource(R.string.stat_mastered), state.mastered.toString(), RewardPalette.grass, Modifier.weight(1f))
                StatCard(stringResource(R.string.stat_due_now), state.dueToday.toString(), RewardPalette.coral, Modifier.weight(1f))
            }
        }

        // Today accuracy
        item {
            StatCard(
                stringResource(R.string.stat_today),
                "${state.todayCorrect}/${state.todayReviews}",
                RewardPalette.grape,
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            )
        }

        item {
            OutlinedButton(
                onClick = onFamilyProgress,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = openFamilyProgressCd },
                shape = RoundedCornerShape(20.dp),
            ) {
                Text(stringResource(R.string.family_progress), fontWeight = FontWeight.Bold)
            }
        }

        item {
            Card(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.daily_goal), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsManager.GOAL_OPTIONS.forEach { goal ->
                            FilterChip(
                                selected = state.dailyGoal == goal,
                                onClick = { viewModel.setGoal(userId, goal) },
                                label = { Text(stringResource(R.string.goal_n_words, goal)) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.practice_style), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PracticeStyle.entries.forEach { style ->
                            FilterChip(
                                selected = state.practiceStyle == style,
                                onClick = { viewModel.setPracticeStyle(userId, style) },
                                label = { Text(style.labelText()) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.theme_look),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppThemePalette.current.accent,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeId.entries.forEach { theme ->
                            val unlocked = theme in state.unlockedThemes
                            val selected = state.equippedTheme == theme
                            val label = theme.labelText()
                            val need = when (theme) {
                                AppThemeId.SUNRISE -> 0
                                AppThemeId.LAGOON -> AppThemeCatalog.LAGOON_AT
                                AppThemeId.EMBER -> AppThemeCatalog.EMBER_AT
                            }
                            val remaining = (need - state.wordIslesStars).coerceAtLeast(0)
                            val chipCd = when {
                                !unlocked -> stringResource(R.string.cd_theme_locked, label, remaining)
                                selected -> stringResource(R.string.cd_theme_equipped, label)
                                else -> stringResource(R.string.cd_theme_equip, label)
                            }
                            FilterChip(
                                selected = selected,
                                enabled = unlocked,
                                onClick = { viewModel.equipTheme(userId, theme) },
                                label = {
                                    Text(
                                        if (unlocked) label
                                        else stringResource(R.string.theme_locked_earn, remaining),
                                    )
                                },
                                modifier = Modifier.semantics { contentDescription = chipCd },
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.settings_language),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { language ->
                            FilterChip(
                                selected = selectedLanguage == language,
                                onClick = {
                                    if (selectedLanguage == language) return@FilterChip
                                    selectedLanguage = language
                                    AppLanguage.apply(language)
                                },
                                label = { Text(language.nativeLabel) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.daily_reminder), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Switch(
                            checked = state.reminderEnabled,
                            onCheckedChange = { want ->
                                if (!want) {
                                    viewModel.setReminderEnabled(false, state.reminderHour)
                                    return@Switch
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setReminderEnabled(true, state.reminderHour)
                                }
                            },
                        )
                    }
                    Text(
                        stringResource(R.string.remind_me_at),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(16, 18, 20).forEach { hour ->
                            FilterChip(
                                selected = state.reminderHour == hour,
                                onClick = { viewModel.setReminderHour(hour, state.reminderEnabled) },
                                label = { Text("${hour}:00") },
                            )
                        }
                    }
                }
            }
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
                        Text(stringResource(R.string.other_learners), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.other_learners_hint),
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

        // Badges
        item {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Text(stringResource(R.string.badges), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if (state.achievements.isEmpty()) {
                    EmptyState(
                        title = noBadgesTitle,
                        subtitle = noBadgesSubtitle,
                    )
                } else {
                    val unlockedKeys = state.achievements.map { it.key }.toSet()
                    val allBadges = Badge.entries
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        allBadges.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { badge ->
                                    val unlocked = badge.key in unlockedKeys
                                    val date = state.achievements.find { it.key == badge.key }?.unlockedAt?.let { ts ->
                                        java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault())
                                            .format(java.util.Date(ts))
                                    }
                                    BadgeCard(badge = badge, unlocked = unlocked, unlockedDate = date, modifier = Modifier.weight(1f))
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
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
                Text(stringResource(R.string.sign_out), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StreakTimelineStep(day: Int, achieved: Boolean, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(50))
                .background(if (achieved) RewardPalette.gold else MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (achieved) "🔥" else "", fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = if (achieved) FontWeight.Bold else FontWeight.Normal)
    }
}
