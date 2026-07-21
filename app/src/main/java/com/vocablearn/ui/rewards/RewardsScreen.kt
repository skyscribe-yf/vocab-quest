package com.vocablearn.ui.rewards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.reward.FlairTitle
import com.vocablearn.domain.reward.RewardEconomy
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.theme.RewardPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RewardsScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RewardsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId) { viewModel.load(userId) }

    Column(modifier = modifier.fillMaxSize().padding(contentPadding)) {
        TopAppBar(
            title = { Text(stringResource(R.string.rewards_shop)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
            },
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                state.message?.let { message ->
                    MessageBanner(message, onDismiss = viewModel::dismissMessage)
                }

                BalanceSection(state.balance)

                Section(stringResource(R.string.section_boost_packs)) {
                    BoostType.entries.forEach { type ->
                        BoostCard(
                            type = type,
                            owned = state.boosts[type] ?: 0,
                            balance = state.balance,
                            onBuy = { viewModel.buyBoost(userId, type) },
                        )
                    }
                }

                Section(stringResource(R.string.section_frames)) {
                    FlairFrame.entries.forEach { frame ->
                        FrameCard(
                            frame = frame,
                            owned = frame.key in state.ownedKeys,
                            equipped = state.equippedFrame == frame.key,
                            balance = state.balance,
                            onBuy = { viewModel.buyFrame(userId, frame) },
                            onEquip = {
                                val nextKey = if (state.equippedFrame == frame.key) null else frame.key
                                viewModel.equipFrame(userId, nextKey)
                            },
                        )
                    }
                }

                Section(stringResource(R.string.section_titles)) {
                    FlairTitle.entries.forEach { title ->
                        TitleCard(
                            title = title,
                            owned = title.key in state.ownedKeys,
                            equipped = state.equippedTitle == title.key,
                            balance = state.balance,
                            onBuy = { viewModel.buyTitle(userId, title) },
                            onEquip = {
                                val nextKey = if (state.equippedTitle == title.key) null else title.key
                                viewModel.equipTitle(userId, nextKey)
                            },
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun BalanceSection(balance: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("⭐", style = MaterialTheme.typography.displayMedium)
            Text(
                stringResource(R.string.stars_balance, balance),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = RewardPalette.gold,
            )
            Text(
                stringResource(R.string.earn_stars_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MessageBanner(message: String, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = RewardPalette.sky.copy(alpha = 0.18f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_dismiss))
            }
        }
    }
}

@Composable
private fun BoostCard(type: BoostType, owned: Int, balance: Int, onBuy: () -> Unit) {
    val price = RewardEconomy.boostPackPrice(type)
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(boostEmoji(type), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(type.labelText(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.boost_schedule_note),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.owned_count, owned),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onBuy, enabled = balance >= price) {
                Text(stringResource(R.string.price_stars, price))
            }
        }
    }
}

@Composable
private fun FrameCard(
    frame: FlairFrame,
    owned: Boolean,
    equipped: Boolean,
    balance: Int,
    onBuy: () -> Unit,
    onEquip: () -> Unit,
) {
    FlairCard(
        emoji = frame.emoji,
        label = frame.labelText(),
        price = frame.priceStars,
        owned = owned,
        equipped = equipped,
        balance = balance,
        onBuy = onBuy,
        onEquip = onEquip,
    )
}

@Composable
private fun TitleCard(
    title: FlairTitle,
    owned: Boolean,
    equipped: Boolean,
    balance: Int,
    onBuy: () -> Unit,
    onEquip: () -> Unit,
) {
    FlairCard(
        emoji = "🏷️",
        label = title.labelText(),
        price = title.priceStars,
        owned = owned,
        equipped = equipped,
        balance = balance,
        onBuy = onBuy,
        onEquip = onEquip,
    )
}

@Composable
private fun FlairCard(
    emoji: String,
    label: String,
    price: Int,
    owned: Boolean,
    equipped: Boolean,
    balance: Int,
    onBuy: () -> Unit,
    onEquip: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (equipped) RewardPalette.gold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(emoji, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (equipped) {
                    Text(
                        stringResource(R.string.equipped),
                        style = MaterialTheme.typography.labelMedium,
                        color = RewardPalette.grass,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (owned) {
                OutlinedButton(onClick = onEquip) {
                    Text(
                        if (equipped) {
                            stringResource(R.string.unequip)
                        } else {
                            stringResource(R.string.equip)
                        },
                    )
                }
            } else {
                Button(onClick = onBuy, enabled = balance >= price) {
                    Text(stringResource(R.string.price_stars, price))
                }
            }
        }
    }
}

private fun boostEmoji(type: BoostType): String = when (type) {
    BoostType.XP_BOOST -> "⚡"
    BoostType.HINT_TOKEN -> "💡"
    BoostType.STREAK_SHIELD -> "🛡️"
}
