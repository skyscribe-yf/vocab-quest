package com.vocablearn.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.ui.components.SelectChip
import com.vocablearn.R
import com.vocablearn.ui.components.EmptyState
import com.vocablearn.ui.components.SectionHeader
import com.vocablearn.ui.components.WordEditorFields
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.components.practice.LoadingLabel
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordDetailScreen(
    userId: Long,
    wordId: Long,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: WordDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(userId, wordId) { viewModel.load(userId, wordId) }
    LaunchedEffect(state.deleted) {
        if (state.deleted) onBack()
    }

    val context = LocalContext.current
    val speaker = remember { WordSpeaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text(stringResource(R.string.delete_word_title)) },
            text = { Text(stringResource(R.string.delete_word_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                        viewModel.deleteWord(userId)
                    },
                ) {
                    Text(stringResource(R.string.delete_word_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) {
                    Text(stringResource(R.string.keep_word))
                }
            },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.word_detail_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
            },
            actions = {
                if (state.canEdit && !state.editing) {
                    IconButton(onClick = viewModel::beginEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_edit_custom_word))
                    }
                }
            },
        )

        val word = state.word
        if (word == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(Spacing.xl),
                contentAlignment = Alignment.Center,
            ) {
                if (state.loading) {
                    LoadingLabel(stringResource(R.string.loading_ellipsis))
                } else {
                    EmptyState(
                        stringResource(R.string.word_not_found),
                        stringResource(R.string.word_not_found_hint),
                    )
                }
            }
            return@Column
        }

        Column(
            Modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = Spacing.xl, vertical = Spacing.md)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (state.editing) {
                val draft = state.draft
                if (draft != null) {
                    Text(
                        stringResource(R.string.edit_your_word),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    WordEditorFields(
                        draft = draft,
                        onDraftChange = viewModel::updateDraft,
                        showDefinitionError = state.error != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SectionHeader(stringResource(R.string.deck))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        state.ownedDecks.forEach { deck ->
                            SelectChip(
                                selected = state.selectedDeckId == deck.id,
                                onClick = { viewModel.selectDeck(deck.id) },
                                label = deck.name,
                            )
                        }
                    }
                    state.error?.let { error ->
                        Text(
                            error,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics {
                                liveRegion = LiveRegionMode.Assertive
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        OutlinedButton(
                            onClick = viewModel::cancelEdit,
                            enabled = !state.saving,
                            modifier = Modifier.weight(1f).heightIn(min = Sizes.touchTarget),
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                        Button(
                            onClick = { viewModel.saveEdit(userId) },
                            enabled = !state.saving,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) {
                            Text(
                                if (state.saving) {
                                    stringResource(R.string.saving)
                                } else {
                                    stringResource(R.string.save)
                                },
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showDeleteConfirmation = true },
                        enabled = !state.saving,
                        modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null)
                        Spacer(Modifier.size(Spacing.sm))
                        Text(
                            stringResource(R.string.delete_this_word),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                return@Column
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    word.text,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { speaker.speak(word.text) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.play_pronunciation),
                    )
                }
            }

            if (word.partOfSpeech.isNotBlank() || word.phonetic.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    if (word.partOfSpeech.isNotBlank()) {
                        Text(
                            word.partOfSpeech,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (word.phonetic.isNotBlank()) {
                        Text(
                            word.phonetic,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (state.canEdit) {
                AssistChip(
                    onClick = viewModel::beginEdit,
                    label = { Text(stringResource(R.string.your_custom_word)) },
                    shape = RoundedCornerShape(50),
                    leadingIcon = {
                        Icon(Icons.Filled.Edit, contentDescription = null)
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                )
            } else {
                Text(
                    if (word.builtInWord()) {
                        stringResource(R.string.built_in_word)
                    } else {
                        stringResource(R.string.shared_legacy_word)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(word.definition, style = MaterialTheme.typography.titleMedium)

            if (word.example.isNotBlank()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(
                        stringResource(R.string.example),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("\"${word.example}\"", style = MaterialTheme.typography.bodyLarge)
                    if (word.exampleTranslation.isNotBlank()) {
                        Text(
                            word.exampleTranslation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (word.tags.isNotBlank()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    word.tags.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { tag ->
                        AssistChip(
                            onClick = {},
                            label = { Text(tag) },
                            shape = RoundedCornerShape(50),
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }

            val stars = "★".repeat(word.difficulty.coerceIn(1, 5)) +
                "☆".repeat(5 - word.difficulty.coerceIn(1, 5))
            Text(
                stringResource(R.string.difficulty_stars, stars),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.message?.let { message ->
                Text(
                    message,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

private fun com.vocablearn.data.local.WordEntity.builtInWord(): Boolean = source == "seed"

/** Deck picker chip in edit mode — same selected treatment as the Explore pickers. */
