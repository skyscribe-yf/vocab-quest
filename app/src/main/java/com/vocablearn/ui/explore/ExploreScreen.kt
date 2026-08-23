package com.vocablearn.ui.explore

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import com.vocablearn.R
import com.vocablearn.domain.curriculum.CurriculumPack
import com.vocablearn.domain.curriculum.CurriculumUnit
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.i18n.titleText
import com.vocablearn.ui.theme.RewardPalette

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
            start = 20.dp,
            end = 20.dp,
            top = contentPadding.calculateTopPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    label = { Text(stringResource(R.string.explore_search)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    singleLine = true,
                )
            }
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
                Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                    Text(
                        stringResource(R.string.explore_decks),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.selectedDeckId == null,
                            onClick = { viewModel.selectDeck(null) },
                            label = { Text(stringResource(R.string.explore_all)) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.decksWithProgress.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            stringResource(R.string.explore_wotd),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(wotd.text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        if (wotd.phonetic.isNotBlank()) Text(wotd.phonetic, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.height(4.dp))
                        Text(wotd.definition, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        item {
            Button(
                onClick = onReading,
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.sky),
                shape = RoundedCornerShape(20.dp),
            ) {
                Text(stringResource(R.string.explore_reading), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        item {
            Button(
                onClick = onScan,
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.grass),
                shape = RoundedCornerShape(20.dp),
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = Color.White)
                Text("  " + stringResource(R.string.explore_scan), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        if (state.searchResults.isEmpty() && !state.loading) {
            item {
                EmptyState(
                    stringResource(R.string.explore_empty_title),
                    stringResource(R.string.explore_empty_subtitle),
                    Modifier.widthIn(max = 720.dp),
                )
            }
        } else {
            items(state.searchResults, key = { it.id }) { word ->
                Row(
                    Modifier
                        .widthIn(max = 720.dp).fillMaxWidth()
                        .clickable { onOpenWord(word.id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(word.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            if (word.phonetic.isNotBlank()) Text(word.phonetic, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(word.definition, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val packLabel = stringResource(R.string.explore_units)

    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        Text(packLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CurriculumPack.entries.toList().chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { pack ->
                        FilterChip(
                            selected = packFilter == pack,
                            onClick = {
                                packFilter = pack
                                if (pack == CurriculumPack.MY_WORDS) {
                                    onSelectUnit(UnitCatalog.MY_WORDS_ID)
                                }
                            },
                            label = { Text(pack.labelText()) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (packFilter != CurriculumPack.MY_WORDS) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleUnits.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { unit ->
                            val title = unit.titleText()
                            val selectLabel = stringResource(R.string.cd_select_unit, title)
                            FilterChip(
                                selected = unit.id == currentUnitId,
                                onClick = { onSelectUnit(unit.id) },
                                label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .semantics { contentDescription = selectLabel },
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
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                             else MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(deck.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.deck_word_count, wordCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = RewardPalette.grass,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}
