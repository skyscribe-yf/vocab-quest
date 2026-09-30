package com.vocablearn.ui.components.practice

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.vocablearn.R
import com.vocablearn.domain.practice.InputKind
import com.vocablearn.domain.practice.PracticeMode
import com.vocablearn.domain.practice.PracticeQuestion
import com.vocablearn.ui.components.WordListener
import com.vocablearn.ui.components.WordSpeaker
import com.vocablearn.ui.i18n.instructionText
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Spacing

@Composable
fun PracticeQuestionView(
    question: PracticeQuestion,
    speaker: WordSpeaker,
    onChoice: (String) -> Unit,
    onSubmitText: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hintAvailable: Boolean = false,
    hint: String? = null,
    onUseHint: () -> Unit = {},
    onSpeech: (List<String>) -> Unit = {},
) {
    LaunchedEffect(question.wordId, question.mode) {
        question.audioWord?.let { speaker.speak(it) }
    }

    val useHintCd = stringResource(R.string.cd_use_hint)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PromptCard(question = question, speaker = speaker)
        if (hint == null && hintAvailable) {
            OutlinedButton(
                onClick = onUseHint,
                enabled = enabled,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = useHintCd },
            ) {
                Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = RewardPalette.gold)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.hint))
            }
        } else if (hint != null && question.inputKind != InputKind.CHOICE) {
            val suffix = if (question.mode == PracticeMode.TYPED_RECALL ||
                question.mode == PracticeMode.SPEAK
            ) {
                "…"
            } else {
                ""
            }
            Text(
                stringResource(R.string.hint_revealed, "$hint$suffix"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when (question.inputKind) {
            InputKind.CHOICE -> {
                question.options.forEachIndexed { index, option ->
                    val isHintedAnswer = hint != null && option == hint
                    ChoiceButton(
                        label = option,
                        letter = ('A' + index).toString(),
                        enabled = enabled,
                        highlighted = isHintedAnswer,
                        onClick = { onChoice(option) },
                    )
                }
            }

            InputKind.TEXT -> {
                TextAnswer(
                    question = question,
                    enabled = enabled,
                    onSubmit = onSubmitText,
                )
            }

            InputKind.SPEECH -> {
                SpeechAnswer(
                    question = question,
                    enabled = enabled,
                    onSpeech = onSpeech,
                    onSubmitText = onSubmitText,
                )
            }
        }
    }
}

/**
 * One multiple-choice option. A letter badge plus a left-aligned label keeps long definitions
 * scannable and survives translation better than centered text of varying length.
 */
@Composable
private fun ChoiceButton(
    label: String,
    letter: String,
    enabled: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            width = if (highlighted) 2.dp else 1.dp,
            color = if (highlighted) RewardPalette.gold else MaterialTheme.colorScheme.outlineVariant,
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Box(
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                letter,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
        Spacer(Modifier.width(Spacing.md))
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Start,
        )
    }
}

@Composable
private fun PromptCard(question: PracticeQuestion, speaker: WordSpeaker) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier.padding(Spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = question.mode.instructionText().uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
            )
            question.audioWord?.let { audioWord ->
                PronunciationButton(
                    onPlayPronunciation = { speaker.speak(audioWord) },
                )
            }
            if (question.promptText.isNotBlank()) {
                Text(
                    text = question.promptText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            if (question.subPrompt.isNotBlank() || question.phonetic.isNotBlank()) {
                Text(
                    text = listOf(question.subPrompt, question.phonetic)
                        .filter { it.isNotBlank() }
                        .joinToString("  "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun PronunciationButton(
    onPlayPronunciation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playPronunciation = stringResource(R.string.play_pronunciation)
    Button(
        onClick = onPlayPronunciation,
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics { contentDescription = playPronunciation },
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = null,
        )
        Spacer(Modifier.width(8.dp))
        Text(playPronunciation)
    }
}

@Composable
private fun SpeechAnswer(
    question: PracticeQuestion,
    enabled: Boolean,
    onSpeech: (List<String>) -> Unit,
    onSubmitText: (String) -> Unit,
) {
    val context = LocalContext.current
    var preferTyping by rememberSaveable(question.wordId, question.mode) { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val recognitionAvailable = remember(context) { WordListener.isRecognitionAvailable(context) }
    val speakPrompt = stringResource(R.string.speech_prompt)
    val micCd = stringResource(R.string.cd_say_word)
    val unavailableMsg = stringResource(R.string.speech_unavailable)
    val deniedMsg = stringResource(R.string.speech_permission_denied)

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val transcripts = WordListener.transcripts(result.data)
            if (transcripts.isEmpty()) {
                statusMessage = unavailableMsg
                preferTyping = true
            } else {
                statusMessage = null
                onSpeech(transcripts)
            }
        } else {
            preferTyping = true
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            speechLauncher.launch(WordListener.recognizeIntent(speakPrompt))
        } else {
            statusMessage = deniedMsg
            preferTyping = true
        }
    }

    fun startListening() {
        if (!recognitionAvailable) {
            statusMessage = unavailableMsg
            preferTyping = true
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            speechLauncher.launch(WordListener.recognizeIntent(speakPrompt))
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (preferTyping || !recognitionAvailable) {
        statusMessage?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextAnswer(question = question, enabled = enabled, onSubmit = onSubmitText)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (enabled) startListening() },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = micCd },
            ) {
                Icon(Icons.Filled.Mic, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.say_the_word), fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { preferTyping = true },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.type_instead))
            }
            statusMessage?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TextAnswer(
    question: PracticeQuestion,
    enabled: Boolean,
    onSubmit: (String) -> Unit,
) {
    // Remount with non-saveable state so a prior answer cannot be restored across prompts.
    key(question.wordId, question.mode, question.inputKind) {
        var value by remember { mutableStateOf("") }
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
                label = { Text(stringResource(R.string.your_answer)) },
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Done,
                    autoCorrectEnabled = false,
                    // Ascii maps to TYPE_TEXT_FLAG_NO_SUGGESTIONS: hides the IME
                    // suggestion strip / auto-complete so kids type the answer themselves.
                    keyboardType = KeyboardType.Ascii,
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
            ) {
                Text(stringResource(R.string.check), fontWeight = FontWeight.Bold)
            }
        }
    }
}
