package com.vocablearn.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.vocablearn.R
import com.vocablearn.data.repository.CustomWordDraft
import com.vocablearn.ui.theme.Spacing

/**
 * The shared word form (word, definition, pronunciation, part of speech, example, tags,
 * difficulty). All fields use one corner language and one vertical rhythm so an editor screen
 * reads as a single stack no matter which screen embeds it.
 */
@Composable
fun WordEditorFields(
    draft: CustomWordDraft,
    onDraftChange: (CustomWordDraft) -> Unit,
    modifier: Modifier = Modifier,
    showDefinitionError: Boolean = false,
) {
    val fieldShape = MaterialTheme.shapes.large
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        OutlinedTextField(
            value = draft.text,
            onValueChange = { onDraftChange(draft.copy(text = it)) },
            label = { Text(stringResource(R.string.word_editor_word)) },
            singleLine = true,
            shape = fieldShape,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.definition,
            onValueChange = { onDraftChange(draft.copy(definition = it)) },
            label = { Text(stringResource(R.string.word_editor_definition)) },
            isError = showDefinitionError && draft.definition.isBlank(),
            supportingText = if (showDefinitionError && draft.definition.isBlank()) {
                {
                    Text(
                        stringResource(R.string.word_editor_definition_error),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 2,
            shape = fieldShape,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.phonetic,
            onValueChange = { onDraftChange(draft.copy(phonetic = it)) },
            label = { Text(stringResource(R.string.word_editor_pronunciation)) },
            singleLine = true,
            shape = fieldShape,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.partOfSpeech,
            onValueChange = { onDraftChange(draft.copy(partOfSpeech = it)) },
            label = { Text(stringResource(R.string.word_editor_pos)) },
            singleLine = true,
            shape = fieldShape,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.example,
            onValueChange = { onDraftChange(draft.copy(example = it)) },
            label = { Text(stringResource(R.string.word_editor_example)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 2,
            shape = fieldShape,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.exampleTranslation,
            onValueChange = { onDraftChange(draft.copy(exampleTranslation = it)) },
            label = { Text(stringResource(R.string.word_editor_example_tr)) },
            minLines = 2,
            shape = fieldShape,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.tags,
            onValueChange = { onDraftChange(draft.copy(tags = it)) },
            label = { Text(stringResource(R.string.word_editor_tags)) },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                keyboardType = KeyboardType.Text,
            ),
            singleLine = true,
            shape = fieldShape,
            modifier = Modifier.fillMaxWidth(),
        )
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                text = stringResource(R.string.word_editor_difficulty, draft.difficulty),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = draft.difficulty.toFloat(),
                onValueChange = { onDraftChange(draft.copy(difficulty = it.toInt().coerceIn(1, 5))) },
                valueRange = 1f..5f,
                steps = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
