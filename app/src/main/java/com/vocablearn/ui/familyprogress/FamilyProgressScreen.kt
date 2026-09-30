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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.data.repository.DailyActivity
import com.vocablearn.data.repository.LearnerWeeklyProgress
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.components.LearnerAvatar
import com.vocablearn.ui.components.StatCard
import com.vocablearn.ui.components.StreakFlame
import com.vocablearn.ui.components.practice.LoadingLabel
import com.vocablearn.ui.theme.LocalRewardInk
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing
import com.vocablearn.ui.theme.forFill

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
                LoadingLabel(stringResource(R.string.loading_ellipsis))
            }
        }
        state.error != null && state.snapshot == null -> {
            FamilyErrorCard(
                message = state.error,
                onRetry = onRetry,
                onBack = onBack,
                modifier = modifier
                    .fillMaxSize()
                    .padding(contentPadding),
            )
        }
        else -> {
            val learners = state.snapshot?.learners.orEmpty()
            val backToProfileCd = stringResource(R.string.cd_back_to_profile)
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = contentPadding.calculateTopPadding() + Spacing.lg,
                    start = Spacing.xl,
                    end = Spacing.xl,
                    bottom = contentPadding.calculateBottomPadding() + Spacing.lg,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .widthIn(max = Sizes.contentMaxWidth)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Text(
                            text = stringResource(R.string.family_progress),
                            style = MaterialTheme.typography.headlineMedium,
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
                                .heightIn(min = Sizes.touchTarget)
                                .semantics { contentDescription = backToProfileCd },
                        ) {
                            Text(stringResource(R.string.back), maxLines = 2)
                        }
                    }
                }

                if (learners.isEmpty()) {
                    item {
                        EmptyState(
                            title = stringResource(R.string.family_empty_title),
                            subtitle = stringResource(R.string.family_empty_subtitle),
                            modifier = Modifier
                                .widthIn(max = Sizes.contentMaxWidth)
                                .fillMaxWidth(),
                        )
                    }
                } else {
                    items(learners, key = { it.userId }) { learner ->
                        LearnerWeeklyCard(
                            learner = learner,
                            modifier = Modifier
                                .widthIn(max = Sizes.contentMaxWidth)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

/** Load failure with one obvious way out: try again, or go back. */
@Composable
private fun FamilyErrorCard(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val retryCd = stringResource(R.string.cd_retry_family)
    val backToProfileCd = stringResource(R.string.cd_back_to_profile)
    Column(
        modifier = modifier.padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(Spacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Box(
                    Modifier
                        .size(Spacing.huge * 2)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("⚠️", fontSize = 40.sp, modifier = Modifier.clearAndSetSemantics { })
                }
                Text(
                    text = stringResource(R.string.family_progress),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .semantics { contentDescription = retryCd },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.retry), fontWeight = FontWeight.Bold, maxLines = 2)
                }
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.touchTarget)
                        .semantics { contentDescription = backToProfileCd },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.back), maxLines = 2)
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
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LearnerAvatar(avatarSeed = learner.avatarSeed, size = 48.dp)
                Text(
                    text = learner.name,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (learner.streakDays > 0) {
                    StreakFlame(learner.streakDays)
                }
            }

            Text(
                text = stringResource(R.string.this_week),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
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
            Text(
                text = if (!learner.hasReviews) {
                    stringResource(R.string.no_reviews_this_week)
                } else {
                    if (learner.activeDays == 1) {
                        stringResource(R.string.family_active_days_one, learner.activeDays)
                    } else {
                        stringResource(R.string.family_active_days_other, learner.activeDays)
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )

            WeeklyActivityStrip(days = learner.days)

            Text(
                text = stringResource(R.string.right_now),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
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
    val ink = LocalRewardInk.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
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
                        .heightIn(min = Spacing.huge)
                        .clip(MaterialTheme.shapes.small)
                        .background(
                            if (day.hasReviews) {
                                RewardPalette.sky.copy(alpha = 0.35f + 0.45f * day.reviewCount.coerceAtMost(8) / 8f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        )
                        .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (day.hasReviews) day.reviewCount.toString() else "·",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (day.hasReviews) {
                            ink.forFill(RewardPalette.sky)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = day.dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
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
