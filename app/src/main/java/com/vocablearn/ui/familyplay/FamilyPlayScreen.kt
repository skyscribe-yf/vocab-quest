package com.vocablearn.ui.familyplay

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.domain.race.RaceLevel
import com.vocablearn.domain.race.RacePhase
import com.vocablearn.domain.race.RacePlayerStatus
import com.vocablearn.domain.race.RaceStanding
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.components.SectionHeader
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.components.practice.PracticeQuestionView
import com.vocablearn.ui.components.practice.SessionProgressHeader
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing
import kotlinx.coroutines.delay

@Composable
fun FamilyPlayScreen(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: FamilyPlayViewModel = hiltViewModel(),
) {
    val peer by viewModel.peerState.collectAsStateWithLifecycle()
    val race by viewModel.raceState.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    var level by remember { mutableStateOf(RaceLevel.EASY) }
    val context = LocalContext.current
    val speaker = remember(context) { WordSpeaker(context) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }

    peer.pendingPairing?.let { prompt ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPrompt(prompt.peerDeviceId) },
            title = { Text(stringResource(R.string.p2p_pair_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.p2p_pair_body))
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        stringResource(R.string.p2p_pair_code, prompt.fingerprint),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        stringResource(R.string.p2p_pair_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.acceptPairing() }) {
                    Text(stringResource(R.string.p2p_pair_accept), maxLines = 2)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.rejectPairing() }) {
                    Text(stringResource(R.string.p2p_pair_reject), maxLines = 2)
                }
            },
        )
    }

    when (race.phase) {
        RacePhase.QUESTION, RacePhase.BETWEEN_QUESTIONS, RacePhase.COUNTDOWN -> {
            RacePlayPane(
                race = race,
                contentPadding = contentPadding,
                speaker = speaker,
                onChoice = viewModel::answerChoice,
                onText = viewModel::answerText,
                onTimeout = viewModel::timeout,
                onAdvance = {
                    if (race.phase == RacePhase.COUNTDOWN || race.phase == RacePhase.BETWEEN_QUESTIONS) {
                        viewModel.beginQuestion(race.questionIndex)
                    } else {
                        viewModel.beginQuestion(race.questionIndex + 1)
                    }
                },
            )
        }
        RacePhase.RESULTS, RacePhase.CANCELLED -> {
            RaceResultsPane(
                race = race,
                contentPadding = contentPadding,
                onDone = {
                    viewModel.clearRace()
                    onBack()
                },
            )
        }
        else -> {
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
                    Column(
                        modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        Text(
                            stringResource(R.string.p2p_family_play),
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            stringResource(R.string.p2p_family_play_blurb),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!peer.running) {
                            Text(
                                stringResource(R.string.p2p_searching),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item {
                    HostRaceCard(
                        level = level,
                        onLevelChange = { level = it },
                        onHost = { viewModel.hostRace(level) },
                        modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                    )
                }

                if (race.phase == RacePhase.LOBBY && race.raceId != null) {
                    item {
                        LobbyCard(
                            players = race.players,
                            onReady = { viewModel.setReady(true) },
                            modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.p2p_nearby),
                        modifier = Modifier.widthIn(max = Sizes.contentMaxWidth),
                    )
                }
                if (peer.discovered.isEmpty()) {
                    item {
                        EmptyState(
                            title = stringResource(R.string.p2p_no_peers_title),
                            subtitle = stringResource(R.string.p2p_no_peers_subtitle),
                            modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                        )
                    }
                } else {
                    items(peer.discovered, key = { it.deviceId }) { peerItem ->
                        FamilyRow(
                            emoji = "📶",
                            name = peerItem.serviceName,
                            metric = "${peerItem.host ?: "?"}:${peerItem.port}",
                            modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.p2p_trusted),
                        modifier = Modifier.widthIn(max = Sizes.contentMaxWidth),
                    )
                }
                items(members, key = { it.deviceId }) { member ->
                    FamilyRow(
                        emoji = "🔗",
                        name = member.displayName,
                        metric = member.deviceId.take(8),
                        modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                        trailing = {
                            OutlinedButton(
                                onClick = { viewModel.revokeMember(member.deviceId) },
                                modifier = Modifier.heightIn(min = Sizes.touchTarget),
                            ) {
                                Text(stringResource(R.string.p2p_revoke), maxLines = 2)
                            }
                        },
                    )
                }

                item {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier
                            .widthIn(max = Sizes.contentMaxWidth)
                            .fillMaxWidth()
                            .heightIn(min = Sizes.touchTarget),
                    ) {
                        Text(stringResource(R.string.back), maxLines = 2)
                    }
                }
            }
        }
    }
}

