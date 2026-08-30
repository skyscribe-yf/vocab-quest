package com.vocablearn.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.vocablearn.R
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.domain.Badge
import com.vocablearn.domain.NextStep
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.ui.components.BadgeUnlockScreen
import com.vocablearn.ui.components.ChestLootDialog
import com.vocablearn.ui.components.ConfettiOverlay
import com.vocablearn.ui.components.DailyChestCard
import com.vocablearn.ui.components.DailyGoalRing
import com.vocablearn.ui.components.QuestCard
import com.vocablearn.ui.components.StreakFlame
import com.vocablearn.ui.components.StatCard
import com.vocablearn.ui.components.XpBar
import com.vocablearn.ui.i18n.detailText
import com.vocablearn.ui.i18n.titleRes
import com.vocablearn.ui.i18n.titleText
import com.vocablearn.ui.theme.LocalAppThemePalette
import com.vocablearn.ui.theme.RewardPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@Composable
fun HomeScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onLearn: () -> Unit,
    onReview: () -> Unit,
    onWordIsles: () -> Unit,
    onSpellCheck: () -> Unit,
    onFamilyPlay: () -> Unit,
    onExplore: () -> Unit,
    onOpenWord: (Long) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(userId, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.load(userId)
                delay(viewModel.nextQuestRefreshDelayMillis())
            }
        }
    }

    val next = state.nextStep
    val user = state.user

    var showConfetti by remember { mutableStateOf(false) }
    var levelUpLevel by remember { mutableStateOf(0) }
    var unlockedBadge by remember { mutableStateOf<Badge?>(null) }
    var chestLoot by remember { mutableStateOf<ChestLoot?>(null) }

    LaunchedEffect(Unit) {
        viewModel.levelUp.collectLatest { level ->
            levelUpLevel = level
            showConfetti = true
        }
    }
    LaunchedEffect(Unit) {
        viewModel.badgeUnlocked.collectLatest { badge ->
            unlockedBadge = badge
        }
    }
    LaunchedEffect(Unit) {
        viewModel.chestLoot.collectLatest { loot ->
            chestLoot = loot
        }
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = 20.dp,
            vertical = 16.dp + contentPadding.calculateTopPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            val accent = LocalAppThemePalette.current.accent
            Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.home_hi, user?.name ?: ""),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    if (user != null) StreakFlame(user.streakDays)
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent.copy(alpha = 0.35f)),
                )
                Spacer(Modifier.height(12.dp))
                XpBar(user?.totalXp ?: 0L, Modifier.fillMaxWidth())
            }
        }

        // The forgetting-curve recommendation — the heart of "what should I learn next".
        if (next != null) {
            item {
                NextStepCard(next = next, onLearn = onLearn, onReview = onReview, onExplore = onExplore)
            }
        }

        item {
            ThisUnitCard(
                unitId = state.currentUnitId,
                unseen = state.currentUnitUnseen,
                onLearn = onLearn,
                onChangeUnit = onExplore,
            )
        }

        if (state.dailyChestAvailable) {
            item {
                DailyChestCard(onOpen = { viewModel.openDailyChest(userId) })
            }
        }

        if (state.quests.isNotEmpty()) {
            item {
                QuestCard(quests = state.quests)
            }
        }

        if (state.questsUnavailable) {
            item {
                QuestsUnavailable(
                    onRetry = { viewModel.load(userId) },
                )
            }
        }

        item {
            Row(Modifier.fillMaxWidth().widthIn(max = 720.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(stringResource(R.string.stat_due_now), state.dueToday.toString(), RewardPalette.coral, Modifier.weight(1f))
                StatCard(stringResource(R.string.stat_learned), state.learned.toString(), RewardPalette.sky, Modifier.weight(1f))
                StatCard(stringResource(R.string.stat_mastered), state.mastered.toString(), RewardPalette.grass, Modifier.weight(1f))
            }
        }

        item {
            Card(Modifier.fillMaxWidth().widthIn(max = 720.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(20.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.home_today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        DailyGoalRing(done = state.dailyDone, target = state.dailyGoal)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.home_reviews_correct, state.todayCorrect, state.todayReviews))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.home_forecast_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    ForecastBars(forecast = state.forecast)
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth().widthIn(max = 720.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickAction(stringResource(R.string.quick_learn), Icons.Filled.MenuBook, RewardPalette.sky, onLearn, Modifier.weight(1f))
                QuickAction(stringResource(R.string.quick_review), Icons.Filled.Repeat, RewardPalette.coral, onReview, Modifier.weight(1f))
                QuickAction(stringResource(R.string.quick_spell_check), Icons.Filled.Spellcheck, RewardPalette.grass, onSpellCheck, Modifier.weight(1f))
                QuickAction(stringResource(R.string.quick_explore), Icons.Filled.Explore, RewardPalette.grape, onExplore, Modifier.weight(1f))
            }
        }

        item {
            WordIslesLaunchCard(onLaunch = onWordIsles)
        }

        item {
            FamilyPlayLaunchCard(onLaunch = onFamilyPlay)
        }
    }

    // Overlays
    if (showConfetti) {
        ConfettiOverlay(onFinished = { showConfetti = false })
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.home_level_up, levelUpLevel),
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }

    unlockedBadge?.let { badge ->
        BadgeUnlockScreen(badge = badge, onDismiss = { unlockedBadge = null })
    }

    chestLoot?.let { loot ->
        ChestLootDialog(loot = loot, onDismiss = { chestLoot = null })
    }
    } // Box close
}

