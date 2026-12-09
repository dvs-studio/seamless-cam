package com.seamlesstexture.studio.ui.components

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.seamlesstexture.studio.gl.SeamlessPreviewRenderer
import com.seamlesstexture.studio.model.AspectRatioOption
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.model.SeamlessParams
import com.seamlesstexture.studio.model.SeamAlgorithm
import com.seamlesstexture.studio.model.TransformFillPolicy
import com.seamlesstexture.studio.ui.theme.StudioColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SeamlessStageView(
    renderConfig: SeamlessPreviewRenderer.RenderConfig,
    staticBitmap: Bitmap?,
    touchToCaptureEnabled: Boolean,
    staticBeforeBitmap: Bitmap? = null,
    onSurfaceTextureReady: (SurfaceTexture) -> Unit = {},
    onTouchToCapture: () -> Unit = {},
    onLiveCameraPinchZoom: (zoomFactor: Float) -> Unit = {},
    onInspectionTransform: (zoomDelta: Float, panDeltaX: Float, panDeltaY: Float, viewportAspect: Float) -> Unit = { _, _, _, _ -> },
    onViewportAspectChanged: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentConfig by rememberUpdatedState(renderConfig)
    val currentTouchCapture by rememberUpdatedState(touchToCaptureEnabled)
    val currentOnCapture by rememberUpdatedState(onTouchToCapture)
    val currentOnLiveZoom by rememberUpdatedState(onLiveCameraPinchZoom)
    val currentOnTransform by rememberUpdatedState(onInspectionTransform)
    val currentOnViewportAspect by rememberUpdatedState(onViewportAspectChanged)

    val lifecycleOwner = LocalLifecycleOwner.current
    var glSurfaceView by remember { mutableStateOf<GLSurfaceView?>(null) }
    var stageAspect by remember { mutableFloatStateOf(1.0f) }

    val renderer = remember {
        SeamlessPreviewRenderer(onSurfaceTextureReady = onSurfaceTextureReady)
    }

    LaunchedEffect(renderConfig) {
        renderer.updateConfig(renderConfig)
    }

    LaunchedEffect(staticBitmap) {
        renderer.setStaticBitmap(staticBitmap)
    }

    LaunchedEffect(staticBeforeBitmap) {
        renderer.setStaticBeforeBitmap(staticBeforeBitmap)
    }

    DisposableEffect(lifecycleOwner, glSurfaceView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView?.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceView?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose { renderer.release() }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.BgCharcoal)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(8.dp))
            .onSizeChanged { intSize ->
                if (intSize.width > 0 && intSize.height > 0) {
                    val aspect = intSize.width.toFloat() / intSize.height.toFloat()
                    stageAspect = aspect
                    currentOnViewportAspect(aspect)
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(2)
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    glSurfaceView = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val pausedOrInspecting = currentConfig.pauseInspect.isInspectionEnabled ||
                            currentConfig.pauseInspect.isCameraPaused
                        if (pausedOrInspecting) {
                            currentOnTransform(
                                zoom,
                                pan.x / size.width.toFloat().coerceAtLeast(1f),
                                -pan.y / size.height.toFloat().coerceAtLeast(1f),
                                stageAspect
                            )
                        } else if (currentConfig.useLiveCamera && zoom != 1f) {
                            currentOnLiveZoom(zoom)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        if (currentTouchCapture &&
                            !currentConfig.pauseInspect.isInspectionEnabled &&
                            !currentConfig.pauseInspect.isCameraPaused
                        ) {
                            val nx = offset.x / size.width.toFloat().coerceAtLeast(1f)
                            val ny = offset.y / size.height.toFloat().coerceAtLeast(1f)
                            if (nx in 0.15f..0.85f && ny in 0.15f..0.85f) {
                                currentOnCapture()
                            }
                        }
                    }
                }
        )
    }
}

@Composable
fun PrecisionSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueFormatter: (Float) -> String = { String.format(Locale.US, "%.2f", it) },
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = StudioColors.TextPrimary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = valueFormatter(value),
                    color = StudioColors.AccentCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                if (onReset != null) {
                    IconButton(
                        onClick = onReset,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset $label",
                            tint = StudioColors.TextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = StudioColors.AccentCyan,
                activeTrackColor = StudioColors.AccentCyan,
                inactiveTrackColor = StudioColors.BorderSubtle
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        )
    }
}