/** One card per device/learner row: picture, name, a single metric, then the trailing action. */
@Composable
private fun FamilyRow(
    emoji: String,
    name: String,
    metric: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    emoji,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    metric,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun HostRaceCard(
    level: RaceLevel,
    onLevelChange: (RaceLevel) -> Unit,
    onHost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(R.string.p2p_host_race),
                style = MaterialTheme.typography.titleLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                RaceLevel.entries.forEach { entry ->
                    FilterChip(
                        selected = level == entry,
                        onClick = { onLevelChange(entry) },
                        label = { Text(entry.name.replace('_', ' '), maxLines = 2) },
                    )
                }
            }
            Button(
                onClick = onHost,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(
                    stringResource(R.string.p2p_start_lobby),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun LobbyCard(
    players: List<RaceStanding>,
    onReady: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(R.string.p2p_lobby),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            players.forEach { player ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "🧑",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.clearAndSetSemantics { },
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            player.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            player.status.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2,
                        )
                    }
                }
            }
            Button(
                onClick = onReady,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(R.string.p2p_ready), fontWeight = FontWeight.Bold, maxLines = 2)
            }
        }
    }
}

@Composable
private fun RacePlayPane(
    race: com.vocablearn.data.p2p.RaceUiState,
    contentPadding: PaddingValues,
    speaker: WordSpeaker,
    onChoice: (String) -> Unit,
    onText: (String) -> Unit,
    onTimeout: () -> Unit,
    onAdvance: () -> Unit,
) {
    LaunchedEffect(race.phase, race.startAtEpochMs) {
        if (race.phase == RacePhase.COUNTDOWN) {
            val wait = (race.startAtEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
            delay(wait)
            onAdvance()
        }
    }
    LaunchedEffect(race.phase, race.questionIndex, race.questionStartedAt) {
        if (race.phase == RacePhase.QUESTION && race.timeLimitMs > 0) {
            delay(race.timeLimitMs)
            onTimeout()
        }
    }
    LaunchedEffect(race.phase, race.questionIndex) {
        if (race.phase == RacePhase.BETWEEN_QUESTIONS) {
            delay(800)
            onAdvance()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(Spacing.xl)
            .widthIn(max = Sizes.practiceMaxWidth)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        SessionProgressHeader(
            label = stringResource(
                R.string.p2p_race_progress,
                race.questionIndex + 1,
                RACE_QUESTION_COUNT,
            ),
            progress = (race.questionIndex + 1f) / RACE_QUESTION_COUNT,
        )
        StandingsCard(players = race.players)
        when (race.phase) {
            RacePhase.COUNTDOWN -> Text(
                stringResource(R.string.p2p_countdown),
                style = MaterialTheme.typography.headlineSmall,
            )
            RacePhase.QUESTION -> {
                race.question?.let { q ->
                    PracticeQuestionView(
                        question = q,
                        speaker = speaker,
                        onChoice = onChoice,
                        onSubmitText = onText,
                    )
                }
            }
            RacePhase.BETWEEN_QUESTIONS -> Text(
                stringResource(R.string.p2p_points, race.lastPoints),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            else -> Unit
        }
    }
}

@Composable
private fun StandingsCard(
    players: List<RaceStanding>,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                stringResource(R.string.p2p_live_standings),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            players.forEachIndexed { index, player ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clearAndSetSemantics { },
                        )
                    }
                    Text(
                        player.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        player.totalPoints.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun RaceResultsPane(
    race: com.vocablearn.data.p2p.RaceUiState,
    contentPadding: PaddingValues,
    onDone: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(Spacing.xl)
            .widthIn(max = Sizes.practiceMaxWidth)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Text(
            if (race.phase == RacePhase.CANCELLED) {
                stringResource(R.string.p2p_race_cancelled)
            } else {
                stringResource(R.string.p2p_race_results)
            },
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                race.players.forEachIndexed { index, player ->
                    val dnf = player.status == RacePlayerStatus.DNF
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.clearAndSetSemantics { },
                            )
                        }
                        Text(
                            player.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (dnf) {
                            Text(
                                "DNF",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        Text(
                            player.totalPoints.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .semantics { contentDescription = "Done" },
            shape = MaterialTheme.shapes.large,
        ) {
            Text(stringResource(R.string.done), fontWeight = FontWeight.Bold, maxLines = 2)
        }
    }
}

/** The race is always ten questions; kept as one constant so the header and the bar agree. */
private const val RACE_QUESTION_COUNT = 10
