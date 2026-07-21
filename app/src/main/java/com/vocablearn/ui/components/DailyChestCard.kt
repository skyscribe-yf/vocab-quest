package com.vocablearn.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocablearn.R
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.ChestLoot
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.theme.RewardPalette

/** Home-screen banner offering today's unclaimed daily chest. */
@Composable
fun DailyChestCard(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth().widthIn(max = 720.dp),
        colors = CardDefaults.cardColors(containerColor = RewardPalette.gold.copy(alpha = 0.18f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("🎁", fontSize = 40.sp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.daily_chest_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(R.string.daily_chest_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onOpen, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.open), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Reveal dialog + confetti burst shared by the daily chest and end-of-session chests. */
@Composable
fun ChestLootDialog(
    loot: ChestLoot,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        ConfettiOverlay()
        AlertDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                Button(onClick = onDismiss) {
                    Text(stringResource(R.string.chest_nice), fontWeight = FontWeight.Bold)
                }
            },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("🎁", fontSize = 56.sp)
                    Text(stringResource(R.string.chest_opened), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    if (loot.stars > 0) {
                        Text(
                            stringResource(R.string.chest_stars, loot.stars),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    loot.boost?.let { boost ->
                        Text(
                            "${chestBoostEmoji(boost)} ${stringResource(R.string.chest_boost_plus, boost.labelText())}",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    loot.frameKey?.let {
                        Text(
                            stringResource(R.string.chest_new_frame),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    loot.titleKey?.let {
                        Text(
                            stringResource(R.string.chest_new_title),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            },
        )
    }
}

private fun chestBoostEmoji(type: BoostType): String = when (type) {
    BoostType.XP_BOOST -> "⚡"
    BoostType.HINT_TOKEN -> "💡"
    BoostType.STREAK_SHIELD -> "🛡️"
}
