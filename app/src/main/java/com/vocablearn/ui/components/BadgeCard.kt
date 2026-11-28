package com.vocablearn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vocablearn.domain.Badge
import com.vocablearn.ui.i18n.descriptionText
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.theme.RewardPalette

/**
 * A single badge tile for the Profile grid. Every tile has the same structure so rows stay
 * uniform: emoji (or a lock when not earned) on top, then the label, then the unlock date for
 * earned badges or a one-line "how to earn" hint for locked ones.
 */
@Composable
fun BadgeCard(
    badge: Badge,
    unlocked: Boolean,
    unlockedDate: String? = null,
    modifier: Modifier = Modifier,
) {
    val background = if (unlocked) {
        Brush.verticalGradient(
            listOf(RewardPalette.gold.copy(alpha = 0.30f), RewardPalette.gold.copy(alpha = 0.10f)),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        )
    }
    Card(
        modifier = modifier.heightIn(min = 116.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(background)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                if (unlocked) badge.emoji else "🔒",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                badge.labelText(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (unlocked && unlockedDate != null) {
                Text(
                    unlockedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (!unlocked) {
                Text(
                    badge.descriptionText(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
