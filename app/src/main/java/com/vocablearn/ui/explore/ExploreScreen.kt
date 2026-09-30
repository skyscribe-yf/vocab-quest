package com.vocablearn.ui.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.ui.components.SelectChip
import com.vocablearn.R
import com.vocablearn.domain.curriculum.CurriculumPack
import com.vocablearn.domain.curriculum.CurriculumUnit
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.components.SectionHeader
import com.vocablearn.ui.components.practice.LoadingLabel
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.i18n.titleText
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing

@Composable
fun ExploreScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onOpenWord: (Long) -> Unit,
    onScan: () -> Unit,
    onReading: () -> Unit,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId) { viewModel.load(userId) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.xl,
            end = Spacing.xl,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                label = { Text(stringResource(R.string.explore_search)) },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null)
                },
                modifier = Modifier
                    .widthIn(max = Sizes.contentMaxWidth)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                shape = MaterialTheme.shapes.large,
                singleLine = true,
            )
        }

        item {
            UnitPicker(
                currentUnitId = state.currentUnitId,
                units = state.units,
                onSelectUnit = viewModel::selectUnit,
            )
        }

        // Deck browser
        if (state.decksWithProgress.isNotEmpty()) {
            item {
                Column(Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth()) {
                    SectionHeader(stringResource(R.string.explore_decks))
                    Spacer(Modifier.height(Spacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SelectChip(
                            selected = state.selectedDeckId == null,
                            onClick = { viewModel.selectDeck(null) },
                            label = stringResource(R.string.explore_all),
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        state.decksWithProgress.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                row.forEach { dwp ->
                                    DeckCard(
                                        deck = dwp.deck, wordCount = dwp.wordCount, learnedCount = dwp.learnedCount,
                                        isSelected = state.selectedDeckId == dwp.deck.id,
                                        onClick = { viewModel.selectDeck(dwp.deck.id) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        state.wordOfTheDay?.let { wotd ->
            item {
                Card(
                    onClick = { onOpenWord(wotd.id) },
                    modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.padding(Spacing.xxl)) {
                        Text(
                            stringResource(R.string.explore_wotd),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Text(wotd.text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        if (wotd.phonetic.isNotBlank()) Text(wotd.phonetic, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.height(Spacing.xs))
                        Text(wotd.definition, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        item {
            Button(
                onClick = onReading,
                modifier = Modifier
                    .widthIn(max = Sizes.contentMaxWidth)
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.sky),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(stringResource(R.string.explore_reading), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        item {
            Button(
                onClick = onScan,
                modifier = Modifier
                    .widthIn(max = Sizes.contentMaxWidth)
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.grass),
                shape = MaterialTheme.shapes.large,
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = Color.White)
                Spacer(Modifier.size(Spacing.sm))
                Text(stringResource(R.string.explore_scan), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        if (state.searchResults.isEmpty()) {
            item {
                if (state.loading) {
                    LoadingLabel(
                        stringResource(R.string.loading_ellipsis),
                        Modifier
                            .widthIn(max = Sizes.contentMaxWidth)
                            .fillMaxWidth()
                            .padding(vertical = Spacing.huge),
                    )
                } else {
                    EmptyState(
                        stringResource(R.string.explore_empty_title),
                        stringResource(R.string.explore_empty_subtitle),
                        Modifier.widthIn(max = Sizes.contentMaxWidth),
                    )
                }
            }
        } else {
            items(state.searchResults, key = { it.id }) { word ->
                Row(
                    Modifier
                        .widthIn(max = Sizes.contentMaxWidth).fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { onOpenWord(word.id) }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Text(word.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            if (word.phonetic.isNotBlank()) Text(
                                word.phonetic,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(word.definition, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitPicker(
    currentUnitId: String,
    units: List<CurriculumUnit>,
    onSelectUnit: (String) -> Unit,
) {
    val current = UnitCatalog.resolve(currentUnitId)
    var packFilter by remember(currentUnitId) { mutableStateOf(current.pack) }
    val visibleUnits = units.filter { it.pack == packFilter }

    Column(Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth()) {
        SectionHeader(stringResource(R.string.explore_units))
        Spacer(Modifier.height(Spacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CurriculumPack.entries.toList().chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    row.forEach { pack ->
                        SelectChip(
                            selected = packFilter == pack,
                            onClick = {
                                packFilter = pack
                                if (pack == CurriculumPack.MY_WORDS) {
                                    onSelectUnit(UnitCatalog.MY_WORDS_ID)
                                }
                            },
                            label = pack.labelText(),
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (packFilter != CurriculumPack.MY_WORDS) {
            Spacer(Modifier.height(Spacing.md))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                visibleUnits.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        row.forEach { unit ->
                            val title = unit.titleText()
                            SelectChip(
                                selected = unit.id == currentUnitId,
                                onClick = { onSelectUnit(unit.id) },
                                label = title,
                                maxLines = 2,
                                contentDescription = stringResource(R.string.cd_select_unit, title),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckCard(
    deck: com.vocablearn.data.local.DeckEntity,
    wordCount: Int,
    learnedCount: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (wordCount > 0) learnedCount.toFloat() / wordCount else 0f
    val metaColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                             else MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                           else MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    deck.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isSelected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                    )
                }
            }
            Spacer(Modifier.height(Spacing.xs))
            Text(
                stringResource(R.string.deck_word_count, wordCount),
                style = MaterialTheme.typography.bodySmall,
                color = metaColor,
            )
            Spacer(Modifier.height(Spacing.sm))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = RewardPalette.grass,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
    }
}
