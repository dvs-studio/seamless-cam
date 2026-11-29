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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seamlesstexture.studio.gl.SeamlessPreviewRenderer
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.processing.core.CropEngine
import com.seamlesstexture.studio.ui.components.AspectRatioSelectorStrip
import com.seamlesstexture.studio.ui.components.InspectionControlsBar
import com.seamlesstexture.studio.ui.components.PrecisionSliderRow
import com.seamlesstexture.studio.ui.components.SeamlessEnginePanel
import com.seamlesstexture.studio.ui.components.SeamlessStageView
import com.seamlesstexture.studio.ui.theme.StudioColors
import com.seamlesstexture.studio.viewmodel.StudioUiState
import com.seamlesstexture.studio.viewmodel.StudioViewModel

@Composable
fun EditScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showTiledCropPreview by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importPhotoFromUri(uri)
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importPhotoFromUri(uri)
    }

    fun launchImport() {
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
            documentPickerLauncher.launch(arrayOf("image/*"))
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
                        text = "Select an existing photograph to crop non-destructively, inspect 3×3 or expanded repetitions, eliminate seams, and generate PBR maps.",
                        color = StudioColors.TextMuted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { launchImport() },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Photo Picker", color = StudioColors.BgCharcoal, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { documentPickerLauncher.launch(arrayOf("image/*")) },
                            border = BorderStroke(1.dp, StudioColors.BorderSubtle)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = StudioColors.TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Browse Files", color = StudioColors.TextPrimary)
                        }
                    }
                }
            }
            return
        }

        val sourceBmp = state.editSourcePreviewBitmap

        if (state.isEditingCrop) {
            // Dedicated Non-Destructive Crop Interface
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Crop & Frame (${state.editCropSpec.aspectRatio.label})",
                    color = StudioColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.GridOn, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(16.dp))
                    Text("3×3 Preview", color = StudioColors.TextMuted, fontSize = 11.sp)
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
                        cropSpec = state.editCropSpec,
                        seamlessParams = state.seamlessParams,
                        pauseInspect = PauseInspectState(isCameraPaused = true, isInspectionEnabled = false),
                        surroundingOpacity = state.cameraSettings.surroundingTileOpacity,
                        showTileBoundaries = state.cameraSettings.showTileBoundaries,
                        borderWidthPx = state.cameraSettings.borderWidthPx,
                        borderOpacity = state.cameraSettings.borderOpacity,
                        beforeAfterSplit = 1.0f,
                        sourceAspectRatio = state.editSourceAspectRatio
                    )
                    SeamlessStageView(
                        renderConfig = cropPreviewCfg,
                        staticBitmap = sourceBmp,
                        touchToCaptureEnabled = false,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CropOverlayStage(
                        bitmap = sourceBmp,
                        cropSpec = state.editCropSpec,
                        onTransform = { zoomDelta, panDx, panDy ->
                            viewModel.updateEditCrop { spec ->
                                spec.copy(
                                    zoom = spec.zoom * zoomDelta,
                                    panX = spec.panX - panDx,
                                    panY = spec.panY - panDy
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
                        valueFormatter = { String.format(java.util.Locale.US, "%.2fx", it) },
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.resetEditCrop() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { viewModel.returnToOriginalCrop() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Original", fontSize = 12.sp)
                }
                Button(
                    onClick = { viewModel.confirmEditCrop() },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Confirm", color = StudioColors.BgCharcoal, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
        } else {
            // Post-Crop Shared Seamless Processing & Inspection Workspace
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.reopenEditCrop() },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Re-Crop", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { launchImport() },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Replace", fontSize = 11.sp)
                    }
                }

                Button(
                    onClick = { viewModel.sendEditTextureToPbrStudio() },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("To PBR Studio", color = StudioColors.BgCharcoal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val renderConfig = SeamlessPreviewRenderer.RenderConfig(
                    useLiveCamera = false,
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
                    staticBitmap = sourceBmp,
                    touchToCaptureEnabled = false,
                    onInspectionTransform = { zoomDelta, panDx, panDy ->
                        viewModel.setInspectionZoomAndPan(
                            zoom = state.pauseInspect.zoom * zoomDelta,
                            panX = state.pauseInspect.panX + panDx,
                            panY = state.pauseInspect.panY + panDy
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    color = StudioColors.BgCharcoal.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = if (state.pauseInspect.isInspectionEnabled) {
                            "INSPECT ${state.pauseInspect.repetitionCount}×${state.pauseInspect.repetitionCount}"
                        } else {
                            "EDIT 3×3 • ${state.editCropSpec.aspectRatio.label}"
                        },
                        color = if (state.pauseInspect.isInspectionEnabled) StudioColors.AccentAmber else StudioColors.AccentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            InspectionControlsBar(
                pauseInspect = state.pauseInspect,
                onTogglePause = {
                    if (state.pauseInspect.isCameraPaused) {
                        viewModel.setInspectionEnabled(false)
                    } else {
                        viewModel.pauseCameraAndPreserveFrame()
                    }
                },
                onToggleInspection = { enabled -> viewModel.setInspectionEnabled(enabled) },
                onSelectRepetition = { viewModel.setInspectionRepetitionCount(it) },
                onZoomStep = { delta -> viewModel.adjustInspectionZoom(delta) },
                onResetView = { viewModel.resetInspectionView() },
                onUseFrozenFrame = { viewModel.sendEditTextureToPbrStudio() },
                useFrameLabel = "Create PBR"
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
}

@Composable
private fun CropOverlayStage(
    bitmap: Bitmap,
    cropSpec: com.seamlesstexture.studio.model.CropSpec,
    onTransform: (zoomDelta: Float, panDx: Float, panDy: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.BgCharcoal)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    onTransform(
                        zoom,
                        pan.x / size.width.toFloat().coerceAtLeast(1f) * 2f,
                        pan.y / size.height.toFloat().coerceAtLeast(1f) * 2f
                    )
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

            // Dimmed outer crop regions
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

            // Active Crop Frame
            drawRect(
                color = StudioColors.AccentCyan,
                topLeft = Offset(cropLeft, cropTop),
                size = Size(cropW, cropH),
                style = Stroke(width = 3f)
            )
        }
    }
}
