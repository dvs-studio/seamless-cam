package com.seamlesstexture.studio.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seamlesstexture.studio.gl.SeamlessPreviewRenderer
import com.seamlesstexture.studio.model.CloneSampleMode
import com.seamlesstexture.studio.model.EditBrushSettings
import com.seamlesstexture.studio.model.EditBrushTool
import com.seamlesstexture.studio.model.EditLayerUiItem
import com.seamlesstexture.studio.model.EditTilePreviewSettings
import com.seamlesstexture.studio.model.ImportItemReport
import com.seamlesstexture.studio.model.NormalizedPoint2D
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.model.PerspectivePinCorner
import com.seamlesstexture.studio.model.PerspectivePinSpec
import com.seamlesstexture.studio.model.PbrMapType
import com.seamlesstexture.studio.model.TilePreviewBackground
import com.seamlesstexture.studio.model.WipStage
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
import kotlin.math.roundToInt

@Composable
fun EditScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showTiledCropPreview by remember { mutableStateOf(false) }
    var isTransformMode by remember { mutableStateOf(false) }
    var showLayersPanel by remember { mutableStateOf(false) }
    var showPrePbrColorPrep by remember { mutableStateOf(false) }
    var showPrePbrColorPrep by remember { mutableStateOf(false) }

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
                        text = "Decodes all Android-viewable images (JPEG, PNG with RGBA Alpha, WebP, GIF, BMP, ICO, WBMP, TIFF/DNG, HEIF/HEIC, AVIF) regardless of file name or extension. Rectify flat perspective pins, transform & crop, inspect H/V repeat tiles, and build PBR maps.",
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
        val workingSourceBmp = state.editPerspectivePreviewBitmap ?: sourceBmp
        val canonicalReady = state.editProcessedPreviewBitmap != null && !state.isEditCanonicalStale

        EditWorkflowStageHeader(
            state = state,
            canonicalReady = canonicalReady
        )

        if (state.isEditingCrop && state.isEditingPerspectivePins) {
            PerspectivePinsEditorWorkspace(
                sourceBitmap = sourceBmp,
                state = state,
                viewModel = viewModel,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else if (state.isEditingCrop) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val xformTag = if (state.editTransformSpec.isIdentity) "" else {
                    " • ${String.format(Locale.US, "%+.0f° %.2fx", state.editTransformSpec.rotationDegrees, state.editTransformSpec.scale)}"
                }
                val pinsTag = if (state.committedPerspectivePins.isApplied) " • Pins" else ""
                Text(
                    text = "Transform & Crop (${state.editCropSpec.aspectRatio.label})$pinsTag$xformTag",
                    color = StudioColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.GridOn, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(16.dp))
                    Text("Repeat Est.", color = StudioColors.TextMuted, fontSize = 11.sp)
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
                        sourceAspectRatio = state.editSourceAspectRatio,
                        editTilePreview = state.editTilePreviewSettings,
                        enforceEditAxisBounds = true
                    )
                    SeamlessStageView(
                        renderConfig = cropPreviewCfg,
                        staticBitmap = workingSourceBmp,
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
                            text = "GLSL ${state.editTilePreviewSettings.axisSummary.uppercase()} ESTIMATE • Confirm for Canonical CPU",
                            color = StudioColors.AccentAmber,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    CropOverlayStage(
                        bitmap = state.editTransformedPreviewBitmap ?: workingSourceBmp,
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !isTransformMode,
                    onClick = { isTransformMode = false },
                    label = { Text("Crop", fontSize = 11.sp, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = StudioColors.AccentCyan,
                        containerColor = StudioColors.SurfaceElevated,
                        labelColor = StudioColors.TextMuted
                    ),
                    modifier = Modifier.weight(0.85f)
                )
                FilterChip(
                    selected = isTransformMode,
                    onClick = { isTransformMode = true },
                    label = {
                        val suffix = if (state.editTransformSpec.isIdentity) "" else " *"
                        Text("Transform$suffix", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = StudioColors.AccentCyan,
                        containerColor = StudioColors.SurfaceElevated,
                        labelColor = StudioColors.TextMuted
                    ),
                    modifier = Modifier.weight(1.05f)
                )
                FilterChip(
                    selected = state.committedPerspectivePins.isApplied,
                    onClick = { viewModel.enterPerspectivePinMode() },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.CropFree,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = { Text("Perspective", fontSize = 11.sp, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioColors.AccentAmber.copy(alpha = 0.2f),
                        selectedLabelColor = StudioColors.AccentAmber,
                        containerColor = StudioColors.SurfaceElevated,
                        labelColor = StudioColors.TextPrimary
                    ),
                    modifier = Modifier.weight(1.1f)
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
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.reopenEditCrop() },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Crop / Xform", fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.enterPerspectivePinMode() },
                        border = BorderStroke(
                            1.dp,
                            if (state.committedPerspectivePins.isApplied) StudioColors.AccentAmber else StudioColors.BorderSubtle
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            Icons.Default.CropFree,
                            contentDescription = null,
                            tint = if (state.committedPerspectivePins.isApplied) StudioColors.AccentAmber else StudioColors.TextPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Pins",
                            color = if (state.committedPerspectivePins.isApplied) StudioColors.AccentAmber else StudioColors.TextPrimary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = { launchSingleImport() },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Replace", fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { multiDocumentPickerLauncher.launch(arrayOf("*/*")) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Files", fontSize = 11.sp, maxLines = 1)
                    }
                }

                Spacer(Modifier.width(6.dp))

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

            Surface(
                color = StudioColors.SurfaceGraphite,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showPrePbrColorPrep = !showPrePbrColorPrep },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Pre-PBR Base Color Preparation",
                                color = StudioColors.AccentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Photoshop-style Levels + HSL · Base Color only; source remains preserved for data maps",
                                color = StudioColors.TextMuted,
                                fontSize = 10.sp
                            )
                        }
                        Text(
                            if (showPrePbrColorPrep) "Hide" else "Adjust",
                            color = StudioColors.AccentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    AnimatedVisibility(visible = showPrePbrColorPrep) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val albedo = state.pbrSettings.albedo
                            PrecisionSliderRow("Input Black", albedo.inputBlack, 0f..0.9f, { v ->
                                viewModel.updateAlbedoParams { it.copy(inputBlack = v.coerceAtMost(albedo.inputWhite - 0.02f)) }
                            })
                            PrecisionSliderRow("Input White", albedo.inputWhite, 0.1f..1f, { v ->
                                viewModel.updateAlbedoParams { it.copy(inputWhite = v.coerceAtLeast(albedo.inputBlack + 0.02f)) }
                            })
                            PrecisionSliderRow("Gamma / Midtones", albedo.gamma, 0.25f..3f, { v ->
                                viewModel.updateAlbedoParams { it.copy(gamma = v) }
                            })
                            PrecisionSliderRow("Output Black", albedo.outputBlack, 0f..0.9f, { v ->
                                viewModel.updateAlbedoParams { it.copy(outputBlack = v.coerceAtMost(albedo.outputWhite - 0.02f)) }
                            })
                            PrecisionSliderRow("Output White", albedo.outputWhite, 0.1f..1f, { v ->
                                viewModel.updateAlbedoParams { it.copy(outputWhite = v.coerceAtLeast(albedo.outputBlack + 0.02f)) }
                            })
                            PrecisionSliderRow("Hue", albedo.hueShift, -180f..180f, { v ->
                                viewModel.updateAlbedoParams { it.copy(hueShift = v) }
                            })
                            PrecisionSliderRow("Saturation", albedo.saturation, 0f..2f, { v ->
                                viewModel.updateAlbedoParams { it.copy(saturation = v) }
                            })
                            PrecisionSliderRow("Lightness", albedo.lightness, -0.5f..0.5f, { v ->
                                viewModel.updateAlbedoParams { it.copy(lightness = v) }
                            })
                            state.mapThumbnails[PbrMapType.ALBEDO]?.let { preview ->
                                Text("Current graded Base Color preview", color = StudioColors.TextMuted, fontSize = 10.sp)
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = "Graded Base Color map preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().height(100.dp)
                                )
                            }
                        }
                    }
                }
            }

            EditBrushToolStrip(
                state = state,
                showLayersPanel = showLayersPanel,
                onToggleLayersPanel = { showLayersPanel = !showLayersPanel },
                onSelectTool = { tool ->
                    viewModel.updateEditBrushSettings { it.copy(tool = tool, isPickingCloneSource = false) }
                },
                onUndo = { viewModel.undoEditLayer() },
                onRedo = { viewModel.redoEditLayer() }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (state.editBrushSettings.tool != EditBrushTool.NONE) {
                    EditLayerPaintCanvas(
                        bitmap = state.editSourcePreviewBitmap ?: workingSourceBmp,
                        brush = state.editBrushSettings,
                        isLocked = state.activeEditLayerLocked,
                        activeLayerName = state.editLayers.firstOrNull { it.isActive }?.name ?: "Layer",
                        onPickCloneSource = viewModel::pickCloneSourceAtNormalized,
                        onBeginStroke = viewModel::beginEditLayerStroke,
                        onAppendStroke = viewModel::appendEditLayerStroke,
                        onCommitStroke = viewModel::commitEditLayerStroke,
                        onCancelStroke = viewModel::cancelEditLayerStroke,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val stageBitmap = state.editProcessedPreviewBitmap ?: state.editRawCroppedBitmap ?: workingSourceBmp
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
                        sourceAspectRatio = state.editCropSpec.aspectRatio.aspectRatio,
                        editTilePreview = state.editTilePreviewSettings,
                        enforceEditAxisBounds = true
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
                        color = StudioColors.BgCharcoal.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        val xformSuffix = if (state.committedEditTransformSpec.isIdentity) "" else " • Xform"
                        val pinsSuffix = if (state.committedPerspectivePins.isApplied) " • Pins" else ""
                        val alphaSuffix = if (state.hasSourceAlpha) " • RGBA Alpha" else ""
                        val tileLabel = state.editTilePreviewSettings.axisSummary
                        val badgeText = when {
                            !canonicalReady || state.editProcessedPreviewBitmap == null ->
                                "PROCESSING CPU SEAMLESS… • ${state.editCropSpec.aspectRatio.label}"
                            state.pauseInspect.isInspectionEnabled || state.pauseInspect.zoom < 0.99f ->
                                "CANONICAL INSPECT $tileLabel$pinsSuffix$xformSuffix$alphaSuffix"
                            else ->
                                "CPU $tileLabel • ${state.editCropSpec.aspectRatio.label}$pinsSuffix$xformSuffix$alphaSuffix • rev ${state.activeCanonicalRevision}"
                        }
                        Text(
                            text = badgeText,
                            color = if (!canonicalReady || state.pauseInspect.isInspectionEnabled) StudioColors.AccentAmber else StudioColors.AccentCyan,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    state.perspectiveNoticeMessage?.let { msg ->
                        Surface(
                            color = StudioColors.BgCharcoal.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, StudioColors.AccentAmber),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = msg,
                                    color = StudioColors.AccentAmber,
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { viewModel.dismissPerspectiveNotice() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Dismiss perspective notice",
                                        tint = StudioColors.TextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showLayersPanel || state.editBrushSettings.tool != EditBrushTool.NONE) {
                EditLayersAndBrushDrawer(
                    state = state,
                    viewModel = viewModel,
                    showLayersSection = showLayersPanel
                )
            }

            EditTileRepeatAndBackdropBar(
                settings = state.editTilePreviewSettings,
                hasSourceAlpha = state.hasSourceAlpha,
                onUpdate = { viewModel.updateEditTilePreviewSettings(it) },
                onReset = { viewModel.resetEditTilePreviewSettings() }
            )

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
private fun EditTileRepeatAndBackdropBar(
    settings: EditTilePreviewSettings,
    hasSourceAlpha: Boolean,
    onUpdate: ((EditTilePreviewSettings) -> EditTilePreviewSettings) -> Unit,
    onReset: () -> Unit
) {
    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Repeat H", color = StudioColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = settings.repeatHorizontal,
                        onCheckedChange = { on -> onUpdate { it.copy(repeatHorizontal = on) } }
                    )
                    if (settings.repeatHorizontal) {
                        listOf(1, 2, 3, 5).forEach { count ->
                            FilterChip(
                                selected = settings.tileCountX == count,
                                onClick = { onUpdate { it.copy(tileCountX = count) } },
                                label = { Text("${count}H", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = StudioColors.AccentCyan
                                ),
                                modifier = Modifier.height(26.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Repeat V", color = StudioColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = settings.repeatVertical,
                        onCheckedChange = { on -> onUpdate { it.copy(repeatVertical = on) } }
                    )
                    if (settings.repeatVertical) {
                        listOf(1, 2, 3, 5).forEach { count ->
                            FilterChip(
                                selected = settings.tileCountY == count,
                                onClick = { onUpdate { it.copy(tileCountY = count) } },
                                label = { Text("${count}V", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = StudioColors.AccentCyan
                                ),
                                modifier = Modifier.height(26.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (hasSourceAlpha) {
                    Surface(
                        color = StudioColors.AccentCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, StudioColors.AccentCyan.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "RGBA Alpha",
                            color = StudioColors.AccentCyan,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text("Bg:", color = StudioColors.TextMuted, fontSize = 10.sp)
                TilePreviewBackground.entries.forEach { bg ->
                    FilterChip(
                        selected = settings.background == bg,
                        onClick = { onUpdate { it.copy(background = bg) } },
                        label = { Text(bg.label, fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                            selectedLabelColor = StudioColors.AccentCyan
                        ),
                        modifier = Modifier.height(26.dp)
                    )
                }
                if (settings.background == TilePreviewBackground.CHECKERBOARD) {
                    Text("Checker", color = StudioColors.TextMuted, fontSize = 10.sp)
                    Slider(
                        value = settings.checkerScale,
                        onValueChange = { s -> onUpdate { it.copy(checkerScale = s) } },
                        valueRange = 0.4f..2.5f,
                        modifier = Modifier.width(86.dp)
                    )
                }
                TextButton(
                    onClick = onReset,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("Reset", fontSize = 10.sp, color = StudioColors.TextMuted)
                }
            }
        }
    }
}

@Composable
private fun PerspectivePinsEditorWorkspace(
    sourceBitmap: Bitmap,
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val draft = state.draftPerspectivePins
    var viewScale by remember { mutableFloatStateOf(1f) }
    var viewPanX by remember { mutableFloatStateOf(0f) }
    var viewPanY by remember { mutableFloatStateOf(0f) }
    var widthInput by remember(draft.outputWidth) { mutableStateOf(draft.outputWidth.toString()) }
    var heightInput by remember(draft.outputHeight) { mutableStateOf(draft.outputHeight.toString()) }
    val density = LocalDensity.current
    val handleSizeDp = 48.dp
    val handleHalfPx = with(density) { (handleSizeDp * 0.5f).toPx() }
    val currentDraft by rememberUpdatedState(draft)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Perspective Pins (Planar 3×3 Homography)",
                color = StudioColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (viewScale > 1.05f || kotlin.math.abs(viewPanX) > 2f || kotlin.math.abs(viewPanY) > 2f) {
                TextButton(
                    onClick = { viewScale = 1f; viewPanX = 0f; viewPanY = 0f },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Reset Zoom", fontSize = 10.sp, color = StudioColors.AccentCyan)
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(StudioColors.BgCharcoal)
                .border(
                    1.dp,
                    if (state.perspectivePinValidationError == null) StudioColors.BorderSubtle else StudioColors.DangerRed,
                    RoundedCornerShape(8.dp)
                )
                .clipToBounds()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (viewScale * zoom).coerceIn(1f, 5f)
                        viewScale = nextScale
                        val maxX = size.width * (nextScale - 1f) * 0.5f + 80f
                        val maxY = size.height * (nextScale - 1f) * 0.5f + 80f
                        viewPanX = (viewPanX + pan.x).coerceIn(-maxX, maxX)
                        viewPanY = (viewPanY + pan.y).coerceIn(-maxY, maxY)
                    }
                }
        ) {
            val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val imgAspect = sourceBitmap.width.toFloat() / sourceBitmap.height.toFloat().coerceAtLeast(1f)
            val boxAspect = boxW / boxH
            val baseDrawW: Float
            val baseDrawH: Float
            if (boxAspect > imgAspect) {
                baseDrawH = boxH
                baseDrawW = baseDrawH * imgAspect
            } else {
                baseDrawW = boxW
                baseDrawH = baseDrawW / imgAspect
            }
            val drawW = baseDrawW * viewScale
            val drawH = baseDrawH * viewScale
            val offsetX = (boxW - drawW) * 0.5f + viewPanX
            val offsetY = (boxH - drawH) * 0.5f + viewPanY

            val imgBmp = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }

            Image(
                bitmap = imgBmp,
                contentDescription = "Perspective rectification source",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = viewScale
                        scaleY = viewScale
                        translationX = viewPanX
                        translationY = viewPanY
                    }
            )

            if (!state.showPerspectiveBefore) {
                val quadColor = if (state.perspectivePinValidationError == null) {
                    StudioColors.AccentCyan
                } else {
                    StudioColors.DangerRed
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    fun toCanvas(pt: NormalizedPoint2D): Offset =
                        Offset(offsetX + pt.x * drawW, offsetY + pt.y * drawH)

                    val tl = toCanvas(draft.topLeft)
                    val tr = toCanvas(draft.topRight)
                    val br = toCanvas(draft.bottomRight)
                    val bl = toCanvas(draft.bottomLeft)

                    val quadPath = Path().apply {
                        moveTo(tl.x, tl.y)
                        lineTo(tr.x, tr.y)
                        lineTo(br.x, br.y)
                        lineTo(bl.x, bl.y)
                        close()
                    }
                    drawPath(path = quadPath, color = quadColor.copy(alpha = 0.14f))
                    drawPath(path = quadPath, color = quadColor, style = Stroke(width = 3f))

                    // Subtle 3x3 internal bilinear perspective grid + center crosshair
                    listOf(1f / 3f, 0.5f, 2f / 3f).forEach { t ->
                        val top = Offset(tl.x + (tr.x - tl.x) * t, tl.y + (tr.y - tl.y) * t)
                        val bot = Offset(bl.x + (br.x - bl.x) * t, bl.y + (br.y - bl.y) * t)
                        val left = Offset(tl.x + (bl.x - tl.x) * t, tl.y + (bl.y - tl.y) * t)
                        val right = Offset(tr.x + (br.x - tr.x) * t, tr.y + (br.y - tr.y) * t)
                        val alpha = if (t == 0.5f) 0.55f else 0.30f
                        drawLine(quadColor.copy(alpha = alpha), top, bot, strokeWidth = if (t == 0.5f) 2f else 1.2f)
                        drawLine(quadColor.copy(alpha = alpha), left, right, strokeWidth = if (t == 0.5f) 2f else 1.2f)
                    }
                }

                val corners = listOf(
                    PerspectivePinCorner.TOP_LEFT to draft.topLeft,
                    PerspectivePinCorner.TOP_RIGHT to draft.topRight,
                    PerspectivePinCorner.BOTTOM_RIGHT to draft.bottomRight,
                    PerspectivePinCorner.BOTTOM_LEFT to draft.bottomLeft
                )
                corners.forEach { (corner, point) ->
                    val pxX = offsetX + point.x * drawW - handleHalfPx
                    val pxY = offsetY + point.y * drawH - handleHalfPx
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset { IntOffset(pxX.roundToInt(), pxY.roundToInt()) }
                            .size(handleSizeDp)
                            .pointerInput(corner, drawW, drawH) {
                                var dragStartSnapshot: PerspectivePinSpec? = null
                                var curX = 0f
                                var curY = 0f
                                detectDragGestures(
                                    onDragStart = {
                                        dragStartSnapshot = currentDraft
                                        val p = when (corner) {
                                            PerspectivePinCorner.TOP_LEFT -> currentDraft.topLeft
                                            PerspectivePinCorner.TOP_RIGHT -> currentDraft.topRight
                                            PerspectivePinCorner.BOTTOM_RIGHT -> currentDraft.bottomRight
                                            PerspectivePinCorner.BOTTOM_LEFT -> currentDraft.bottomLeft
                                        }
                                        curX = p.x
                                        curY = p.y
                                        viewModel.snapshotPerspectiveUndoState(currentDraft)
                                    },
                                    onDragEnd = { dragStartSnapshot = null },
                                    onDragCancel = { dragStartSnapshot = null },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (dragStartSnapshot == null) return@detectDragGestures
                                        curX = (curX + dragAmount.x / drawW).coerceIn(0f, 1f)
                                        curY = (curY + dragAmount.y / drawH).coerceIn(0f, 1f)
                                        viewModel.updateDraftPerspectivePinCorner(
                                            corner = corner,
                                            point = NormalizedPoint2D(curX, curY),
                                            recordUndo = false
                                        )
                                    }
                                )
                            }
                    ) {
                        Surface(
                            color = if (state.perspectivePinValidationError == null) StudioColors.AccentCyan else StudioColors.DangerRed,
                            shape = CircleShape,
                            border = BorderStroke(2.dp, StudioColors.BgCharcoal),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = corner.label,
                                    color = StudioColors.BgCharcoal,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                color = StudioColors.BgCharcoal.copy(alpha = 0.84f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = if (state.showPerspectiveBefore) "BEFORE (ORIGINAL)" else "DRAG TL • TR • BR • BL CORNERS (${draft.outputWidth}×${draft.outputHeight})",
                    color = if (state.showPerspectiveBefore) StudioColors.AccentAmber else StudioColors.AccentCyan,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        state.perspectivePinValidationError?.let { err ->
            Surface(
                color = StudioColors.DangerRed.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, StudioColors.DangerRed),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    color = StudioColors.DangerRed,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { viewModel.undoPerspectivePin() },
                enabled = state.perspectivePinUndoStack.isNotEmpty(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(Icons.Default.Undo, contentDescription = "Undo pin move", modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text("Undo", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { viewModel.redoPerspectivePin() },
                enabled = state.perspectivePinRedoStack.isNotEmpty(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(Icons.Default.Redo, contentDescription = "Redo pin move", modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text("Redo", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { viewModel.togglePerspectiveBeforeAfter() },
                border = BorderStroke(1.dp, if (state.showPerspectiveBefore) StudioColors.AccentAmber else StudioColors.BorderSubtle),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(Icons.Default.Compare, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text(if (state.showPerspectiveBefore) "Show Pins" else "Before", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { viewModel.fitPerspectivePinsToSource() },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text("Fit", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { viewModel.resetPerspectivePins() },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text("Reset", fontSize = 11.sp)
            }
        }

        Surface(
            color = StudioColors.SurfaceGraphite,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, StudioColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Lock Aspect", color = StudioColors.TextPrimary, fontSize = 11.sp)
                    Switch(
                        checked = draft.lockAspectRatio,
                        onCheckedChange = { lock -> viewModel.updateDraftPerspectiveOptions { it.copy(lockAspectRatio = lock) } }
                    )
                    OutlinedTextField(
                        value = widthInput,
                        onValueChange = { rawTxt ->
                            widthInput = rawTxt.filter { it.isDigit() }.take(4)
                            widthInput.toIntOrNull()?.let { v ->
                                if (v in 64..4096) viewModel.updateDraftPerspectiveOptions { it.copy(outputWidth = v) }
                            }
                        },
                        enabled = !draft.lockAspectRatio,
                        label = { Text("W", fontSize = 10.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightInput,
                        onValueChange = { rawTxt ->
                            heightInput = rawTxt.filter { it.isDigit() }.take(4)
                            heightInput.toIntOrNull()?.let { v ->
                                if (v in 64..4096) viewModel.updateDraftPerspectiveOptions { it.copy(outputHeight = v) }
                            }
                        },
                        enabled = !draft.lockAspectRatio,
                        label = { Text("H", fontSize = 10.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Transparent Outside Quad", color = StudioColors.TextPrimary, fontSize = 11.sp)
                    Switch(
                        checked = draft.fillTransparentOutside,
                        onCheckedChange = { trans -> viewModel.updateDraftPerspectiveOptions { it.copy(fillTransparentOutside = trans) } }
                    )
                }
                Text(
                    text = "Planar 3×3 homography rectifies flat surfaces (walls, floors, decals). Does not fix 3D multi-depth objects or guarantee seamless edges.",
                    color = StudioColors.TextMuted,
                    fontSize = 10.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { viewModel.cancelPerspectivePins() },
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel", fontSize = 12.sp)
            }
            Button(
                onClick = { viewModel.applyPerspectivePins() },
                enabled = state.perspectivePinValidationError == null && !state.isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                modifier = Modifier.weight(1.3f)
            ) {
                Icon(Icons.Default.Transform, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Apply Pins", color = StudioColors.BgCharcoal, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }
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
    val alphaTag = if (state.hasSourceAlpha) " RGBA" else ""
    val fileLabel = state.activeOriginalFilename.ifBlank { state.materialTitle }
    val stepText = when {
        state.isEditingPerspectivePins -> "Source → [Perspective Pins] → Crop → Seamless"
        state.isEditingCrop -> "Source → [Crop/Xform] → Seamless → PBR"
        !canonicalReady -> "Source → Crop → [CPU Seamless…] → PBR"
        state.wipStage == WipStage.PBR_READY || state.wipStage == WipStage.SAVED ->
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
                text = "$fileLabel • $fmt$alphaTag $srcDim$canonDim • r${state.activeSourceRevision}",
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

@Composable
private fun EditBrushToolStrip(
    state: StudioUiState,
    showLayersPanel: Boolean,
    onToggleLayersPanel: () -> Unit,
    onSelectTool: (EditBrushTool) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditBrushTool.entries.forEach { tool ->
                val selected = state.editBrushSettings.tool == tool
                FilterChip(
                    selected = selected,
                    onClick = { onSelectTool(tool) },
                    leadingIcon = {
                        Icon(
                            imageVector = when (tool) {
                                EditBrushTool.NONE -> Icons.Default.GridOn
                                EditBrushTool.ERASER -> Icons.Default.AutoFixHigh
                                EditBrushTool.CLONE_STAMP -> Icons.Default.Brush
                            },
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = {
                        val txt = if (tool == EditBrushTool.NONE) "Inspect" else tool.label
                        Text(txt, fontSize = 10.sp)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = StudioColors.AccentCyan
                    ),
                    modifier = Modifier.height(28.dp)
                )
            }
            FilterChip(
                selected = showLayersPanel,
                onClick = onToggleLayersPanel,
                leadingIcon = {
                    Icon(
                        imageVector = if (state.activeEditLayerLocked) Icons.Default.Lock else Icons.Default.Layers,
                        contentDescription = null,
                        tint = if (state.activeEditLayerLocked) StudioColors.AccentAmber else StudioColors.AccentCyan,
                        modifier = Modifier.size(14.dp)
                    )
                },
                label = {
                    val activeName = state.editLayers.firstOrNull { it.isActive }?.name ?: "Layer"
                    Text("Layers (${state.editLayers.size}): $activeName", fontSize = 10.sp, maxLines = 1)
                },
                modifier = Modifier.height(28.dp)
            )
            IconButton(
                onClick = onUndo,
                enabled = state.canUndoEditLayer,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.Undo,
                    contentDescription = "Undo Layer",
                    tint = if (state.canUndoEditLayer) StudioColors.TextPrimary else StudioColors.TextMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = state.canRedoEditLayer,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.Redo,
                    contentDescription = "Redo Layer",
                    tint = if (state.canRedoEditLayer) StudioColors.TextPrimary else StudioColors.TextMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun EditLayerPaintCanvas(
    bitmap: Bitmap,
    brush: EditBrushSettings,
    isLocked: Boolean,
    activeLayerName: String,
    onPickCloneSource: (Float, Float) -> Unit,
    onBeginStroke: (Float, Float) -> Boolean,
    onAppendStroke: (Float, Float) -> Unit,
    onCommitStroke: () -> Unit,
    onCancelStroke: () -> Unit,
    modifier: Modifier = Modifier
) {
    val curBitmap by rememberUpdatedState(bitmap)
    val curBrush by rememberUpdatedState(brush)
    var pointerNorm by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.BgCharcoal)
            .border(
                1.dp,
                if (isLocked) StudioColors.AccentAmber else StudioColors.AccentCyan.copy(alpha = 0.65f),
                RoundedCornerShape(8.dp)
            )
    ) {
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val imgAspect = curBitmap.width.toFloat() / curBitmap.height.toFloat().coerceAtLeast(1f)
        val boxAspect = boxW / boxH
        val drawW = if (boxAspect > imgAspect) boxH * imgAspect else boxW
        val drawH = if (boxAspect > imgAspect) boxH else boxW / imgAspect
        val offX = (boxW - drawW) * 0.5f
        val offY = (boxH - drawH) * 0.5f

        fun toNorm(pos: Offset): Pair<Float, Float> {
            val nx = ((pos.x - offX) / drawW.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val ny = ((pos.y - offY) / drawH.coerceAtLeast(1f)).coerceIn(0f, 1f)
            return nx to ny
        }

        // Checkerboard background so real Eraser transparency shows clearly
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cell = 16f
            val cols = kotlin.math.ceil((drawW / cell).toDouble()).toInt()
            val rows = kotlin.math.ceil((drawH / cell).toDouble()).toInt()
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val col = if ((r + c) % 2 == 0) Color(0xFF333842) else Color(0xFF23272E)
                    val x = offX + c * cell
                    val y = offY + r * cell
                    drawRect(
                        color = col,
                        topLeft = Offset(x, y),
                        size = Size(minOf(cell, offX + drawW - x), minOf(cell, offY + drawH - y))
                    )
                }
            }
        }

        val imgBmp = remember(bitmap) { bitmap.asImageBitmap() }
        Image(
            bitmap = imgBmp,
            contentDescription = "Editable layer stack composite",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val (nx, ny) = toNorm(pos)
                        if (curBrush.tool == EditBrushTool.CLONE_STAMP && curBrush.isPickingCloneSource) {
                            onPickCloneSource(nx, ny)
                        } else if (onBeginStroke(nx, ny)) {
                            onCommitStroke()
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            val (nx, ny) = toNorm(pos)
                            pointerNorm = nx to ny
                            onBeginStroke(nx, ny)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val (nx, ny) = toNorm(change.position)
                            pointerNorm = nx to ny
                            onAppendStroke(nx, ny)
                        },
                        onDragEnd = {
                            pointerNorm = null
                            onCommitStroke()
                        },
                        onDragCancel = {
                            pointerNorm = null
                            onCancelStroke()
                        }
                    )
                }
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val srcX = brush.cloneSourceX
            val srcY = brush.cloneSourceY
            if (brush.tool == EditBrushTool.CLONE_STAMP && srcX != null && srcY != null) {
                val sx = offX + (srcX / bitmap.width.coerceAtLeast(1)) * drawW
                val sy = offY + (srcY / bitmap.height.coerceAtLeast(1)) * drawH
                drawCircle(StudioColors.AccentAmber, radius = 10f, center = Offset(sx, sy), style = Stroke(2f))
                drawLine(StudioColors.AccentAmber, Offset(sx - 14f, sy), Offset(sx + 14f, sy), strokeWidth = 2f)
                drawLine(StudioColors.AccentAmber, Offset(sx, sy - 14f), Offset(sx, sy + 14f), strokeWidth = 2f)
            }
            pointerNorm?.let { (nx, ny) ->
                val cx = offX + nx * drawW
                val cy = offY + ny * drawH
                val rPx = (brush.sizePx * 0.5f / bitmap.width.coerceAtLeast(1)) * drawW
                drawCircle(
                    color = if (isLocked) StudioColors.AccentAmber else StudioColors.AccentCyan,
                    radius = rPx.coerceAtLeast(6f),
                    center = Offset(cx, cy),
                    style = Stroke(2f)
                )
            }
        }

        Surface(
            color = StudioColors.BgCharcoal.copy(alpha = 0.88f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, if (isLocked) StudioColors.AccentAmber else StudioColors.BorderSubtle),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            val msg = when {
                isLocked -> "LOCKED LAYER ($activeLayerName) — UNLOCK TO PAINT"
                brush.tool == EditBrushTool.CLONE_STAMP && brush.isPickingCloneSource ->
                    "TAP CANVAS TO SET CLONE SOURCE POINT"
                brush.tool == EditBrushTool.CLONE_STAMP ->
                    "CLONE STAMP ($activeLayerName • ${brush.sampleMode.label})"
                else -> "ERASER ($activeLayerName • Alpha Transparent)"
            }
            Text(
                text = msg,
                color = if (isLocked || brush.isPickingCloneSource) StudioColors.AccentAmber else StudioColors.AccentCyan,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun EditLayersAndBrushDrawer(
    state: StudioUiState,
    viewModel: StudioViewModel,
    showLayersSection: Boolean
) {
    var renamingLayer by remember { mutableStateOf<EditLayerUiItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    val brush = state.editBrushSettings

    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (brush.tool != EditBrushTool.NONE) {
                PrecisionSliderRow(
                    label = "Brush Size",
                    value = brush.sizePx,
                    valueRange = 4f..220f,
                    valueFormatter = { "${it.roundToInt()} px" },
                    onValueChange = { v -> viewModel.updateEditBrushSettings { it.copy(sizePx = v) } }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrecisionSliderRow(
                        label = "Hardness",
                        value = brush.hardness,
                        valueRange = 0f..1f,
                        onValueChange = { v -> viewModel.updateEditBrushSettings { it.copy(hardness = v) } },
                        modifier = Modifier.weight(1f)
                    )
                    PrecisionSliderRow(
                        label = "Opacity",
                        value = brush.opacity,
                        valueRange = 0.05f..1f,
                        onValueChange = { v -> viewModel.updateEditBrushSettings { it.copy(opacity = v) } },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Wrap Edges", color = StudioColors.TextPrimary, fontSize = 11.sp)
                    Switch(
                        checked = brush.wrapSeamless,
                        onCheckedChange = { w -> viewModel.updateEditBrushSettings { it.copy(wrapSeamless = w) } }
                    )
                    if (brush.tool == EditBrushTool.CLONE_STAMP) {
                        FilterChip(
                            selected = brush.isPickingCloneSource,
                            onClick = { viewModel.updateEditBrushSettings { it.copy(isPickingCloneSource = !it.isPickingCloneSource) } },
                            leadingIcon = { Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            label = {
                                Text(
                                    if (brush.isPickingCloneSource) "Tap Image…"
                                    else if (state.hasCloneSourceSelected) "Reselect Source"
                                    else "Pick Source",
                                    fontSize = 10.sp
                                )
                            },
                            modifier = Modifier.height(28.dp)
                        )
                        CloneSampleMode.entries.forEach { mode ->
                            FilterChip(
                                selected = brush.sampleMode == mode,
                                onClick = { viewModel.updateEditBrushSettings { it.copy(sampleMode = mode) } },
                                label = { Text(mode.label, fontSize = 10.sp) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
            }

            if (showLayersSection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Layer Stack", color = StudioColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.resetToImmutableOriginal() },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Reset Source", fontSize = 10.sp)
                        }
                        Button(
                            onClick = { viewModel.addEditLayer() },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Layer", color = StudioColors.BgCharcoal, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                state.editLayers.asReversed().forEach { layer ->
                    Surface(
                        color = if (layer.isActive) StudioColors.SurfaceElevated else StudioColors.BgCharcoal.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            when {
                                layer.isActive && layer.locked -> StudioColors.AccentAmber
                                layer.isActive -> StudioColors.AccentCyan
                                else -> StudioColors.BorderSubtle
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectEditLayer(layer.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.toggleEditLayerVisibility(layer.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle visibility",
                                    tint = if (layer.visible) StudioColors.AccentCyan else StudioColors.TextMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.toggleEditLayerLock(layer.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = "Toggle layer lock",
                                    tint = if (layer.locked) StudioColors.AccentAmber else StudioColors.TextMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = layer.name,
                                color = if (layer.visible) StudioColors.TextPrimary else StudioColors.TextMuted,
                                fontSize = 11.sp,
                                fontWeight = if (layer.isActive) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { renamingLayer = layer; renameText = layer.name },
                                enabled = !layer.locked,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Rename", tint = StudioColors.TextMuted, modifier = Modifier.size(14.dp))
                            }
                            IconButton(
                                onClick = { viewModel.duplicateEditLayer(layer.id) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", tint = StudioColors.TextMuted, modifier = Modifier.size(14.dp))
                            }
                            IconButton(
                                onClick = { viewModel.moveEditLayer(layer.id, 1) },
                                enabled = !layer.locked,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = StudioColors.TextMuted, modifier = Modifier.size(14.dp))
                            }
                            IconButton(
                                onClick = { viewModel.moveEditLayer(layer.id, -1) },
                                enabled = !layer.locked,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = StudioColors.TextMuted, modifier = Modifier.size(14.dp))
                            }
                            IconButton(
                                onClick = { viewModel.deleteEditLayer(layer.id) },
                                enabled = !layer.locked && state.editLayers.size > 1,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StudioColors.TextMuted, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    renamingLayer?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingLayer = null },
            containerColor = StudioColors.SurfaceGraphite,
            title = { Text("Rename Layer", color = StudioColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Layer Name") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameEditLayer(target.id, renameText)
                        renamingLayer = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan)
                ) {
                    Text("Save", color = StudioColors.BgCharcoal, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingLayer = null }) {
                    Text("Cancel", color = StudioColors.TextMuted)
                }
            }
        )
    }
}

