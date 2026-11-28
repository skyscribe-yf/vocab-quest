package com.vocablearn.ui.wordisles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.data.repository.TrailPhase
import com.vocablearn.data.repository.TrailSession
import com.vocablearn.data.repository.TrailUnavailableReason
import com.vocablearn.domain.wordisles.WordIsland
import com.vocablearn.domain.wordisles.WordIsles
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.components.practice.LoadingLabel
import com.vocablearn.ui.components.practice.PracticeQuestionView
import com.vocablearn.ui.components.practice.ResultChip
import com.vocablearn.ui.components.practice.SessionDoneCard
import com.vocablearn.ui.components.practice.SessionProgressHeader
import com.vocablearn.ui.components.practice.SessionResultCard
import com.vocablearn.ui.i18n.displayNameText
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.i18n.landmarkLabel
import com.vocablearn.ui.i18n.titleText
import com.vocablearn.ui.theme.LocalAppThemePalette
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing
import com.vocablearn.ui.theme.VocabQuestTheme

@Composable
fun WordIslesScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onBackHome: () -> Unit,
    onLearn: () -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WordIslesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId) { viewModel.start(userId) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val speaker = remember { WordSpeaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (state.phase) {
            WordIslesPhase.LOADING -> LoadingView()
            WordIslesPhase.MAP -> WordIslesMap(
                state = state,
                startingIslandId = state.startingIslandId,
                onStartIsland = viewModel::startIsland,
                onResume = viewModel::resumeTrail,
                onAbandon = viewModel::requestAbandon,
            )

            WordIslesPhase.QUESTION -> QuestionView(
                state = state,
                speaker = speaker,
                onChoice = viewModel::answerChoice,
                onSubmitText = viewModel::answerText,
            )

            WordIslesPhase.FEEDBACK -> FeedbackView(state = state, onNext = viewModel::next)
            WordIslesPhase.SETTLING -> SettlingView(
                message = state.settlingMessage,
                canRetry = state.canRetrySettlement,
                onRetry = viewModel::retrySettlement,
            )
            WordIslesPhase.RESULTS -> ResultsView(state = state, onBackHome = onBackHome)
            WordIslesPhase.UNAVAILABLE -> UnavailableView(
                reason = state.unavailableReason,
                onBackHome = onBackHome,
                onLearn = onLearn,
                onReview = onReview,
            )
            WordIslesPhase.ERROR -> ErrorView(
                error = state.error,
                onRetry = viewModel::retryAfterError,
                onBackHome = onBackHome,
            )
        }

        if (state.showAbandonConfirmation && state.phase != WordIslesPhase.SETTLING) {
            AbandonConfirmation(
                abandoning = state.abandoning,
                onConfirm = viewModel::confirmAbandon,
                onDismiss = viewModel::dismissAbandon,
            )
        }
    }
}

@Composable
private fun LoadingView(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .widthIn(max = Sizes.contentMaxWidth)
            .fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        LoadingLabel(stringResource(R.string.wi_loading_map))
    }
}

@Composable
private fun WordIslesMap(
    state: WordIslesUiState,
    startingIslandId: String?,
    onStartIsland: (WordIsland) -> Unit,
    onResume: () -> Unit,
    onAbandon: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Memoized: the unlock set only changes when the star total changes, not on every
    // recomposition of the map (scroll, animation frames, sibling state).
    val availableIslands = remember(state.totalStars) {
        WordIsles.availableIslands(state.totalStars).toSet()
    }
    val palette = LocalAppThemePalette.current
    LazyColumn(
        modifier = modifier
            .widthIn(max = Sizes.contentMaxWidth)
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    text = stringResource(R.string.wi_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.accent,
                )
                Text(
                    text = stringResource(R.string.wi_blurb),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ResultChip(
                    text = stringResource(R.string.wi_stars_collected, state.totalStars),
                    accent = RewardPalette.gold,
                )
            }
        }

        state.activeTrail?.takeIf { it.phase != TrailPhase.SETTLING }?.let { trail ->
            item {
                ResumeTrailCard(
                    trail = trail,
                    onResume = onResume,
                    onAbandon = onAbandon,
                )
            }
        }

        item {
            WordIslesMapScene(
                islands = state.islands,
                availableIslands = availableIslands,
                totalStars = state.totalStars,
                startingIslandId = startingIslandId,
                actionsEnabled = startingIslandId == null,
                onStartIsland = onStartIsland,
            )
        }
    }
}

