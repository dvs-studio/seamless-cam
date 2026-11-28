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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.seamlesstexture.studio.model.AspectRatioOption
import com.seamlesstexture.studio.model.CaptureQuality
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.FlashPreference
import com.seamlesstexture.studio.ui.components.AspectRatioSelectorStrip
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

    fun triggerFullResCapture() {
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
                onSuccess = { saved -> viewModel.processFullResolutionCaptureFile(saved) },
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

        // Live 3x3 / Inspection Tiled OpenGL ES 2.0 Preview Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val renderConfig = SeamlessPreviewRenderer.RenderConfig(
                useLiveCamera = true,
                cropSpec = CropSpec(aspectRatio = state.cameraSettings.aspectRatio),
                seamlessParams = state.seamlessParams,
                pauseInspect = state.pauseInspect,
                surroundingOpacity = state.cameraSettings.surroundingTileOpacity,
                showTileBoundaries = state.cameraSettings.showTileBoundaries,
                beforeAfterSplit = state.beforeAfterSplit,
                sourceAspectRatio = sourceAspectRatio
            )

            SeamlessStageView(
                renderConfig = renderConfig,
                staticBitmap = null,
                touchToCaptureEnabled = state.cameraSettings.touchToCapture,
                onSurfaceTextureReady = { st -> pendingSurfaceTexture = st },
                onTouchToCapture = { triggerFullResCapture() },
                onInspectionTransform = { zoomDelta, panDx, panDy ->
                    viewModel.setInspectionZoomAndPan(
                        zoom = state.pauseInspect.zoom * zoomDelta,
                        panX = state.pauseInspect.panX + panDx,
                        panY = state.pauseInspect.panY + panDy
                    )
                },
                modifier = Modifier.fillMaxSize()
            )

            // Top stage overlay badges + Camera Settings button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = StudioColors.BgCharcoal.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, StudioColors.BorderSubtle)
                ) {
                    val badgeText = when {
                        state.pauseInspect.isInspectionEnabled ->
                            "INSPECT ${state.pauseInspect.repetitionCount}×${state.pauseInspect.repetitionCount}"
                        state.pauseInspect.isCameraPaused -> "PAUSED 3×3"
                        else -> "LIVE 3×3 • ${state.cameraSettings.aspectRatio.label}"
                    }
                    Text(
                        text = badgeText,
                        color = if (state.pauseInspect.isInspectionEnabled || state.pauseInspect.isCameraPaused) {
                            StudioColors.AccentAmber
                        } else {
                            StudioColors.AccentCyan
                        },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.toggleCameraSettingsDialog(true) },
                    modifier = Modifier
                        .size(34.dp)
                        .background(StudioColors.BgCharcoal.copy(alpha = 0.8f), CircleShape)
                        .border(1.dp, StudioColors.BorderSubtle, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Camera Settings",
                        tint = StudioColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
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
                if (state.pauseInspect.isCameraPaused) {
                    viewModel.resumeLiveCamera()
                } else {
                    viewModel.pauseCameraAndPreserveFrame { tempFile ->
                        cameraManager.captureFullResolution(
                            outputFile = tempFile,
                            onSuccess = { saved -> viewModel.onPausedFullResCaptured(saved) },
                            onFailure = { /* Fallback capture available on Use Frame */ }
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
            onResetView = { viewModel.resetInspectionView() },
            onUseFrozenFrame = {
                viewModel.usePausedFrameIfAvailable {
                    triggerFullResCapture()
                }
            },
            useFrameLabel = "Use Frame"
        )

        // Aspect Ratio Strip (hidden in expanded inspection so inspection controls stay clean)
        if (!state.pauseInspect.isInspectionEnabled) {
            AspectRatioSelectorStrip(
                selected = state.cameraSettings.aspectRatio,
                onSelect = { viewModel.setCaptureAspectRatio(it) }
            )
        }

        // Collapsible Seamless Engine Panel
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

        // Dedicated Bottom-Centre Shutter Button (always accessible)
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
                            viewModel.usePausedFrameIfAvailable { triggerFullResCapture() }
                        } else {
                            triggerFullResCapture()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = "Capture Full-Resolution Texture",
                    tint = StudioColors.BgCharcoal,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }

    if (state.showCameraSettingsDialog) {
        CameraSettingsDialog(
            state = state,
            onDismiss = { viewModel.toggleCameraSettingsDialog(false) },
            viewModel = viewModel
        )
    }
}

@Composable
private fun CameraSettingsDialog(
    state: StudioUiState,
    onDismiss: () -> Unit,
    viewModel: StudioViewModel
) {
    val cfg = state.cameraSettings
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.SurfaceGraphite,
        title = { Text("Camera Settings", color = StudioColors.TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Touch-to-Capture", color = StudioColors.TextPrimary, fontSize = 13.sp)
                        Text("Tap central tile to shoot (Off by default)", color = StudioColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = cfg.touchToCapture,
                        onCheckedChange = { enabled ->
                            viewModel.updateCameraSettings { it.copy(touchToCapture = enabled) }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Tile Boundaries", color = StudioColors.TextPrimary, fontSize = 13.sp)
                    Switch(
                        checked = cfg.showTileBoundaries,
                        onCheckedChange = { show ->
                            viewModel.updateCameraSettings { it.copy(showTileBoundaries = show) }
                        }
                    )
                }

                PrecisionSliderRow(
                    label = "Surrounding Tile Visibility",
                    value = cfg.surroundingTileOpacity,
                    valueRange = 0.15f..0.85f,
                    onValueChange = { v -> viewModel.updateCameraSettings { it.copy(surroundingTileOpacity = v) } }
                )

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
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = StudioColors.AccentCyan)
            }
        }
    )
}
