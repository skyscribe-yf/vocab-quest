package com.vocablearn.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.vocablearn.R
import com.vocablearn.ui.components.ChestLootDialog
import com.vocablearn.ui.components.ConfettiOverlay
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.components.practice.PracticeQuestionView
import com.vocablearn.ui.components.practice.XpBoostOfferDialog
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.theme.RewardPalette

@Composable
fun ReviewScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onDone: () -> Unit,
    viewModel: ReviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId) { viewModel.start(userId) }
    var showQuestConfetti by remember(userId) { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner, userId) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.questComboCelebration.collect { completedUserId ->
                if (completedUserId == userId) showQuestConfetti = true
            }
        }
    }
    val context = LocalContext.current
    val speaker = remember { WordSpeaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    Box(Modifier.fillMaxSize().padding(contentPadding).padding(20.dp)) {
        if (state.loading) {
            Text(stringResource(R.string.review_loading), Modifier.align(Alignment.Center))
            return@Box
        }
        Column(
            Modifier.fillMaxSize().align(Alignment.Center).widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.phase != ReviewPhase.DONE) {
                LinearProgressIndicator(
                    progress = { (state.index + 1f) / state.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
                    color = RewardPalette.gold,
                )
                Text(
                    stringResource(R.string.review_card_of, state.index + 1, state.total),
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            when (state.phase) {
                ReviewPhase.QUESTION -> state.question?.let { question ->
                    PracticeQuestionView(
                        question = question,
                        speaker = speaker,
                        onChoice = viewModel::answerChoice,
                        onSubmitText = viewModel::answerText,
                        onSpeech = viewModel::answerSpeech,
                        enabled = !state.answering && !state.hintPending,
                        hintAvailable = state.hintAvailable,
                        hint = state.hintRevealed,
                        onUseHint = viewModel::useHint,
                    )
                }
                ReviewPhase.GRADED -> {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            state.lastGrade?.labelText() ?: "",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            stringResource(R.string.xp_plus, state.lastXp),
                            style = MaterialTheme.typography.titleMedium,
                            color = RewardPalette.gold,
                        )
                        if (state.lastStars > 0) {
                            Text(
                                stringResource(R.string.stars_plus, state.lastStars),
                                style = MaterialTheme.typography.titleMedium,
                                color = RewardPalette.gold,
                            )
                        }
                        Text(state.lastHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        state.speechCoaching?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!state.lastCorrect && state.correctAnswer.isNotBlank()) {
                            Text(
                                stringResource(R.string.answer_prefix, state.correctAnswer),
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = viewModel::next,
                            enabled = !state.finishing,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        ) {
                            Text(stringResource(R.string.next_arrow), fontWeight = FontWeight.Bold)
                        }
                    }
                }
                ReviewPhase.DONE -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("🏆", fontSize = 80.sp)
                        Text(state.finishedMessage, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        if (state.sessionBonus > 0) {
                            Text(
                                stringResource(R.string.bonus_xp, state.sessionBonus),
                                style = MaterialTheme.typography.titleMedium,
                                color = RewardPalette.gold,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onDone, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                            Text(
                                stringResource(R.string.back_home),
                                color = androidx.compose.ui.graphics.Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
        if (showQuestConfetti) {
            ConfettiOverlay(onFinished = { showQuestConfetti = false })
        }
        if (state.xpBoostOfferPending) {
            XpBoostOfferDialog(
                onUse = viewModel::useXpBoost,
                onDecline = viewModel::declineXpBoost,
                loading = state.xpBoostConsuming,
                errorMessage = state.xpBoostError,
            )
        }
        state.sessionChestLoot?.let { loot ->
            ChestLootDialog(loot = loot, onDismiss = viewModel::dismissSessionChest)
        }
    }
}
