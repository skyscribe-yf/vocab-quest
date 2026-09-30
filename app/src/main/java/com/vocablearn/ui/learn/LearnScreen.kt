package com.vocablearn.ui.learn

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.vocablearn.ui.components.ChestLootDialog
import com.vocablearn.ui.components.ConfettiOverlay
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.components.practice.LoadingLabel
import com.vocablearn.ui.components.practice.PracticeQuestionView
import com.vocablearn.ui.components.practice.ResultChip
import com.vocablearn.ui.components.practice.SessionDoneCard
import com.vocablearn.ui.components.practice.SessionProgressHeader
import com.vocablearn.ui.components.practice.SessionResultCard
import com.vocablearn.ui.components.practice.XpBoostOfferDialog
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing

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
    val context = LocalContext.current
    val speaker = remember { WordSpeaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    Box(Modifier.fillMaxSize().padding(contentPadding).padding(Spacing.xl)) {
        if (state.loading) {
            LoadingLabel(stringResource(R.string.learn_loading), Modifier.align(Alignment.Center))
            return@Box
        }
        Column(
            Modifier.fillMaxSize().align(Alignment.Center).widthIn(max = Sizes.practiceMaxWidth),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            if (state.phase != LearnPhase.DONE) {
                SessionProgressHeader(
                    label = stringResource(R.string.learn_word_of, state.index + 1, state.total),
                    progress = (state.index + 1f) / state.total.coerceAtLeast(1),
                )
            }

            when (state.phase) {
                LearnPhase.DONE -> DoneView(state, onDone, onChangeUnit)
                LearnPhase.INTRO -> state.word?.let { word ->
                    IntroCard(
                        text = word.text,
                        phonetic = word.phonetic,
                        pos = word.partOfSpeech,
                        definition = word.definition,
                        example = word.example,
                        exampleTr = word.exampleTranslation,
                        speaker = speaker,
                        onStartQuiz = viewModel::beginQuiz,
                    )
                }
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
private fun IntroCard(
    text: String,
    phonetic: String,
    pos: String,
    definition: String,
    example: String,
    exampleTr: String,
    speaker: WordSpeaker,
    onStartQuiz: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(Modifier.padding(Spacing.xxl), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                stringResource(R.string.learn_new_word).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                val playCd = stringResource(R.string.play_pronunciation)
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { speaker.speak(text) }
                        .semantics { contentDescription = playCd },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            if (pos.isNotBlank() || phonetic.isNotBlank()) {
                Text(
                    listOf(pos, phonetic).filter { it.isNotBlank() }.joinToString("  "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(definition, style = MaterialTheme.typography.titleMedium)
            if (example.isNotBlank()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(
                        stringResource(R.string.learn_example).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("\"$example\"", style = MaterialTheme.typography.bodyLarge)
                    if (exampleTr.isNotBlank()) {
                        Text(
                            exampleTr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xs))
            Button(
                onClick = onStartQuiz,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RewardPalette.grape,
                    contentColor = Color.White,
                ),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(R.string.learn_quiz_me), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ResultView(state: LearnUiState, onNext: () -> Unit) {
    val accent = if (state.correct) RewardPalette.grass else RewardPalette.coral
    val title = if (state.correct) {
        stringResource(R.string.learn_correct, state.xpThisSession)
    } else {
        stringResource(R.string.learn_incorrect)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SessionResultCard(
            emoji = if (state.correct) "🎉" else "💪",
            title = title,
            accent = accent,
            visible = state.phase == LearnPhase.RESULT,
        ) {
            if (state.correct && state.lastStars > 0) {
                ResultChip(stringResource(R.string.learn_correct_stars, state.lastStars), RewardPalette.gold)
            }
            state.speechCoaching?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!state.correct && state.correctAnswer.isNotBlank()) {
                Text(
                    text = stringResource(R.string.answer_prefix, state.correctAnswer),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(Spacing.sm))
            Button(
                onClick = onNext,
                enabled = !state.finishing,
                modifier = Modifier.heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(R.string.next_arrow), fontWeight = FontWeight.Bold)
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
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SessionDoneCard(message = state.finishedMessage) {
            if (state.sessionBonus > 0) {
                ResultChip(stringResource(R.string.bonus_xp, state.sessionBonus), RewardPalette.gold)
            }
            Spacer(Modifier.height(Spacing.lg))
            if (state.emptyUnit) {
                Button(
                    onClick = onChangeUnit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.sky, contentColor = Color.White),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.learn_change_unit), fontWeight = FontWeight.Bold)
                }
            }
            Button(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(R.string.back_home), fontWeight = FontWeight.Bold)
            }
        }
    }
}
