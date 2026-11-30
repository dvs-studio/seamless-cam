package com.seamlesstexture.studio.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seamlesstexture.studio.gl.SeamlessPreviewRenderer
import com.seamlesstexture.studio.model.ImportItemReport
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.processing.core.CropEngine
import com.seamlesstexture.studio.ui.components.AspectRatioSelectorStrip
import com.seamlesstexture.studio.ui.components.ImageTransformControlsPanel
import com.seamlesstexture.studio.ui.components.InspectionControlsBar
import com.seamlesstexture.studio.ui.components.PrecisionSliderRow
import com.seamlesstexture.studio.ui.components.SeamlessEnginePanel
import com.seamlesstexture.studio.ui.components.SeamlessStageView
import com.seamlesstexture.studio.ui.theme.StudioColors
import com.seamlesstexture.studio.viewmodel.StudioUiState
import com.seamlesstexture.studio.viewmodel.StudioViewModel
import java.util.Locale

@Composable
fun EditScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showTiledCropPreview by remember { mutableStateOf(false) }
    var isTransformMode by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importPhotoFromUri(uri)
    }

    val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importMultiplePhotos(uris)
    }

    val multiDocumentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importMultiplePhotos(uris)
    }

    fun launchSingleImport() {
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
            multiDocumentPickerLauncher.launch(arrayOf("*/*"))
        }
    }

    fun launchMultiImport() {
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            multiPhotoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
            multiDocumentPickerLauncher.launch(arrayOf("*/*"))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!state.hasImportedSource || state.editSourcePreviewBitmap == null) {
            Surface(
                color = StudioColors.SurfaceGraphite,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = StudioColors.AccentCyan,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Import Surface Photograph",
                        color = StudioColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Decodes all Android-viewable images (JPEG, PNG, WebP, GIF, BMP, ICO, WBMP, TIFF/DNG, HEIF/HEIC, AVIF) regardless of file name or extension. Transform & crop non-destructively, inspect tile grids, eliminate seams, and build PBR maps.",
                        color = StudioColors.TextMuted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { launchSingleImport() },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Photo Picker", color = StudioColors.BgCharcoal, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { launchMultiImport() },
                            border = BorderStroke(1.dp, StudioColors.AccentCyan)
                        ) {
                            Icon(Icons.Default.Collections, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Multi-Select", color = StudioColors.AccentCyan, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { multiDocumentPickerLauncher.launch(arrayOf("*/*")) },
                        border = BorderStroke(1.dp, StudioColors.BorderSubtle)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = StudioColors.TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Browse Files (Any Name / Format)", color = StudioColors.TextPrimary, fontSize = 12.sp)
                    }
                }
            }
            return
        }

        val sourceBmp = state.editSourcePreviewBitmap
        val canonicalReady = state.editProcessedPreviewBitmap != null && !state.isEditCanonicalStale

        EditWorkflowStageHeader(
            state = state,
            canonicalReady = canonicalReady
        )

        if (state.isEditingCrop) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val xformTag = if (state.editTransformSpec.isIdentity) "" else {
                    " • ${String.format(Locale.US, "%+.0f° %.2fx", state.editTransformSpec.rotationDegrees, state.editTransformSpec.scale)}"
                }
                Text(
                    text = "Transform & Crop (${state.editCropSpec.aspectRatio.label})$xformTag",
                    color = StudioColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.GridOn, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(16.dp))
                    Text("3×3 Est.", color = StudioColors.TextMuted, fontSize = 11.sp)
                    Switch(
                        checked = showTiledCropPreview,
                        onCheckedChange = { showTiledCropPreview = it }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (showTiledCropPreview) {
                    val cropPreviewCfg = SeamlessPreviewRenderer.RenderConfig(
                        useLiveCamera = false,
                        bypassSeamless = false,
                        cropSpec = state.editCropSpec,
                        seamlessParams = state.seamlessParams,
                        pauseInspect = PauseInspectState(isCameraPaused = true, isInspectionEnabled = false),
                        surroundingOpacity = state.cameraSettings.surroundingTileOpacity,
                        showTileBoundaries = state.cameraSettings.showTileBoundaries,
                        borderWidthPx = state.cameraSettings.borderWidthPx,
                        borderOpacity = state.cameraSettings.borderOpacity,
                        transformSpec = state.editTransformSpec,
                        beforeAfterSplit = 1.0f,
                        sourceAspectRatio = state.editSourceAspectRatio
                    )
                    SeamlessStageView(
                        renderConfig = cropPreviewCfg,
                        staticBitmap = sourceBmp,
                        touchToCaptureEnabled = false,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        color = StudioColors.BgCharcoal.copy(alpha = 0.82f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "GLSL 3×3 ESTIMATE • Confirm for Canonical CPU",
                            color = StudioColors.AccentAmber,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    CropOverlayStage(
                        bitmap = state.editTransformedPreviewBitmap ?: sourceBmp,
                        cropSpec = state.editCropSpec,
                        isTransformGestureMode = isTransformMode,
                        onCropTransform = { zoomDelta, panDx, panDy ->
                            viewModel.updateEditCrop { spec ->
                                spec.copy(
                                    zoom = spec.zoom * zoomDelta,
                                    panX = spec.panX - panDx,
                                    panY = spec.panY - panDy
                                )
                            }
                        },
                        onImageTransform = { scaleDelta, rotDelta, panNormX, panNormY ->
                            viewModel.updateEditTransform { spec ->
                                spec.copy(
                                    scale = spec.scale * scaleDelta,
                                    rotationDegrees = spec.rotationDegrees + rotDelta,
                                    offsetX = spec.offsetX + panNormX,
                                    offsetY = spec.offsetY + panNormY
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            AspectRatioSelectorStrip(
                selected = state.editCropSpec.aspectRatio,
                onSelect = { ratio -> viewModel.updateEditCrop { it.copy(aspectRatio = ratio) } }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !isTransformMode,
                    onClick = { isTransformMode = false },
                    label = { Text("Crop Frame", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = StudioColors.AccentCyan,
                        containerColor = StudioColors.SurfaceElevated,
                        labelColor = StudioColors.TextMuted
                    ),
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = isTransformMode,
                    onClick = { isTransformMode = true },
                    label = {
                        val suffix = if (state.editTransformSpec.isIdentity) "" else " *"
                        Text("Transform (Scale/Rotate/Pan)$suffix", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = StudioColors.AccentCyan,
                        containerColor = StudioColors.SurfaceElevated,
                        labelColor = StudioColors.TextMuted
                    ),
                    modifier = Modifier.weight(1.3f)
                )
            }

            if (isTransformMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    ImageTransformControlsPanel(
                        transformSpec = state.editTransformSpec,
                        collapsible = false,
                        expanded = true,
                        onUpdateTransform = { viewModel.updateEditTransform(it) },
                        onRotate90 = { delta -> viewModel.rotateEdit90(delta) },
                        onResetTransform = { viewModel.resetEditTransform() },
                        title = "Image Transform"
                    )
                }
            } else {
                Surface(
                    color = StudioColors.SurfaceGraphite,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PrecisionSliderRow(
                            label = "Crop Zoom",
                            value = state.editCropSpec.zoom,
                            valueRange = 1.0f..6.0f,
                            valueFormatter = { String.format(Locale.US, "%.2fx", it) },
                            onValueChange = { z -> viewModel.updateEditCrop { it.copy(zoom = z) } },
                            onReset = { viewModel.updateEditCrop { it.copy(zoom = 1f) } }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrecisionSliderRow(
                                label = "Pan X",
                                value = state.editCropSpec.panX,
                                valueRange = -1.0f..1.0f,
                                onValueChange = { x -> viewModel.updateEditCrop { it.copy(panX = x) } },
                                modifier = Modifier.weight(1f)
                            )
                            PrecisionSliderRow(
                                label = "Pan Y",
                                value = state.editCropSpec.panY,
                                valueRange = -1.0f..1.0f,
                                onValueChange = { y -> viewModel.updateEditCrop { it.copy(panY = y) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.resetEditCrop() },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Reset", fontSize = 11.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { viewModel.returnToOriginalCrop() },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Original", fontSize = 11.sp, maxLines = 1)
                }
                if (state.canCancelEditTransform) {
                    OutlinedButton(
                        onClick = { viewModel.cancelEditTransformAndCrop() },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", fontSize = 11.sp, maxLines = 1)
                    }
                }
                Button(
                    onClick = { viewModel.confirmEditCrop() },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1.25f)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Confirm", color = StudioColors.BgCharcoal, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1)
                }
            }
        } else {
            // Post-Crop Authoritative Canonical CPU Seamless Processing & Inspection Workspace
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.reopenEditCrop() },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Crop / Xform", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { launchSingleImport() },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Replace", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { multiDocumentPickerLauncher.launch(arrayOf("*/*")) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Files", fontSize = 11.sp)
                    }
                }

                Button(
                    onClick = { viewModel.sendEditTextureToPbrStudio() },
                    enabled = canonicalReady && !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("To PBR", color = StudioColors.BgCharcoal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val stageBitmap = state.editProcessedPreviewBitmap ?: state.editRawCroppedBitmap ?: sourceBmp
                val stageBeforeBitmap = state.editRawCroppedBitmap
                val renderConfig = SeamlessPreviewRenderer.RenderConfig(
                    useLiveCamera = false,
                    bypassSeamless = canonicalReady,
                    cropSpec = state.editCropSpec.copy(zoom = 1f, panX = 0f, panY = 0f),
                    seamlessParams = state.seamlessParams,
                    pauseInspect = state.pauseInspect,
                    surroundingOpacity = state.cameraSettings.surroundingTileOpacity,
                    showTileBoundaries = state.cameraSettings.showTileBoundaries,
                    borderWidthPx = state.cameraSettings.borderWidthPx,
                    borderOpacity = state.cameraSettings.borderOpacity,
                    beforeAfterSplit = state.beforeAfterSplit,
                    sourceAspectRatio = state.editCropSpec.aspectRatio.aspectRatio
                )

                SeamlessStageView(
                    renderConfig = renderConfig,
                    staticBitmap = stageBitmap,
                    staticBeforeBitmap = stageBeforeBitmap,
                    touchToCaptureEnabled = false,
                    onInspectionTransform = { zoomDelta, panDx, panDy, viewportAspect ->
                        viewModel.setInspectionZoomAndPan(
                            zoom = state.pauseInspect.zoom * zoomDelta,
                            panX = state.pauseInspect.panX + panDx,
                            panY = state.pauseInspect.panY + panDy,
                            viewportAspect = viewportAspect
                        )
                    },
                    onViewportAspectChanged = { aspect -> viewModel.updateViewportAspect(aspect) },
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    color = StudioColors.BgCharcoal.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    val xformSuffix = if (state.committedEditTransformSpec.isIdentity) "" else " • Xform"
                    val badgeText = when {
                        !canonicalReady || state.editProcessedPreviewBitmap == null ->
                            "PROCESSING CPU SEAMLESS… • ${state.editCropSpec.aspectRatio.label}"
                        state.pauseInspect.isInspectionEnabled || state.pauseInspect.zoom < 0.99f ->
                            "CANONICAL INSPECT ${state.pauseInspect.repetitionCount}×${state.pauseInspect.repetitionCount}$xformSuffix"
                        else ->
                            "CANONICAL CPU 3×3 • ${state.editCropSpec.aspectRatio.label}$xformSuffix • rev ${state.activeCanonicalRevision}"
                    }
                    Text(
                        text = badgeText,
                        color = if (!canonicalReady || state.pauseInspect.isInspectionEnabled) StudioColors.AccentAmber else StudioColors.AccentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            InspectionControlsBar(
                pauseInspect = state.pauseInspect,
                showPauseButton = false,
                onTogglePause = { viewModel.setInspectionEnabled(false) },
                onToggleInspection = { enabled -> viewModel.setInspectionEnabled(enabled) },
                onSelectRepetition = { viewModel.setInspectionRepetitionCount(it) },
                onZoomStep = { delta -> viewModel.adjustInspectionZoom(delta) },
                onFitGrid = { viewModel.fitInspectionGrid() },
                onResetView = { viewModel.resetInspectionView() },
                onUseFrozenFrame = { viewModel.sendEditTextureToPbrStudio() },
                useFrameLabel = "Create PBR",
                useFrameEnabled = canonicalReady && !state.isBusy
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (state.isSeamlessPanelExpanded) Modifier.height(220.dp).verticalScroll(rememberScrollState())
                        else Modifier
                    )
            ) {
                SeamlessEnginePanel(
                    params = state.seamlessParams,
                    expanded = state.isSeamlessPanelExpanded,
                    beforeAfterSplit = state.beforeAfterSplit,
                    showBlendLevelDialog = state.showBlendLevelDialog,
                    onToggleExpanded = { viewModel.toggleSeamlessPanel() },
                    onUpdateParams = { viewModel.updateSeamlessParams(it) },
                    onRandomiseSeed = { viewModel.randomiseSeed() },
                    onToggleSeedLock = { viewModel.toggleSeedLocked() },
                    onReset = { viewModel.resetSeamlessParams() },
                    onBeforeAfterChange = { viewModel.updateBeforeAfterSplit(it) },
                    onShowBlendLevelDialog = { viewModel.toggleBlendLevelDialog(it) }
                )
            }
        }
    }

    if (state.showImportBatchDialog && state.importBatchReports.isNotEmpty()) {
        ImportBatchReportDialog(
            reports = state.importBatchReports,
            onDismiss = { viewModel.dismissImportBatchDialog() }
        )
    }
}

