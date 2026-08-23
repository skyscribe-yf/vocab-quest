package com.vocablearn.ui.learn

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.vocablearn.ui.theme.RewardPalette

@Composable
fun LearnScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onDone: () -> Unit,
    onChangeUnit: () -> Unit = onDone,
    viewModel: LearnViewModel = hiltViewModel(),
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val speaker = androidx.compose.runtime.remember { WordSpeaker(context) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    Box(Modifier.fillMaxSize().padding(contentPadding).padding(20.dp)) {
        if (state.loading) {
            Text(stringResource(R.string.learn_loading), Modifier.align(Alignment.Center))
            return@Box
        }
        Column(
            Modifier.fillMaxSize().align(Alignment.Center).widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.phase != LearnPhase.DONE) {
                LinearProgressIndicator(
                    progress = { (state.index + 1f) / state.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
                    color = RewardPalette.gold,
                )
                Text(
                    stringResource(R.string.learn_word_of, state.index + 1, state.total),
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            when (state.phase) {
                LearnPhase.DONE -> DoneView(state, onDone, onChangeUnit)
                LearnPhase.INTRO -> state.word?.let { word -> IntroCard(word.text, word.phonetic, word.partOfSpeech, word.definition, word.example, word.exampleTranslation, speaker, onStartQuiz = viewModel::beginQuiz) }
                LearnPhase.QUIZ -> state.question?.let { question ->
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
                LearnPhase.RESULT -> ResultView(state, viewModel::next)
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

@Composable
private fun IntroCard(text: String, phonetic: String, pos: String, definition: String, example: String, exampleTr: String, speaker: WordSpeaker, onStartQuiz: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(4.dp)) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text("  🔊", fontSize = 28.sp, modifier = Modifier.clickable { speaker.speak(text) })
            }
            Text("$pos  $phonetic", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            Text(definition, style = MaterialTheme.typography.titleMedium)
            if (example.isNotBlank()) {
                Text("\"$example\"", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (exampleTr.isNotBlank()) Text(exampleTr, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Button(onClick = onStartQuiz, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.grape)) {
                Text(stringResource(R.string.learn_quiz_me), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ResultView(state: LearnUiState, onNext: () -> Unit) {
    val (emoji, msg, color) = if (state.correct) {
        Triple(
            "🎉",
            stringResource(R.string.learn_correct, state.xpThisSession) +
                if (state.lastStars > 0) {
                    " " + stringResource(R.string.learn_correct_stars, state.lastStars)
                } else {
                    ""
                },
            RewardPalette.grass,
        )
    } else {
        Triple("💪", stringResource(R.string.learn_incorrect), RewardPalette.coral)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(state.phase == LearnPhase.RESULT, enter = scaleIn() + fadeIn()) {
            Box(Modifier.clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(listOf(color, MaterialTheme.colorScheme.background))).padding(28.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(emoji, fontSize = 64.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(msg, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    state.speechCoaching?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    }
                    if (!state.correct && state.correctAnswer.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.answer_prefix, state.correctAnswer),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onNext,
                        enabled = !state.finishing,
                        colors = ButtonDefaults.buttonColors(containerColor = color),
                    ) {
                        Text(stringResource(R.string.next_arrow), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DoneView(state: LearnUiState, onDone: () -> Unit, onChangeUnit: () -> Unit) {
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
        if (state.emptyUnit) {
            Button(
                onClick = onChangeUnit,
                colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.sky),
            ) {
                Text(stringResource(R.string.learn_change_unit), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Button(onClick = onDone, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Text(stringResource(R.string.back_home), color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}
