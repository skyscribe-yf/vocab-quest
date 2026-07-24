package com.vocablearn.ui.familyplay

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.domain.race.RaceLevel
import com.vocablearn.domain.race.RacePhase
import com.vocablearn.domain.race.RacePlayerStatus
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.components.practice.PracticeQuestionView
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
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.p2p_pair_code, prompt.fingerprint),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.p2p_pair_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.acceptPairing() }) {
                    Text(stringResource(R.string.p2p_pair_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.rejectPairing() }) {
                    Text(stringResource(R.string.p2p_pair_reject))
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
                    start = 20.dp,
                    end = 20.dp,
                    top = 16.dp + contentPadding.calculateTopPadding(),
                    bottom = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                        Text(
                            stringResource(R.string.p2p_family_play),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            stringResource(R.string.p2p_family_play_blurb),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!peer.running) {
                            Text(
                                stringResource(R.string.p2p_searching),
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }

                item {
                    Card(
                        Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.p2p_host_race), fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RaceLevel.entries.forEach { entry ->
                                    FilterChip(
                                        selected = level == entry,
                                        onClick = { level = entry },
                                        label = { Text(entry.name.replace('_', ' ')) },
                                    )
                                }
                            }
                            Button(
                                onClick = { viewModel.hostRace(level) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.p2p_start_lobby), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (race.phase == RacePhase.LOBBY && race.raceId != null) {
                    item {
                        Card(
                            Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.p2p_lobby), fontWeight = FontWeight.Bold)
                                race.players.forEach { p ->
                                    Text("${p.displayName} · ${p.status.name}")
                                }
                                Button(
                                    onClick = { viewModel.setReady(true) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.p2p_ready))
                                }
                            }
                        }
                    }
                }

                item {
                    Text(stringResource(R.string.p2p_nearby), fontWeight = FontWeight.Bold)
                }
                if (peer.discovered.isEmpty()) {
                    item {
                        EmptyState(
                            title = stringResource(R.string.p2p_no_peers_title),
                            subtitle = stringResource(R.string.p2p_no_peers_subtitle),
                        )
                    }
                } else {
                    items(peer.discovered, key = { it.deviceId }) { peerItem ->
                        Text(
                            "${peerItem.serviceName} · ${peerItem.host ?: "?"}:${peerItem.port}",
                            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        )
                    }
                }

                item {
                    Text(stringResource(R.string.p2p_trusted), fontWeight = FontWeight.Bold)
                }
                items(members, key = { it.deviceId }) { member ->
                    Row(
                        Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(member.displayName, fontWeight = FontWeight.Bold)
                            Text(member.deviceId.take(8), style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { viewModel.revokeMember(member.deviceId) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.p2p_revoke))
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.back))
                    }
                }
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
            .padding(20.dp)
            .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(
                R.string.p2p_race_progress,
                race.questionIndex + 1,
                10,
            ),
            fontWeight = FontWeight.Bold,
        )
        Text(stringResource(R.string.p2p_live_standings), style = MaterialTheme.typography.labelLarge)
        race.players.forEach { p ->
            Text("${p.displayName}: ${p.totalPoints}")
        }
        when (race.phase) {
            RacePhase.COUNTDOWN -> Text(stringResource(R.string.p2p_countdown))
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
            RacePhase.BETWEEN_QUESTIONS -> Text(stringResource(R.string.p2p_points, race.lastPoints))
            else -> Unit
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
            .padding(20.dp)
            .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (race.phase == RacePhase.CANCELLED) {
                stringResource(R.string.p2p_race_cancelled)
            } else {
                stringResource(R.string.p2p_race_results)
            },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        race.players.forEachIndexed { index, p ->
            val dnf = if (p.status == RacePlayerStatus.DNF) " (DNF)" else ""
            Text("${index + 1}. ${p.displayName} — ${p.totalPoints}$dnf")
        }
        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Done" },
            shape = RoundedCornerShape(20.dp),
        ) {
            Text(stringResource(R.string.done), fontWeight = FontWeight.Bold)
        }
    }
}
