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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.vocablearn.ui.components.practice.PracticeQuestionView
import com.vocablearn.ui.i18n.displayNameText
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.i18n.landmarkLabel
import com.vocablearn.ui.i18n.titleText
import com.vocablearn.ui.theme.LocalAppThemePalette
import com.vocablearn.ui.theme.RewardPalette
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
            .padding(horizontal = 20.dp, vertical = 16.dp),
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
    Column(
        modifier = modifier
            .widthIn(max = 720.dp)
            .fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.wi_loading_map), style = MaterialTheme.typography.titleMedium)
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
    val availableIslands = WordIsles.availableIslands(state.totalStars).toSet()
    val palette = LocalAppThemePalette.current
    LazyColumn(
        modifier = modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.wi_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                )
                Text(
                    text = stringResource(R.string.wi_blurb),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.wi_stars_collected, state.totalStars),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.accent,
                    fontWeight = FontWeight.Bold,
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
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.mapSkyTop, palette.mapSeaBottom),
                ),
            )
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            islands.forEachIndexed { index, island ->
                if (index > 0) {
                    Box(
                        Modifier
                            .width(6.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(3.dp))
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
    val restored = WordIsles.restoredLandmarks(island.island, island.stars)
    val restoredLabels = restored.map { label -> context.landmarkLabel(label) }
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
        shape = RoundedCornerShape(24.dp),
    ) {
        Text(
            text = island.island.emoji,
            modifier = Modifier
                .padding(start = 16.dp, top = 16.dp)
                .clearAndSetSemantics {},
            fontSize = 40.sp,
        )
        Text(
            text = displayName,
            modifier = Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = palette.accent,
        )
        if (isAvailable) {
            Text(
                text = stringResource(
                    R.string.wi_local_stars_landmarks,
                    island.stars,
                    restored.size,
                    island.island.landmarkLabels.size,
                ),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            style = MaterialTheme.typography.labelLarge,
            color = if (isAvailable) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.wi_trail_waiting),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(
                    R.string.wi_island_question,
                    islandName,
                    questionNumber,
                    WordIsles.TRAIL_QUESTION_COUNT,
                ),
            )
            Button(
                onClick = onResume,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = resumeCd },
            ) {
                Text(
                    stringResource(
                        R.string.wi_resume,
                        questionNumber,
                        WordIsles.TRAIL_QUESTION_COUNT,
                    ),
                )
            }
            OutlinedButton(
                onClick = onAbandon,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = abandonCd },
            ) {
                Text(stringResource(R.string.wi_abandon_trail))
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = islandName,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(
                R.string.wi_question_of,
                questionNumber,
                WordIsles.TRAIL_QUESTION_COUNT,
            ),
            style = MaterialTheme.typography.labelLarge,
        )
        LinearProgressIndicator(
            progress = { questionNumber.toFloat() / WordIsles.TRAIL_QUESTION_COUNT },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
            color = RewardPalette.gold,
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
    val color = if (feedback.correct) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val nextCd = when {
        state.advancing -> stringResource(R.string.cd_loading_next)
        isFinalQuestion -> stringResource(R.string.cd_finish_trail)
        else -> stringResource(R.string.cd_go_next_question)
    }
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = if (feedback.correct) {
                stringResource(R.string.wi_correct)
            } else {
                stringResource(R.string.wi_try_again_feedback)
            },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = color,
        )
        Text(
            text = stringResource(R.string.xp_plus, feedback.xpEarned),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        if (!feedback.correct) {
            Text(
                text = stringResource(R.string.answer_prefix, state.question?.answer.orEmpty()),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Button(
            onClick = onNext,
            enabled = !state.advancing,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = nextCd },
        ) {
            Text(
                when {
                    state.advancing -> stringResource(R.string.wi_loading_next)
                    isFinalQuestion -> stringResource(R.string.wi_finish)
                    else -> stringResource(R.string.wi_next)
                },
            )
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.wi_finishing),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = message.ifBlank { recovering },
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (canRetry) {
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = tryFinishCd },
            ) {
                Text(stringResource(R.string.wi_try_again))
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("🏆", modifier = Modifier.clearAndSetSemantics {}, fontSize = 72.sp)
        Text(
            text = stringResource(R.string.wi_trail_complete),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(
                if (state.resultStars == 1) R.string.wi_earned_stars_one else R.string.wi_earned_stars_other,
                state.resultStars,
            ),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.wi_trail_xp, state.resultTrailXp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (landmarks.isNotEmpty()) {
            Text(
                text = stringResource(R.string.wi_landmarks_restored, landmarks.joinToString()),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        SessionRewards(session = session)
        Button(
            onClick = onBackHome,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = backHome },
        ) {
            Text(backHome)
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
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (session.bonusXp > 0) {
            Text(stringResource(R.string.wi_session_bonus, session.bonusXp))
        }
        session.unlockedBadge?.let { badge ->
            Text(stringResource(R.string.wi_badge_unlocked, badge.labelText()))
        }
        if (session.dailyGoalMet) {
            Text(stringResource(R.string.wi_daily_goal_complete))
        }
        session.completedQuests.forEach { quest ->
            Text(stringResource(R.string.wi_quest_complete, quest.titleText()))
        }
        if (session.questComboMet) {
            Text(stringResource(R.string.wi_all_quests_complete))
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("🗺️", modifier = Modifier.clearAndSetSemantics {}, fontSize = 64.sp)
        Text(
            text = stringResource(R.string.wi_adventure_paused),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(20.dp))
        if (reason == TrailUnavailableReason.NOT_ENOUGH_CARDS) {
            Button(
                onClick = onLearn,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = learnCd },
            ) {
                Text(stringResource(R.string.learn_words))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onReview,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = reviewCd },
            ) {
                Text(stringResource(R.string.review_words))
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(
            onClick = onBackHome,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = backHome },
        ) {
            Text(backHome)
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.wi_needs_check),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = checkTrailCd },
        ) {
            Text(stringResource(R.string.wi_check_trail))
        }
        OutlinedButton(
            onClick = onBackHome,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = backHome },
        ) {
            Text(backHome)
        }
    }
}

@Composable
private fun WordIslesScrollColumn(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .widthIn(max = 720.dp)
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
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = confirmCd },
            ) {
                Text(
                    if (abandoning) {
                        stringResource(R.string.wi_leaving)
                    } else {
                        stringResource(R.string.wi_abandon)
                    },
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !abandoning,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = keepCd },
            ) {
                Text(stringResource(R.string.wi_keep_trail))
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