@Composable
private fun WordIslesMapScene(
    islands: List<WordIslesIslandUiState>,
    availableIslands: Set<WordIsland>,
    totalStars: Int,
    startingIslandId: String?,
    actionsEnabled: Boolean,
    onStartIsland: (WordIsland) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppThemePalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.mapSkyTop, palette.mapSeaBottom),
                ),
            )
            .padding(horizontal = Spacing.lg, vertical = Spacing.xl),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            islands.forEachIndexed { index, island ->
                if (index > 0) {
                    Box(
                        Modifier
                            .width(6.dp)
                            .heightIn(min = Spacing.huge)
                            .clip(RoundedCornerShape(50))
                            .background(palette.path.copy(alpha = 0.85f)),
                    )
                }
                IslandMapNode(
                    island = island,
                    totalStars = totalStars,
                    isAvailable = island.island in availableIslands,
                    isStarting = startingIslandId == island.island.id,
                    actionsEnabled = actionsEnabled,
                    onClick = { onStartIsland(island.island) },
                )
            }
        }
    }
}

@Composable
private fun IslandMapNode(
    island: WordIslesIslandUiState,
    totalStars: Int,
    isAvailable: Boolean,
    isStarting: Boolean,
    actionsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppThemePalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val restored = remember(island.island, island.stars) {
        WordIsles.restoredLandmarks(island.island, island.stars)
    }
    val restoredLabels = remember(restored) { restored.map { label -> context.landmarkLabel(label) } }
    val unlockRemaining = (island.island.unlockAtTotalStars - totalStars).coerceAtLeast(0)
    val displayName = island.island.displayNameText()
    val status = if (isStarting) {
        stringResource(R.string.wi_getting_ready)
    } else if (isAvailable) {
        stringResource(
            R.string.wi_status_local_stars,
            island.stars,
            restored.size,
            island.island.landmarkLabels.size,
        )
    } else {
        stringResource(R.string.wi_locked_earn, unlockRemaining)
    }
    val cardCd = if (isAvailable) {
        if (isStarting) {
            stringResource(R.string.cd_getting_island_ready, displayName)
        } else {
            stringResource(R.string.cd_start_island, displayName)
        }
    } else {
        stringResource(R.string.cd_island_locked, displayName)
    }
    val fill = if (isAvailable) palette.islandFill else palette.islandLocked
    val subtitle = when {
        !isAvailable -> stringResource(R.string.wi_locked_earn_short, unlockRemaining)
        isStarting -> stringResource(R.string.wi_getting_ready_ellipsis)
        restored.isEmpty() -> stringResource(R.string.wi_start_first_landmark)
        else -> stringResource(R.string.wi_restored_list, restoredLabels.joinToString())
    }
    Card(
        onClick = onClick,
        enabled = isAvailable && actionsEnabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = cardCd
                stateDescription = status
            },
        colors = CardDefaults.cardColors(containerColor = fill),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = island.island.emoji,
                modifier = Modifier.clearAndSetSemantics {},
                fontSize = 40.sp,
            )
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleLarge,
                color = palette.accent,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (isAvailable) {
                // The whole tile is the action — this chevron is only the affordance hint.
                Text(
                    text = "›",
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.accent,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
        }
        if (isAvailable) {
            Text(
                text = stringResource(
                    R.string.wi_local_stars_landmarks,
                    island.stars,
                    restored.size,
                    island.island.landmarkLabels.size,
                ),
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            island.island.landmarkLabels.forEach { label ->
                val lit = label in restored
                // ponytail: emoji/glyph slots — swap for illustrated landmark painters later
                Text(
                    text = if (lit) "✦" else "✧",
                    fontSize = 18.sp,
                    color = if (lit) palette.landmarkLit else palette.landmarkGhost,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
        Text(
            text = subtitle,
            modifier = Modifier.padding(
                start = Spacing.lg,
                end = Spacing.lg,
                bottom = Spacing.lg,
            ),
            style = MaterialTheme.typography.labelLarge,
            color = if (isAvailable) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * "You have a trail waiting" — kicker, island name, how far in, then resume/abandon. Tinted
 * (primaryContainer) because it is an invitation to act, so it outranks the map below it.
 */
@Composable
private fun ResumeTrailCard(
    trail: TrailSession,
    onResume: () -> Unit,
    onAbandon: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val island = WordIsland.entries.firstOrNull { it.id == trail.islandId }
    val islandName = island?.displayNameText() ?: stringResource(R.string.wi_your_island_fallback)
    val questionNumber = trail.currentPosition + 1
    val resumeCd = stringResource(
        R.string.cd_resume_trail,
        islandName,
        questionNumber,
        WordIsles.TRAIL_QUESTION_COUNT,
    )
    val abandonCd = stringResource(R.string.cd_abandon_trail)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = stringResource(R.string.wi_trail_waiting),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
            )
            Text(
                text = islandName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.wi_question_of,
                    questionNumber,
                    WordIsles.TRAIL_QUESTION_COUNT,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
            )
            LinearProgressIndicator(
                progress = { questionNumber.toFloat() / WordIsles.TRAIL_QUESTION_COUNT },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .clearAndSetSemantics { },
                color = RewardPalette.gold,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f),
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Button(
                onClick = onResume,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .semantics { contentDescription = resumeCd },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(
                    text = stringResource(
                        R.string.wi_resume,
                        questionNumber,
                        WordIsles.TRAIL_QUESTION_COUNT,
                    ),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
            }
            OutlinedButton(
                onClick = onAbandon,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Sizes.touchTarget)
                    .semantics { contentDescription = abandonCd },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(R.string.wi_abandon_trail), maxLines = 2)
            }
        }
    }
}

@Composable
private fun QuestionView(
    state: WordIslesUiState,
    speaker: WordSpeaker,
    onChoice: (String) -> Unit,
    onSubmitText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trail = state.activeTrail ?: return
    val question = state.question ?: return
    val island = WordIsland.entries.firstOrNull { it.id == trail.islandId }
    val islandName = island?.displayNameText() ?: stringResource(R.string.wi_title)
    val questionNumber = trail.currentPosition + 1
    WordIslesScrollColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        Text(
            text = islandName,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        SessionProgressHeader(
            label = stringResource(
                R.string.wi_question_of,
                questionNumber,
                WordIsles.TRAIL_QUESTION_COUNT,
            ),
            progress = questionNumber.toFloat() / WordIsles.TRAIL_QUESTION_COUNT,
        )
        PracticeQuestionView(
            question = question,
            speaker = speaker,
            onChoice = onChoice,
            onSubmitText = onSubmitText,
            enabled = !state.answering,
        )
    }
}

@Composable
private fun FeedbackView(
    state: WordIslesUiState,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trail = state.activeTrail ?: return
    val feedback = state.feedback ?: return
    val isFinalQuestion = trail.currentPosition == trail.steps.lastIndex
    val accent = if (feedback.correct) RewardPalette.grass else RewardPalette.coral
    val nextCd = when {
        state.advancing -> stringResource(R.string.cd_loading_next)
        isFinalQuestion -> stringResource(R.string.cd_finish_trail)
        else -> stringResource(R.string.cd_go_next_question)
    }
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SessionResultCard(
            emoji = if (feedback.correct) "🎉" else "💪",
            title = if (feedback.correct) {
                stringResource(R.string.wi_correct)
            } else {
                stringResource(R.string.wi_try_again_feedback)
            },
            accent = accent,
        ) {
            ResultChip(stringResource(R.string.xp_plus, feedback.xpEarned), RewardPalette.gold)
            if (!feedback.correct) {
                Text(
                    text = stringResource(R.string.answer_prefix, state.question?.answer.orEmpty()),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Spacing.sm))
            Button(
                onClick = onNext,
                enabled = !state.advancing,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .semantics { contentDescription = nextCd },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(
                    text = when {
                        state.advancing -> stringResource(R.string.wi_loading_next)
                        isFinalQuestion -> stringResource(R.string.wi_finish)
                        else -> stringResource(R.string.wi_next)
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun SettlingView(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tryFinishCd = stringResource(R.string.cd_try_finish_rewards)
    val recovering = stringResource(R.string.wi_recovering)
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WordIslesMessageCard(
            emoji = "⏳",
            title = stringResource(R.string.wi_finishing),
            message = message.ifBlank { recovering },
            busy = true,
        ) {
            if (canRetry) {
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .semantics { contentDescription = tryFinishCd },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(
                        stringResource(R.string.wi_try_again),
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultsView(
    state: WordIslesUiState,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = state.sessionResult
    val context = androidx.compose.ui.platform.LocalContext.current
    val landmarks = state.newlyRestoredLandmarks.map { label -> context.landmarkLabel(label) }
    val backHome = stringResource(R.string.back_home)
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SessionDoneCard(message = stringResource(R.string.wi_trail_complete)) {
            ResultChip(
                text = stringResource(
                    if (state.resultStars == 1) {
                        R.string.wi_earned_stars_one
                    } else {
                        R.string.wi_earned_stars_other
                    },
                    state.resultStars,
                ),
                accent = RewardPalette.gold,
            )
            ResultChip(
                text = stringResource(R.string.wi_trail_xp, state.resultTrailXp),
                accent = RewardPalette.gold,
            )
            if (landmarks.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.wi_landmarks_restored, landmarks.joinToString()),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            SessionRewards(session = session)
            Spacer(Modifier.height(Spacing.lg))
            Button(
                onClick = onBackHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .semantics { contentDescription = backHome },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(backHome, fontWeight = FontWeight.Bold, maxLines = 2)
            }
        }
    }
}

@Composable
private fun SessionRewards(
    session: SessionResult?,
    modifier: Modifier = Modifier,
) {
    if (session == null) return
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (session.bonusXp > 0) {
            ResultChip(stringResource(R.string.wi_session_bonus, session.bonusXp), RewardPalette.gold)
        }
        session.unlockedBadge?.let { badge ->
            ResultChip(stringResource(R.string.wi_badge_unlocked, badge.labelText()), RewardPalette.grape)
        }
        if (session.dailyGoalMet) {
            ResultChip(stringResource(R.string.wi_daily_goal_complete), RewardPalette.grass)
        }
        session.completedQuests.forEach { quest ->
            ResultChip(stringResource(R.string.wi_quest_complete, quest.titleText()), RewardPalette.sky)
        }
        if (session.questComboMet) {
            ResultChip(stringResource(R.string.wi_all_quests_complete), RewardPalette.grape)
        }
    }
}

@Composable
private fun UnavailableView(
    reason: TrailUnavailableReason?,
    onBackHome: () -> Unit,
    onLearn: () -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val message = when (reason) {
        TrailUnavailableReason.LOCKED_ISLAND -> stringResource(R.string.wi_locked_msg)
        TrailUnavailableReason.NOT_ENOUGH_CARDS -> stringResource(R.string.wi_need_5_cards)
        TrailUnavailableReason.UNKNOWN_ISLAND,
        TrailUnavailableReason.INVALID_TRAIL,
        null,
        -> stringResource(R.string.wi_fresh_start)
    }
    val learnCd = stringResource(R.string.cd_learn_more_words)
    val reviewCd = stringResource(R.string.cd_review_saved_words)
    val backHome = stringResource(R.string.back_home)
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WordIslesMessageCard(
            emoji = "🗺️",
            title = stringResource(R.string.wi_adventure_paused),
            message = message,
        ) {
            if (reason == TrailUnavailableReason.NOT_ENOUGH_CARDS) {
                Button(
                    onClick = onLearn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .semantics { contentDescription = learnCd },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.learn_words), fontWeight = FontWeight.Bold, maxLines = 2)
                }
                OutlinedButton(
                    onClick = onReview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.touchTarget)
                        .semantics { contentDescription = reviewCd },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.review_words), maxLines = 2)
                }
            }
            OutlinedButton(
                onClick = onBackHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Sizes.touchTarget)
                    .semantics { contentDescription = backHome },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(backHome, maxLines = 2)
            }
        }
    }
}

@Composable
private fun ErrorView(
    error: WordIslesError?,
    onRetry: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val message = when (error) {
        WordIslesError.MAP_LOAD -> stringResource(R.string.wi_err_map)
        WordIslesError.TRAIL_CREATION -> stringResource(R.string.wi_err_start)
        WordIslesError.ABANDON -> stringResource(R.string.wi_err_abandon)
        WordIslesError.ADVANCE -> stringResource(R.string.wi_err_advance)
        WordIslesError.ANSWER -> stringResource(R.string.wi_err_answer)
        null -> stringResource(R.string.wi_err_generic)
    }
    val checkTrailCd = stringResource(R.string.cd_check_trail)
    val backHome = stringResource(R.string.back_home)
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WordIslesMessageCard(
            emoji = "🧭",
            title = stringResource(R.string.wi_needs_check),
            message = message,
        ) {
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .semantics { contentDescription = checkTrailCd },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(R.string.wi_check_trail), fontWeight = FontWeight.Bold, maxLines = 2)
            }
            OutlinedButton(
                onClick = onBackHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Sizes.touchTarget)
                    .semantics { contentDescription = backHome },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(backHome, maxLines = 2)
            }
        }
    }
}

