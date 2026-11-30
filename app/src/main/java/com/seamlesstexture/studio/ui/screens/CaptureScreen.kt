package com.seamlesstexture.studio.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.seamlesstexture.studio.camera.CameraXManager
import com.seamlesstexture.studio.gl.SeamlessPreviewRenderer
import com.seamlesstexture.studio.model.CaptureQuality
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.FlashPreference
import com.seamlesstexture.studio.ui.components.AspectRatioSelectorStrip
import com.seamlesstexture.studio.ui.components.ImageTransformControlsPanel
import com.seamlesstexture.studio.ui.components.InspectionControlsBar
import com.seamlesstexture.studio.ui.components.PrecisionSliderRow
import com.seamlesstexture.studio.ui.components.SeamlessEnginePanel
import com.seamlesstexture.studio.ui.components.SeamlessStageView
import com.seamlesstexture.studio.ui.theme.StudioColors
import com.seamlesstexture.studio.viewmodel.StudioUiState
import com.seamlesstexture.studio.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun CaptureScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var sourceAspectRatio by remember { mutableFloatStateOf(4f / 3f) }
    var liveZoomRatio by remember { mutableFloatStateOf(1.0f) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val cameraManager = remember { CameraXManager(context) }
    var pendingSurfaceTexture by remember { mutableStateOf<android.graphics.SurfaceTexture?>(null) }

    LaunchedEffect(hasCameraPermission, pendingSurfaceTexture, state.cameraSettings.quality) {
        val st = pendingSurfaceTexture
        if (hasCameraPermission && st != null) {
            cameraManager.bindToLifecycle(
                lifecycleOwner = lifecycleOwner,
                surfaceTexture = st,
                quality = state.cameraSettings.quality,
                flashPreference = state.cameraSettings.flash,
                onPreviewSizeKnown = { w, h ->
                    if (h > 0) sourceAspectRatio = w.toFloat() / h.toFloat()
                    viewModel.setHasFlashUnit(cameraManager.hasFlashUnit)
                },
                onError = { msg -> cameraError = msg }
            )
        }
    }

    LaunchedEffect(state.cameraSettings.flash) {
        cameraManager.updateFlashMode(state.cameraSettings.flash)
    }

    DisposableEffect(Unit) {
        onDispose { cameraManager.release() }
    }

    fun triggerFullResCaptureForReview() {
        scope.launch {
            val countdown = state.cameraSettings.countdownSeconds
            if (countdown > 0) {
                for (sec in countdown downTo 1) {
                    viewModel.updateCountdown(sec)
                    delay(1000L)
                }
                viewModel.updateCountdown(0)
            }
            val outFile = File(context.cacheDir, "capture_fullres_${System.currentTimeMillis()}.jpg")
            cameraManager.captureFullResolution(
                outputFile = outFile,
                onSuccess = { saved -> viewModel.stageCapturedFileForReview(saved) },
                onFailure = { err -> cameraError = err }
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!hasCameraPermission) {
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
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = StudioColors.AccentCyan,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Camera Access Required",
                        color = StudioColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Seamless Texture Studio uses the rear camera to render a live 3×3 repeating surface preview and capture full-resolution textures.",
                        color = StudioColors.TextMuted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan)
                    ) {
                        Text("Grant Camera Permission", color = StudioColors.BgCharcoal, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            return
        }

        // Live 3x3 Estimate / Staged Capture / Inspection Tiled OpenGL ES 2.0 Preview Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val showingStagedBitmap = state.isAwaitingCaptureConfirmation && state.pendingCapturePreviewBitmap != null
            val renderConfig = SeamlessPreviewRenderer.RenderConfig(
                useLiveCamera = !showingStagedBitmap,
                bypassSeamless = false,
                cropSpec = CropSpec(aspectRatio = state.cameraSettings.aspectRatio),
                seamlessParams = state.seamlessParams,
                pauseInspect = state.pauseInspect,
                surroundingOpacity = state.cameraSettings.surroundingTileOpacity,
                showTileBoundaries = state.cameraSettings.showTileBoundaries,
                borderWidthPx = state.cameraSettings.borderWidthPx,
                borderOpacity = state.cameraSettings.borderOpacity,
                mirrorX = state.cameraSettings.mirrorX,
                mirrorY = state.cameraSettings.mirrorY,
                transformSpec = state.captureTransformSpec,
                beforeAfterSplit = state.beforeAfterSplit,
                sourceAspectRatio = if (showingStagedBitmap) state.pendingCaptureAspectRatio else sourceAspectRatio
            )

            SeamlessStageView(
                renderConfig = renderConfig,
                staticBitmap = if (showingStagedBitmap) state.pendingCapturePreviewBitmap else null,
                touchToCaptureEnabled = state.cameraSettings.touchToCapture && !state.isAwaitingCaptureConfirmation,
                onSurfaceTextureReady = { st -> pendingSurfaceTexture = st },
                onTouchToCapture = { triggerFullResCaptureForReview() },
                onLiveCameraPinchZoom = { zoomFactor ->
                    liveZoomRatio = cameraManager.adjustZoomByFactor(zoomFactor)
                },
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

            // Top stage overlay badges + Capture Options button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = StudioColors.BgCharcoal.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, StudioColors.BorderSubtle)
                ) {
                    val zoomLabel = if (!showingStagedBitmap && liveZoomRatio > 1.04f) {
                        " • ${String.format(Locale.US, "%.1fx", liveZoomRatio)}"
                    } else {
                        ""
                    }
                    val hasLiveFilter = state.seamlessParams.seamBlendLevel > 0 ||
                        state.seamlessParams.curlIntensity > 0.01f ||
                        state.seamlessParams.noiseAmount > 0.01f
                    val xformLabel = if (!state.captureTransformSpec.isIdentity) {
                        " • ${String.format(Locale.US, "%+.0f° %.2fx", state.captureTransformSpec.rotationDegrees, state.captureTransformSpec.scale)}"
                    } else {
                        ""
                    }
                    val badgeText = when {
                        state.pauseInspect.isInspectionEnabled ->
                            "INSPECT ${state.pauseInspect.repetitionCount}×${state.pauseInspect.repetitionCount}$xformLabel"
                        state.isAwaitingCaptureConfirmation ->
                            "CAPTURED • REVIEW 3×3$xformLabel"
                        state.pauseInspect.isCameraPaused -> "PAUSED ${state.pauseInspect.repetitionCount}×${state.pauseInspect.repetitionCount}$xformLabel"
                        hasLiveFilter -> "LIVE 3×3 EST • ${state.cameraSettings.aspectRatio.label}$zoomLabel$xformLabel"
                        else -> "LIVE 3×3 • ${state.cameraSettings.aspectRatio.label}$zoomLabel$xformLabel"
                    }
                    Text(
                        text = badgeText,
                        color = if (state.pauseInspect.isInspectionEnabled || state.pauseInspect.isCameraPaused || state.isAwaitingCaptureConfirmation) {
                            StudioColors.AccentAmber
                        } else {
                            StudioColors.AccentCyan
                        },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    color = StudioColors.BgCharcoal.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { viewModel.toggleCameraSettingsDialog(true) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Capture Options",
                            tint = StudioColors.AccentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Options",
                            color = StudioColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (state.countdownRemaining > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StudioColors.BgCharcoal.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${state.countdownRemaining}",
                        color = StudioColors.AccentCyan,
                        fontSize = 54.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            cameraError?.let { err ->
                Surface(
                    color = StudioColors.DangerRed.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp)
                ) {
                    Text(
                        text = err,
                        color = StudioColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Pause / Inspection Controls
        InspectionControlsBar(
            pauseInspect = state.pauseInspect,
            onTogglePause = {
                if (state.isAwaitingCaptureConfirmation) {
                    viewModel.retakePendingCapture()
                } else if (state.pauseInspect.isCameraPaused) {
                    viewModel.resumeLiveCamera()
                } else {
                    viewModel.pauseCameraAndPreserveFrame { tempFile ->
                        cameraManager.captureFullResolution(
                            outputFile = tempFile,
                            onSuccess = { saved -> viewModel.onPausedFullResCaptured(saved) },
                            onFailure = {}
                        )
                    }
                }
            },
            onToggleInspection = { enabled ->
                if (enabled && !state.pauseInspect.isCameraPaused) {
                    viewModel.pauseCameraAndPreserveFrame { tempFile ->
                        cameraManager.captureFullResolution(
                            outputFile = tempFile,
                            onSuccess = { saved -> viewModel.onPausedFullResCaptured(saved) },
                            onFailure = {}
                        )
                    }
                }
                viewModel.setInspectionEnabled(enabled)
            },
            onSelectRepetition = { viewModel.setInspectionRepetitionCount(it) },
            onZoomStep = { delta -> viewModel.adjustInspectionZoom(delta) },
            onFitGrid = { viewModel.fitInspectionGrid() },
            onResetView = { viewModel.resetInspectionView() },
            onUseFrozenFrame = {
                if (state.isAwaitingCaptureConfirmation) {
                    viewModel.confirmPendingCaptureToPbr()
                } else {
                    viewModel.usePausedFrameIfAvailable {
                        triggerFullResCaptureForReview()
                    }
                }
            },
            useFrameLabel = if (state.isAwaitingCaptureConfirmation) "Proceed to PBR" else "Use Frame"
        )

        // Aspect Ratio Strip (hidden in expanded inspection so inspection controls stay clean)
        if (!state.pauseInspect.isInspectionEnabled) {
            AspectRatioSelectorStrip(
                selected = state.cameraSettings.aspectRatio,
                onSelect = { viewModel.setCaptureAspectRatio(it) }
            )
        }

        // Collapsible Image Transform & Seamless Engine Panels (bounded scrollable when expanded)
        val anyPanelExpanded = state.isCaptureTransformPanelExpanded || state.isSeamlessPanelExpanded
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (anyPanelExpanded) Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())
                    else Modifier
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ImageTransformControlsPanel(
                transformSpec = state.captureTransformSpec,
                collapsible = true,
                expanded = state.isCaptureTransformPanelExpanded,
                onToggleExpanded = { viewModel.toggleCaptureTransformPanel() },
                onUpdateTransform = { viewModel.updateCaptureTransform(it) },
                onRotate90 = { delta -> viewModel.rotateCapture90(delta) },
                onResetTransform = { viewModel.resetCaptureTransform() },
                title = "Image Transform"
            )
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

        // Dedicated Bottom Action: Shutter Button OR Two-Step Capture Confirmation
        if (state.isAwaitingCaptureConfirmation) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { viewModel.retakePendingCapture() },
                    enabled = !state.isBusy,
                    border = BorderStroke(1.dp, StudioColors.AccentAmber),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = StudioColors.AccentAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retake", color = StudioColors.AccentAmber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { viewModel.confirmPendingCaptureToPbr() },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                    modifier = Modifier.weight(1.4f).height(46.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Proceed to PBR", color = StudioColors.BgCharcoal, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .border(3.dp, StudioColors.AccentCyan, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(StudioColors.TextPrimary)
                        .clickable(enabled = !state.isBusy) {
                            if (state.pauseInspect.isCameraPaused) {
                                viewModel.usePausedFrameIfAvailable { triggerFullResCaptureForReview() }
                            } else {
                                triggerFullResCaptureForReview()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Capture Texture for Review",
                        tint = StudioColors.BgCharcoal,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }

    if (state.showCameraSettingsDialog) {
        CameraSettingsDialog(
            state = state,
            onDismiss = { viewModel.toggleCameraSettingsDialog(false) },
            onResetZoom = {
                cameraManager.resetZoom()
                liveZoomRatio = 1.0f
            },
            viewModel = viewModel
        )
    }
}

@Composable
private fun CameraSettingsDialog(
    state: StudioUiState,
    onDismiss: () -> Unit,
    onResetZoom: () -> Unit,
    viewModel: StudioViewModel
) {
    val cfg = state.cameraSettings
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.SurfaceGraphite,
        title = { Text("Capture Options", color = StudioColors.TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("3×3 Grid & Orientation", color = StudioColors.AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                PrecisionSliderRow(
                    label = "3×3 Border Width",
                    value = cfg.borderWidthPx,
                    valueRange = 0f..12f,
                    valueFormatter = { v ->
                        if (v <= 0.05f) "Off (0 px)" else "${String.format(Locale.US, "%.1f", v)} px"
                    },
                    onValueChange = { w ->
                        viewModel.updateCameraSettings { it.copy(borderWidthPx = if (w < 0.25f) 0f else w) }
                    },
                    onReset = { viewModel.updateCameraSettings { it.copy(borderWidthPx = 1.5f) } }
                )

                if (cfg.showTileBoundaries) {
                    PrecisionSliderRow(
                        label = "Border Opacity",
                        value = cfg.borderOpacity,
                        valueRange = 0.1f..1.0f,
                        onValueChange = { a -> viewModel.updateCameraSettings { it.copy(borderOpacity = a) } },
                        onReset = { viewModel.updateCameraSettings { it.copy(borderOpacity = 0.55f) } }
                    )
                }

                PrecisionSliderRow(
                    label = "Surrounding Grid Brightness",
                    value = cfg.surroundingTileOpacity,
                    valueRange = 0.15f..1.0f,
                    onValueChange = { v -> viewModel.updateCameraSettings { it.copy(surroundingTileOpacity = v) } },
                    onReset = { viewModel.updateCameraSettings { it.copy(surroundingTileOpacity = 0.62f) } }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Mirror X (Flip Horizontal)", color = StudioColors.TextPrimary, fontSize = 12.sp)
                    Switch(
                        checked = cfg.mirrorX,
                        onCheckedChange = { mx -> viewModel.updateCameraSettings { it.copy(mirrorX = mx) } }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Mirror Y (Flip Vertical)", color = StudioColors.TextPrimary, fontSize = 12.sp)
                    Switch(
                        checked = cfg.mirrorY,
                        onCheckedChange = { my -> viewModel.updateCameraSettings { it.copy(mirrorY = my) } }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Touch-to-Capture", color = StudioColors.TextPrimary, fontSize = 12.sp)
                        Text("Tap central tile to capture for review", color = StudioColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = cfg.touchToCapture,
                        onCheckedChange = { enabled ->
                            viewModel.updateCameraSettings { it.copy(touchToCapture = enabled) }
                        }
                    )
                }

                Text("Capture Quality", color = StudioColors.TextPrimary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CaptureQuality.entries.forEach { q ->
                        FilterChip(
                            selected = cfg.quality == q,
                            onClick = { viewModel.updateCameraSettings { it.copy(quality = q) } },
                            label = { Text(q.label, fontSize = 11.sp) }
                        )
                    }
                }

                if (state.hasFlashUnit) {
                    Text("Flash", color = StudioColors.TextPrimary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlashPreference.entries.forEach { f ->
                            FilterChip(
                                selected = cfg.flash == f,
                                onClick = { viewModel.updateCameraSettings { it.copy(flash = f) } },
                                label = { Text(f.label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                Text("Countdown Timer", color = StudioColors.TextPrimary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 3, 5).forEach { sec ->
                        FilterChip(
                            selected = cfg.countdownSeconds == sec,
                            onClick = { viewModel.updateCameraSettings { it.copy(countdownSeconds = sec) } },
                            label = { Text(if (sec == 0) "Off" else "${sec}s", fontSize = 11.sp) }
                        )
                    }
                }

                Text("Aspect Ratio", color = StudioColors.TextPrimary, fontSize = 12.sp)
                AspectRatioSelectorStrip(
                    selected = cfg.aspectRatio,
                    onSelect = { ratio -> viewModel.setCaptureAspectRatio(ratio) }
                )

                OutlinedButton(
                    onClick = onResetZoom,
                    modifier = Modifier.fillMaxWidth().height(34.dp)
                ) {
                    Text("Reset Camera Pinch Zoom (1.0×)", fontSize = 11.sp, color = StudioColors.TextPrimary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = StudioColors.AccentCyan)
            }
        }
    )
}
