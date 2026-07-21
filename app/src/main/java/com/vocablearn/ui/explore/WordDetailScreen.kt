package com.vocablearn.ui.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import com.vocablearn.R
import com.vocablearn.ui.components.WordEditorFields
import com.vocablearn.ui.components.WordSpeaker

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
            if (state.loading) {
                Text(stringResource(R.string.loading_ellipsis), Modifier.padding(20.dp))
            } else {
                Text(stringResource(R.string.word_not_found), Modifier.padding(20.dp))
            }
            return@Column
        }

        Column(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    Text(
                        stringResource(R.string.deck),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.ownedDecks.forEach { deck ->
                            FilterChip(
                                selected = state.selectedDeckId == deck.id,
                                onClick = { viewModel.selectDeck(deck.id) },
                                label = { Text(deck.name) },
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = viewModel::cancelEdit,
                            enabled = !state.saving,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                        Button(
                            onClick = { viewModel.saveEdit(userId) },
                            enabled = !state.saving,
                            modifier = Modifier.weight(1f),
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
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null)
                        Text(
                            "  " + stringResource(R.string.delete_this_word),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                return@Column
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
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

            if (state.canEdit) {
                AssistChip(
                    onClick = viewModel::beginEdit,
                    label = { Text(stringResource(R.string.your_custom_word)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Edit, contentDescription = null)
                    },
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

            if (word.partOfSpeech.isNotBlank()) {
                Text(word.partOfSpeech, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }

            if (word.phonetic.isNotBlank()) {
                Text(word.phonetic, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Text(word.definition, style = MaterialTheme.typography.titleMedium)

            if (word.example.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.example),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("\"${word.example}\"", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (word.exampleTranslation.isNotBlank()) {
                    Text(word.exampleTranslation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (word.tags.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    word.tags.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { tag ->
                        AssistChip(onClick = {}, label = { Text(tag) })
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            val stars = "★".repeat(word.difficulty.coerceIn(1, 5)) +
                "☆".repeat(5 - word.difficulty.coerceIn(1, 5))
            Text(
                stringResource(R.string.difficulty_stars, stars),
                style = MaterialTheme.typography.bodyLarge,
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
