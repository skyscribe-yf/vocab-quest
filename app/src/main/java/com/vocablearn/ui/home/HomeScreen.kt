package com.vocablearn.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.vocablearn.R
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.domain.quest.QuestType
import com.vocablearn.domain.Badge
import com.vocablearn.domain.NextStep
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.ui.components.BadgeUnlockScreen
import com.vocablearn.ui.components.ChestLootDialog
import com.vocablearn.ui.components.ConfettiOverlay
import com.vocablearn.ui.components.DailyChestCard
import com.vocablearn.ui.components.DailyGoalRing
import com.vocablearn.ui.components.ExpandableSection
import com.vocablearn.ui.components.QuestCard
import com.vocablearn.ui.components.StreakFlame
import com.vocablearn.ui.components.StatCard
import com.vocablearn.ui.components.XpBar
import com.vocablearn.ui.i18n.detailText
import com.vocablearn.ui.i18n.nextDueHint
import com.vocablearn.ui.i18n.titleRes
import com.vocablearn.ui.i18n.titleText
import com.vocablearn.ui.theme.LocalAppThemePalette
import com.vocablearn.ui.theme.LocalRewardInk
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing
import com.vocablearn.ui.theme.forFill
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
            start = Spacing.xl,
            end = Spacing.xl,
            top = Spacing.lg + contentPadding.calculateTopPadding(),
            bottom = Spacing.lg + contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        item {
            HomeHeader(
                name = user?.name.orEmpty(),
                streakDays = user?.streakDays,
                totalXp = user?.totalXp ?: 0L,
            )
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

        item {
            ExpandableSection(title = stringResource(R.string.quest_card_title)) {
                if (state.quests.isNotEmpty()) {
                    QuestCard(
                        quests = state.quests,
                        onQuestClick = { type ->
                            when (type) {
                                QuestType.NEW_WORDS -> onLearn()
                                else -> onReview()
                            }
                        },
                    )
                }
                if (state.questsUnavailable) {
                    QuestsUnavailable(
                        onRetry = { viewModel.load(userId) },
                    )
                }
            }
        }

        item {
            ExpandableSection(
                title = stringResource(R.string.home_today),
                trailing = { DailyGoalRing(done = state.dailyDone, target = state.dailyGoal) },
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    StatCard(stringResource(R.string.stat_due_now), state.dueToday.toString(), RewardPalette.coral, Modifier.weight(1f))
                    StatCard(stringResource(R.string.stat_learned), state.learned.toString(), RewardPalette.sky, Modifier.weight(1f))
                    StatCard(stringResource(R.string.stat_mastered), state.mastered.toString(), RewardPalette.grass, Modifier.weight(1f))
                }
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Column(Modifier.padding(Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Text(
                            stringResource(R.string.home_reviews_correct, state.todayCorrect, state.todayReviews),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Text(
                                stringResource(R.string.home_forecast_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ForecastBars(forecast = state.forecast)
                        }
                    }
                }
            }
        }

        item {
            QuickActionGrid(
                onLearn = onLearn,
                onReview = onReview,
                onSpellCheck = onSpellCheck,
                onExplore = onExplore,
            )
        }

        item {
            ExpandableSection(title = stringResource(R.string.home_more_play)) {
                WordIslesLaunchCard(onLaunch = onWordIsles)
                FamilyPlayLaunchCard(onLaunch = onFamilyPlay)
            }
        }
    }

    // Overlays
    if (showConfetti) {
        ConfettiOverlay(onFinished = { showConfetti = false })
        // Scrim + inverse ink so the level-up line stays readable over the home surface in both
        // light and dark themes (matches the BadgeUnlockScreen celebration treatment).
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.home_level_up, levelUpLevel),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = Spacing.xl),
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
    LaunchCard(
        title = stringResource(R.string.home_family_play_title),
        blurb = stringResource(R.string.home_family_play_blurb),
        cta = stringResource(R.string.home_family_play_cta),
        ctaContentDescription = stringResource(R.string.cd_open_family_play),
        emoji = "👨‍👩‍👧",
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        onLaunch = onLaunch,
        modifier = modifier,
    )
}

@Composable
private fun WordIslesLaunchCard(
    onLaunch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchCard(
        title = stringResource(R.string.home_word_isles_title),
        blurb = stringResource(R.string.home_word_isles_blurb),
        cta = stringResource(R.string.home_word_isles_cta),
        ctaContentDescription = stringResource(R.string.cd_open_word_isles),
        emoji = "🏝️",
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        onLaunch = onLaunch,
        modifier = modifier,
    )
}

/**
 * Shared "enter this mode" card: emoji medallion, title, one-line pitch and a full-width CTA.
 * Word Isles and Family Play differ only by copy and container tint.
 */
