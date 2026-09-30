package com.vocablearn.ui.spellcheck

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocablearn.ui.components.SelectChip
import com.vocablearn.R
import com.vocablearn.domain.curriculum.CurriculumPack
import com.vocablearn.domain.curriculum.CurriculumUnit
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.ui.components.practice.LoadingLabel
import com.vocablearn.ui.components.practice.SessionDoneCard
import com.vocablearn.ui.components.practice.SessionProgressHeader
import com.vocablearn.ui.components.practice.SessionResultCard
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.i18n.titleText
import com.vocablearn.ui.theme.LocalRewardInk
import com.vocablearn.ui.theme.RewardPalette
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing
import com.vocablearn.ui.theme.forFill
import java.io.File
import java.util.concurrent.Executors

@Composable
fun SpellCheckScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onDone: () -> Unit,
    viewModel: SpellCheckViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onPermissionResult(granted) }
    LaunchedEffect(Unit) {
        if (!state.cameraPermissionGranted) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    LaunchedEffect(userId) { viewModel.start(userId) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = Spacing.xl,
                top = contentPadding.calculateTopPadding() + Spacing.lg,
                end = Spacing.xl,
                bottom = contentPadding.calculateBottomPadding() + Spacing.lg,
            )
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            when (state.phase) {
                SpellCheckPhase.SETUP -> SetupPhase(
                    onScan = viewModel::openScan,
                    onPickUnit = viewModel::openUnitPicker,
                )
                SpellCheckPhase.SCAN -> ScanPhase(state, viewModel) {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }
                SpellCheckPhase.UNIT_PICK -> UnitPickPhase(viewModel, userId)
                SpellCheckPhase.EDIT -> EditPhase(state, viewModel)
                SpellCheckPhase.QUIZ -> QuizPhase(state, viewModel, userId)
                SpellCheckPhase.GRADED -> GradedPhase(state, viewModel)
                SpellCheckPhase.SUMMARY -> SummaryPhase(state, viewModel, onDone)
            }
        }
    }
}

/** Every phase wears the same header: a quiet product kicker over the phase's own title. */
@Composable
private fun PhaseChrome(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        PhaseKicker()
        PhaseTitle(title)
        subtitle?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PhaseKicker() {
    Text(
        stringResource(R.string.quick_spell_check).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PhaseTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
    )
}

/** Sub-heading inside a phase (e.g. the scanned word list). Quieter than the phase title. */
@Composable
private fun SubTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun SetupPhase(onScan: () -> Unit, onPickUnit: () -> Unit) {
    PhaseChrome(
        title = stringResource(R.string.spell_check_title),
        subtitle = stringResource(R.string.spell_check_setup_blurb),
    )
    SourceCard(
        icon = Icons.Filled.CameraAlt,
        accent = RewardPalette.grass,
        title = stringResource(R.string.spell_check_scan),
        blurb = stringResource(R.string.spell_check_scan_hint),
        onClick = onScan,
    )
    SourceCard(
        icon = Icons.Filled.MenuBook,
        accent = RewardPalette.sky,
        title = stringResource(R.string.spell_check_pick_unit),
        blurb = stringResource(R.string.spell_check_pick_unit_hint),
        onClick = onPickUnit,
    )
}

/** An invitation to act: tinted icon circle, title, one line of why — the whole tile taps. */
@Composable
private fun SourceCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    blurb: String,
    onClick: () -> Unit,
) {
    val ink = LocalRewardInk.current.forFill(accent)
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(26.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    blurb,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A word tile. Selected/unselected are explicit container roles, never just a tint shift. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanPhase(
    state: SpellCheckUiState,
    viewModel: SpellCheckViewModel,
    onRequestPermission: () -> Unit,
) {
    PhaseChrome(title = stringResource(R.string.spell_check_scan))
    if (state.cameraPermissionGranted) {
        CapturePreview(
            onCaptured = viewModel::recognize,
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp),
        )
    } else {
        Text(
            stringResource(R.string.scan_camera_permission),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onRequestPermission,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Sizes.touchTarget),
        ) {
            Text(stringResource(R.string.scan_grant_permission))
        }
    }
    if (state.scanning) {
        LoadingLabel(
            text = stringResource(R.string.spell_check_scanning),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    state.ocrError?.let { error ->
        Text(
            error,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (state.detectedWords.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            SubTitle(stringResource(R.string.spell_check_choose_words))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                state.detectedWords.forEach { word ->
                    SelectChip(
                        selected = word in state.selectedWords,
                        label = word,
                        onClick = { viewModel.toggleSelected(word) },
                    )
                }
            }
            Button(
                onClick = viewModel::proceedToEdit,
                enabled = state.selectedWords.isNotEmpty() && !state.scanning,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(stringResource(R.string.spell_check_next), fontWeight = FontWeight.Bold)
            }
        }
    }
    OutlinedButton(
        onClick = viewModel::backToSetup,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.touchTarget),
    ) {
        Text(stringResource(R.string.back))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitPickPhase(viewModel: SpellCheckViewModel, userId: Long) {
    PhaseChrome(title = stringResource(R.string.spell_check_pick_unit))
    // Local-only: marks the tapped unit while its words load. Selection itself is decided by
    // pickUnit below — this just makes the tap land somewhere visible.
    var picked by remember { mutableStateOf<CurriculumUnit?>(null) }
    listOf(CurriculumPack.G7S1, CurriculumPack.G7S2, CurriculumPack.G8S1).forEach { pack ->
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SubTitle(pack.labelText())
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                UnitCatalog.all.filter { it.pack == pack }.forEach { unit ->
                    SelectChip(
                        selected = unit == picked,
                        label = unit.titleText(),
                        onClick = {
                            picked = unit
                            viewModel.pickUnit(userId, unit)
                        },
                    )
                }
            }
        }
    }
    OutlinedButton(
        onClick = viewModel::backToSetup,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.touchTarget),
    ) {
        Text(stringResource(R.string.back))
    }
}

