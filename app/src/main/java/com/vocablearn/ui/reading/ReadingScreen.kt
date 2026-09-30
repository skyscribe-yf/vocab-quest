package com.vocablearn.ui.reading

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.data.repository.PassageListItem
import com.vocablearn.ui.components.SectionHeader
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.components.practice.LoadingLabel
import com.vocablearn.ui.components.practice.PracticeQuestionView
import com.vocablearn.ui.components.practice.ResultChip
import com.vocablearn.ui.components.practice.SessionDoneCard
import com.vocablearn.ui.components.practice.SessionResultCard
import com.vocablearn.ui.theme.LocalRewardInk
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing
import com.vocablearn.ui.theme.forFill

/** A book page breathes: passage text gets more air than a UI label would. */
private val PassageLineHeight = 32.sp

@Composable
fun ReadingScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: ReadingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId) { viewModel.load(userId) }
    val context = LocalContext.current
    val speaker = remember { WordSpeaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            IconButton(onClick = {
                if (state.phase == ReadingPhase.LIST) onBack() else viewModel.backToList()
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }

            when (state.phase) {
                ReadingPhase.LIST -> {
                    SectionHeader(
                        title = stringResource(R.string.reading_title),
                        subtitle = stringResource(R.string.reading_subtitle),
                    )
                    if (state.loading) {
                        LoadingLabel(
                            text = stringResource(R.string.reading_loading),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = Spacing.huge),
                        )
                    } else {
                        state.passages.forEach { item ->
                            PassageRow(item) { viewModel.openPassage(item.passage.id) }
                        }
                    }
                    state.errorMessage?.let {
                        Text(
                            stringResource(R.string.reading_missing_words),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                ReadingPhase.READ -> state.passage?.let { passage ->
                    // The text column is narrower than the screen: reading, not scanning.
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = Sizes.practiceMaxWidth)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        Text(
                            stringResource(R.string.reading_title).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            passage.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            passage.body,
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = PassageLineHeight),
                        )
                    }
                    Button(
                        onClick = viewModel::beginQuestions,
                        modifier = Modifier
                            .widthIn(max = Sizes.practiceMaxWidth)
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                    ) {
                        Text(stringResource(R.string.reading_start_questions), fontWeight = FontWeight.Bold)
                    }
                }

                ReadingPhase.QUESTION -> state.question?.let { question ->
                    Text(
                        stringResource(R.string.reading_question_of, state.index + 1, state.questions.size)
                            .uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PracticeQuestionView(
                        question = question,
                        speaker = speaker,
                        onChoice = viewModel::answerChoice,
                        onSubmitText = viewModel::answerText,
                        enabled = !state.answering,
                    )
                }

                ReadingPhase.GRADED -> {
                    val correct = state.lastCorrect
                    SessionResultCard(
                        emoji = if (correct) "✓" else "✗",
                        title = if (correct) {
                            stringResource(R.string.reading_correct)
                        } else {
                            stringResource(R.string.learn_incorrect)
                        },
                        accent = if (correct) RewardPalette.grass else RewardPalette.coral,
                    ) {
                        if (!correct) {
                            Text(
                                stringResource(R.string.answer_prefix, state.correctAnswer),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Button(
                        onClick = viewModel::next,
                        modifier = Modifier
                            .widthIn(max = Sizes.practiceMaxWidth)
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                    ) {
                        Text(stringResource(R.string.next_arrow), fontWeight = FontWeight.Bold)
                    }
                }

                ReadingPhase.DONE -> SessionDoneCard(message = stringResource(R.string.reading_done)) {
                    ResultChip(
                        text = stringResource(R.string.xp_plus, state.xpThisSession),
                        accent = RewardPalette.gold,
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Button(
                        onClick = viewModel::backToList,
                        modifier = Modifier
                            .widthIn(max = Sizes.practiceMaxWidth)
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                    ) {
                        Text(stringResource(R.string.reading_back_to_list), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * One passage in the list: title leads, progress is quiet metadata, and a passage whose target
 * words are not all in the library yet fades out instead of pretending to be tappable.
 */
@Composable
private fun PassageRow(item: PassageListItem, onOpen: () -> Unit) {
    val available = item.availableTargets > 0
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (available) 1f else 0.6f)
            .clickable(enabled = available) { onOpen() },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    item.passage.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (item.completed) {
                        stringResource(R.string.reading_completed)
                    } else {
                        stringResource(
                            R.string.reading_targets_ready,
                            item.availableTargets,
                            item.passage.targetWords.size,
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (item.completed) CompletedMark()
        }
    }
}

@Composable
private fun CompletedMark() {
    val ink = LocalRewardInk.current.forFill(RewardPalette.grass)
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(50))
            .background(RewardPalette.grass.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "✓",
            style = MaterialTheme.typography.titleMedium,
            color = ink,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}
