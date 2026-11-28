package com.vocablearn.ui.scan

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.vocablearn.ui.components.SelectChip
import com.vocablearn.R
import com.vocablearn.ui.components.SectionHeader
import com.vocablearn.ui.components.WordEditorFields
import com.vocablearn.ui.theme.Sizes
import com.vocablearn.ui.theme.Spacing
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanScreen(
    userId: Long,
    contentPadding: PaddingValues,
    onDone: () -> Unit,
    viewModel: ScanViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onPermissionResult(granted) }

    LaunchedEffect(Unit) {
        if (!state.cameraPermissionGranted) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    LaunchedEffect(userId) { viewModel.loadDecks(userId) }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.importCsv(userId, uri, context) }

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
        ) {
            when (state.phase) {
                ScanPhase.CAPTURE -> {
                    Text(
                        stringResource(R.string.scan_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(Spacing.md))
                    if (state.cameraPermissionGranted) {
                        CameraPreview(
                            lifecycleOwner = lifecycleOwner,
                            onTextDetected = viewModel::addDetected,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .clip(MaterialTheme.shapes.large),
                        )
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Column(
                                modifier = Modifier.padding(Spacing.xl),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    Icons.Filled.CameraAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(Spacing.sm))
                                Text(stringResource(R.string.scan_camera_permission))
                                Spacer(Modifier.height(Spacing.md))
                                OutlinedButton(
                                    onClick = {
                                        permissionLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    modifier = Modifier.heightIn(min = Sizes.touchTarget),
                                ) {
                                    Text(stringResource(R.string.scan_grant_permission))
                                }
                            }
                        }
                    }

                    if (state.detectedWords.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.lg))
                        SectionHeader(stringResource(R.string.scan_choose_words))
                        Spacer(Modifier.height(Spacing.md))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            state.detectedWords.forEach { word ->
                                SelectChip(
                                    selected = word in state.selectedWords,
                                    onClick = { viewModel.toggleSelected(word) },
                                    label = word,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.lg))
                        Button(
                            onClick = viewModel::reviewSelected,
                            enabled = state.selectedWords.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        ) {
                            Text(
                                if (state.selectedWords.size == 1) {
                                    stringResource(
                                        R.string.scan_review_selected_one,
                                        state.selectedWords.size,
                                    )
                                } else {
                                    stringResource(
                                        R.string.scan_review_selected_other,
                                        state.selectedWords.size,
                                    )
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(Spacing.xxl))
                    SectionHeader(stringResource(R.string.scan_import_csv))
                    Spacer(Modifier.height(Spacing.md))
                    Button(
                        onClick = {
                            csvLauncher.launch(
                                arrayOf("text/csv", "text/comma-separated-values", "*/*"),
                            )
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = com.vocablearn.ui.theme.RewardPalette.grass,
                        ),
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null)
                        Spacer(Modifier.size(Spacing.sm))
                        Text(stringResource(R.string.scan_pick_csv), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        stringResource(R.string.scan_csv_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.csvResultMessage?.let { message ->
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = com.vocablearn.ui.theme.RewardPalette.grass,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                        )
                    }
                    state.error?.let { error ->
                        Spacer(Modifier.height(Spacing.sm))
                        ErrorMessage(error)
                    }
                    Spacer(Modifier.height(Spacing.xxl))
                    OutlinedButton(
                        onClick = onDone,
                        modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget),
                    ) {
                        Text(stringResource(R.string.done))
                    }
                }

                ScanPhase.REVIEW,
                ScanPhase.SAVING,
                -> {
                    SectionHeader(
                        title = stringResource(R.string.scan_finish_cards),
                        subtitle = stringResource(R.string.scan_finish_blurb),
                    )
                    Spacer(Modifier.height(Spacing.lg))
                    state.drafts.forEachIndexed { index, draft ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            WordEditorFields(
                                draft = draft,
                                onDraftChange = { viewModel.updateDraft(index, it) },
                                modifier = Modifier.padding(Spacing.lg),
                                showDefinitionError = state.error != null,
                            )
                        }
                        Spacer(Modifier.height(Spacing.md))
                    }

                    SectionHeader(stringResource(R.string.scan_choose_deck))
                    if (state.ownedDecks.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.md))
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
                    }
                    Spacer(Modifier.height(Spacing.md))
                    OutlinedTextField(
                        value = state.newDeckName,
                        onValueChange = viewModel::updateNewDeckName,
                        label = { Text(stringResource(R.string.scan_new_deck_label)) },
                        supportingText = { Text(stringResource(R.string.scan_new_deck_support)) },
                        singleLine = true,
                        enabled = !state.loading,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    state.error?.let { error ->
                        Spacer(Modifier.height(Spacing.sm))
                        ErrorMessage(error)
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        OutlinedButton(
                            onClick = viewModel::backToCapture,
                            enabled = !state.loading,
                            modifier = Modifier.weight(1f).heightIn(min = Sizes.touchTarget),
                        ) {
                            Text(stringResource(R.string.back))
                        }
                        Button(
                            onClick = { viewModel.saveDrafts(userId) },
                            enabled = !state.loading,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) {
                            if (state.loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(stringResource(R.string.save_cards))
                            }
                        }
                    }
                }

                ScanPhase.RESULT -> {
                    Text(
                        stringResource(R.string.cards_ready),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(Spacing.lg))
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            state.resultMessage.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(Spacing.xxl)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    Button(
                        onClick = viewModel::resetAfterResult,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(stringResource(R.string.scan_more))
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    OutlinedButton(
                        onClick = onDone,
                        modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget),
                    ) {
                        Text(stringResource(R.string.done))
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorMessage(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
    )
}


@Composable
private fun CameraPreview(
    lifecycleOwner: LifecycleOwner,
    onTextDetected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val recognizer = remember {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    val cameraProviderFuture = remember(context) {
        ProcessCameraProvider.getInstance(context)
    }
    val disposed = remember { AtomicBoolean(false) }
    // Remember last detected text set to throttle
    var lastText by remember { mutableStateOf("") }
    DisposableEffect(cameraExecutor, recognizer, cameraProviderFuture) {
        onDispose {
            disposed.set(true)
            cameraProviderFuture.addListener(
                {
                    runCatching { cameraProviderFuture.get().unbindAll() }
                },
                ContextCompat.getMainExecutor(context),
            )
            recognizer.close()
            cameraExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            cameraProviderFuture.addListener(
                {
                    if (disposed.get()) return@addListener
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                processImage(recognizer, imageProxy) { text ->
                                    if (text != lastText && text.isNotBlank()) {
                                        lastText = text
                                        onTextDetected(text)
                                    }
                                }
                            }
                        }
                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(lifecycleOwner, androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
                    } catch (_: Exception) {
                        // Camera binding failure — preview stays blank
                    }
                },
                ContextCompat.getMainExecutor(ctx),
            )
            previewView
        },
        modifier = modifier,
    )
}

@androidx.annotation.OptIn(markerClass = [androidx.camera.core.ExperimentalGetImage::class])
private fun processImage(
    recognizer: com.google.mlkit.vision.text.TextRecognizer,
    imageProxy: ImageProxy,
    onResult: (String) -> Unit,
) {
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    recognizer.process(inputImage)
        .addOnSuccessListener { visionText ->
            onResult(visionText.text)
        }
        .addOnCompleteListener {
            imageProxy.close()
        }
}
