package com.vocablearn.ui.wordisles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.vocablearn.data.repository.SessionResult
import com.vocablearn.data.repository.TrailPhase
import com.vocablearn.data.repository.TrailSession
import com.vocablearn.data.repository.TrailUnavailableReason
import com.vocablearn.domain.adventure.AdventureNodeType
import com.vocablearn.domain.adventure.StoryChoice
import com.vocablearn.domain.wordisles.WordIsland
import com.vocablearn.domain.wordisles.WordIsles
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.components.practice.PracticeQuestionView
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
                onOpenAdventure = viewModel::openAdventure,
            )

            WordIslesPhase.ADVENTURE_HUB -> AdventureHubView(
                hub = state.adventureHub,
                onContinue = viewModel::continueAdventureNode,
                onBack = viewModel::backToIslandMap,
            )

            WordIslesPhase.EPISODE_MAP -> EpisodeMapView(
                state = state,
                onContinue = viewModel::continueAdventureNode,
                onSkipDiscovery = viewModel::skipDiscovery,
                onBack = viewModel::backToIslandMap,
            )

            WordIslesPhase.DIALOGUE -> DialogueView(
                state = state,
                onChoice = viewModel::chooseStory,
                onContinue = viewModel::advanceDialogue,
                onBack = viewModel::backToIslandMap,
            )

            WordIslesPhase.PREPARE -> PrepareView(
                state = state,
                onRefresh = viewModel::refreshPreparation,
                onLearn = onLearn,
                onReview = onReview,
                onBack = viewModel::backToIslandMap,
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
            WordIslesPhase.RESULTS -> ResultsView(
                state = state,
                onBackHome = onBackHome,
                onContinueStory = viewModel::afterResultsContinue,
            )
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
        Text("Drawing your island map…", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun WordIslesMap(
    state: WordIslesUiState,
    startingIslandId: String?,
    onStartIsland: (WordIsland) -> Unit,
    onResume: () -> Unit,
    onAbandon: () -> Unit,
    onOpenAdventure: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val availableIslands = WordIsles.availableIslands(state.totalStars).toSet()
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
                    text = "Word Isles",
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Sail through word adventures and restore each island.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "⭐ ${state.totalStars} stars collected",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (state.adventureAvailable) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "The Lost Lexicon",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "A word-stealing fog threatens the isles. Begin the season voyage.",
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Button(
                            onClick = onOpenAdventure,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = "Open The Lost Lexicon adventure" },
                        ) {
                            Text("Continue the voyage", fontWeight = FontWeight.Bold)
                        }
                    }
                }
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

        items(
            count = state.islands.size,
            key = { index -> state.islands[index].island.id },
        ) { index ->
            val island = state.islands[index]
            IslandCard(
                island = island,
                totalStars = state.totalStars,
                isAvailable = island.island in availableIslands,
                isStarting = startingIslandId == island.island.id,
                actionsEnabled = startingIslandId == null,
                onClick = { onStartIsland(island.island) },
            )
        }
    }
}

@Composable
private fun ResumeTrailCard(
    trail: TrailSession,
    onResume: () -> Unit,
    onAbandon: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val islandName = WordIsland.entries.firstOrNull { it.id == trail.islandId }?.displayName
        ?: "your island"
    val questionNumber = trail.currentPosition + 1
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Your trail is waiting",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text("$islandName · Question $questionNumber of ${WordIsles.TRAIL_QUESTION_COUNT}")
            Button(
                onClick = onResume,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription =
                            "Resume $islandName, question $questionNumber of ${WordIsles.TRAIL_QUESTION_COUNT}"
                    },
            ) {
                Text("Resume · $questionNumber of ${WordIsles.TRAIL_QUESTION_COUNT}")
            }
            OutlinedButton(
                onClick = onAbandon,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Abandon the current Word Isles trail" },
            ) {
                Text("Abandon trail")
            }
        }
    }
}

