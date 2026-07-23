package com.vocablearn.ui.reading

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.components.practice.PracticeQuestionView
import com.vocablearn.ui.theme.RewardPalette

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
            .padding(20.dp)
            .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton(onClick = {
            if (state.phase == ReadingPhase.LIST) onBack() else viewModel.backToList()
        }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
        }

        when (state.phase) {
            ReadingPhase.LIST -> {
                Text(
                    stringResource(R.string.reading_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(R.string.reading_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.loading) {
                    Text(stringResource(R.string.reading_loading))
                } else {
                    state.passages.forEach { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = item.availableTargets > 0) {
                                    viewModel.openPassage(item.passage.id)
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.completed) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            ),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(item.passage.title, fontWeight = FontWeight.Bold)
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
                                )
                            }
                        }
                    }
                }
                state.errorMessage?.let {
                    Text(
                        stringResource(R.string.reading_missing_words),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            ReadingPhase.READ -> state.passage?.let { passage ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(passage.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(passage.body, style = MaterialTheme.typography.bodyLarge)
                }
                Button(
                    onClick = viewModel::beginQuestions,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    Text(stringResource(R.string.reading_start_questions))
                }
            }

            ReadingPhase.QUESTION -> state.question?.let { question ->
                Text(
                    stringResource(R.string.reading_question_of, state.index + 1, state.questions.size),
                    style = MaterialTheme.typography.labelMedium,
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
                Text(
                    if (state.lastCorrect) {
                        stringResource(R.string.reading_correct)
                    } else {
                        stringResource(R.string.learn_incorrect)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (state.lastCorrect) RewardPalette.grass else RewardPalette.coral,
                )
                if (!state.lastCorrect) {
                    Text(stringResource(R.string.answer_prefix, state.correctAnswer))
                }
                Button(onClick = viewModel::next, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(stringResource(R.string.next_arrow))
                }
            }

            ReadingPhase.DONE -> {
                Text(
                    stringResource(R.string.reading_done),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(R.string.xp_plus, state.xpThisSession))
                Spacer(Modifier.height(8.dp))
                Button(onClick = viewModel::backToList, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.reading_back_to_list))
                }
            }
        }
    }
}
