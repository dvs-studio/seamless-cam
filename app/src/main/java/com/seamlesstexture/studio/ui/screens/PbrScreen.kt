package com.seamlesstexture.studio.ui.screens

import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.seamlesstexture.studio.export.MaterialExporter
import com.seamlesstexture.studio.gl.PbrMaterialRenderer
import com.seamlesstexture.studio.model.AlbedoFormat
import com.seamlesstexture.studio.model.ExportResolution
import com.seamlesstexture.studio.model.MaterialPackageFormat
import com.seamlesstexture.studio.model.NormalConvention
import com.seamlesstexture.studio.model.NormalOperator
import com.seamlesstexture.studio.model.PbrAccordionSlot
import com.seamlesstexture.studio.model.PbrMapType
import com.seamlesstexture.studio.model.PreviewGeometry
import com.seamlesstexture.studio.model.PbrProjectionMode
import com.seamlesstexture.studio.model.PbrReliefSettings
import com.seamlesstexture.studio.model.ReliefPreviewQuality
import com.seamlesstexture.studio.model.WorkspaceTab
import com.seamlesstexture.studio.processing.pbr.MapSeamQaResult
import com.seamlesstexture.studio.processing.pbr.PbrQaReport
import com.seamlesstexture.studio.ui.components.PrecisionSliderRow
import com.seamlesstexture.studio.ui.theme.StudioColors
import com.seamlesstexture.studio.viewmodel.StudioUiState
import com.seamlesstexture.studio.viewmodel.StudioViewModel
import java.util.Locale

@Composable
fun PbrScreen(state: StudioUiState, viewModel: StudioViewModel, modifier: Modifier = Modifier) {
    var pendingSingleMapExport by remember { mutableStateOf<PbrMapType?>(null) }
    var panelExpanded by remember { mutableStateOf(false) }
    var activeMap by remember { mutableStateOf(PbrMapType.ALBEDO) }
    var landscapeSide by remember { mutableStateOf(DockSide.RIGHT) }
    val panelProgress by animateFloatAsState(
        targetValue = if (panelExpanded) 1f else 0f,
        animationSpec = tween(durationMillis = 225),
        label = "PBR N-panel visibility"
    )

    val createPackageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri -> if (uri != null) viewModel.exportCompletePackage(uri) }
    val createSinglePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val mapType = pendingSingleMapExport
        pendingSingleMapExport = null
        if (uri != null && mapType != null) viewModel.exportIndividualMap(mapType, uri)
    }

    val renderer = remember {
        PbrMaterialRenderer(
            onPreviewTextureUploaded = { type, width, height ->
                if (type == PbrMapType.DISPLACEMENT) {
                    viewModel.updatePreviewHeightResolution(width, height)
                }
            }
        )
    }
    DisposableEffect(renderer) {
        viewModel.registerActivePbrRenderer(renderer)
        onDispose { viewModel.registerActivePbrRenderer(null) }
    }
    LaunchedEffect(
        state.previewGeometry,
        state.pbrReliefSettings,
        state.pbrUvTiling,
        state.previewProjection,
        state.previewFovDegrees
    ) {
        val relief = state.pbrReliefSettings
        renderer.updateViewerState { current ->
            current.copy(
                geometry = state.previewGeometry,
                reliefEnabled = relief.enabled,
                heightScale = relief.toShaderDepth(),
                heightMidpoint = relief.midpoint,
                reliefQuality = relief.quality,
                uvTiling = state.pbrUvTiling,
                projection = state.previewProjection,
                fovDegrees = state.previewFovDegrees
            )
        }
    }
    LaunchedEffect(state.mapThumbnails) {
        state.mapThumbnails.forEach { (type, bitmap) -> renderer.submitMapBitmap(type, bitmap) }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
        val landscape = maxWidth > maxHeight
        val useSideDock = landscape && maxWidth >= 600.dp && maxHeight >= 480.dp
        val dockWidth = minOf(380.dp, maxWidth * 0.46f)
        val bottomPanelHeight = maxHeight * 0.68f

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PbrHeaderBar(
                materialTitle = state.materialTitle,
                previewGeometry = state.previewGeometry,
                uvTiling = state.pbrUvTiling,
                qaReport = state.qaReport,
                isGenerating = state.generatingMaps.isNotEmpty(),
                isStale = state.isPbrStaleForSource,
                activePbrRevision = state.activePbrRevision,
                onSelectGeometry = viewModel::setPreviewGeometry,
                onSelectTiling = viewModel::setPbrUvTiling,
                onOpenQaModal = { viewModel.togglePreTilingQaDialog(true) },
                onResetOrbit = { renderer.resetOrbit() },
                onSaveProject = { viewModel.saveCurrentProject() },
                onOpenExport = { viewModel.toggleExportDialog(true) }
            )
            PbrProjectionControls(
                mode = state.previewProjection, fov = state.previewFovDegrees,
                onMode = viewModel::setPreviewProjection, onFov = viewModel::setPreviewFovDegrees
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Interactive3dStage(
                    renderer = renderer, geometry = state.previewGeometry, uvTiling = state.pbrUvTiling,
                    onResetOrbit = { renderer.resetOrbit() }, modifier = Modifier.fillMaxSize()
                )
                if (useSideDock) {
                    DockEdgeTrigger(
                        side = DockSide.LEFT,
                        expanded = panelExpanded && landscapeSide == DockSide.LEFT,
                        onClick = {
                            if (panelExpanded && landscapeSide == DockSide.LEFT) panelExpanded = false
                            else { landscapeSide = DockSide.LEFT; panelExpanded = true }
                        },
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                    DockEdgeTrigger(
                        side = DockSide.RIGHT,
                        expanded = panelExpanded && landscapeSide == DockSide.RIGHT,
                        onClick = {
                            if (panelExpanded && landscapeSide == DockSide.RIGHT) panelExpanded = false
                            else { landscapeSide = DockSide.RIGHT; panelExpanded = true }
                        },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                    if (panelProgress > 0.001f) {
                        PbrNPanel(
                            activeMap = activeMap, onSelectMap = { activeMap = it }, state = state,
                            viewModel = viewModel, transparentLandscape = true,
                            onClose = { panelExpanded = false },
                            onExport = { type -> viewModel.exportIndividualMap(type, null) },
                            onSaveAs = { type ->
                                pendingSingleMapExport = type
                                createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                            },
                            modifier = Modifier
                                .align(if (landscapeSide == DockSide.LEFT) Alignment.CenterStart else Alignment.CenterEnd)
                                .width(dockWidth).fillMaxHeight(0.96f)
                                .graphicsLayer {
                                    alpha = panelProgress
                                    val direction = if (landscapeSide == DockSide.LEFT) -1f else 1f
                                    translationX = (1f - panelProgress) * size.width * direction
                                }
                        )
                    }
                } else {
                    if (!panelExpanded) {
                        Surface(
                            color = StudioColors.SurfaceGraphite,
                            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                            border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                            modifier = Modifier.align(Alignment.BottomCenter).clickable { panelExpanded = true }
                        ) {
                            Row(
                                Modifier.padding(horizontal = 22.dp, vertical = 8.dp).heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, tint = StudioColors.AccentCyan)
                                Text("PBR Controls", color = StudioColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.Default.ExpandLess, contentDescription = "Expand PBR controls", tint = StudioColors.TextMuted)
                            }
                        }
                    }
                    if (panelProgress > 0.001f) {
                        PbrNPanel(
                            activeMap = activeMap, onSelectMap = { activeMap = it }, state = state,
                            viewModel = viewModel, transparentLandscape = false,
                            onClose = { panelExpanded = false },
                            onExport = { type -> viewModel.exportIndividualMap(type, null) },
                            onSaveAs = { type ->
                                pendingSingleMapExport = type
                                createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                            },
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .height(bottomPanelHeight)
                                .graphicsLayer {
                                    alpha = panelProgress
                                    translationY = (1f - panelProgress) * size.height
                                }
                        )
                    }
                }
            }
        }
    }
    if (state.showPreTilingQaDialog) {
        PreTilingQaDialog(
            qaReport = state.qaReport, qaAtlases = state.qaAtlasBitmaps, canReturnToEdit = state.hasImportedSource,
            onRegenerateAll = { viewModel.regenerateAllPbrWithQa() },
            onRegenerateMap = viewModel::regenerateMap,
            onOpenMapLightbox = { activeMap = it; panelExpanded = true; viewModel.togglePreTilingQaDialog(false) },
            onBackToEdit = { viewModel.togglePreTilingQaDialog(false); viewModel.selectTab(WorkspaceTab.EDIT) },
            onDismiss = { viewModel.togglePreTilingQaDialog(false) }
        )
    }
    if (state.showExportDialog) {
        OverallExportDialog(
            state = state, viewModel = viewModel,
            onDismiss = { viewModel.toggleExportDialog(false) },
            onExportToDownloads = { viewModel.exportCompletePackage(null) },
            onExportViaSaf = {
                val safe = MaterialExporter.sanitizeFilename(state.exportConfig.materialName)
                val ext = state.exportConfig.packageFormat.extension
                createPackageLauncher.launch("${safe}_PBR_Package.$ext")
            }
        )
    }
}