@Composable
private fun IslandCard(
    island: WordIslesIslandUiState,
    totalStars: Int,
    isAvailable: Boolean,
    isStarting: Boolean,
    actionsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val restored = WordIsles.restoredLandmarks(island.island, island.stars)
    val unlockRemaining = (island.island.unlockAtTotalStars - totalStars).coerceAtLeast(0)
    val status = if (isStarting) {
        "Getting your adventure ready."
    } else if (isAvailable) {
        "${island.stars} local stars. ${restored.size} of ${island.island.landmarkLabels.size} landmarks restored."
    } else {
        "Locked. Earn $unlockRemaining more stars to unlock."
    }
    Card(
        onClick = onClick,
        enabled = isAvailable && actionsEnabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 112.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = if (isAvailable) {
                    if (isStarting) {
                        "Getting ${island.island.displayName} ready"
                    } else {
                        "Start ${island.island.displayName}"
                    }
                } else {
                    "${island.island.displayName} is locked"
                }
                stateDescription = status
            },
        colors = CardDefaults.cardColors(
            containerColor = if (isAvailable) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = island.island.emoji,
                modifier = Modifier.clearAndSetSemantics {},
                fontSize = 36.sp,
            )
            Text(
                text = island.island.displayName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            if (isAvailable) {
                Text(
                    text = "⭐ ${island.stars} local stars · ${restored.size} / ${island.island.landmarkLabels.size} landmarks",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (isStarting) {
                        "Getting your adventure ready…"
                    } else if (restored.isEmpty()) {
                        "Start a trail to restore your first landmark."
                    } else {
                        "Restored: ${restored.joinToString()}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Text(
                    text = "Locked · earn $unlockRemaining more stars",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
    val islandName = WordIsland.entries.firstOrNull { it.id == trail.islandId }?.displayName
        ?: "Word Isles"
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
            text = "Question $questionNumber of ${WordIsles.TRAIL_QUESTION_COUNT}",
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
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = if (feedback.correct) "Correct!" else "Try again!",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = color,
        )
        Text(
            text = "+${feedback.xpEarned} XP",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        if (!feedback.correct) {
            Text(
                text = "Answer: ${state.question?.answer.orEmpty()}",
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
                .semantics {
                    contentDescription = if (state.advancing) {
                        "Loading the next question"
                    } else if (isFinalQuestion) {
                        "Finish Word Isles trail"
                    } else {
                        "Go to the next question"
                    }
                },
        ) {
            Text(
                when {
                    state.advancing -> "Loading next question…"
                    isFinalQuestion -> "Finish"
                    else -> "Next"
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
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Finishing your adventure…",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = message.ifBlank { "This completed trail is being recovered." },
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (canRetry) {
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Try finishing your Word Isles rewards again" },
            ) {
                Text("Try again")
            }
        }
    }
}

@Composable
private fun ResultsView(
    state: WordIslesUiState,
    onBackHome: () -> Unit,
    onContinueStory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = state.sessionResult
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("🏆", modifier = Modifier.clearAndSetSemantics {}, fontSize = 72.sp)
        Text(
            text = "Trail complete!",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "You earned ${state.resultStars} star${if (state.resultStars == 1) "" else "s"}.",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Trail XP: +${state.resultTrailXp}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (state.newlyRestoredLandmarks.isNotEmpty()) {
            Text(
                text = "Landmarks restored: ${state.newlyRestoredLandmarks.joinToString()}",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        SessionRewards(session = session)
        if (state.storyMode) {
            Button(
                onClick = onContinueStory,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Continue the Lost Lexicon story" },
            ) {
                Text("Continue story")
            }
        }
        Button(
            onClick = onBackHome,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Back home" },
        ) {
            Text("Back home")
        }
    }
}

@Composable
private fun AdventureHubView(
    hub: AdventureHubUi?,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WordIslesScrollColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = hub?.seasonTitle ?: "The Lost Lexicon",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = hub?.theme.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Episodes ${hub?.completedEpisodes ?: 0} / ${hub?.totalEpisodes ?: 6}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        hub?.episodeTitle?.let { title ->
            Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(text = hub.episodeSynopsis.orEmpty(), style = MaterialTheme.typography.bodyMedium)
        }
        if (!hub?.journal.isNullOrEmpty()) {
            val entries = hub?.journal.orEmpty()
            Text("Voyage journal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            entries.takeLast(5).forEach { entry ->
                Text("• $entry", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (hub?.canContinue == true) {
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Continue current Lost Lexicon episode" },
            ) {
                Text("Continue episode")
            }
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Back to island map" },
        ) {
            Text("Back to islands")
        }
    }
}

@Composable
private fun EpisodeMapView(
    state: WordIslesUiState,
    onContinue: () -> Unit,
    onSkipDiscovery: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = state.currentAdventureNodeId
    val currentNode = state.episodeNodes.firstOrNull { it.id == current }
    WordIslesScrollColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = state.adventureEpisodeTitle.ifBlank { "Episode path" },
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Next: ${state.adventureNodeTitle}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        state.episodeNodes.forEach { node ->
            val done = node.id in state.completedAdventureNodeIds
            val active = node.id == current
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        contentDescription = node.title
                        stateDescription = when {
                            done -> "Complete"
                            active -> "Current"
                            else -> "Upcoming"
                        }
                    },
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        active -> MaterialTheme.colorScheme.primaryContainer
                        done -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.surface
                    },
                ),
            ) {
                Text(
                    text = node.title,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = node.type.name.lowercase().replace('_', ' '),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Button(
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Start ${state.adventureNodeTitle}" },
        ) {
            Text("Start ${state.adventureNodeTitle.ifBlank { "encounter" }}")
        }
        if (currentNode?.type == AdventureNodeType.DISCOVERY && currentNode.optional) {
            OutlinedButton(
                onClick = onSkipDiscovery,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Skip optional discovery" },
            ) {
                Text("Skip discovery")
            }
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Back to island map" },
        ) {
            Text("Back to islands")
        }
    }
}

@Composable
private fun DialogueView(
    state: WordIslesUiState,
    onChoice: (String) -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WordIslesScrollColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = state.adventureNodeTitle.ifBlank { "Story" },
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        state.adventureDialogue.forEach { line ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = line.speakerId.replaceFirstChar { it.titlecase() },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = line.text,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 4.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        if (state.adventureChoices.isNotEmpty()) {
            state.adventureChoices.forEach { choice: StoryChoice ->
                Button(
                    onClick = { onChoice(choice.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = choice.text },
                ) {
                    Text(choice.text)
                }
            }
        } else {
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Continue story" },
            ) {
                Text("Continue")
            }
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Back to island map" },
        ) {
            Text("Back to islands")
        }
    }
}

@Composable
private fun PrepareView(
    state: WordIslesUiState,
    onRefresh: () -> Unit,
    onLearn: () -> Unit,
    onReview: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val done = state.preparationDone
    val target = state.preparationTarget.coerceAtLeast(1)
    WordIslesScrollColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = state.adventureNodeTitle.ifBlank { "Prepare" },
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Practice $target words to charge the Compass. Progress counts from Learn, Review, or free-play trails.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = "$done / $target reviews",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        LinearProgressIndicator(
            progress = { (done.toFloat() / target).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
            color = RewardPalette.gold,
        )
        Button(
            onClick = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Check preparation progress" },
        ) {
            Text(if (done >= target) "Continue voyage" else "Check progress")
        }
        Button(
            onClick = onReview,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Review words for preparation" },
        ) {
            Text("Review words")
        }
        OutlinedButton(
            onClick = onLearn,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Learn words for preparation" },
        ) {
            Text("Learn words")
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Back to island map" },
        ) {
            Text("Back to islands")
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
        if (session.bonusXp > 0) Text("Session bonus: +${session.bonusXp} XP")
        session.unlockedBadge?.let { Text("Badge unlocked: ${it.label}") }
        if (session.dailyGoalMet) Text("Daily goal complete!")
        session.completedQuests.forEach { quest -> Text("Quest complete: ${quest.title}") }
        if (session.questComboMet) Text("All quests complete!")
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
        TrailUnavailableReason.LOCKED_ISLAND ->
            "This island is still locked. Earn more stars, then come back to sail here."

        TrailUnavailableReason.NOT_ENOUGH_CARDS ->
            "You need 5 word cards for this adventure. Learn or add more words, then try again."

        TrailUnavailableReason.UNKNOWN_ISLAND,
        TrailUnavailableReason.INVALID_TRAIL,
        null,
        -> "This trail needs a fresh start. Please head home and try again."
    }
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("🗺️", modifier = Modifier.clearAndSetSemantics {}, fontSize = 64.sp)
        Text(
            text = "Adventure paused",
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
                    .semantics { contentDescription = "Learn more words" },
            ) {
                Text("Learn words")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onReview,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Review saved words" },
            ) {
                Text("Review words")
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(
            onClick = onBackHome,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Back home" },
        ) {
            Text("Back home")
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
        WordIslesError.MAP_LOAD ->
            "Your island map needs a moment. Check it again, or head home and come back soon."

        WordIslesError.TRAIL_CREATION ->
            "We could not get that adventure ready. Check your trail again before trying another island."

        WordIslesError.ABANDON ->
            "We could not leave that trail just yet. Check your trail again to see where you are."

        WordIslesError.ADVANCE ->
            "We could not move to the next card. Check your trail again to continue safely."

        WordIslesError.ANSWER ->
            "We need to check whether your answer was saved before you continue."

        WordIslesError.ADVENTURE ->
            "The Lost Lexicon needs a moment. Check again, or return to free-play islands."

        null -> "We need to check your trail before you continue."
    }
    WordIslesScrollColumn(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Adventure needs a check",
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
                .semantics { contentDescription = "Check my Word Isles trail again" },
        ) {
            Text("Check my trail")
        }
        OutlinedButton(
            onClick = onBackHome,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Back home" },
        ) {
            Text("Back home")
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
    AlertDialog(
        onDismissRequest = { if (!abandoning) onDismiss() },
        title = { Text("Leave this trail?") },
        text = { Text("Your answered cards stay saved, but this unfinished trail will be removed.") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !abandoning,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Confirm abandon trail" },
            ) {
                Text(if (abandoning) "Leaving trail…" else "Abandon")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !abandoning,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Keep current trail" },
            ) {
                Text("Keep trail")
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
            onOpenAdventure = {},
        )
    }
}