@Composable
fun AspectRatioSelectorStrip(
    selected: AspectRatioOption,
    onSelect: (AspectRatioOption) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AspectRatioOption.entries.forEach { ratio ->
            val isSelected = ratio == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(ratio) },
                label = {
                    Text(
                        text = ratio.label,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                    selectedLabelColor = StudioColors.AccentCyan,
                    containerColor = StudioColors.SurfaceElevated,
                    labelColor = StudioColors.TextMuted
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = StudioColors.BorderSubtle,
                    selectedBorderColor = StudioColors.AccentCyan
                )
            )
        }
    }
}

@Composable
fun InspectionControlsBar(
    pauseInspect: PauseInspectState,
    onTogglePause: () -> Unit,
    onToggleInspection: (Boolean) -> Unit,
    onSelectRepetition: (Int) -> Unit,
    onZoomStep: (Float) -> Unit,
    onFitGrid: () -> Unit,
    onResetView: () -> Unit,
    onUseFrozenFrame: () -> Unit,
    useFrameLabel: String = "Use Frame",
    useFrameEnabled: Boolean = true,
    showPauseButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    val showZoomToolbar = pauseInspect.isCameraPaused || pauseInspect.isInspectionEnabled
    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp,
            if (pauseInspect.isInspectionEnabled) StudioColors.AccentAmber else StudioColors.BorderSubtle
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showPauseButton) {
                        OutlinedButton(
                            onClick = onTogglePause,
                            border = BorderStroke(
                                1.dp,
                                if (pauseInspect.isCameraPaused) StudioColors.AccentAmber else StudioColors.AccentCyan
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(
                                imageVector = if (pauseInspect.isCameraPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null,
                                tint = if (pauseInspect.isCameraPaused) StudioColors.AccentAmber else StudioColors.AccentCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (pauseInspect.isCameraPaused) "Resume" else "Pause",
                                fontSize = 12.sp,
                                color = StudioColors.TextPrimary
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onToggleInspection(!pauseInspect.isInspectionEnabled) }
                            .padding(end = 6.dp)
                    ) {
                        Checkbox(
                            checked = pauseInspect.isInspectionEnabled,
                            onCheckedChange = onToggleInspection,
                            colors = CheckboxDefaults.colors(
                                checkedColor = StudioColors.AccentAmber,
                                checkmarkColor = StudioColors.BgCharcoal,
                                uncheckedColor = StudioColors.TextMuted
                            ),
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Inspect",
                            fontSize = 12.sp,
                            color = if (pauseInspect.isInspectionEnabled) StudioColors.AccentAmber else StudioColors.TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (pauseInspect.isCameraPaused || pauseInspect.isInspectionEnabled) {
                    Button(
                        onClick = onUseFrozenFrame,
                        enabled = useFrameEnabled,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = StudioColors.BgCharcoal,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = useFrameLabel,
                            fontSize = 12.sp,
                            color = StudioColors.BgCharcoal,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showZoomToolbar) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${pauseInspect.repetitionCount}×${pauseInspect.repetitionCount} Grid • ${(pauseInspect.zoom * 100f).roundToInt()}%",
                            color = if (pauseInspect.isInspectionEnabled) StudioColors.AccentAmber else StudioColors.AccentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onZoomStep(-0.18f) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Remove, contentDescription = "Zoom out", tint = StudioColors.TextPrimary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onZoomStep(0.18f) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Add, contentDescription = "Zoom in", tint = StudioColors.TextPrimary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = onFitGrid, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.FitScreen, contentDescription = "Fit Grid", tint = StudioColors.AccentCyan, modifier = Modifier.size(16.dp))
                            }
                            TextButton(
                                onClick = onResetView,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("Reset", fontSize = 11.sp, color = StudioColors.TextMuted)
                            }
                            if (pauseInspect.isInspectionEnabled) {
                                TextButton(
                                    onClick = { onToggleInspection(false) },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("Exit", fontSize = 11.sp, color = StudioColors.AccentCyan)
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = pauseInspect.isInspectionEnabled || pauseInspect.zoom < 0.99f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PauseInspectState.AVAILABLE_REPETITIONS.forEach { count ->
                                val selected = pauseInspect.repetitionCount == count
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectRepetition(count) },
                                    label = {
                                        Text("${count}×$count", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StudioColors.AccentAmber.copy(alpha = 0.22f),
                                        selectedLabelColor = StudioColors.AccentAmber,
                                        containerColor = StudioColors.SurfaceElevated,
                                        labelColor = StudioColors.TextMuted
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SeamlessEnginePanel(
    params: SeamlessParams,
    expanded: Boolean,
    beforeAfterSplit: Float,
    showBlendLevelDialog: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateParams: ((SeamlessParams) -> SeamlessParams) -> Unit,
    onRandomiseSeed: () -> Unit,
    onToggleSeedLock: () -> Unit,
    onReset: () -> Unit,
    onBeforeAfterChange: (Float) -> Unit,
    onShowBlendLevelDialog: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Seamless Engine",
                        color = StudioColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Blend L${params.seamBlendLevel} • Seed ${params.seed}",
                        color = StudioColors.TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Toggle Seamless Controls",
                    tint = StudioColors.AccentCyan
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PrecisionSliderRow(
                        label = "Curl Frequency",
                        value = params.curlFrequency,
                        valueRange = 1f..12f,
                        valueFormatter = { "${it.roundToInt()}" },
                        onValueChange = { v -> onUpdateParams { it.copy(curlFrequency = v) } },
                        onReset = { onUpdateParams { it.copy(curlFrequency = 2f) } }
                    )
                    PrecisionSliderRow(
                        label = "Curl Intensity",
                        value = params.curlIntensity,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParams { it.copy(curlIntensity = v) } },
                        onReset = { onUpdateParams { it.copy(curlIntensity = 0f) } }
                    )
                    PrecisionSliderRow(
                        label = "Noise Amount",
                        value = params.noiseAmount,
                        valueRange = 0f..1f,
                        onValueChange = { v -> onUpdateParams { it.copy(noiseAmount = v) } },
                        onReset = { onUpdateParams { it.copy(noiseAmount = 0f) } }
                    )
                    PrecisionSliderRow(
                        label = "Noise Scale",
                        value = params.noiseScale,
                        valueRange = 1f..24f,
                        valueFormatter = { "${it.roundToInt()}" },
                        onValueChange = { v -> onUpdateParams { it.copy(noiseScale = v) } },
                        onReset = { onUpdateParams { it.copy(noiseScale = 4f) } }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SeamAlgorithm.entries.forEach { algorithm ->
                            FilterChip(
                                selected = params.seamAlgorithm == algorithm,
                                onClick = { onUpdateParams { it.copy(seamAlgorithm = algorithm) } },
                                label = { Text(algorithm.label, fontSize = 10.sp, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    AnimatedVisibility(visible = params.seamAlgorithm == SeamAlgorithm.MULTISCALE) {
                        Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Seam Blend Level",
                            color = StudioColors.TextPrimary,
                            fontSize = 12.sp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    onUpdateParams { it.copy(seamBlendLevel = (it.seamBlendLevel - 1).coerceAtLeast(0)) }
                                },
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(StudioColors.SurfaceElevated, RoundedCornerShape(6.dp))
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease blend level", tint = StudioColors.TextPrimary, modifier = Modifier.size(16.dp))
                            }
                            Surface(
                                color = StudioColors.SurfaceElevated,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, StudioColors.AccentCyan),
                                modifier = Modifier
                                    .clickable { onShowBlendLevelDialog(true) }
                                    .padding(horizontal = 2.dp)
                            ) {
                                Text(
                                    text = "L${params.seamBlendLevel}",
                                    color = StudioColors.AccentCyan,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateParams { it.copy(seamBlendLevel = (it.seamBlendLevel + 1).coerceAtMost(5)) }
                                },
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(StudioColors.SurfaceElevated, RoundedCornerShape(6.dp))
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase blend level", tint = StudioColors.TextPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                        }
                    }
                    AnimatedVisibility(visible = params.seamAlgorithm == SeamAlgorithm.MULTISCALE) {
                        Column {
                    PrecisionSliderRow(
                        label = "Blend Width",
                        value = params.blendWidth,
                        valueRange = 0.02f..0.45f,
                        onValueChange = { v -> onUpdateParams { it.copy(blendWidth = v) } },
                        onReset = { onUpdateParams { it.copy(blendWidth = 0.18f) } }
                    )
                        }
                    }
                    PrecisionSliderRow(
                        label = "Blend Softness",
                        value = params.blendSoftness,
                        valueRange = 0.05f..1f,
                        onValueChange = { v -> onUpdateParams { it.copy(blendSoftness = v) } },
                        onReset = { onUpdateParams { it.copy(blendSoftness = 0.65f) } }
                    )
                    AnimatedVisibility(visible = params.seamAlgorithm == SeamAlgorithm.MIRRORED_OPPOSITE_EDGES) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Mirrored edge bleed: the first edge pixel uses an inset sample from the opposite side; opacity feathers toward the untouched centre.",
                                color = StudioColors.TextMuted,
                                fontSize = 10.sp
                            )
                            PrecisionSliderRow(
                                label = "Opposite Source Inset (px)",
                                value = params.mirrorSourceOffsetPx.toFloat(),
                                valueRange = 0f..512f,
                                valueFormatter = { "${it.roundToInt()} px" },
                                onValueChange = { v -> onUpdateParams { it.copy(mirrorSourceOffsetPx = v.roundToInt()) } },
                                onReset = { onUpdateParams { it.copy(mirrorSourceOffsetPx = 30) } }
                            )
                            PrecisionSliderRow(
                                label = "Bleed / Fade Distance (px)",
                                value = params.mirrorBlendDistancePx.toFloat(),
                                valueRange = 1f..512f,
                                valueFormatter = { "${it.roundToInt()} px" },
                                onValueChange = { v -> onUpdateParams { it.copy(mirrorBlendDistancePx = v.roundToInt()) } },
                                onReset = { onUpdateParams { it.copy(mirrorBlendDistancePx = 30) } }
                            )
                            PrecisionSliderRow(
                                label = "Mirrored Layer Opacity",
                                value = params.mirrorOpacity,
                                valueRange = 0f..1f,
                                valueFormatter = { "${(it * 100).roundToInt()}%" },
                                onValueChange = { v -> onUpdateParams { it.copy(mirrorOpacity = v) } },
                                onReset = { onUpdateParams { it.copy(mirrorOpacity = 1f) } }
                            )
                        }
                    }
                    PrecisionSliderRow(
                        label = "Before / After Split",
                        value = beforeAfterSplit,
                        valueRange = 0f..1f,
                        valueFormatter = { if (it >= 0.99f) "After" else if (it <= 0.01f) "Before" else "${(it * 100).roundToInt()}%" },
                        onValueChange = onBeforeAfterChange,
                        onReset = { onBeforeAfterChange(1.0f) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onRandomiseSeed,
                            enabled = !params.seedLocked,
                            modifier = Modifier.weight(1f).height(34.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Randomise", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onToggleSeedLock,
                            border = BorderStroke(1.dp, if (params.seedLocked) StudioColors.AccentCyan else StudioColors.BorderSubtle),
                            modifier = Modifier.weight(1f).height(34.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (params.seedLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = if (params.seedLocked) StudioColors.AccentCyan else StudioColors.TextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (params.seedLocked) "Locked" else "Lock Seed", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onReset,
                            modifier = Modifier.height(34.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }

    if (showBlendLevelDialog) {
        val descriptions = listOf(
            "0: No additional blending",
            "1: Light edge bleed",
            "2: Stronger overlap & feathering",
            "3: Multiscale blending",
            "4: Extensive local seam correction",
            "5: Maximum iterative seam repair"
        )
        AlertDialog(
            onDismissRequest = { onShowBlendLevelDialog(false) },
            containerColor = StudioColors.SurfaceGraphite,
            title = { Text("Select Seam Blend Level", color = StudioColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    descriptions.forEachIndexed { level, desc ->
                        val selected = params.seamBlendLevel == level
                        Surface(
                            color = if (selected) StudioColors.AccentCyan.copy(alpha = 0.16f) else StudioColors.SurfaceElevated,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, if (selected) StudioColors.AccentCyan else StudioColors.BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateParams { it.copy(seamBlendLevel = level) }
                                    onShowBlendLevelDialog(false)
                                }
                        ) {
                            Text(
                                text = desc,
                                color = if (selected) StudioColors.AccentCyan else StudioColors.TextPrimary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onShowBlendLevelDialog(false) }) {
                    Text("Close", color = StudioColors.AccentCyan)
                }
            }
        )
    }
}

@Composable
fun ImageTransformControlsPanel(
    transformSpec: ImageTransformSpec,
    collapsible: Boolean = false,
    expanded: Boolean = true,
    onToggleExpanded: () -> Unit = {},
    onUpdateTransform: ((ImageTransformSpec) -> ImageTransformSpec) -> Unit,
    onRotate90: (Int) -> Unit,
    onResetTransform: () -> Unit,
    title: String = "Image Transform",
    modifier: Modifier = Modifier
) {
    val summaryText = if (transformSpec.isIdentity) {
        "1.00× • 0° • ${transformSpec.fillPolicy.label}"
    } else {
        "${String.format(Locale.US, "%.2fx", transformSpec.scale)} • ${String.format(Locale.US, "%+.0f°", transformSpec.rotationDegrees)} • ${transformSpec.fillPolicy.label}"
    }

    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp,
            if (!transformSpec.isIdentity) StudioColors.AccentCyan.copy(alpha = 0.7f) else StudioColors.BorderSubtle
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (collapsible) Modifier.clickable { onToggleExpanded() } else Modifier)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = if (transformSpec.isIdentity) StudioColors.TextMuted else StudioColors.AccentCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = title,
                        color = StudioColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = summaryText,
                        color = if (transformSpec.isIdentity) StudioColors.TextMuted else StudioColors.AccentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (collapsible) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Toggle $title",
                        tint = StudioColors.AccentCyan
                    )
                }
            }

            AnimatedVisibility(visible = !collapsible || expanded) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TransformFillPolicy.entries.forEach { policy ->
                            val selected = transformSpec.fillPolicy == policy
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateTransform { it.copy(fillPolicy = policy) } },
                                label = { Text(policy.label, fontSize = 10.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = StudioColors.AccentCyan,
                                    containerColor = StudioColors.SurfaceElevated,
                                    labelColor = StudioColors.TextMuted
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = StudioColors.BorderSubtle,
                                    selectedBorderColor = StudioColors.AccentCyan
                                )
                            )
                        }
                    }

                    PrecisionSliderRow(
                        label = "Image Scale",
                        value = transformSpec.scale,
                        valueRange = 0.35f..3.0f,
                        valueFormatter = { String.format(Locale.US, "%.2fx", it) },
                        onValueChange = { s -> onUpdateTransform { it.copy(scale = s) } },
                        onReset = { onUpdateTransform { it.copy(scale = 1.0f) } }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRotate90(-1) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(Icons.Default.RotateLeft, contentDescription = "Rotate -90°", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("-90°", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                        OutlinedButton(
                            onClick = { onRotate90(1) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(Icons.Default.RotateRight, contentDescription = "Rotate +90°", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("+90°", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                        OutlinedButton(
                            onClick = onResetTransform,
                            enabled = !transformSpec.isIdentity || transformSpec.fillPolicy != TransformFillPolicy.COVER_FILL,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f).height(30.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Transform", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    PrecisionSliderRow(
                        label = "Rotation Angle",
                        value = transformSpec.rotationDegrees,
                        valueRange = -180f..180f,
                        valueFormatter = { String.format(Locale.US, "%+.1f°", it) },
                        onValueChange = { deg -> onUpdateTransform { it.copy(rotationDegrees = deg) } },
                        onReset = { onUpdateTransform { it.copy(rotationDegrees = 0f) } }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrecisionSliderRow(
                            label = "Offset X",
                            value = transformSpec.offsetX,
                            valueRange = -0.6f..0.6f,
                            valueFormatter = { String.format(Locale.US, "%+.2f", it) },
                            onValueChange = { ox -> onUpdateTransform { it.copy(offsetX = ox) } },
                            onReset = { onUpdateTransform { it.copy(offsetX = 0f) } },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionSliderRow(
                            label = "Offset Y",
                            value = transformSpec.offsetY,
                            valueRange = -0.6f..0.6f,
                            valueFormatter = { String.format(Locale.US, "%+.2f", it) },
                            onValueChange = { oy -> onUpdateTransform { it.copy(offsetY = oy) } },
                            onReset = { onUpdateTransform { it.copy(offsetY = 0f) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

