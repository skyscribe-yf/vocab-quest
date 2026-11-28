package com.vocablearn.ui.components.practice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocablearn.ui.theme.LocalRewardInk
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Spacing
import com.vocablearn.ui.theme.forFill

/**
 * Centered "working on it" state used while a session loads. Beats a bare line of text:
 * the spinner says the app is busy, the label says what it is busy with.
 */
@Composable
fun LoadingLabel(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        CircularProgressIndicator(
            color = RewardPalette.gold,
            strokeWidth = 4.dp,
            modifier = Modifier.size(44.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The shared header of a practice session (Learn and Review): where the learner is, and how
 * much is left. Identical on both screens so a session always feels like the same ritual.
 */
@Composable
fun SessionProgressHeader(
    label: String,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val fraction by animateFloatAsState(progress.coerceIn(0f, 1f), label = "session-progress")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .clearAndSetSemantics { },
            color = RewardPalette.gold,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}

/**
 * One graded answer, presented as a card: outcome emoji, headline and the reward chips the
 * caller supplies. Keeps "correct / not yet" feedback loud and consistent in both modes.
 */
@Composable
fun SessionResultCard(
    emoji: String,
    title: String,
    accent: Color,
    visible: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val ink = LocalRewardInk.current.forFill(accent)
    AnimatedVisibility(visible = visible, enter = scaleIn() + fadeIn(), modifier = modifier) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .border(1.dp, ink.copy(alpha = 0.22f), MaterialTheme.shapes.extraLarge)
                    .padding(Spacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Box(
                    Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(emoji, fontSize = 44.sp, modifier = Modifier.clearAndSetSemantics { })
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                content()
            }
        }
    }
}

/** Reward chips used inside [SessionResultCard] (XP, stars, streak bonus). */
@Composable
fun ResultChip(text: String, accent: Color, modifier: Modifier = Modifier) {
    val ink = LocalRewardInk.current.forFill(accent)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink, fontWeight = FontWeight.Bold)
    }
}

/** End-of-session celebration: trophy medallion, headline, then the caller's actions. */
@Composable
fun SessionDoneCard(
    message: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Box(
            Modifier
                .size(112.dp)
                .clip(RoundedCornerShape(50))
                .background(RewardPalette.gold.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Text("🏆", fontSize = 56.sp, modifier = Modifier.clearAndSetSemantics { })
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            message,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        content()
    }
}
