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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.vocablearn.R
import com.vocablearn.domain.curriculum.CurriculumPack
import com.vocablearn.domain.curriculum.UnitCatalog
import com.vocablearn.ui.i18n.labelText
import com.vocablearn.ui.i18n.titleText
import com.vocablearn.ui.theme.RewardPalette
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
                start = 20.dp,
                top = contentPadding.calculateTopPadding() + 16.dp,
                end = 20.dp,
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            )
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(),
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

@Composable
private fun PhaseTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun SetupPhase(onScan: () -> Unit, onPickUnit: () -> Unit) {
    PhaseTitle(stringResource(R.string.spell_check_title))
    Spacer(Modifier.height(8.dp))
    Text(
        stringResource(R.string.spell_check_setup_blurb),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(16.dp))
    SourceCard(
        icon = Icons.Filled.CameraAlt,
        color = RewardPalette.grass,
        title = stringResource(R.string.spell_check_scan),
        blurb = stringResource(R.string.spell_check_scan_hint),
        onClick = onScan,
    )
    Spacer(Modifier.height(12.dp))
    SourceCard(
        icon = Icons.Filled.MenuBook,
        color = RewardPalette.sky,
        title = stringResource(R.string.spell_check_pick_unit),
        blurb = stringResource(R.string.spell_check_pick_unit_hint),
        onClick = onPickUnit,
    )
}

@Composable
private fun SourceCard(
    icon: ImageVector,
    color: Color,
    title: String,
    blurb: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(40.dp))
            Column {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanPhase(
    state: SpellCheckUiState,
    viewModel: SpellCheckViewModel,
    onRequestPermission: () -> Unit,
) {
    PhaseTitle(stringResource(R.string.spell_check_scan))
    Spacer(Modifier.height(12.dp))
    if (state.cameraPermissionGranted) {
        CapturePreview(
            onCaptured = viewModel::recognize,
            modifier = Modifier.fillMaxWidth().height(280.dp),
        )
    } else {
        Text(
            stringResource(R.string.scan_camera_permission),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onRequestPermission) {
            Text(stringResource(R.string.scan_grant_permission))
        }
    }
    if (state.scanning) {
        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.spell_check_scanning))
        }
    }
    state.ocrError?.let { error ->
        Spacer(Modifier.height(12.dp))
        Text(
            error,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (state.detectedWords.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        PhaseTitle(stringResource(R.string.spell_check_choose_words))
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.detectedWords.forEach { word ->
                FilterChip(
                    selected = word in state.selectedWords,
                    onClick = { viewModel.toggleSelected(word) },
                    label = { Text(word) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = viewModel::proceedToEdit,
            enabled = state.selectedWords.isNotEmpty() && !state.scanning,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.spell_check_next), fontWeight = FontWeight.Bold)
        }
    }
    Spacer(Modifier.height(16.dp))
    OutlinedButton(onClick = viewModel::backToSetup, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.back))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitPickPhase(viewModel: SpellCheckViewModel, userId: Long) {
    PhaseTitle(stringResource(R.string.spell_check_pick_unit))
    Spacer(Modifier.height(12.dp))
    listOf(CurriculumPack.G7S1, CurriculumPack.G7S2, CurriculumPack.G8S1).forEach { pack ->
        Text(
            pack.labelText(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UnitCatalog.all.filter { it.pack == pack }.forEach { unit ->
                FilterChip(
                    selected = false,
                    onClick = { viewModel.pickUnit(userId, unit) },
                    label = { Text(unit.titleText()) },
                )
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    OutlinedButton(onClick = viewModel::backToSetup, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.back))
    }
}

@Composable
private fun EditPhase(state: SpellCheckUiState, viewModel: SpellCheckViewModel) {
    PhaseTitle(stringResource(R.string.spell_check_edit_title))
    if (state.loading) {
        Spacer(Modifier.height(12.dp))
        CircularProgressIndicator()
    }
    state.drafts.forEachIndexed { index, draft ->
        Spacer(Modifier.height(12.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft.text,
                        onValueChange = { viewModel.updateDraft(index, draft.copy(text = it)) },
                        label = { Text(stringResource(R.string.word_editor_word)) },
                        singleLine = true,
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
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.phonetic,
                        onValueChange = { viewModel.updateDraft(index, draft.copy(phonetic = it)) },
                        label = { Text(stringResource(R.string.word_editor_pronunciation)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = draft.partOfSpeech,
                        onValueChange = { viewModel.updateDraft(index, draft.copy(partOfSpeech = it)) },
                        label = { Text(stringResource(R.string.word_editor_pos)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    OutlinedButton(onClick = viewModel::addDraft, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.Add, contentDescription = null)
        Text("  " + stringResource(R.string.spell_check_add_word))
    }
    state.error?.let { error ->
        Spacer(Modifier.height(8.dp))
        Text(
            error,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
    Spacer(Modifier.height(16.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = viewModel::backToSetup, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.back))
        }
        Button(
            onClick = viewModel::startCheck,
            enabled = state.drafts.isNotEmpty() && !state.loading,
            modifier = Modifier.weight(1f),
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
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.spell_check_round, state.round),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = RewardPalette.gold,
            )
            Text(
                stringResource(R.string.spell_check_remaining, state.remaining),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = {
                (state.total - state.remaining).toFloat() / state.total.coerceAtLeast(1)
            },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
            color = RewardPalette.gold,
        )
        Spacer(Modifier.height(24.dp))
        Text(
            card.definition,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        if (card.phonetic.isNotBlank() || card.partOfSpeech.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                listOf(card.phonetic, card.partOfSpeech).filter(String::isNotBlank).joinToString(" "),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = state.input,
            onValueChange = viewModel::updateInput,
            label = { Text(stringResource(R.string.word_editor_word)) },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { viewModel.submitAnswer(userId) },
            enabled = state.input.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.check), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun GradedPhase(state: SpellCheckUiState, viewModel: SpellCheckViewModel) {
    val correct = state.lastCorrect == true
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (correct) "✓" else "✗",
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = if (correct) RewardPalette.grass else MaterialTheme.colorScheme.error,
        )
        Text(
            if (correct) stringResource(R.string.spell_check_correct_short) else state.lastNote.orEmpty(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        if (correct && state.lastNote != null) {
            Text(
                state.lastNote,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = viewModel::nextQuestion,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.spell_check_next_word), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SummaryPhase(
    state: SpellCheckUiState,
    viewModel: SpellCheckViewModel,
    onDone: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("🏆", style = MaterialTheme.typography.displayMedium)
        PhaseTitle(stringResource(R.string.spell_check_summary_title))
        Text(
            stringResource(
                R.string.spell_check_stats,
                state.total,
                state.correctFirstTry,
                state.wrongCount,
            ),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        state.savedNote?.let { note ->
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = viewModel::restart, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.spell_check_again), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.spell_check_done))
        }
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
    Box(modifier.clip(RoundedCornerShape(16.dp))) {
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
                .padding(16.dp),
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
