package com.vocablearn.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.vocablearn.data.repository.CustomWordDraft

@Composable
fun WordEditorFields(
    draft: CustomWordDraft,
    onDraftChange: (CustomWordDraft) -> Unit,
    modifier: Modifier = Modifier,
    showDefinitionError: Boolean = false,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = draft.text,
            onValueChange = { onDraftChange(draft.copy(text = it)) },
            label = { Text("Word *") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.definition,
            onValueChange = { onDraftChange(draft.copy(definition = it)) },
            label = { Text("Definition *") },
            isError = showDefinitionError && draft.definition.isBlank(),
            supportingText = if (showDefinitionError && draft.definition.isBlank()) {
                { Text("Add a meaning before saving") }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.phonetic,
            onValueChange = { onDraftChange(draft.copy(phonetic = it)) },
            label = { Text("Pronunciation (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.partOfSpeech,
            onValueChange = { onDraftChange(draft.copy(partOfSpeech = it)) },
            label = { Text("Part of speech (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.example,
            onValueChange = { onDraftChange(draft.copy(example = it)) },
            label = { Text("Example sentence (optional)") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.exampleTranslation,
            onValueChange = { onDraftChange(draft.copy(exampleTranslation = it)) },
            label = { Text("Example translation (optional)") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.tags,
            onValueChange = { onDraftChange(draft.copy(tags = it)) },
            label = { Text("Tags, separated by commas (optional)") },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                keyboardType = KeyboardType.Text,
            ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Difficulty: ${draft.difficulty}",
            style = MaterialTheme.typography.labelLarge,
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
