package com.vocablearn.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vocablearn.R
import com.vocablearn.domain.DailyGoal
import com.vocablearn.ui.theme.LocalRewardInk
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing
import com.vocablearn.ui.theme.forFill

/** A pill that shows an XP value with a gold tint — the core reward signal. */
@Composable
fun XpPill(amount: Long, modifier: Modifier = Modifier) {
    val ink = LocalRewardInk.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(RewardPalette.gold.copy(alpha = 0.18f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⭐", style = MaterialTheme.typography.labelMedium, modifier = Modifier.clearAndSetSemantics { })
        Spacer(Modifier.size(6.dp))
        Text(
            stringResource(R.string.xp_pill, amount),
            color = ink.gold,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/**
 * A compact stat tile used on the dashboard and profile. The number leads; the label is
 * quiet metadata underneath, so a row of three tiles scans as one summary block.
 */
@Composable
fun StatCard(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    val ink = LocalRewardInk.current
    val readable = ink.forFill(accent)
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, readable.copy(alpha = 0.22f), MaterialTheme.shapes.large)
            .padding(horizontal = Spacing.md, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.headlineMedium,
            color = readable,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Maps a vivid reward fill to its readable ink sibling (identity for theme colors). */
/** Animated XP progress toward the next level. Level = floor(xp / 100). */
@Composable
fun XpBar(totalXp: Long, modifier: Modifier = Modifier) {
    val ink = LocalRewardInk.current
    val level = (totalXp / 100).toInt()
    val intoLevel = (totalXp % 100).toInt()
    val fraction by animateFloatAsState(targetValue = intoLevel / 100f, animationSpec = tween(600), label = "xp")
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.level_n, level),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.xp_into_level, intoLevel),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(RewardPalette.gold, ink.gold))),
            )
        }
    }
}

/** Streak chip. Reads as "resting" at 0 days instead of celebrating an empty streak. */
@Composable
fun StreakFlame(days: Int, modifier: Modifier = Modifier) {
    val ink = LocalRewardInk.current
    val active = days > 0
    val tint = if (active) RewardPalette.coral else MaterialTheme.colorScheme.outline
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = if (active) 0.16f else 0.10f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (active) "🔥" else "💤", style = MaterialTheme.typography.labelLarge, modifier = Modifier.clearAndSetSemantics { })
        Spacer(Modifier.size(6.dp))
        Text(
            stringResource(
                if (days == 1) R.string.streak_days_one else R.string.streak_days_other,
                days,
            ),
            color = if (active) ink.coral else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun EmptyState(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(Spacing.huge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text("🗺️", style = MaterialTheme.typography.displaySmall, modifier = Modifier.clearAndSetSemantics { })
        }
        Spacer(Modifier.height(Spacing.lg))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Spacing.xs))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp),
        )
    }
}

/**
 * Section heading used to break long scrolling screens into narrative blocks. Keeps every
 * screen's "kicker + title" rhythm identical instead of each screen inventing its own.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = Sizes.contentMaxWidth)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun DailyGoalRing(done: Int, target: Int, modifier: Modifier = Modifier) {
    val ink = LocalRewardInk.current
    val progress = DailyGoal.progress(done, target)
    val fraction by animateFloatAsState(progress.fraction, tween(600), label = "goal")
    Box(modifier.size(88.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(88.dp)) {
            val stroke = 10.dp.toPx()
            drawArc(
                color = RewardPalette.grape.copy(alpha = 0.16f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = if (progress.met) RewardPalette.grass else RewardPalette.gold,
                startAngle = -90f,
                sweepAngle = 360f * fraction,
                useCenter = false,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (progress.met) "✅" else "🎯",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.clearAndSetSemantics { },
            )
            Text(
                stringResource(R.string.quest_progress, done, target),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (progress.met) ink.grass else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