@Composable
private fun EditWorkflowStageHeader(
    state: StudioUiState,
    canonicalReady: Boolean
) {
    val srcDim = state.editSourceDimensions?.let { "${it.first}×${it.second}" } ?: ""
    val canonDim = state.editCanonicalDimensions?.let { " → ${it.first}×${it.second}" } ?: ""
    val fmt = state.activeDetectedFormat.takeIf { it.isNotBlank() } ?: "Image"
    val fileLabel = state.activeOriginalFilename.ifBlank { state.materialTitle }
    val stepText = when {
        state.isEditingCrop -> "Source → [Crop/Xform] → Seamless → PBR"
        !canonicalReady -> "Source → Crop → [CPU Seamless…] → PBR"
        state.wipStage == com.seamlesstexture.studio.model.WipStage.PBR_READY ||
            state.wipStage == com.seamlesstexture.studio.model.WipStage.SAVED ->
            "Source → Crop → Seamless → [Ready for PBR]"
        else -> "Source → Crop → [CPU Seamless Ready] → PBR"
    }
    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stepText,
                color = if (state.isEditingCrop || !canonicalReady) StudioColors.AccentAmber else StudioColors.AccentCyan,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "$fileLabel • $fmt $srcDim$canonDim • r${state.activeSourceRevision}",
                color = StudioColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ImportBatchReportDialog(
    reports: List<ImportItemReport>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.SurfaceGraphite,
        title = { Text("Multi-Import Queue Report", color = StudioColors.TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                reports.forEach { item ->
                    Surface(
                        color = StudioColors.SurfaceElevated,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (item.succeeded) StudioColors.AccentCyan.copy(alpha = 0.5f) else StudioColors.DangerRed.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (item.succeeded) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = if (item.succeeded) StudioColors.AccentCyan else StudioColors.DangerRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.displayName} (${item.formatLabel})",
                                    color = StudioColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.message,
                                    color = if (item.succeeded) StudioColors.TextMuted else StudioColors.DangerRed,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK", color = StudioColors.AccentCyan)
            }
        }
    )
}

@Composable
private fun CropOverlayStage(
    bitmap: Bitmap,
    cropSpec: com.seamlesstexture.studio.model.CropSpec,
    isTransformGestureMode: Boolean,
    onCropTransform: (zoomDelta: Float, panDx: Float, panDy: Float) -> Unit,
    onImageTransform: (scaleDelta: Float, rotDeltaDeg: Float, panNormX: Float, panNormY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentTransformMode by rememberUpdatedState(isTransformGestureMode)
    val currentOnCrop by rememberUpdatedState(onCropTransform)
    val currentOnImageTransform by rememberUpdatedState(onImageTransform)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.BgCharcoal)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, rotation ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    if (currentTransformMode) {
                        currentOnImageTransform(
                            zoom,
                            rotation,
                            pan.x / w,
                            pan.y / h
                        )
                    } else {
                        currentOnCrop(
                            zoom,
                            pan.x / w * 2f,
                            pan.y / h * 2f
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val imgBmp = remember(bitmap) { bitmap.asImageBitmap() }
        Image(
            bitmap = imgBmp,
            contentDescription = "Source image to crop",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val imgAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
            val canvasAspect = size.width / size.height.coerceAtLeast(1f)

            val drawW: Float
            val drawH: Float
            if (canvasAspect > imgAspect) {
                drawH = size.height
                drawW = drawH * imgAspect
            } else {
                drawW = size.width
                drawH = drawW / imgAspect
            }
            val offsetX = (size.width - drawW) * 0.5f
            val offsetY = (size.height - drawH) * 0.5f

            val rect = CropEngine.computeNormalizedCropRect(bitmap.width, bitmap.height, cropSpec)
            val cropLeft = offsetX + rect.left * drawW
            val cropTop = offsetY + rect.top * drawH
            val cropW = rect.width * drawW
            val cropH = rect.height * drawH

            drawRect(
                color = StudioColors.BgCharcoal.copy(alpha = 0.65f),
                topLeft = Offset(0f, 0f),
                size = Size(size.width, cropTop)
            )
            drawRect(
                color = StudioColors.BgCharcoal.copy(alpha = 0.65f),
                topLeft = Offset(0f, cropTop + cropH),
                size = Size(size.width, size.height - (cropTop + cropH))
            )
            drawRect(
                color = StudioColors.BgCharcoal.copy(alpha = 0.65f),
                topLeft = Offset(0f, cropTop),
                size = Size(cropLeft, cropH)
            )
            drawRect(
                color = StudioColors.BgCharcoal.copy(alpha = 0.65f),
                topLeft = Offset(cropLeft + cropW, cropTop),
                size = Size(size.width - (cropLeft + cropW), cropH)
            )

            drawRect(
                color = StudioColors.AccentCyan,
                topLeft = Offset(cropLeft, cropTop),
                size = Size(cropW, cropH),
                style = Stroke(width = 3f)
            )
        }
    }
}