private enum class DockSide { LEFT, RIGHT }

@Composable
private fun DockEdgeTrigger(side: DockSide, expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = StudioColors.SurfaceGraphite.copy(alpha = 0.92f),
        shape = if (side == DockSide.LEFT) RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp) else RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp),
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = modifier.size(width = 48.dp, height = 64.dp).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = when (side) {
                    DockSide.LEFT -> if (expanded) Icons.Default.ChevronLeft else Icons.Default.ChevronRight
                    DockSide.RIGHT -> if (expanded) Icons.Default.ChevronRight else Icons.Default.ChevronLeft
                },
                contentDescription = if (expanded) "Collapse PBR panel" else "Open PBR panel from ${side.name.lowercase()}",
                tint = StudioColors.AccentCyan
            )
        }
    }
}

@Composable
private fun PbrProjectionControls(
    mode: PbrProjectionMode, fov: Float, onMode: (PbrProjectionMode) -> Unit, onFov: (Float) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PbrProjectionMode.entries.forEach { option ->
            FilterChip(selected = option == mode, onClick = { onMode(option) }, label = { Text(option.label, fontSize = 11.sp) })
        }
        Text("FOV", color = StudioColors.TextMuted, fontSize = 10.sp)
        androidx.compose.material3.Slider(
            value = fov, onValueChange = onFov, valueRange = 25f..85f,
            enabled = mode == PbrProjectionMode.PERSPECTIVE,
            modifier = Modifier.widthIn(min = 110.dp, max = 180.dp)
        )
        Text("${fov.toInt()}°", color = StudioColors.TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun PbrNPanel(
    activeMap: PbrMapType, onSelectMap: (PbrMapType) -> Unit, state: StudioUiState,
    viewModel: StudioViewModel, transparentLandscape: Boolean, onClose: () -> Unit,
    onExport: (PbrMapType) -> Unit, onSaveAs: (PbrMapType) -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember(activeMap) { mutableFloatStateOf(1f) }
    var offsetX by remember(activeMap) { mutableFloatStateOf(0f) }
    var offsetY by remember(activeMap) { mutableFloatStateOf(0f) }
    val bitmap = state.mapThumbnails[activeMap]
    Surface(
        color = StudioColors.SurfaceGraphite.copy(alpha = if (transparentLandscape) 0.84f else 1f),
        shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        tonalElevation = 8.dp, modifier = modifier.fillMaxSize()
    ) {
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("PBR MATERIAL EDITOR", color = StudioColors.AccentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = when {
                            activeMap in state.generatingMaps -> "${activeMap.title} · Generating"
                            state.isPbrStaleForSource -> "${activeMap.title} · Stale source"
                            else -> "${activeMap.title} · ${bitmap?.width ?: 0} × ${bitmap?.height ?: 0}"
                        },
                        color = StudioColors.TextPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onExport(activeMap) }) { Icon(Icons.Default.Download, contentDescription = "Export ${activeMap.title} PNG", tint = StudioColors.AccentCyan) }
                IconButton(onClick = { onSaveAs(activeMap) }) { Icon(Icons.Default.SaveAlt, contentDescription = "Save ${activeMap.title} as", tint = StudioColors.TextPrimary) }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close PBR controls", tint = StudioColors.TextPrimary) }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PbrMapType.entries.forEach { type ->
                    FilterChip(
                        selected = type == activeMap, onClick = { onSelectMap(type) },
                        label = { Text(if (type in state.generatingMaps) "${type.title}…" else type.title, fontSize = 11.sp) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            Box(
                Modifier.fillMaxWidth().weight(if (transparentLandscape) 0.42f else 0.38f)
                    .clip(RoundedCornerShape(8.dp)).background(StudioColors.BgCharcoal.copy(alpha = 0.88f))
                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(8.dp)).clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val cell = 18.dp.toPx()
                    var y = 0f
                    var row = 0
                    while (y < size.height) {
                        var x = 0f
                        var col = 0
                        while (x < size.width) {
                            if ((row + col) % 2 == 0) drawRect(Color(0xFF343A43), Offset(x, y), Size(cell, cell))
                            x += cell; col++
                        }
                        y += cell; row++
                    }
                }
                if (bitmap != null && !bitmap.isRecycled) {
                    val img = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        bitmap = img, contentDescription = "${activeMap.title} 2D texture preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().pointerInput(activeMap) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 8f)
                                val limit = (scale - 1f) * 120f
                                offsetX = (offsetX + pan.x).coerceIn(-limit, limit)
                                offsetY = (offsetY + pan.y).coerceIn(-limit, limit)
                            }
                        }.graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX; translationY = offsetY }
                    )
                } else Text("Map will appear here after generation", color = StudioColors.TextMuted, fontSize = 12.sp)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (bitmap != null) "${bitmap.width} × ${bitmap.height} px" else "No map",
                    color = StudioColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                TextButton(onClick = { scale = 1f; offsetX = 0f; offsetY = 0f }) { Text("Fit") }
                TextButton(onClick = { scale = 2.5f; offsetX = 0f; offsetY = 0f }) { Text("1:1") }
                TextButton(onClick = { viewModel.regenerateMap(activeMap) }) { Text("Regenerate") }
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (activeMap) {
                    PbrMapType.ALBEDO -> AlbedoControls(state, viewModel)
                    PbrMapType.NORMAL -> NormalControls(state, viewModel)
                    PbrMapType.DISPLACEMENT -> HeightControls(state, viewModel)
                    PbrMapType.ROUGHNESS -> RoughnessOnlyControls(state, viewModel)
                    PbrMapType.METALLIC -> MetallicOnlyControls(state, viewModel)
                }
            }
        }
    }
}

