package com.vocablearn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vocablearn.R
import com.vocablearn.domain.quest.DailyQuest
import com.vocablearn.domain.quest.QuestProgress
import com.vocablearn.domain.quest.QuestType
import com.vocablearn.ui.i18n.titleText
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Spacing
import com.vocablearn.ui.theme.VocabQuestTheme

@Composable
fun QuestCard(
    quests: List<QuestProgress>,
    onQuestClick: (QuestType) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (quests.isEmpty()) return

    Card(
        modifier = modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            quests.forEach { progress ->
                QuestRow(progress, onClick = { onQuestClick(progress.quest.type) })
            }
        }
    }
}

@Composable
private fun QuestRow(progress: QuestProgress, onClick: () -> Unit) {
    val complete = progress.complete
    val progressState = stringResource(
        if (complete) R.string.quest_progress_complete
        else R.string.quest_progress_incomplete,
        progress.done,
        progress.quest.target,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(
                if (complete) RewardPalette.grass.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surface,
            )
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                stateDescription = progressState
            }
            .padding(Spacing.md),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = progress.quest.emoji,
                modifier = Modifier.clearAndSetSemantics { },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = progress.quest.titleText(),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (complete) {
                Text(
                    text = "✅",
                    modifier = Modifier.clearAndSetSemantics { },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        LinearProgressIndicator(
            progress = { progress.fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .clearAndSetSemantics { },
            color = if (complete) RewardPalette.grass else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = stringResource(
                R.string.quest_progress,
                progress.done,
                progress.quest.target,
            ),
            modifier = Modifier
                .align(Alignment.End)
                .clearAndSetSemantics { },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun QuestCardPreview() {
    VocabQuestTheme {
        QuestCard(
            quests = listOf(
                QuestProgress(
                    DailyQuest(
                        slot = 0,
                        type = QuestType.REVIEW_COUNT,
                        title = "Practice 5 words",
                        emoji = "⚔️",
                        target = 5,
                        xpReward = 15L,
                    ),
                    done = 5,
                ),
                QuestProgress(
                    DailyQuest(
                        slot = 1,
                        type = QuestType.CORRECT_COUNT,
                        title = "Get 6 answers right",
                        emoji = "🎯",
                        target = 6,
                        xpReward = 15L,
                    ),
                    done = 3,
                ),
            ),
            modifier = Modifier.padding(16.dp),
        )
    }
}