@Composable
private fun EditPhase(state: SpellCheckUiState, viewModel: SpellCheckViewModel) {
    PhaseChrome(title = stringResource(R.string.spell_check_edit_title))
    if (state.loading) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = RewardPalette.gold)
        }
    }
    state.drafts.forEachIndexed { index, draft ->
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    OutlinedTextField(
                        value = draft.text,
                        onValueChange = { viewModel.updateDraft(index, draft.copy(text = it)) },
                        label = { Text(stringResource(R.string.word_editor_word)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.removeDraft(index) }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.definition,
                    onValueChange = { viewModel.updateDraft(index, draft.copy(definition = it)) },
                    label = { Text(stringResource(R.string.word_editor_definition)) },
                    minLines = 1,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.phonetic,
                    onValueChange = { viewModel.updateDraft(index, draft.copy(phonetic = it)) },
                    label = { Text(stringResource(R.string.word_editor_pronunciation)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.partOfSpeech,
                    onValueChange = { viewModel.updateDraft(index, draft.copy(partOfSpeech = it)) },
                    label = { Text(stringResource(R.string.word_editor_pos)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    OutlinedButton(
        onClick = viewModel::addDraft,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.touchTarget),
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(Spacing.sm))
        Text(stringResource(R.string.spell_check_add_word))
    }
    state.error?.let { error ->
        Text(
            error,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        OutlinedButton(
            onClick = viewModel::backToSetup,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.back))
        }
        Button(
            onClick = viewModel::startCheck,
            enabled = state.drafts.isNotEmpty() && !state.loading,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp),
        ) {
            Text(
                stringResource(R.string.spell_check_start, state.drafts.size),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun QuizPhase(state: SpellCheckUiState, viewModel: SpellCheckViewModel, userId: Long) {
    val card = state.current ?: return
    PhaseChrome(title = stringResource(R.string.spell_check_round, state.round))
    SessionProgressHeader(
        label = stringResource(R.string.spell_check_remaining, state.remaining),
        progress = (state.total - state.remaining).toFloat() / state.total.coerceAtLeast(1),
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                card.definition,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            if (card.phonetic.isNotBlank() || card.partOfSpeech.isNotBlank()) {
                Text(
                    listOf(card.phonetic, card.partOfSpeech).filter(String::isNotBlank).joinToString(" "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    OutlinedTextField(
        value = state.input,
        onValueChange = viewModel::updateInput,
        label = { Text(stringResource(R.string.word_editor_word)) },
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = { viewModel.submitAnswer(userId) },
        enabled = state.input.isNotBlank(),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Text(stringResource(R.string.check), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GradedPhase(state: SpellCheckUiState, viewModel: SpellCheckViewModel) {
    val correct = state.lastCorrect == true
    PhaseKicker()
    SessionResultCard(
        emoji = if (correct) "✓" else "✗",
        title = if (correct) {
            stringResource(R.string.spell_check_correct_short)
        } else {
            state.lastNote.orEmpty()
        },
        accent = if (correct) RewardPalette.grass else RewardPalette.coral,
    ) {
        if (correct) {
            state.lastNote?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            // The wrong word is already on its way into the Wrong Words deck (see the
            // view model's persistWrong) — say where it went, not just that it was wrong.
            ResultRow(
                glyph = "💾",
                text = stringResource(R.string.spell_check_saved_note),
                accent = RewardPalette.grass,
            )
        }
    }
    Button(
        onClick = viewModel::nextQuestion,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Text(stringResource(R.string.spell_check_next_word), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SummaryPhase(
    state: SpellCheckUiState,
    viewModel: SpellCheckViewModel,
    onDone: () -> Unit,
) {
    PhaseKicker()
    SessionDoneCard(message = stringResource(R.string.spell_check_summary_title)) {
        ResultRow(
            glyph = "📝",
            text = stringResource(
                R.string.spell_check_stats,
                state.total,
                state.correctFirstTry,
                state.wrongCount,
            ),
            accent = RewardPalette.gold,
        )
        state.savedNote?.let { note ->
            ResultRow(glyph = "💾", text = note, accent = RewardPalette.grass)
        }
    }
    Button(
        onClick = viewModel::restart,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Text(stringResource(R.string.spell_check_again), fontWeight = FontWeight.Bold)
    }
    OutlinedButton(
        onClick = onDone,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.touchTarget),
    ) {
        Text(stringResource(R.string.spell_check_done))
    }
}

/** One line of result detail: tinted glyph medallion, then the message. */
@Composable
private fun ResultRow(glyph: String, text: String, accent: Color) {
    val ink = LocalRewardInk.current.forFill(accent)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(50))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                glyph,
                style = MaterialTheme.typography.titleMedium,
                color = ink,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CapturePreview(
    onCaptured: (ByteArray) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var captureRef by remember { mutableStateOf<ImageCapture?>(null) }
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    DisposableEffect(cameraExecutor, cameraProviderFuture) {
        onDispose {
            cameraProviderFuture.addListener(
                { runCatching { cameraProviderFuture.get().unbindAll() } },
                ContextCompat.getMainExecutor(context),
            )
            cameraExecutor.shutdown()
        }
    }
    Box(modifier.clip(MaterialTheme.shapes.large)) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                cameraProviderFuture.addListener(
                    {
                        val provider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build().also {
                                it.targetRotation =
                                    previewView.display?.rotation ?: Surface.ROTATION_0
                            }
                        captureRef = capture
                        try {
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                capture,
                            )
                        } catch (_: Exception) {
                            // Camera binding failure — preview stays blank
                        }
                    },
                    ContextCompat.getMainExecutor(ctx),
                )
                previewView
            },
            modifier = Modifier.fillMaxSize(),
        )
        Button(
            onClick = {
                val capture = captureRef ?: return@Button
                val file = File(context.cacheDir, "spell_check_capture.jpg")
                val options = ImageCapture.OutputFileOptions.Builder(file).build()
                capture.takePicture(
                    options,
                    cameraExecutor,
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                            val bytes = runCatching {
                                val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                                    ?: return@runCatching null
                                val scaled = if (bitmap.width > 1280) {
                                    Bitmap.createScaledBitmap(
                                        bitmap,
                                        1280,
                                        (bitmap.height * 1280f / bitmap.width).toInt(),
                                        true,
                                    )
                                } else {
                                    bitmap
                                }
                                compressJpeg(scaled)
                            }.getOrNull()
                            if (bytes != null) onCaptured(bytes)
                        }

                        override fun onError(exception: ImageCaptureException) = Unit
                    },
                )
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(Spacing.lg)
                .heightIn(min = 52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RewardPalette.grass),
        ) {
            Text(stringResource(R.string.spell_check_capture), fontWeight = FontWeight.Bold)
        }
    }
}

private fun compressJpeg(bitmap: Bitmap): ByteArray {
    val stream = java.io.ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
    stream.close()
    return stream.toByteArray()
}
