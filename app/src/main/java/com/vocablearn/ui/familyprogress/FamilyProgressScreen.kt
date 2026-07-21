package com.vocablearn.ui.familyprogress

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.data.repository.DailyActivity
import com.vocablearn.data.repository.LearnerWeeklyProgress
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.components.StatCard
import com.vocablearn.ui.components.StreakFlame
import com.vocablearn.ui.theme.RewardPalette

@Composable
fun FamilyProgressScreen(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: FamilyProgressViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FamilyProgressContent(
        state = state,
        contentPadding = contentPadding,
        onBack = onBack,
        onRetry = viewModel::refresh,
    )
}

@Composable
fun FamilyProgressContent(
    state: FamilyProgressUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        state.loading && state.snapshot == null -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        state.error != null && state.snapshot == null -> {
            val retryCd = stringResource(R.string.cd_retry_family)
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(20.dp)
                    .widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = retryCd },
                ) {
                    Text(stringResource(R.string.retry))
                }
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.back))
                }
            }
        }
        else -> {
            val learners = state.snapshot?.learners.orEmpty()
            val backToProfileCd = stringResource(R.string.cd_back_to_profile)
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = contentPadding.calculateTopPadding() + 16.dp,
                    start = 20.dp,
                    end = 20.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.family_progress),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = stringResource(R.string.family_progress_blurb),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = onBack,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = backToProfileCd },
                        ) {
                            Text(stringResource(R.string.back))
                        }
                    }
                }

                if (learners.isEmpty()) {
                    item {
                        EmptyState(
                            title = stringResource(R.string.family_empty_title),
                            subtitle = stringResource(R.string.family_empty_subtitle),
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth(),
                        )
                    }
                } else {
                    items(learners, key = { it.userId }) { learner ->
                        LearnerWeeklyCard(
                            learner = learner,
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LearnerWeeklyCard(
    learner: LearnerWeeklyProgress,
    modifier: Modifier = Modifier,
) {
    val cardDescription = learnerCardDescription(learner)
    Card(
        modifier = modifier.semantics {
            contentDescription = cardDescription
        },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = UserRepository.avatarFor(learner.avatarSeed),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = learner.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (learner.streakDays > 0) {
                    StreakFlame(learner.streakDays)
                }
            }

            Text(
                text = stringResource(R.string.this_week),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatCard(
                    label = stringResource(R.string.label_reviews),
                    value = learner.reviewCount.toString(),
                    accent = RewardPalette.coral,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = stringResource(R.string.label_accuracy),
                    value = learner.accuracyPercent?.let { "$it%" } ?: "—",
                    accent = RewardPalette.sky,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = stringResource(R.string.label_new_words),
                    value = learner.newWords.toString(),
                    accent = RewardPalette.grape,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!learner.hasReviews) {
                Text(
                    text = stringResource(R.string.no_reviews_this_week),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = if (learner.activeDays == 1) {
                        stringResource(R.string.family_active_days_one, learner.activeDays)
                    } else {
                        stringResource(R.string.family_active_days_other, learner.activeDays)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            WeeklyActivityStrip(days = learner.days)

            Text(
                text = stringResource(R.string.right_now),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatCard(
                    label = stringResource(R.string.stat_learned),
                    value = learner.learned.toString(),
                    accent = RewardPalette.sky,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = stringResource(R.string.stat_mastered),
                    value = learner.mastered.toString(),
                    accent = RewardPalette.grass,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = stringResource(R.string.stat_due_now),
                    value = learner.dueNow.toString(),
                    accent = RewardPalette.coral,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun WeeklyActivityStrip(
    days: List<DailyActivity>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        days.forEach { day ->
            val activityDescription = dayActivityDescription(day)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = activityDescription
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (day.hasReviews) {
                                RewardPalette.sky.copy(alpha = 0.35f + 0.45f * day.reviewCount.coerceAtMost(8) / 8f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (day.hasReviews) day.reviewCount.toString() else "·",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = day.dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun dayActivityDescription(day: DailyActivity): String {
    val accuracy = day.accuracyPercent
    return if (accuracy == null) {
        stringResource(R.string.a11y_day_no_reviews, day.dayLabel)
    } else {
        stringResource(R.string.a11y_day_reviews, day.dayLabel, day.reviewCount, accuracy)
    }
}

@Composable
internal fun learnerCardDescription(learner: LearnerWeeklyProgress): String {
    val accuracy = learner.accuracyPercent?.let {
        stringResource(R.string.a11y_percent_accuracy, it)
    } ?: stringResource(R.string.a11y_no_reviews_yet)
    return stringResource(R.string.a11y_learner_card, learner.name, learner.reviewCount, accuracy)
}
