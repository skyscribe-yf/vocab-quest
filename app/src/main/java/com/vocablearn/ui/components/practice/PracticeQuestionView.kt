package com.vocablearn.ui.components.practice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.theme.RewardPalette

@Composable
fun PracticeQuestionView(
    question: PracticeQuestion,
    speaker: WordSpeaker,
    onChoice: (String) -> Unit,
    onSubmitText: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    LaunchedEffect(question.wordId, question.mode) {
        question.audioWord?.let { speaker.speak(it) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PromptCard(question = question, speaker = speaker)
        when (question.inputKind) {
            InputKind.CHOICE -> {
                question.options.forEach { option ->
                    Button(
                        onClick = { onChoice(option) },
                        enabled = enabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text(option, textAlign = TextAlign.Center)
                    }
                }
            }

            InputKind.TEXT -> {
                TextAnswer(
                    enabled = enabled,
                    onSubmit = onSubmitText,
                )
            }
        }
    }
}

@Composable
private fun PromptCard(question: PracticeQuestion, speaker: WordSpeaker) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = question.instruction,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(8.dp))
            if (question.audioWord != null) {
                Text(
                    text = "🔊",
                    fontSize = 48.sp,
                    modifier = Modifier.clickable { speaker.speak(question.audioWord) },
                )
            } else {
                Text(
                    text = question.promptText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            if (question.subPrompt.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = question.subPrompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun TextAnswer(
    enabled: Boolean,
    onSubmit: (String) -> Unit,
) {
    var value by rememberSaveable { mutableStateOf("") }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            enabled = enabled,
            modifier = Modifier.weight(1f),
            singleLine = true,
            label = { Text("Your answer") },
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Done,
                autoCorrectEnabled = false,
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (enabled && value.isNotBlank()) {
                        onSubmit(value)
                    }
                },
            ),
        )
        Button(
            onClick = {
                if (enabled && value.isNotBlank()) {
                    onSubmit(value)
                }
            },
            enabled = enabled,
            modifier = Modifier.heightIn(min = 56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.grape),
        ) {
            Text("Check", fontWeight = FontWeight.Bold)
        }
    }
}
