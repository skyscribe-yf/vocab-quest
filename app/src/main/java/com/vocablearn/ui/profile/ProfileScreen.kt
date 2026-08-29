package com.vocablearn.ui.profile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.vocablearn.ui.components.StatCard
import com.vocablearn.ui.components.StreakFlame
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
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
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
                    Spacer(Modifier.height(8.dp))
                    Text(
                        user?.name ?: "",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.avatar_change_hint),
                        modifier = Modifier.clickable { showAvatarPicker = true },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(12.dp))
                    XpBar(user?.totalXp ?: 0L, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    if (user != null) StreakFlame(user.streakDays)
                }
            }

            item {
                Card(
                    onClick = onOpenRewards,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .settingsGuideHighlight(activeGuideStep == SettingsGuideStep.REWARDS),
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
                    onClick = onFamilyPlay,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = openFamilyPlayCd },
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Text(stringResource(R.string.p2p_open_from_profile), fontWeight = FontWeight.Bold)
                }
            }

            item {
                OutlinedButton(
                    onClick = onFamilyProgress,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = openFamilyProgressCd
                        },
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Text(stringResource(R.string.family_progress), fontWeight = FontWeight.Bold)
                }
            }

            item {
                Card(
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .settingsGuideHighlight(activeGuideStep == SettingsGuideStep.DAILY_GOAL),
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
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .settingsGuideHighlight(activeGuideStep == SettingsGuideStep.PRACTICE_STYLE),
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
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                stringResource(R.string.phonetic_hint_setting),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                stringResource(R.string.phonetic_hint_setting_blurb),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.phoneticHintEnabled,
                            onCheckedChange = { want -> viewModel.setPhoneticHintEnabled(userId, want) },
                        )
                    }
                }
            }

            item {
                Card(
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .settingsGuideHighlight(activeGuideStep == SettingsGuideStep.THEME),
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
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .settingsGuideHighlight(activeGuideStep == SettingsGuideStep.LANGUAGE),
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
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .settingsGuideHighlight(activeGuideStep == SettingsGuideStep.REMINDER),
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

            item {
                Card(
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .settingsGuideHighlight(activeGuideStep == SettingsGuideStep.REPLAY),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                stringResource(R.string.settings_beginners_guide),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                stringResource(R.string.settings_beginners_guide_blurb),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.settingsGuideWanted == true,
                            onCheckedChange = { want -> viewModel.setSettingsGuideWanted(want) },
                            modifier = Modifier.semantics { contentDescription = beginnersGuideCd },
                        )
                    }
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
                                val switchCd = stringResource(R.string.cd_switch_to_learner, other.name)
                                val deleteCd = stringResource(R.string.cd_delete_learner, other.name)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable(onClickLabel = switchCd) { onSwitchUser(other.id) }
                                        .semantics { contentDescription = switchCd }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LearnerAvatar(
                                        avatarSeed = other.avatarSeed,
                                        size = 36.dp,
                                    )
                                    Text(
                                        "  ${other.name}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f),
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
        Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.mimo_voice_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.mimo_voice_blurb),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { voiceMenuExpanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = voicePickerDescription },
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
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = clearDescription },
            ) {
                Text(stringResource(R.string.mimo_voice_clear_cache))
            }
            if (cacheCleared) {
                Text(
                    stringResource(R.string.mimo_voice_cache_cleared),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** LazyColumn indices for guide scroll targets (stable; optional "other learners" is after these). */
private fun scrollIndexForGuideStep(step: SettingsGuideStep): Int = when (step) {
    SettingsGuideStep.WELCOME -> 0
    SettingsGuideStep.REWARDS -> 1
    SettingsGuideStep.DAILY_GOAL -> 6
    SettingsGuideStep.PRACTICE_STYLE -> 7
    SettingsGuideStep.THEME -> 8
    SettingsGuideStep.LANGUAGE -> 9
    SettingsGuideStep.REMINDER -> 10
    SettingsGuideStep.REPLAY -> 11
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