@Composable
private fun PbrHeaderBar(
    materialTitle: String,
    previewGeometry: PreviewGeometry,
    uvTiling: Float,
    qaReport: PbrQaReport?,
    isGenerating: Boolean,
    isStale: Boolean,
    activePbrRevision: Long,
    onSelectGeometry: (PreviewGeometry) -> Unit,
    onSelectTiling: (Float) -> Unit,
    onOpenQaModal: () -> Unit,
    onResetOrbit: () -> Unit,
    onSaveProject: () -> Unit,
    onOpenExport: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = materialTitle,
                    color = StudioColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusTag = when {
                    isGenerating -> "Generating maps…"
                    isStale -> "Stale (source changed)"
                    activePbrRevision > 0L -> "Current • r$activePbrRevision"
                    else -> "Starter Material"
                }
                Text(
                    text = statusTag,
                    color = if (isGenerating || isStale) StudioColors.AccentAmber else StudioColors.TextMuted,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val qaPassed = qaReport?.allPassed ?: true
                OutlinedButton(
                    onClick = onOpenQaModal,
                    border = BorderStroke(
                        1.dp,
                        if (qaPassed) StudioColors.AccentCyan.copy(alpha = 0.6f) else StudioColors.AccentAmber
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = if (qaPassed) Icons.Default.GridView else Icons.Default.WarningAmber,
                        contentDescription = "3×3 Pre-Tile QA",
                        tint = if (qaPassed) StudioColors.AccentCyan else StudioColors.AccentAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (qaPassed) "3×3 QA" else "QA Warn",
                        color = if (qaPassed) StudioColors.TextPrimary else StudioColors.AccentAmber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(
                    onClick = onResetOrbit,
                    modifier = Modifier
                        .size(32.dp)
                        .background(StudioColors.SurfaceElevated, RoundedCornerShape(6.dp))
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset 3D Orbit & Zoom",
                        tint = StudioColors.TextPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = onSaveProject,
                    modifier = Modifier
                        .size(32.dp)
                        .background(StudioColors.SurfaceElevated, RoundedCornerShape(6.dp))
                ) {
                    Icon(
                        imageVector = Icons.Default.BookmarkAdd,
                        contentDescription = "Save Project Locally",
                        tint = StudioColors.AccentCyan,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Button(
                    onClick = onOpenExport,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Export", color = StudioColors.BgCharcoal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
            PreviewGeometry.entries.forEach { geo ->
                val selected = geo == previewGeometry
                FilterChip(
                    selected = selected,
                    onClick = { onSelectGeometry(geo) },
                    label = { Text(geo.label, fontSize = 10.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = StudioColors.AccentCyan,
                        containerColor = StudioColors.SurfaceElevated,
                        labelColor = StudioColors.TextMuted
                    ),
                    modifier = Modifier.height(26.dp)
                )
            }

            Spacer(Modifier.width(4.dp))
            Text("Tile:", color = StudioColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            listOf(1f, 2f, 3f, 4f).forEach { repeatCount ->
                val selected = kotlin.math.abs(uvTiling - repeatCount) < 0.1f
                FilterChip(
                    selected = selected,
                    onClick = { onSelectTiling(repeatCount) },
                    label = { Text("${repeatCount.toInt()}×", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioColors.AccentAmber.copy(alpha = 0.22f),
                        selectedLabelColor = StudioColors.AccentAmber,
                        containerColor = StudioColors.SurfaceElevated,
                        labelColor = StudioColors.TextMuted
                    ),
                    modifier = Modifier.height(26.dp)
                )
            }
        }
    }
}

@Composable
private fun Interactive3dStage(
    renderer: PbrMaterialRenderer,
    geometry: PreviewGeometry,
    uvTiling: Float,
    onResetOrbit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var glView by remember { mutableStateOf<GLSurfaceView?>(null) }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView?.onResume()
                Lifecycle.Event.ON_PAUSE -> glView?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.BgCharcoal)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(8.dp))
    ) {
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(2)
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    glView = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        renderer.rotateAndZoom(
                            dxPx = pan.x,
                            dyPx = pan.y,
                            zoomFactor = zoom
                        )
                    }
                }
        )

        Surface(
            color = StudioColors.BgCharcoal.copy(alpha = 0.78f),
            shape = RoundedCornerShape(5.dp),
            border = BorderStroke(1.dp, StudioColors.BorderSubtle),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                text = "${geometry.label.uppercase()} • ${uvTiling.toInt()}× TILE • 360°",
                color = StudioColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }

        Surface(
            color = StudioColors.BgCharcoal.copy(alpha = 0.78f),
            shape = RoundedCornerShape(5.dp),
            border = BorderStroke(1.dp, StudioColors.BorderSubtle),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .clickable { onResetOrbit() }
        ) {
            Text(
                text = "Pinch zoom • Drag 360°",
                color = StudioColors.TextMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun PbrAccordionCard(
    slot: PbrAccordionSlot,
    state: StudioUiState,
    viewModel: StudioViewModel,
    onExportSingle: (PbrMapType) -> Unit
) {
    val primaryMap = when (slot) {
        PbrAccordionSlot.TOP_LEFT_ALBEDO -> PbrMapType.ALBEDO
        PbrAccordionSlot.TOP_RIGHT_NORMAL -> PbrMapType.NORMAL
        PbrAccordionSlot.BOTTOM_LEFT_DISPLACEMENT -> PbrMapType.DISPLACEMENT
        PbrAccordionSlot.BOTTOM_RIGHT_SURFACE -> PbrMapType.ROUGHNESS
    }
    val icon: ImageVector = when (slot) {
        PbrAccordionSlot.TOP_LEFT_ALBEDO -> Icons.Default.Palette
        PbrAccordionSlot.TOP_RIGHT_NORMAL -> Icons.Default.Gradient
        PbrAccordionSlot.BOTTOM_LEFT_DISPLACEMENT -> Icons.Default.Terrain
        PbrAccordionSlot.BOTTOM_RIGHT_SURFACE -> Icons.Default.AutoAwesome
    }

    val slotGenerating = when (slot) {
        PbrAccordionSlot.BOTTOM_RIGHT_SURFACE ->
            PbrMapType.ROUGHNESS in state.generatingMaps || PbrMapType.METALLIC in state.generatingMaps
        else -> primaryMap in state.generatingMaps
    }
    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp,
            if (slotGenerating || state.isPbrStaleForSource) StudioColors.AccentAmber.copy(alpha = 0.7f) else StudioColors.BorderSubtle
        ),
        modifier = Modifier
            .fillMaxSize()
            .clickable { viewModel.toggleAccordion(slot) }
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(icon, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = slot.title,
                        color = StudioColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (slotGenerating || state.isPbrStaleForSource) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (slotGenerating) "…" else "!",
                            color = StudioColors.AccentAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.toggleAccordion(slot) },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInFull,
                        contentDescription = "Open ${slot.title} Lightbox",
                        tint = StudioColors.AccentCyan,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            if (slot == PbrAccordionSlot.BOTTOM_RIGHT_SURFACE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MapThumbnailTile(
                        label = "Rough",
                        bitmap = state.mapThumbnails[PbrMapType.ROUGHNESS],
                        onTapPreview = { viewModel.openLightboxForMap(PbrMapType.ROUGHNESS) },
                        onExport = { onExportSingle(PbrMapType.ROUGHNESS) },
                        modifier = Modifier.weight(1f)
                    )
                    MapThumbnailTile(
                        label = "Metal",
                        bitmap = state.mapThumbnails[PbrMapType.METALLIC],
                        onTapPreview = { viewModel.openLightboxForMap(PbrMapType.METALLIC) },
                        onExport = { onExportSingle(PbrMapType.METALLIC) },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MapThumbnailBox(
                        bitmap = state.mapThumbnails[primaryMap],
                        contentDescription = "Open ${primaryMap.title} Lightbox",
                        onClick = { viewModel.openLightboxForMap(primaryMap) },
                        modifier = Modifier.size(50.dp)
                    )
                    OutlinedButton(
                        onClick = { onExportSingle(primaryMap) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("PNG", fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PbrBottomCenterLightbox(
    slot: PbrAccordionSlot,
    state: StudioUiState,
    viewModel: StudioViewModel,
    onExportSingle: (PbrMapType) -> Unit,
    onSaveAsSingle: (PbrMapType) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMap = when (slot) {
        PbrAccordionSlot.TOP_LEFT_ALBEDO -> PbrMapType.ALBEDO
        PbrAccordionSlot.TOP_RIGHT_NORMAL -> PbrMapType.NORMAL
        PbrAccordionSlot.BOTTOM_LEFT_DISPLACEMENT -> PbrMapType.DISPLACEMENT
        PbrAccordionSlot.BOTTOM_RIGHT_SURFACE -> state.activeSurfaceSubTab
    }
    val icon: ImageVector = when (slot) {
        PbrAccordionSlot.TOP_LEFT_ALBEDO -> Icons.Default.Palette
        PbrAccordionSlot.TOP_RIGHT_NORMAL -> Icons.Default.Gradient
        PbrAccordionSlot.BOTTOM_LEFT_DISPLACEMENT -> Icons.Default.Terrain
        PbrAccordionSlot.BOTTOM_RIGHT_SURFACE -> Icons.Default.AutoAwesome
    }

    var previewScale by remember(activeMap) { mutableFloatStateOf(1f) }
    var previewOffsetX by remember(activeMap) { mutableFloatStateOf(0f) }
    var previewOffsetY by remember(activeMap) { mutableFloatStateOf(0f) }

    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, StudioColors.AccentCyan),
        tonalElevation = 8.dp,
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(icon, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = activeMap.title,
                        color = StudioColors.AccentCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val mapStatus = when {
                        activeMap in state.generatingMaps -> "Generating…"
                        state.isPbrStaleForSource -> "Stale"
                        state.activePbrRevision > 0L -> "r${state.activePbrRevision}"
                        else -> "Starter"
                    }
                    Surface(
                        color = StudioColors.SurfaceElevated,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(
                            1.dp,
                            if (activeMap in state.generatingMaps || state.isPbrStaleForSource) StudioColors.AccentAmber
                            else StudioColors.BorderSubtle
                        )
                    ) {
                        Text(
                            text = mapStatus,
                            color = if (activeMap in state.generatingMaps || state.isPbrStaleForSource) StudioColors.AccentAmber else StudioColors.TextMuted,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onExportSingle(activeMap) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("PNG", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { onSaveAsSingle(activeMap) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Save As", fontSize = 11.sp)
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(30.dp)
                            .background(StudioColors.SurfaceElevated, RoundedCornerShape(6.dp))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Lightbox", tint = StudioColors.TextPrimary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (slot == PbrAccordionSlot.BOTTOM_RIGHT_SURFACE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(PbrMapType.ROUGHNESS, PbrMapType.METALLIC).forEach { subTab ->
                        val selected = state.activeSurfaceSubTab == subTab
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectSurfaceSubTab(subTab) },
                            label = { Text(subTab.title, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioColors.AccentCyan.copy(alpha = 0.22f),
                                selectedLabelColor = StudioColors.AccentCyan,
                                containerColor = StudioColors.SurfaceElevated,
                                labelColor = StudioColors.TextMuted
                            ),
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }
            }

            // Pinch-Zoomable Aspect-Preserving 2D Map Preview inside Lightbox
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val bmp = state.mapThumbnails[activeMap]
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioColors.BgCharcoal)
                        .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(6.dp))
                        .clipToBounds()
                        .pointerInput(activeMap) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (previewScale * zoom).coerceIn(1f, 6f)
                                previewScale = nextScale
                                val maxOff = (nextScale - 1f) * 52f
                                previewOffsetX = (previewOffsetX + pan.x).coerceIn(-maxOff, maxOff)
                                previewOffsetY = (previewOffsetY + pan.y).coerceIn(-maxOff, maxOff)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (bmp != null && !bmp.isRecycled) {
                        val img = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = img,
                            contentDescription = "${activeMap.title} 2D Map Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = previewScale
                                    scaleY = previewScale
                                    translationX = previewOffsetX
                                    translationY = previewOffsetY
                                }
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${activeMap.title} 2D Map (${bmp?.width ?: 0}×${bmp?.height ?: 0})",
                        color = StudioColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Pinch preview to zoom. Adjust parameters below while viewing 3D PBR reflections above.",
                        color = StudioColors.TextMuted,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.resetMapParams(activeMap) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Reset", fontSize = 10.sp)
                        }
                        OutlinedButton(
                            onClick = { viewModel.regenerateMap(activeMap) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Refresh", fontSize = 10.sp)
                        }
                        val isFitActive = previewScale <= 1.05f
                        OutlinedButton(
                            onClick = {
                                previewScale = 1f
                                previewOffsetX = 0f
                                previewOffsetY = 0f
                            },
                            border = BorderStroke(1.dp, if (isFitActive) StudioColors.AccentCyan else StudioColors.BorderSubtle),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Fit", fontSize = 10.sp, color = if (isFitActive) StudioColors.AccentCyan else StudioColors.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                previewScale = 2.5f
                                previewOffsetX = 0f
                                previewOffsetY = 0f
                            },
                            border = BorderStroke(1.dp, if (!isFitActive) StudioColors.AccentCyan else StudioColors.BorderSubtle),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("1:1", fontSize = 10.sp, color = if (!isFitActive) StudioColors.AccentCyan else StudioColors.TextPrimary)
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (activeMap) {
                    PbrMapType.ALBEDO -> AlbedoControls(state, viewModel)
                    PbrMapType.NORMAL -> NormalControls(state, viewModel)
                    PbrMapType.DISPLACEMENT -> HeightControls(state, viewModel)
                    PbrMapType.ROUGHNESS -> RoughnessOnlyControls(state, viewModel)
                    PbrMapType.METALLIC -> MetallicOnlyControls(state, viewModel)
                }
            }
        }
    }
}

@Composable
private fun PreTilingQaDialog(
    qaReport: PbrQaReport?,
    qaAtlases: Map<String, Bitmap>,
    canReturnToEdit: Boolean,
    onRegenerateAll: () -> Unit,
    onRegenerateMap: (PbrMapType) -> Unit,
    onOpenMapLightbox: (PbrMapType) -> Unit,
    onBackToEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    val allPassed = qaReport?.allPassed ?: true
    var expandedQaItem by remember { mutableStateOf<MapSeamQaResult?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.SurfaceGraphite,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (allPassed) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = if (allPassed) StudioColors.AccentCyan else StudioColors.AccentAmber
                )
                Text(
                    text = if (allPassed) "3×3 Pre-Tiling QA Passed" else "3×3 Pre-Tiling QA Warning",
                    color = StudioColors.TextPrimary,
                    fontSize = 16.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (qaReport != null) {
                    Text(
                        text = "Tap any 3×3 thumbnail to inspect seams (${qaReport.canonicalWidth}×${qaReport.canonicalHeight}, rev ${qaReport.sourceRevision}). PBR maps use the canonical 1×1 tile, never the 3×3 atlas.",
                        color = StudioColors.TextMuted,
                        fontSize = 11.sp
                    )
                    if (!allPassed) {
                        Surface(
                            color = StudioColors.AccentAmber.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, StudioColors.AccentAmber),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Detected discontinuity: ${qaReport.failedItems.joinToString(", ")}",
                                color = StudioColors.AccentAmber,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    val allResults: List<MapSeamQaResult> = listOf(qaReport.sourceQa) + qaReport.mapQa
                    allResults.forEach { item ->
                        val atlasBmp = qaAtlases[item.label]
                        Surface(
                            color = StudioColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (item.passed) StudioColors.BorderSubtle else StudioColors.AccentAmber
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MapThumbnailBox(
                                        bitmap = atlasBmp,
                                        contentDescription = "Inspect ${item.label} 3×3 QA Atlas",
                                        onClick = { expandedQaItem = item },
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "${item.label} ${if (item.passed) "✓" else "⚠"}",
                                            color = if (item.passed) StudioColors.AccentCyan else StudioColors.AccentAmber,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "H ${if (item.horizontal.passed) "✓" else "⚠"} max ${item.horizontal.maxValueDelta} • mean ${String.format(Locale.US, "%.2f", item.horizontal.meanValueDelta)} • grad ${String.format(Locale.US, "%.1f", item.horizontal.maxGradientDelta)}",
                                            color = if (item.horizontal.passed) StudioColors.TextMuted else StudioColors.AccentAmber,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = "V ${if (item.vertical.passed) "✓" else "⚠"} max ${item.vertical.maxValueDelta} • mean ${String.format(Locale.US, "%.2f", item.vertical.meanValueDelta)} • grad ${String.format(Locale.US, "%.1f", item.vertical.maxGradientDelta)}",
                                            color = if (item.vertical.passed) StudioColors.TextMuted else StudioColors.AccentAmber,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                                item.mapType?.let { mapType ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onOpenMapLightbox(mapType) },
                                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.weight(1f).height(26.dp)
                                        ) {
                                            Text("Adjust", fontSize = 10.sp, color = StudioColors.AccentCyan)
                                        }
                                        OutlinedButton(
                                            onClick = { onRegenerateMap(mapType) },
                                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.weight(1f).height(26.dp)
                                        ) {
                                            Text("Regenerate", fontSize = 10.sp, color = StudioColors.TextPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text("No 3×3 QA data computed yet.", color = StudioColors.TextMuted, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (canReturnToEdit) {
                    OutlinedButton(onClick = onBackToEdit) {
                        Text("Back to Edit", fontSize = 11.sp)
                    }
                }
                OutlinedButton(onClick = onRegenerateAll) {
                    Text("Regenerate", fontSize = 11.sp)
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan)
                ) {
                    Text("Close", color = StudioColors.BgCharcoal, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    )

    expandedQaItem?.let { item ->
        val bmp = qaAtlases[item.label]
        var scale by remember(item.label) { mutableFloatStateOf(1f) }
        var offX by remember(item.label) { mutableFloatStateOf(0f) }
        var offY by remember(item.label) { mutableFloatStateOf(0f) }
        AlertDialog(
            onDismissRequest = { expandedQaItem = null },
            containerColor = StudioColors.SurfaceGraphite,
            title = {
                Text(
                    text = "${item.label} — 3×3 Seam Inspector",
                    color = if (item.passed) StudioColors.AccentCyan else StudioColors.AccentAmber,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.BgCharcoal)
                            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(8.dp))
                            .clipToBounds()
                            .pointerInput(item.label) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 6f)
                                    scale = nextScale
                                    val maxOff = (nextScale - 1f) * 140f
                                    offX = (offX + pan.x).coerceIn(-maxOff, maxOff)
                                    offY = (offY + pan.y).coerceIn(-maxOff, maxOff)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (bmp != null && !bmp.isRecycled) {
                            val img = remember(bmp) { bmp.asImageBitmap() }
                            Image(
                                bitmap = img,
                                contentDescription = "${item.label} zoomed 3×3 atlas",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offX
                                        translationY = offY
                                    }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { scale = 1f; offX = 0f; offY = 0f },
                            modifier = Modifier.weight(1f).height(28.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                        ) {
                            Text("Fit", fontSize = 10.sp)
                        }
                        OutlinedButton(
                            onClick = { scale = 2f; offX = 0f; offY = 0f },
                            modifier = Modifier.weight(1f).height(28.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                        ) {
                            Text("2×", fontSize = 10.sp)
                        }
                        OutlinedButton(
                            onClick = { scale = 4f; offX = 0f; offY = 0f },
                            modifier = Modifier.weight(1f).height(28.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                        ) {
                            Text("4×", fontSize = 10.sp)
                        }
                    }
                    Text(
                        text = "H: maxΔ=${item.horizontal.maxValueDelta}, mean=${String.format(Locale.US, "%.2f", item.horizontal.meanValueDelta)}, gradΔ=${String.format(Locale.US, "%.1f", item.horizontal.maxGradientDelta)}\n" +
                            "V: maxΔ=${item.vertical.maxValueDelta}, mean=${String.format(Locale.US, "%.2f", item.vertical.meanValueDelta)}, gradΔ=${String.format(Locale.US, "%.1f", item.vertical.maxGradientDelta)}",
                        color = StudioColors.TextMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { expandedQaItem = null }) {
                    Text("Close", color = StudioColors.AccentCyan)
                }
            }
        )
    }
}

@Composable
private fun MapThumbnailTile(
    label: String,
    bitmap: Bitmap?,
    onTapPreview: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        MapThumbnailBox(
            bitmap = bitmap,
            contentDescription = "Open $label Lightbox",
            onClick = onTapPreview,
            modifier = Modifier.size(40.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = StudioColors.TextMuted, fontSize = 10.sp, maxLines = 1)
            IconButton(
                onClick = onExport,
                modifier = Modifier.size(22.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = "Export $label", tint = StudioColors.AccentCyan, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun MapThumbnailBox(
    bitmap: Bitmap?,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(StudioColors.BgCharcoal)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            val img = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = img,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun AlbedoControls(state: StudioUiState, viewModel: StudioViewModel) {
    val a = state.pbrSettings.albedo
    PrecisionSliderRow("Hue", a.hueShift, -180f..180f, { v -> viewModel.updateAlbedoParams { it.copy(hueShift = v) } })
    PrecisionSliderRow("Saturation", a.saturation, 0f..2f, { v -> viewModel.updateAlbedoParams { it.copy(saturation = v) } })
    PrecisionSliderRow("Lightness", a.lightness, -0.5f..0.5f, { v -> viewModel.updateAlbedoParams { it.copy(lightness = v) } })
    PrecisionSliderRow("Input Black", a.inputBlack, 0f..0.9f, { v -> viewModel.updateAlbedoParams { it.copy(inputBlack = v) } })
    PrecisionSliderRow("Input White", a.inputWhite, 0.1f..1f, { v -> viewModel.updateAlbedoParams { it.copy(inputWhite = v) } })
    PrecisionSliderRow("Gamma / Midtones", a.gamma, 0.25f..3f, { v -> viewModel.updateAlbedoParams { it.copy(gamma = v) } })
    PrecisionSliderRow("Output Black", a.outputBlack, 0f..0.9f, { v -> viewModel.updateAlbedoParams { it.copy(outputBlack = v) } })
    PrecisionSliderRow("Output White", a.outputWhite, 0.1f..1f, { v -> viewModel.updateAlbedoParams { it.copy(outputWhite = v) } })
    OutlinedButton(onClick = { viewModel.resetMapParams(PbrMapType.ALBEDO) }, modifier = Modifier.fillMaxWidth().height(32.dp)) {
        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("Reset Albedo", fontSize = 11.sp)
    }
}

@Composable
private fun NormalControls(state: StudioUiState, viewModel: StudioViewModel) {
    val n = state.pbrSettings.normal
    PrecisionSliderRow("Normal Strength", n.strength, 0.2f..8f, { v -> viewModel.updateNormalParams { it.copy(strength = v) } })
    PrecisionSliderRow("Fine Detail", n.fineDetail, 0f..1.5f, { v -> viewModel.updateNormalParams { it.copy(fineDetail = v) } })
    PrecisionSliderRow("Smoothing", n.smoothing, 0f..1f, { v -> viewModel.updateNormalParams { it.copy(smoothing = v) } })
    PrecisionSliderRow("Contrast", n.contrast, 0.4f..2.5f, { v -> viewModel.updateNormalParams { it.copy(contrast = v) } })
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Invert Green Channel", color = StudioColors.TextPrimary, fontSize = 12.sp)
        Switch(checked = n.invertGreen, onCheckedChange = { inv -> viewModel.updateNormalParams { it.copy(invertGreen = inv) } })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NormalConvention.entries.forEach { conv ->
            FilterChip(
                selected = n.convention == conv,
                onClick = { viewModel.updateNormalParams { it.copy(convention = conv) } },
                label = { Text(conv.label, fontSize = 10.sp) }
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NormalOperator.entries.forEach { op ->
            FilterChip(
                selected = n.operator == op,
                onClick = { viewModel.updateNormalParams { it.copy(operator = op) } },
                label = { Text(op.label, fontSize = 10.sp) }
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { viewModel.resetMapParams(PbrMapType.NORMAL) }, modifier = Modifier.weight(1f).height(32.dp)) {
            Text("Reset", fontSize = 11.sp)
        }
        OutlinedButton(onClick = { viewModel.regenerateMap(PbrMapType.NORMAL) }, modifier = Modifier.weight(1f).height(32.dp)) {
            Text("Regenerate", fontSize = 11.sp)
        }
    }
}

@Composable
private fun HeightControls(state: StudioUiState, viewModel: StudioViewModel) {
    val relief = state.pbrReliefSettings
    val previewRes = state.pbrPreviewHeightResolution
        ?: state.mapThumbnails[PbrMapType.DISPLACEMENT]?.let { it.width to it.height }
    val exportRes = state.editCanonicalDimensions

    Surface(
        color = StudioColors.SurfaceElevated,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp,
            if (relief.enabled && relief.toShaderDepth() > 0f) StudioColors.AccentCyan.copy(alpha = 0.5f)
            else StudioColors.BorderSubtle
        ),
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "3D Preview Relief (POM)",
                        color = StudioColors.AccentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Instant GPU shader uniform • zero map regeneration",
                        color = StudioColors.TextMuted,
                        fontSize = 9.sp
                    )
                }
                TextButton(
                    onClick = { viewModel.resetPbrReliefSettings() },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Reset", fontSize = 10.sp, color = StudioColors.TextMuted)
                }
                Switch(
                    checked = relief.enabled,
                    onCheckedChange = { enabled -> viewModel.updatePbrReliefSettings { it.copy(enabled = enabled) } }
                )
            }

            PrecisionSliderRow(
                label = "Relief Amount",
                value = relief.depthAmount,
                valueRange = 0.0f..2.0f,
                valueFormatter = { v ->
                    val uvDepth = if (relief.enabled) relief.copy(depthAmount = v).toShaderDepth() else 0f
                    String.format(Locale.US, "%.2f (%.3f uv)", v, uvDepth)
                },
                onValueChange = { v -> viewModel.updatePbrReliefSettings { it.copy(depthAmount = v) } },
                onReset = { viewModel.updatePbrReliefSettings { it.copy(depthAmount = PbrReliefSettings().depthAmount) } }
            )
            PrecisionSliderRow(
                label = "Relief Midpoint",
                value = relief.midpoint,
                valueRange = 0.1f..0.9f,
                onValueChange = { v -> viewModel.updatePbrReliefSettings { it.copy(midpoint = v) } },
                onReset = { viewModel.updatePbrReliefSettings { it.copy(midpoint = PbrReliefSettings().midpoint) } }
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Quality:", color = StudioColors.TextMuted, fontSize = 10.sp)
                ReliefPreviewQuality.entries.forEach { q ->
                    FilterChip(
                        selected = relief.quality == q,
                        onClick = { viewModel.updatePbrReliefSettings { it.copy(quality = q) } },
                        label = {
                            Text(
                                "${q.label} (${q.minSamples}-${q.maxSamples})",
                                fontSize = 10.sp
                            )
                        },
                        modifier = Modifier.height(26.dp)
                    )
                }
            }

            val previewLabel = previewRes?.let { "${it.first}×${it.second}" } ?: "Pending"
            val exportLabel = exportRes?.let { "${it.first}×${it.second}" } ?: "Source"
            Text(
                text = "Height Preview GL: $previewLabel • Export/Canonical: $exportLabel",
                color = StudioColors.TextMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "Parallax Occlusion Mapping offsets UV depth along the view ray; it does not deform mesh silhouettes or cast geometric shadows. Switch to Plane or Sphere and tilt obliquely to inspect relief.",
                color = StudioColors.TextMuted,
                fontSize = 10.sp
            )
        }
    }

    Text(
        text = "Displacement Map Generation (CPU)",
        color = StudioColors.TextPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 2.dp)
    )
    val h = state.pbrSettings.height
    PrecisionSliderRow("Height Scale", h.heightScale, 0f..2f, { v -> viewModel.updateHeightParams { it.copy(heightScale = v) } })
    PrecisionSliderRow("Midpoint", h.midpoint, 0.1f..0.9f, { v -> viewModel.updateHeightParams { it.copy(midpoint = v) } })
    PrecisionSliderRow("Height Contrast", h.contrast, 0.2f..2.5f, { v -> viewModel.updateHeightParams { it.copy(contrast = v) } })
    PrecisionSliderRow("Height Brightness", h.brightness, -0.5f..0.5f, { v -> viewModel.updateHeightParams { it.copy(brightness = v) } })
    PrecisionSliderRow("Black Level", h.blackLevel, 0f..0.8f, { v -> viewModel.updateHeightParams { it.copy(blackLevel = v) } })
    PrecisionSliderRow("White Level", h.whiteLevel, 0.2f..1f, { v -> viewModel.updateHeightParams { it.copy(whiteLevel = v) } })
    PrecisionSliderRow("Fine Detail", h.fineDetail, 0f..1f, { v -> viewModel.updateHeightParams { it.copy(fineDetail = v) } })
    PrecisionSliderRow("Smoothing", h.smoothing, 0f..1f, { v -> viewModel.updateHeightParams { it.copy(smoothing = v) } })
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Invert Height", color = StudioColors.TextPrimary, fontSize = 12.sp)
        Switch(checked = h.invertHeight, onCheckedChange = { inv -> viewModel.updateHeightParams { it.copy(invertHeight = inv) } })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { viewModel.resetMapParams(PbrMapType.DISPLACEMENT) }, modifier = Modifier.weight(1f).height(32.dp)) {
            Text("Reset", fontSize = 11.sp)
        }
        OutlinedButton(onClick = { viewModel.regenerateMap(PbrMapType.DISPLACEMENT) }, modifier = Modifier.weight(1f).height(32.dp)) {
            Text("Regenerate", fontSize = 11.sp)
        }
    }
}

@Composable
private fun RoughnessOnlyControls(state: StudioUiState, viewModel: StudioViewModel) {
    val r = state.pbrSettings.roughness
    PrecisionSliderRow("Base Roughness", r.baseRoughness, 0.04f..1f, { v -> viewModel.updateRoughnessParams { it.copy(baseRoughness = v) } })
    PrecisionSliderRow("Roughness Contrast", r.contrast, 0.2f..2.5f, { v -> viewModel.updateRoughnessParams { it.copy(contrast = v) } })
    PrecisionSliderRow("Fine Surface Variation", r.fineVariation, 0f..1f, { v -> viewModel.updateRoughnessParams { it.copy(fineVariation = v) } })
    PrecisionSliderRow("Large-Scale Variation", r.largeVariation, 0f..1f, { v -> viewModel.updateRoughnessParams { it.copy(largeVariation = v) } })
    PrecisionSliderRow("Highlight Behaviour", r.highlightBehavior, 0f..1f, { v -> viewModel.updateRoughnessParams { it.copy(highlightBehavior = v) } })
    PrecisionSliderRow("Smoothing", r.smoothing, 0f..1f, { v -> viewModel.updateRoughnessParams { it.copy(smoothing = v) } })
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Invert Roughness", color = StudioColors.TextPrimary, fontSize = 12.sp)
        Switch(checked = r.invert, onCheckedChange = { inv -> viewModel.updateRoughnessParams { it.copy(invert = inv) } })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { viewModel.resetMapParams(PbrMapType.ROUGHNESS) }, modifier = Modifier.weight(1f).height(30.dp)) {
            Text("Reset", fontSize = 11.sp)
        }
        OutlinedButton(onClick = { viewModel.regenerateMap(PbrMapType.ROUGHNESS) }, modifier = Modifier.weight(1f).height(30.dp)) {
            Text("Regenerate", fontSize = 11.sp)
        }
    }
}

@Composable
private fun MetallicOnlyControls(state: StudioUiState, viewModel: StudioViewModel) {
    val m = state.pbrSettings.metallic
    PrecisionSliderRow("Metallic Amount", m.metallicAmount, 0f..1f, { v -> viewModel.updateMetallicParams { it.copy(metallicAmount = v) } })
    PrecisionSliderRow("Mask Strength", m.maskStrength, 0f..1f, { v -> viewModel.updateMetallicParams { it.copy(maskStrength = v) } })
    PrecisionSliderRow("Threshold", m.threshold, 0.05f..0.95f, { v -> viewModel.updateMetallicParams { it.copy(threshold = v) } })
    PrecisionSliderRow("Contrast", m.contrast, 0.2f..3.5f, { v -> viewModel.updateMetallicParams { it.copy(contrast = v) } })
    PrecisionSliderRow("Variation", m.variation, 0f..1f, { v -> viewModel.updateMetallicParams { it.copy(variation = v) } })
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { viewModel.resetMapParams(PbrMapType.METALLIC) }, modifier = Modifier.weight(1f).height(30.dp)) {
            Text("Reset", fontSize = 11.sp)
        }
        OutlinedButton(onClick = { viewModel.regenerateMap(PbrMapType.METALLIC) }, modifier = Modifier.weight(1f).height(30.dp)) {
            Text("Regenerate", fontSize = 11.sp)
        }
    }
}

@Composable
private fun OverallExportDialog(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onDismiss: () -> Unit,
    onExportToDownloads: () -> Unit,
    onExportViaSaf: () -> Unit
) {
    val cfg = state.exportConfig
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.SurfaceGraphite,
        title = { Text("Export PBR Material Package", color = StudioColors.TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = cfg.materialName,
                    onValueChange = { name -> viewModel.updateExportConfig { it.copy(materialName = name) } },
                    label = { Text("Material File Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Package Container Format", color = StudioColors.TextPrimary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MaterialPackageFormat.entries.forEach { pkgFmt ->
                        FilterChip(
                            selected = cfg.packageFormat == pkgFmt,
                            onClick = { viewModel.updateExportConfig { it.copy(packageFormat = pkgFmt) } },
                            label = { Text(pkgFmt.label, fontSize = 11.sp) }
                        )
                    }
                }

                Text("Output Resolution", color = StudioColors.TextPrimary, fontSize = 12.sp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExportResolution.entries.chunked(2).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowItems.forEach { res ->
                                FilterChip(
                                    selected = cfg.resolution == res,
                                    onClick = { viewModel.updateExportConfig { it.copy(resolution = res) } },
                                    label = { Text(res.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }

                Text("Albedo Format (PBR maps stay lossless PNG)", color = StudioColors.TextPrimary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlbedoFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = cfg.albedoFormat == fmt,
                            onClick = { viewModel.updateExportConfig { it.copy(albedoFormat = fmt) } },
                            label = { Text(fmt.label, fontSize = 11.sp) }
                        )
                    }
                }
                if (state.hasSourceAlpha && cfg.albedoFormat == AlbedoFormat.JPEG) {
                    Surface(
                        color = StudioColors.AccentAmber.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, StudioColors.AccentAmber),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = StudioColors.AccentAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Source has PNG alpha transparency. JPEG discards alpha and flattens pixels — choose PNG (Lossless) to keep transparency.",
                                color = StudioColors.AccentAmber,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = cfg.includeOriginalSource,
                        onCheckedChange = { v -> viewModel.updateExportConfig { it.copy(includeOriginalSource = v) } }
                    )
                    Text("Include original source image", color = StudioColors.TextPrimary, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = cfg.includeMaterialSettings,
                        onCheckedChange = { v -> viewModel.updateExportConfig { it.copy(includeMaterialSettings = v) } }
                    )
                    Text("Include legacy material-settings.json", color = StudioColors.TextPrimary, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = cfg.includePreviewImage,
                        onCheckedChange = { v -> viewModel.updateExportConfig { it.copy(includePreviewImage = v) } }
                    )
                    Text("Include 3×3 tiled preview image", color = StudioColors.TextPrimary, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onExportViaSaf) {
                    Text("Choose Folder…", fontSize = 12.sp)
                }
                Button(
                    onClick = onExportToDownloads,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan)
                ) {
                    Text(
                        "Save ${cfg.packageFormat.extension.uppercase()}",
                        color = StudioColors.BgCharcoal,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = StudioColors.TextMuted)
            }
        }
    )
}
