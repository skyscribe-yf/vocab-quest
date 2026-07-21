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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
                        .semantics { contentDescription = "Retry loading family progress" },
                ) {
                    Text("Retry")
                }
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Back")
                }
            }
        }
        else -> {
            val learners = state.snapshot?.learners.orEmpty()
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
                            text = "Family progress",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Last 7 days of practice for every learner on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = onBack,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = "Back to profile" },
                        ) {
                            Text("Back")
                        }
                    }
                }

                if (learners.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Add a learner to see family progress",
                            subtitle = "Create a profile, then practice to fill this week.",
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
    Card(
        modifier = modifier.semantics {
            contentDescription = learnerCardDescription(learner)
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
                text = "This week",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatCard(
                    label = "Reviews",
                    value = learner.reviewCount.toString(),
                    accent = RewardPalette.coral,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "Accuracy",
                    value = learner.accuracyPercent?.let { "$it%" } ?: "—",
                    accent = RewardPalette.sky,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "New words",
                    value = learner.newWords.toString(),
                    accent = RewardPalette.grape,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!learner.hasReviews) {
                Text(
                    text = "No reviews yet this week — a short practice session will light this up.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "${learner.activeDays} active day${if (learner.activeDays == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            WeeklyActivityStrip(days = learner.days)

            Text(
                text = "Right now",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatCard(
                    label = "Learned",
                    value = learner.learned.toString(),
                    accent = RewardPalette.sky,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "Mastered",
                    value = learner.mastered.toString(),
                    accent = RewardPalette.grass,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "Due now",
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
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = dayActivityDescription(day)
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

internal fun dayActivityDescription(day: DailyActivity): String {
    val accuracy = day.accuracyPercent
    return if (accuracy == null) {
        "${day.dayLabel}: no reviews"
    } else {
        "${day.dayLabel}: ${day.reviewCount} reviews, $accuracy percent correct"
    }
}

internal fun learnerCardDescription(learner: LearnerWeeklyProgress): String {
    val accuracy = learner.accuracyPercent?.let { "$it percent accuracy" } ?: "no reviews yet"
    return "${learner.name}: ${learner.reviewCount} reviews this week, $accuracy"
}
