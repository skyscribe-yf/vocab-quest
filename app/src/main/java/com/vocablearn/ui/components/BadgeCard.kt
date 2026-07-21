package com.vocablearn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.dp
import com.vocablearn.domain.Badge
import com.vocablearn.ui.i18n.descriptionText
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.theme.RewardPalette

/** A single badge display card — used in Profile grid and unlock overlay. */
@Composable
fun BadgeCard(
    badge: Badge,
    unlocked: Boolean,
    unlockedDate: String? = null,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (unlocked) {
        Brush.horizontalGradient(listOf(RewardPalette.gold.copy(alpha = 0.3f), RewardPalette.sky.copy(alpha = 0.2f)))
    } else {
        Brush.horizontalGradient(listOf(Color.Gray.copy(alpha = 0.2f), Color.Gray.copy(alpha = 0.1f)))
    }
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(containerColor)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (unlocked) badge.emoji else "?",
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (unlocked) badge.labelText() else badge.descriptionText(),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                color = if (unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (unlocked) FontWeight.Bold else FontWeight.Normal,
            )
            if (unlocked && unlockedDate != null) {
                Text(unlockedDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
