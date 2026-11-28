package com.vocablearn.ui.profile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.BuildConfig
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.tts.MimoVoice
import com.vocablearn.domain.Badge
import com.vocablearn.domain.practice.PracticeStyle
import com.vocablearn.domain.theme.AppThemeCatalog
import com.vocablearn.domain.theme.AppThemeId
import com.vocablearn.ui.components.AvatarPickerDialog
import com.vocablearn.ui.components.BadgeCard
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.components.LearnerAvatar
import com.vocablearn.ui.components.SectionHeader
import com.vocablearn.ui.components.SelectChip
import com.vocablearn.ui.components.StatCard
import com.vocablearn.ui.components.StreakFlame
import com.vocablearn.ui.components.XpBar
import com.vocablearn.ui.i18n.AppLanguage
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.theme.LocalAppThemePalette
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onSignOut: () -> Unit,
    onOpenRewards: () -> Unit,
    onFamilyProgress: () -> Unit,
    onFamilyPlay: () -> Unit = {},
    onSwitchUser: (Long) -> Unit = {},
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
    val avatarImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let { viewModel.updateAvatarImage(userId, it) } }

    val user = state.user
    var showAvatarPicker by rememberSaveable(userId) { mutableStateOf(false) }
    var pendingDeleteUserId by rememberSaveable(userId) { mutableStateOf<Long?>(null) }
    var showResetConfirm by rememberSaveable(userId) { mutableStateOf(false) }
    var selectedLanguage by remember { mutableStateOf(AppLanguage.current()) }
    val openFamilyProgressCd = stringResource(R.string.cd_open_family_progress)
    val openFamilyPlayCd = stringResource(R.string.cd_open_family_play)
    val rewardsShopBlurb = stringResource(R.string.rewards_shop_blurb)
    val streakStart = stringResource(R.string.streak_start)
    val noBadgesTitle = stringResource(R.string.no_badges_title)
    val noBadgesSubtitle = stringResource(R.string.no_badges_subtitle)
    val beginnersGuideCd = stringResource(R.string.cd_settings_beginners_guide)
    val changeAvatarCd = stringResource(R.string.cd_change_avatar)

    val listState = rememberLazyListState()
    val guideSteps = SettingsGuideStep.entriesInOrder
    var guideStepIndex by remember { mutableIntStateOf(0) }
    val guideActive = state.settingsGuideWanted == true && !state.loading
    val activeGuideStep = if (guideActive) guideSteps.getOrNull(guideStepIndex) else null

    LaunchedEffect(state.settingsGuideWanted) {
        if (state.settingsGuideWanted == true) guideStepIndex = 0
    }
    LaunchedEffect(activeGuideStep) {
        val step = activeGuideStep ?: return@LaunchedEffect
        listState.animateScrollToItem(scrollIndexForGuideStep(step))
    }

    fun dismissGuide() {
        viewModel.setSettingsGuideWanted(false)
    }

    // Hoisted above the LazyColumn: LazyListScope is not a composable context (no remember),
    // and these derived lists only change when their state inputs change.
    val otherUsers = remember(state.allUsers, userId) { state.allUsers.filter { it.id != userId } }
    val lockedBadges = remember(state.achievements) {
        val unlockedKeys = state.achievements.map { it.key }.toSet()
        Badge.entries
            .filter { it.key !in unlockedKeys }
            .map { badge -> BadgeGridItem(badge = badge, unlocked = false, unlockedDate = null) }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding(),
                start = 20.dp,
                end = 20.dp,
                // Keep the last card (sign out) clear of the bottom navigation bar.
                bottom = 16.dp + contentPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .widthIn(max = Sizes.contentMaxWidth)
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.extraLarge)
                        // ponytail: two flat theme roles blended into a soft tint — swap for a
                        // themed illustration only if the design ever ships one.
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                            ),
                        )
                        .padding(Spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LearnerAvatar(
                        avatarSeed = user?.avatarSeed.orEmpty(),
                        frameKey = state.equippedFrameKey,
                        size = 96.dp,
                        modifier = Modifier
                            .clickable { showAvatarPicker = true }
                            .semantics { contentDescription = changeAvatarCd },
                    )
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        user?.name ?: "",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        stringResource(R.string.avatar_change_hint),
                        modifier = Modifier
                            .clickable { showAvatarPicker = true }
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.lg))
                    XpBar(user?.totalXp ?: 0L, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(Spacing.md))
                    if (user != null) StreakFlame(user.streakDays)
                }
            }

            item {
                Card(
                    onClick = onOpenRewards,
                    modifier = Modifier
                        .widthIn(max = Sizes.contentMaxWidth)
                        .fillMaxWidth()
                        .settingsGuideHighlight(activeGuideStep == SettingsGuideStep.REWARDS),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(RewardPalette.gold.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("⭐", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.width(Spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.rewards_shop),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            val flair = listOfNotNull(state.equippedFrameEmoji, state.equippedTitleLabel)
                            Text(
                                if (flair.isEmpty()) rewardsShopBlurb else flair.joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }

            item {
                Card(
                    Modifier
                        .widthIn(max = Sizes.contentMaxWidth)
                        .fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(Spacing.lg),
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

            item {
                Row(
                    Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    StatCard(stringResource(R.string.stat_learned), state.learned.toString(), RewardPalette.sky, Modifier.weight(1f))
                    StatCard(stringResource(R.string.stat_mastered), state.mastered.toString(), RewardPalette.grass, Modifier.weight(1f))
                    StatCard(stringResource(R.string.stat_due_now), state.dueToday.toString(), RewardPalette.coral, Modifier.weight(1f))
                }
            }

            item {
                StatCard(
                    stringResource(R.string.stat_today),
                    "${state.todayCorrect}/${state.todayReviews}",
                    RewardPalette.grape,
                    Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                )
            }

            item {
                OutlinedButton(
                    onClick = onFamilyPlay,
                    modifier = Modifier
                        .widthIn(max = Sizes.contentMaxWidth)
                        .fillMaxWidth()
                        .heightIn(min = Sizes.touchTarget)
                        .semantics { contentDescription = openFamilyPlayCd },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.p2p_open_from_profile), fontWeight = FontWeight.Bold)
                }
            }

            item {
                OutlinedButton(
                    onClick = onFamilyProgress,
                    modifier = Modifier
                        .widthIn(max = Sizes.contentMaxWidth)
                        .fillMaxWidth()
                        .heightIn(min = Sizes.touchTarget)
                        .semantics(mergeDescendants = true) {
                            contentDescription = openFamilyProgressCd
                        },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.family_progress), fontWeight = FontWeight.Bold)
                }
            }

            item {
                SettingsGroup(Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth()) {
                    SettingsRow(
                        icon = Icons.Filled.Flag,
                        title = stringResource(R.string.daily_goal),
                        modifier = Modifier.settingsGuideHighlight(activeGuideStep == SettingsGuideStep.DAILY_GOAL),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            SettingsManager.GOAL_OPTIONS.forEach { goal ->
                                SelectChip(
                                    selected = state.dailyGoal == goal,
                                    onClick = { viewModel.setGoal(userId, goal) },
                                    label = stringResource(R.string.goal_n_words, goal),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    SettingsDivider()

                    SettingsRow(
                        icon = Icons.Filled.School,
                        title = stringResource(R.string.practice_style),
                        modifier = Modifier.settingsGuideHighlight(activeGuideStep == SettingsGuideStep.PRACTICE_STYLE),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            PracticeStyle.entries.forEach { style ->
                                SelectChip(
                                    selected = state.practiceStyle == style,
                                    onClick = { viewModel.setPracticeStyle(userId, style) },
                                    label = style.labelText(),
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Filled.RecordVoiceOver,
                        title = stringResource(R.string.phonetic_hint_setting),
                        subtitle = stringResource(R.string.phonetic_hint_setting_blurb),
                        trailing = {
                            Switch(
                                checked = state.phoneticHintEnabled,
                                onCheckedChange = { want -> viewModel.setPhoneticHintEnabled(userId, want) },
                            )
                        },
                    )
                }
            }

            item {
                SettingsGroup(Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth()) {
                    SettingsRow(
                        icon = Icons.Filled.Palette,
                        title = stringResource(R.string.theme_look),
                        titleColor = LocalAppThemePalette.current.accent,
                        modifier = Modifier.settingsGuideHighlight(activeGuideStep == SettingsGuideStep.THEME),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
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
                                SelectChip(
                                    selected = selected,
                                    enabled = unlocked,
                                    onClick = { viewModel.equipTheme(userId, theme) },
                                    label = if (unlocked) label else stringResource(R.string.theme_locked_earn, remaining),
                                    maxLines = 2,
                                    showCheck = unlocked,
                                    modifier = Modifier.semantics { contentDescription = chipCd },
                                )
                            }
                        }
                    }
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Filled.Translate,
                        title = stringResource(R.string.settings_language),
                        modifier = Modifier.settingsGuideHighlight(activeGuideStep == SettingsGuideStep.LANGUAGE),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            AppLanguage.entries.forEach { language ->
                                SelectChip(
                                    selected = selectedLanguage == language,
                                    onClick = {
                                        if (selectedLanguage == language) return@SelectChip
                                        selectedLanguage = language
                                        AppLanguage.apply(language)
                                    },
                                    label = language.nativeLabel,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroup(Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth()) {
                    SettingsRow(
                        icon = Icons.Filled.NotificationsActive,
                        title = stringResource(R.string.daily_reminder),
                        modifier = Modifier.settingsGuideHighlight(activeGuideStep == SettingsGuideStep.REMINDER),
                        trailing = {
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
                        },
                    ) {
                        Text(
                            stringResource(R.string.remind_me_at),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            listOf(16, 18, 20).forEach { hour ->
                                FilterChip(
                                    selected = state.reminderHour == hour,
                                    onClick = { viewModel.setReminderHour(hour, state.reminderEnabled) },
                                    label = { Text("${hour}:00") },
                                )
                            }
                        }
                    }
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        title = stringResource(R.string.settings_beginners_guide),
                        subtitle = stringResource(R.string.settings_beginners_guide_blurb),
                        modifier = Modifier.settingsGuideHighlight(activeGuideStep == SettingsGuideStep.REPLAY),
                        trailing = {
                            Switch(
                                checked = state.settingsGuideWanted == true,
                                onCheckedChange = { want -> viewModel.setSettingsGuideWanted(want) },
                                modifier = Modifier.semantics { contentDescription = beginnersGuideCd },
                            )
                        },
                    )
                }
            }

            if (BuildConfig.MIMO_API_KEY.isNotBlank()) {
                item {
                    MimoVoiceSettingsCard(
                        selectedVoice = state.mimoVoice,
                        cacheCleared = state.mimoVoiceCacheCleared,
                        onVoiceSelected = viewModel::setMimoVoice,
                        onClearCache = viewModel::clearMimoVoiceCache,
                    )
                }
            }

            if (otherUsers.isNotEmpty()) {
                item {
                    Card(
                        Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Column(Modifier.padding(Spacing.lg)) {
                            Text(stringResource(R.string.other_learners), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                stringResource(R.string.other_learners_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(Spacing.sm))
                            otherUsers.forEach { other ->
                                val switchCd = stringResource(R.string.cd_switch_to_learner, other.name)
                                val deleteCd = stringResource(R.string.cd_delete_learner, other.name)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = Sizes.touchTarget)
                                        .clickable(onClickLabel = switchCd) { onSwitchUser(other.id) }
                                        .semantics { contentDescription = switchCd }
                                        .padding(vertical = Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LearnerAvatar(
                                        avatarSeed = other.avatarSeed,
                                        size = 36.dp,
                                    )
                                    Text(
                                        other.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = Spacing.md),
                                    )
                                    IconButton(onClick = { pendingDeleteUserId = other.id }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = deleteCd,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth()) {
                    SectionHeader(stringResource(R.string.badges))
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        stringResource(R.string.badge_section_unlocked),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    if (state.achievements.isEmpty()) {
                        EmptyState(
                            title = noBadgesTitle,
                            subtitle = noBadgesSubtitle,
                        )
                    } else {
                        // observeFor orders by unlockedAt DESC — newest first.
                        BadgeGrid(
                            state.achievements.mapNotNull { achievement ->
                                Badge.fromKey(achievement.key)?.let { badge ->
                                    BadgeGridItem(
                                        badge = badge,
                                        unlocked = true,
                                        unlockedDate = formatBadgeDate(achievement.unlockedAt),
                                    )
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(Spacing.xl))
                    Text(
                        stringResource(R.string.badge_section_locked),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    BadgeGrid(lockedBadges)
                }
            }

            item {
                Card(
                    Modifier
                        .widthIn(max = Sizes.contentMaxWidth)
                        .fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(
                        Modifier.padding(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(Spacing.sm))
                            Text(
                                stringResource(R.string.profile_reset_learning_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            stringResource(R.string.profile_reset_learning_blurb),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { showResetConfirm = true },
                            modifier = Modifier.heightIn(min = Sizes.touchTarget),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Text(
                                stringResource(R.string.profile_reset_learning_action),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .widthIn(max = Sizes.contentMaxWidth)
                        .fillMaxWidth()
                        .heightIn(min = Sizes.touchTarget),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RewardPalette.coral),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.sign_out), fontWeight = FontWeight.Bold)
                }
            }
        }

        if (activeGuideStep != null) {
            SettingsBeginnersGuideOverlay(
                step = activeGuideStep,
                stepIndex = guideStepIndex,
                stepCount = guideSteps.size,
                onNext = {
                    if (guideStepIndex < guideSteps.lastIndex) {
                        guideStepIndex += 1
                    } else {
                        dismissGuide()
                    }
                },
                onSkip = { dismissGuide() },
                onDone = { dismissGuide() },
            )
        }

        val pendingDelete = pendingDeleteUserId?.let { id -> state.allUsers.find { it.id == id } }
        if (pendingDelete != null) {
            AlertDialog(
                onDismissRequest = { pendingDeleteUserId = null },
                title = {
                    Text(
                        stringResource(R.string.delete_learner_title, pendingDelete.name),
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = { Text(stringResource(R.string.delete_learner_body, pendingDelete.name)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteUser(pendingDelete.id)
                            pendingDeleteUserId = null
                        },
                    ) {
                        Text(
                            stringResource(R.string.delete),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteUserId = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }

        if (showResetConfirm) {
            AlertDialog(
                onDismissRequest = { showResetConfirm = false },
                title = {
                    Text(
                        stringResource(R.string.profile_reset_learning_confirm_title),
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = { Text(stringResource(R.string.profile_reset_learning_confirm_body, user?.name ?: "")) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.resetLearning(userId)
                            showResetConfirm = false
                        },
                    ) {
                        Text(
                            stringResource(R.string.profile_reset_learning_reset),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetConfirm = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }

        if (showAvatarPicker) {
            AvatarPickerDialog(
                selectedAvatarKey = user?.avatarSeed.orEmpty(),
                onAvatarSelected = { avatarKey ->
                    viewModel.updateAvatar(userId, avatarKey)
                    showAvatarPicker = false
                },
                onPickLocalImage = {
                    showAvatarPicker = false
                    avatarImageLauncher.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                },
                onDismiss = { showAvatarPicker = false },
            )
        }
    }
}

@Composable
private fun MimoVoiceSettingsCard(
    selectedVoice: MimoVoice,
    cacheCleared: Boolean,
    onVoiceSelected: (MimoVoice) -> Unit,
    onClearCache: () -> Unit,
) {
    var voiceMenuExpanded by rememberSaveable { mutableStateOf(false) }
    val voicePickerDescription = stringResource(R.string.cd_mimo_voice_picker)
    val clearDescription = stringResource(R.string.cd_clear_mimo_voice_cache)
    Card(
        Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                stringResource(R.string.mimo_voice_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.mimo_voice_blurb),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { voiceMenuExpanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.touchTarget)
                        .semantics { contentDescription = voicePickerDescription },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mimo_voice_picker_label))
                        Text(selectedVoice.labelText(), style = MaterialTheme.typography.labelLarge)
                    }
                }
                DropdownMenu(
                    expanded = voiceMenuExpanded,
                    onDismissRequest = { voiceMenuExpanded = false },
                ) {
                    MimoVoice.entries.forEach { voice ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(voice.labelText()) },
                            onClick = {
                                voiceMenuExpanded = false
                                onVoiceSelected(voice)
                            },
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = onClearCache,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Sizes.touchTarget)
                    .semantics { contentDescription = clearDescription },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(R.string.mimo_voice_clear_cache))
            }
            if (cacheCleared) {
                Row(
                    Modifier
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.mimo_voice_cache_cleared),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** A settings group: one surface, `HorizontalDivider`s only between its own rows. */
@Composable
private fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(Spacing.lg),
        content = content,
    )
}

/** Row divider inside a [SettingsGroup]; inset to line up with the row titles. */
@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 52.dp, top = Spacing.xs, bottom = Spacing.xs),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/**
 * The one settings-row anatomy: 40dp tinted icon circle, title (+ optional subtitle), trailing
 * control, and optional controls stacked underneath (chips).
 */
@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = Color.Unspecified,
    trailing: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val tint = if (titleColor == Color.Unspecified) MaterialTheme.colorScheme.primary else titleColor
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                )
                subtitle?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            trailing?.invoke()
        }
        content?.let {
            Spacer(Modifier.height(Spacing.sm))
            Box(Modifier.fillMaxWidth().padding(start = 52.dp)) { it() }
        }
    }
}

/** LazyColumn indices for guide scroll targets (stable; optional "other learners" is after these). */
private fun scrollIndexForGuideStep(step: SettingsGuideStep): Int = when (step) {
    SettingsGuideStep.WELCOME -> 0
    SettingsGuideStep.REWARDS -> 1
    // Goal / practice style share one grouped settings surface, and so do theme / language
    // and reminder / guide — hence the repeated indices.
    SettingsGuideStep.DAILY_GOAL -> 7
    SettingsGuideStep.PRACTICE_STYLE -> 7
    SettingsGuideStep.THEME -> 8
    SettingsGuideStep.LANGUAGE -> 8
    SettingsGuideStep.REMINDER -> 9
    SettingsGuideStep.REPLAY -> 9
}

@Composable
private fun StreakTimelineStep(day: Int, achieved: Boolean, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(50))
                .background(if (achieved) RewardPalette.gold else MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(
                    width = 1.dp,
                    color = if (achieved) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(50),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (achieved) "🔥" else "", fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = if (achieved) FontWeight.Bold else FontWeight.Normal)
    }
}

/** One tile in the badge grid; [unlockedDate] is null for locked badges (description shown instead). */
private data class BadgeGridItem(
    val badge: Badge,
    val unlocked: Boolean,
    val unlockedDate: String?,
)

@Composable
private fun BadgeGrid(items: List<BadgeGridItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        items.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.Top,
            ) {
                row.forEach { item ->
                    BadgeCard(
                        badge = item.badge,
                        unlocked = item.unlocked,
                        unlockedDate = item.unlockedDate,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun formatBadgeDate(ts: Long): String =
    java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(java.util.Date(ts))