@Composable
private fun FamilyPlayLaunchCard(
    onLaunch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.home_family_play_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.home_family_play_blurb),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            val openCd = stringResource(R.string.cd_open_family_play)
            Button(
                onClick = onLaunch,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = openCd },
            ) {
                Text(stringResource(R.string.home_family_play_cta), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun WordIslesLaunchCard(
    onLaunch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.home_word_isles_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.home_word_isles_blurb),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            val openIslesCd = stringResource(R.string.cd_open_word_isles)
            Button(
                onClick = onLaunch,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = openIslesCd },
            ) {
                Text(stringResource(R.string.home_word_isles_cta), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun QuestsUnavailable(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.quests_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier
                    .align(Alignment.End)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.retry))
            }
        }
    }
}

@Composable
private fun ThisUnitCard(
    unitId: String,
    unseen: Int,
    onLearn: () -> Unit,
    onChangeUnit: () -> Unit,
) {
    val unit = UnitCatalog.resolve(unitId)
    Card(
        Modifier.fillMaxWidth().widthIn(max = 720.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.home_this_unit),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                stringResource(unit.titleRes()),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(stringResource(R.string.home_unit_unseen, unseen))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (unseen > 0) {
                    Button(
                        onClick = onLearn,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.quick_learn), fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onChangeUnit,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.home_change_unit), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun NextStepCard(next: NextStep, onLearn: () -> Unit, onReview: () -> Unit, onExplore: () -> Unit) {
    val action = when (next.action) {
        NextStep.Action.REVIEW_DUE -> onReview
        NextStep.Action.LEARN_NEW -> onLearn
        NextStep.Action.ALL_CAUGHT_UP,
        NextStep.Action.EXPLORE,
        NextStep.Action.STREAK_AT_RISK,
        -> onExplore
    }
    val palette = LocalAppThemePalette.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .clickable(onClick = action)
            .border(
                BorderStroke(1.dp, palette.accent.copy(alpha = 0.24f)),
                RoundedCornerShape(28.dp),
            ),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = palette.accent)
                Spacer(Modifier.height(0.dp))
                Text(
                    "  ${stringResource(R.string.home_recommended_next)}",
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.76f),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Spacer(Modifier.height(8.dp))
            val caughtUpHint = if (next.action == NextStep.Action.ALL_CAUGHT_UP) {
                next.detail.removePrefix("Next review ").substringBefore('.').trim()
            } else {
                null
            }
            Text(
                next.titleText(),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                next.detailText(caughtUpHint),
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.84f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.height(92.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = color)
            Spacer(Modifier.height(6.dp))
            Text(label, fontWeight = FontWeight.Bold)
        }
    }
}

/** A tiny bar chart of upcoming review counts per day — the forgetting curve made visible. */
@Composable
private fun ForecastBars(forecast: List<com.vocablearn.data.local.DayCount>) {
    if (forecast.isEmpty()) {
        Text(stringResource(R.string.home_forecast_empty), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val maxCount = forecast.maxOf { it.cnt }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        forecast.take(7).forEach { dc ->
            val daysAway = dc.dayBucket - (System.currentTimeMillis() / 86_400_000L).toInt()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.home_forecast_day, daysAway),
                    modifier = Modifier.widthIn(max = 44.dp),
                    style = MaterialTheme.typography.labelSmall,
                )
                Box(
                    Modifier
                        .height(14.dp)
                        .fillMaxWidth(dc.cnt.toFloat() / maxCount)
                        .clip(RoundedCornerShape(50))
                        .background(RewardPalette.sky),
                )
                Text("  ${dc.cnt}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