@Composable
private fun LaunchCard(
    title: String,
    blurb: String,
    cta: String,
    ctaContentDescription: String,
    emoji: String,
    containerColor: Color,
    contentColor: Color,
    onLaunch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = Sizes.contentMaxWidth),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier.padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(contentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(emoji, style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(Spacing.md))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
            }
            Text(text = blurb, color = contentColor.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = onLaunch,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = ctaContentDescription },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(cta, fontWeight = FontWeight.Bold)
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
            .widthIn(max = Sizes.contentMaxWidth),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
    val contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    Card(
        Modifier.fillMaxWidth().widthIn(max = Sizes.contentMaxWidth),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(Modifier.padding(Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                stringResource(R.string.home_this_unit).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.72f),
            )
            Text(
                stringResource(unit.titleRes()),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
            )
            Text(stringResource(R.string.home_unit_unseen, unseen), color = contentColor.copy(alpha = 0.85f))
            Spacer(Modifier.height(Spacing.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (unseen > 0) {
                    Button(
                        onClick = onLearn,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Text(stringResource(R.string.quick_learn), fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onChangeUnit,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.large,
                    // Sits on the warm unit tint, so inherit that container's content color
                    // instead of the global outline/primary pair, which washes out in dark mode.
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
                    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.45f)),
                ) {
                    Text(stringResource(R.string.home_change_unit), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun NextStepCard(next: NextStep, onLearn: () -> Unit, onReview: () -> Unit, onExplore: () -> Unit) {
    val context = LocalContext.current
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
            .widthIn(max = Sizes.contentMaxWidth)
            .clickable(onClick = action)
            .border(
                BorderStroke(1.dp, palette.accent.copy(alpha = 0.20f)),
                MaterialTheme.shapes.extraLarge,
            ),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(Spacing.xxl), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(palette.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    stringResource(R.string.home_recommended_next).uppercase(),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.76f),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                )
            }
            val caughtUpHint = if (next.action == NextStep.Action.ALL_CAUGHT_UP) {
                next.nextDueAt?.let { context.nextDueHint(it - System.currentTimeMillis()) }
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

/**
 * The dashboard header: greeting, streak and level progress share one authored surface so the
 * top of Home reads as a summary block instead of three unrelated rows.
 */
@Composable
private fun HomeHeader(name: String, streakDays: Int?, totalXp: Long, modifier: Modifier = Modifier) {
    val accent = LocalAppThemePalette.current.accent
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = Sizes.contentMaxWidth)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surface,
                    ),
                ),
            )
            .border(1.dp, accent.copy(alpha = 0.16f), MaterialTheme.shapes.extraLarge)
            .padding(Spacing.xl),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.home_hi, name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (streakDays != null) {
                Spacer(Modifier.width(Spacing.sm))
                StreakFlame(streakDays)
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        XpBar(totalXp, Modifier.fillMaxWidth())
    }
}

/** Learn / Review / Spell Check / Explore as one scannable block of equal-weight entries. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickActionGrid(
    onLearn: () -> Unit,
    onReview: () -> Unit,
    onSpellCheck: () -> Unit,
    onExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().widthIn(max = Sizes.contentMaxWidth)) {
        val perRow = if (maxWidth >= 560.dp) 4 else 2
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = perRow,
        ) {
            QuickAction(stringResource(R.string.quick_learn), Icons.Filled.MenuBook, RewardPalette.sky, onLearn, Modifier.weight(1f), tag = QuickActionTags.LEARN)
            QuickAction(stringResource(R.string.quick_review), Icons.Filled.Repeat, RewardPalette.coral, onReview, Modifier.weight(1f), tag = QuickActionTags.REVIEW)
            QuickAction(stringResource(R.string.quick_spell_check), Icons.Filled.Spellcheck, RewardPalette.grass, onSpellCheck, Modifier.weight(1f), tag = QuickActionTags.SPELL_CHECK)
            QuickAction(stringResource(R.string.quick_explore), Icons.Filled.Explore, RewardPalette.grape, onExplore, Modifier.weight(1f), tag = QuickActionTags.EXPLORE)
        }
    }
}

/** Test tags for the quick-action tiles so a UI test can pin "the label must not clip". */
object QuickActionTags {
    const val LEARN = "quick_action_learn"
    const val REVIEW = "quick_action_review"
    const val SPELL_CHECK = "quick_action_spell_check"
    const val EXPLORE = "quick_action_explore"
}

/** One entry in the quick-action grid: tinted icon chip over a label that may wrap. */
@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
) {
    val ink = LocalRewardInk.current.forFill(color)
    Column(
        modifier = modifier
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, color.copy(alpha = 0.22f), MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.lg, horizontal = Spacing.sm)
            .heightIn(min = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(50))
                .background(color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

/** A tiny bar chart of upcoming review counts per day — the forgetting curve made visible. */
@Composable
private fun ForecastBars(forecast: List<com.vocablearn.data.local.DayCount>) {
    if (forecast.isEmpty()) {
        Text(stringResource(R.string.home_forecast_empty), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val ink = LocalRewardInk.current
    val today = remember { (System.currentTimeMillis() / 86_400_000L).toInt() }
    val maxCount = forecast.maxOf { it.cnt }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        forecast.take(7).forEach { dc ->
            val daysAway = dc.dayBucket - today
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.home_forecast_day, daysAway),
                    modifier = Modifier.width(52.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    if (dc.cnt > 0) {
                        Box(
                            Modifier
                                .fillMaxWidth(dc.cnt.toFloat() / maxCount)
                                .height(14.dp)
                                .clip(RoundedCornerShape(50))
                                .background(RewardPalette.sky),
                        )
                    }
                }
                Text(
                    dc.cnt.toString(),
                    modifier = Modifier.width(36.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (dc.cnt > 0) ink.sky else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}
