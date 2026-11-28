package com.seamlesstexture.studio.ui.screens

import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Terrain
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.seamlesstexture.studio.export.MaterialExporter
import com.seamlesstexture.studio.gl.PbrMaterialRenderer
import com.seamlesstexture.studio.model.AlbedoFormat
import com.seamlesstexture.studio.model.ExportResolution
import com.seamlesstexture.studio.model.NormalConvention
import com.seamlesstexture.studio.model.NormalOperator
import com.seamlesstexture.studio.model.PbrAccordionSlot
import com.seamlesstexture.studio.model.PbrMapType
import com.seamlesstexture.studio.model.PreviewGeometry
import com.seamlesstexture.studio.ui.components.PrecisionSliderRow
import com.seamlesstexture.studio.ui.theme.StudioColors
import com.seamlesstexture.studio.viewmodel.StudioUiState
import com.seamlesstexture.studio.viewmodel.StudioViewModel

@Composable
fun PbrScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    var pendingSingleMapExport by remember { mutableStateOf<PbrMapType?>(null) }

    val createZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCompletePackage(uri)
        }
    }

    val createSinglePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val mapType = pendingSingleMapExport
        pendingSingleMapExport = null
        if (uri != null && mapType != null) {
            viewModel.exportIndividualMap(mapType, uri)
        }
    }

    val pbrRenderer = remember { PbrMaterialRenderer() }

    LaunchedEffect(state.previewGeometry, state.pbrSettings.height.heightScale) {
        pbrRenderer.updateViewerState { cur ->
            cur.copy(
                geometry = state.previewGeometry,
                heightScale = state.pbrSettings.height.heightScale * 0.08f
            )
        }
    }

    LaunchedEffect(state.mapThumbnails) {
        state.mapThumbnails.forEach { (type, bmp) ->
            pbrRenderer.submitMapBitmap(type, bmp)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        // Dynamically select mobile portrait vs spacious workstation layout based on window size
        val isLargeWorkstation = maxWidth >= 720.dp || (maxWidth > maxHeight && maxWidth >= 600.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // PBR Workstation Header Bar
            PbrHeaderBar(
                materialTitle = state.materialTitle,
                previewGeometry = state.previewGeometry,
                onSelectGeometry = { viewModel.setPreviewGeometry(it) },
                onSaveProject = { viewModel.saveCurrentProject() },
                onOpenExport = { viewModel.toggleExportDialog(true) }
            )

            if (state.active2dMapEditor != null) {
                // Dedicated 2D Individual Map Editor replacing central 3D viewer
                val editingType = state.active2dMapEditor
                Dedicated2dMapEditor(
                    mapType = editingType,
                    bitmap = state.mapThumbnails[editingType],
                    state = state,
                    viewModel = viewModel,
                    onExportMap = { viewModel.exportIndividualMap(editingType, null) },
                    onClose = { viewModel.close2dMapEditor() },
                    modifier = Modifier.weight(1f)
                )
            } else if (isLargeWorkstation) {
                // Tablet / Foldable / Landscape 4-Corner Workstation Layout
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Interactive3dStage(
                        renderer = pbrRenderer,
                        geometry = state.previewGeometry,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 210.dp, vertical = 4.dp)
                    )

                    // Top-Left: Albedo
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .width(204.dp)
                            .heightIn(max = 260.dp)
                    ) {
                        PbrAccordionCard(
                            slot = PbrAccordionSlot.TOP_LEFT_ALBEDO,
                            state = state,
                            viewModel = viewModel,
                            onExportSingle = { type -> viewModel.exportIndividualMap(type, null) },
                            onSaveAsSingle = { type ->
                                pendingSingleMapExport = type
                                createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                            }
                        )
                    }

                    // Top-Right: Normal
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .width(204.dp)
                            .heightIn(max = 260.dp)
                    ) {
                        PbrAccordionCard(
                            slot = PbrAccordionSlot.TOP_RIGHT_NORMAL,
                            state = state,
                            viewModel = viewModel,
                            onExportSingle = { type -> viewModel.exportIndividualMap(type, null) },
                            onSaveAsSingle = { type ->
                                pendingSingleMapExport = type
                                createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                            }
                        )
                    }

                    // Bottom-Left: Displacement
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .width(204.dp)
                            .heightIn(max = 260.dp)
                    ) {
                        PbrAccordionCard(
                            slot = PbrAccordionSlot.BOTTOM_LEFT_DISPLACEMENT,
                            state = state,
                            viewModel = viewModel,
                            onExportSingle = { type -> viewModel.exportIndividualMap(type, null) },
                            onSaveAsSingle = { type ->
                                pendingSingleMapExport = type
                                createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                            }
                        )
                    }

                    // Bottom-Right: Roughness & Metallic
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .width(204.dp)
                            .heightIn(max = 280.dp)
                    ) {
                        PbrAccordionCard(
                            slot = PbrAccordionSlot.BOTTOM_RIGHT_SURFACE,
                            state = state,
                            viewModel = viewModel,
                            onExportSingle = { type -> viewModel.exportIndividualMap(type, null) },
                            onSaveAsSingle = { type ->
                                pendingSingleMapExport = type
                                createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                            }
                        )
                    }
                }
            } else {
                // Mobile Portrait Layout: Central 3D Viewer + Compact 4-Panel 2x2 Accordion Grid
                Interactive3dStage(
                    renderer = pbrRenderer,
                    geometry = state.previewGeometry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (state.expandedAccordion != null) 0.44f else 0.56f)
                )

                val expandedSlot = state.expandedAccordion
                if (expandedSlot != null) {
                    // Dedicated expanded editing state on mobile without squeezing 4 open panels
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.56f)
                    ) {
                        PbrAccordionCard(
                            slot = expandedSlot,
                            state = state,
                            viewModel = viewModel,
                            onExportSingle = { type -> viewModel.exportIndividualMap(type, null) },
                            onSaveAsSingle = { type ->
                                pendingSingleMapExport = type
                                createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                            }
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.44f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                PbrAccordionCard(
                                    slot = PbrAccordionSlot.TOP_LEFT_ALBEDO,
                                    state = state,
                                    viewModel = viewModel,
                                    onExportSingle = { type -> viewModel.exportIndividualMap(type, null) },
                                    onSaveAsSingle = { type ->
                                        pendingSingleMapExport = type
                                        createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                PbrAccordionCard(
                                    slot = PbrAccordionSlot.TOP_RIGHT_NORMAL,
                                    state = state,
                                    viewModel = viewModel,
                                    onExportSingle = { type -> viewModel.exportIndividualMap(type, null) },
                                    onSaveAsSingle = { type ->
                                        pendingSingleMapExport = type
                                        createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                                    }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                PbrAccordionCard(
                                    slot = PbrAccordionSlot.BOTTOM_LEFT_DISPLACEMENT,
                                    state = state,
                                    viewModel = viewModel,
                                    onExportSingle = { type -> viewModel.exportIndividualMap(type, null) },
                                    onSaveAsSingle = { type ->
                                        pendingSingleMapExport = type
                                        createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                PbrAccordionCard(
                                    slot = PbrAccordionSlot.BOTTOM_RIGHT_SURFACE,
                                    state = state,
                                    viewModel = viewModel,
                                    onExportSingle = { type -> viewModel.exportIndividualMap(type, null) },
                                    onSaveAsSingle = { type ->
                                        pendingSingleMapExport = type
                                        createSinglePngLauncher.launch("${MaterialExporter.sanitizeFilename(state.materialTitle)}_${type.fileBaseName}.png")
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showExportDialog) {
        OverallExportDialog(
            state = state,
            viewModel = viewModel,
            onDismiss = { viewModel.toggleExportDialog(false) },
            onExportToDownloads = { viewModel.exportCompletePackage(null) },
            onExportViaSaf = {
                val safe = MaterialExporter.sanitizeFilename(state.exportConfig.materialName)
                createZipLauncher.launch("${safe}_PBR_Package.zip")
            }
        )
    }
}

@Composable
private fun PbrHeaderBar(
    materialTitle: String,
    previewGeometry: PreviewGeometry,
    onSelectGeometry: (PreviewGeometry) -> Unit,
    onSaveProject: () -> Unit,
    onOpenExport: () -> Unit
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
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onSaveProject,
                modifier = Modifier
                    .size(34.dp)
                    .background(StudioColors.SurfaceElevated, RoundedCornerShape(6.dp))
            ) {
                Icon(
                    imageVector = Icons.Default.BookmarkAdd,
                    contentDescription = "Save Project Locally",
                    tint = StudioColors.AccentCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
            Button(
                onClick = onOpenExport,
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.AccentCyan),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = StudioColors.BgCharcoal, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Export", color = StudioColors.BgCharcoal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Interactive3dStage(
    renderer: PbrMaterialRenderer,
    geometry: PreviewGeometry,
    modifier: Modifier = Modifier
) {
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
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        renderer.updateViewerState { cur ->
                            cur.copy(
                                yawDeg = cur.yawDeg + pan.x * 0.35f,
                                pitchDeg = (cur.pitchDeg + pan.y * 0.35f).coerceIn(-85f, 85f),
                                distance = (cur.distance / zoom).coerceIn(1.6f, 6.2f)
                            )
                        }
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
                text = "${geometry.label.uppercase()} • ES 2.0 GGX + Parallax",
                color = StudioColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun PbrAccordionCard(
    slot: PbrAccordionSlot,
    state: StudioUiState,
    viewModel: StudioViewModel,
    onExportSingle: (PbrMapType) -> Unit,
    onSaveAsSingle: (PbrMapType) -> Unit
) {
    val isExpanded = state.expandedAccordion == slot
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

    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (isExpanded) StudioColors.AccentCyan else StudioColors.BorderSubtle),
        modifier = Modifier.fillMaxSize()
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
                }

                IconButton(
                    onClick = { viewModel.toggleAccordion(slot) },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Expand ${slot.title}",
                        tint = StudioColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // Preview Thumbnails + Individual Export Buttons
            if (slot == PbrAccordionSlot.BOTTOM_RIGHT_SURFACE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MapThumbnailTile(
                        label = "Rough",
                        bitmap = state.mapThumbnails[PbrMapType.ROUGHNESS],
                        onTapPreview = { viewModel.open2dMapEditor(PbrMapType.ROUGHNESS) },
                        onExport = { onExportSingle(PbrMapType.ROUGHNESS) },
                        modifier = Modifier.weight(1f)
                    )
                    MapThumbnailTile(
                        label = "Metal",
                        bitmap = state.mapThumbnails[PbrMapType.METALLIC],
                        onTapPreview = { viewModel.open2dMapEditor(PbrMapType.METALLIC) },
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
                        contentDescription = "Edit ${primaryMap.title} 2D",
                        onClick = { viewModel.open2dMapEditor(primaryMap) },
                        modifier = Modifier.size(48.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = { onExportSingle(primaryMap) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("PNG", fontSize = 10.sp)
                        }
                        if (isExpanded) {
                            OutlinedButton(
                                onClick = { onSaveAsSingle(primaryMap) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("Save As", fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            if (isExpanded) {
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    when (slot) {
                        PbrAccordionSlot.TOP_LEFT_ALBEDO -> AlbedoControls(state, viewModel)
                        PbrAccordionSlot.TOP_RIGHT_NORMAL -> NormalControls(state, viewModel)
                        PbrAccordionSlot.BOTTOM_LEFT_DISPLACEMENT -> HeightControls(state, viewModel)
                        PbrAccordionSlot.BOTTOM_RIGHT_SURFACE -> RoughnessMetallicControls(state, viewModel)
                    }
                }
            }
        }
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
            contentDescription = "Edit $label 2D",
            onClick = onTapPreview,
            modifier = Modifier.size(38.dp)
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
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun Dedicated2dMapEditor(
    mapType: PbrMapType,
    bitmap: Bitmap?,
    state: StudioUiState,
    viewModel: StudioViewModel,
    onExportMap: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioColors.SurfaceGraphite,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, StudioColors.AccentCyan),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "2D Map Editor • ${mapType.title}",
                    color = StudioColors.AccentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onExportMap,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export", fontSize = 11.sp)
                    }
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.SurfaceElevated),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = StudioColors.TextPrimary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Close", color = StudioColors.TextPrimary, fontSize = 11.sp)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.48f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.BgCharcoal)
                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null && !bitmap.isRecycled) {
                    val img = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        bitmap = img,
                        contentDescription = "${mapType.title} 2D preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.52f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (mapType) {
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
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
            Text("Regenerate", fontSize = 11.sp)
        }
    }
}

@Composable
private fun HeightControls(state: StudioUiState, viewModel: StudioViewModel) {
    val h = state.pbrSettings.height
    PrecisionSliderRow("Height Scale (Parallax)", h.heightScale, 0f..1.5f, { v -> viewModel.updateHeightParams { it.copy(heightScale = v) } })
    PrecisionSliderRow("Midpoint", h.midpoint, 0.1f..0.9f, { v -> viewModel.updateHeightParams { it.copy(midpoint = v) } })
    PrecisionSliderRow("Contrast", h.contrast, 0.2f..2.5f, { v -> viewModel.updateHeightParams { it.copy(contrast = v) } })
    PrecisionSliderRow("Brightness", h.brightness, -0.4f..0.4f, { v -> viewModel.updateHeightParams { it.copy(brightness = v) } })
    PrecisionSliderRow("Black Level", h.blackLevel, 0f..0.8f, { v -> viewModel.updateHeightParams { it.copy(blackLevel = v) } })
    PrecisionSliderRow("White Level", h.whiteLevel, 0.2f..1f, { v -> viewModel.updateHeightParams { it.copy(whiteLevel = v) } })
    PrecisionSliderRow("Fine Detail", h.fineDetail, 0f..1.5f, { v -> viewModel.updateHeightParams { it.copy(fineDetail = v) } })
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
private fun RoughnessMetallicControls(state: StudioUiState, viewModel: StudioViewModel) {
    Text("Roughness", color = StudioColors.AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    RoughnessOnlyControls(state, viewModel)
    Spacer(Modifier.height(8.dp))
    Text("Metallic", color = StudioColors.AccentAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    MetallicOnlyControls(state, viewModel)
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
                    Text("Include material-settings.json", color = StudioColors.TextPrimary, fontSize = 12.sp)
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
                    Text("Save ZIP", color = StudioColors.BgCharcoal, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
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