/**
 * Shared "something needs the learner's attention" card: medallion, title, message, actions.
 * Keeps the error / paused / finishing states looking like one family instead of three ad-hoc
 * text stacks.
 */
@Composable
private fun WordIslesMessageCard(
    emoji: String,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Box(
                Modifier
                    .size(Spacing.huge * 2)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(emoji, fontSize = 40.sp, modifier = Modifier.clearAndSetSemantics { })
            }
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (busy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .clearAndSetSemantics { },
                    color = RewardPalette.gold,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
            content()
        }
    }
}

@Composable
private fun WordIslesScrollColumn(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.lg),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .widthIn(max = Sizes.contentMaxWidth)
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

@Composable
private fun AbandonConfirmation(
    abandoning: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val confirmCd = stringResource(R.string.cd_confirm_abandon)
    val keepCd = stringResource(R.string.cd_keep_trail)
    AlertDialog(
        onDismissRequest = { if (!abandoning) onDismiss() },
        title = { Text(stringResource(R.string.wi_leave_title)) },
        text = { Text(stringResource(R.string.wi_leave_body)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !abandoning,
                modifier = Modifier
                    .heightIn(min = Sizes.touchTarget)
                    .semantics { contentDescription = confirmCd },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(
                    if (abandoning) {
                        stringResource(R.string.wi_leaving)
                    } else {
                        stringResource(R.string.wi_abandon)
                    },
                    maxLines = 2,
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !abandoning,
                modifier = Modifier
                    .heightIn(min = Sizes.touchTarget)
                    .semantics { contentDescription = keepCd },
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(R.string.wi_keep_trail), maxLines = 2)
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun WordIslesMapPreview() {
    VocabQuestTheme {
        WordIslesMap(
            state = WordIslesUiState(
                phase = WordIslesPhase.MAP,
                totalStars = 3,
                islands = WordIsles.islands.mapIndexed { index, island ->
                    WordIslesIslandUiState(
                        island = island,
                        stars = index,
                        completedTrails = index,
                    )
                },
            ),
            startingIslandId = null,
            onStartIsland = {},
            onResume = {},
            onAbandon = {},
        )
    }
}
