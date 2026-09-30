package com.vocablearn.ui.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.R
import com.vocablearn.domain.reward.BoostType
import com.vocablearn.domain.reward.FlairFrame
import com.vocablearn.domain.reward.FlairTitle
import com.vocablearn.domain.reward.RewardEconomy
import com.vocablearn.ui.components.SectionHeader
import com.vocablearn.ui.components.practice.ResultChip
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.theme.LocalRewardInk
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing
import com.vocablearn.ui.theme.forFill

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
                    .widthIn(max = Sizes.contentMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.xl),
            ) {
                state.message?.let { message ->
                    MessageBanner(message, onDismiss = viewModel::dismissMessage)
                }

                BalanceHero(state.balance)

                ShopSection(stringResource(R.string.section_boost_packs)) {
                    BoostType.entries.forEach { type ->
                        RewardItemCard(
                            emoji = boostEmoji(type),
                            name = type.labelText(),
                            blurb = stringResource(R.string.boost_schedule_note),
                            price = RewardEconomy.boostPackPrice(type),
                            balance = state.balance,
                            owned = false,
                            equipped = false,
                            meta = stringResource(R.string.owned_count, state.boosts[type] ?: 0),
                            onBuy = { viewModel.buyBoost(userId, type) },
                        )
                    }
                }

                ShopSection(stringResource(R.string.section_frames)) {
                    FlairFrame.entries.forEach { frame ->
                        RewardItemCard(
                            emoji = frame.emoji,
                            name = frame.labelText(),
                            blurb = stringResource(R.string.flair_cosmetic_note),
                            price = frame.priceStars,
                            balance = state.balance,
                            owned = frame.key in state.ownedKeys,
                            equipped = state.equippedFrame == frame.key,
                            onBuy = { viewModel.buyFrame(userId, frame) },
                            onEquip = {
                                val nextKey = if (state.equippedFrame == frame.key) null else frame.key
                                viewModel.equipFrame(userId, nextKey)
                            },
                        )
                    }
                }

                ShopSection(stringResource(R.string.section_titles)) {
                    FlairTitle.entries.forEach { title ->
                        RewardItemCard(
                            emoji = "🏷️",
                            name = title.labelText(),
                            blurb = stringResource(R.string.flair_cosmetic_note),
                            price = title.priceStars,
                            balance = state.balance,
                            owned = title.key in state.ownedKeys,
                            equipped = state.equippedTitle == title.key,
                            onBuy = { viewModel.buyTitle(userId, title) },
                            onEquip = {
                                val nextKey = if (state.equippedTitle == title.key) null else title.key
                                viewModel.equipTitle(userId, nextKey)
                            },
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xs))
            }
        }
    }
}

@Composable
private fun ShopSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader(title = title)
        content()
    }
}

/**
 * The Star balance is the loudest thing on the shop: a gold medallion over one big number, so a
 * kid reads "how rich am I" before scanning prices.
 */
@Composable
private fun BalanceHero(balance: Int) {
    val ink = LocalRewardInk.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = ink.forFill(RewardPalette.gold).copy(alpha = 0.22f),
                    shape = MaterialTheme.shapes.extraLarge,
                )
                .padding(Spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Box(
                Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(50))
                    .background(RewardPalette.gold.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "⭐",
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
            Text(
                stringResource(R.string.stars_balance, balance),
                style = MaterialTheme.typography.headlineLarge,
                color = ink.forFill(RewardPalette.gold),
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.earn_stars_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MessageBanner(message: String, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_dismiss))
            }
        }
    }
}

/**
 * One purchasable item: picture, name, a one-line blurb, then the price and the single action.
 * Every item in the shop (boost, frame, title) shares this anatomy so prices scan as a column.
 */
@Composable
private fun RewardItemCard(
    emoji: String,
    name: String,
    blurb: String,
    price: Int,
    balance: Int,
    owned: Boolean,
    equipped: Boolean,
    onBuy: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = null,
    onEquip: (() -> Unit)? = null,
) {
    val affordable = balance >= price
    Card(
        modifier = modifier.fillMaxWidth(),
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
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        emoji,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.clearAndSetSemantics { },
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        blurb,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!owned) {
                            ResultChip(stringResource(R.string.price_stars, price), RewardPalette.gold)
                        }
                        if (equipped) {
                            ResultChip(stringResource(R.string.equipped), RewardPalette.grass)
                        }
                    }
                    meta?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!owned && !affordable) {
                        Text(
                            stringResource(R.string.need_more_stars, price - balance),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
                if (onEquip != null && owned) {
                    OutlinedButton(
                        onClick = onEquip,
                        modifier = Modifier.heightIn(min = Sizes.touchTarget),
                    ) {
                        Text(
                            stringResource(if (equipped) R.string.unequip else R.string.equip),
                            maxLines = 2,
                        )
                    }
                } else {
                    Button(
                        onClick = onBuy,
                        enabled = affordable,
                        modifier = Modifier.heightIn(min = Sizes.touchTarget),
                        colors = ButtonDefaults.buttonColors(
                            // M3's default disabled pair (onSurface at 12%/38%) turns the price
                            // button into an empty grey blob; keep the label readable instead.
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        Text(stringResource(R.string.buy), maxLines = 2)
                    }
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
