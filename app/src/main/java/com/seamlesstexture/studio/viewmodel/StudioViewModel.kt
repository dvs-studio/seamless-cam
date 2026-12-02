package com.seamlesstexture.studio.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.seamlesstexture.studio.export.CanonicalPackageCodec
import com.seamlesstexture.studio.export.MaterialExporter
import com.seamlesstexture.studio.gl.PbrMaterialRenderer
import com.seamlesstexture.studio.gl.SphereThumbnailResult
import com.seamlesstexture.studio.model.AlbedoParams
import com.seamlesstexture.studio.model.AspectRatioOption
import com.seamlesstexture.studio.model.CameraSettingsState
import com.seamlesstexture.studio.model.CloneSampleMode
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.EditBrushSettings
import com.seamlesstexture.studio.model.EditBrushTool
import com.seamlesstexture.studio.model.EditLayerMetadata
import com.seamlesstexture.studio.model.EditLayerUiItem
import com.seamlesstexture.studio.model.EditTilePreviewSettings
import com.seamlesstexture.studio.model.ExportConfig
import com.seamlesstexture.studio.model.HeightParams
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.ImportItemReport
import com.seamlesstexture.studio.model.MetallicParams
import com.seamlesstexture.studio.model.NormalParams
import com.seamlesstexture.studio.model.NormalizedPoint2D
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.model.PbrAccordionSlot
import com.seamlesstexture.studio.model.PbrMapType
import com.seamlesstexture.studio.model.PbrMaterialSettings
import com.seamlesstexture.studio.model.PbrProjectionMode
import com.seamlesstexture.studio.model.PbrReliefSettings
import com.seamlesstexture.studio.model.PerspectivePinCorner
import com.seamlesstexture.studio.model.PerspectivePinSpec
import com.seamlesstexture.studio.model.PreviewGeometry
import com.seamlesstexture.studio.model.RoughnessParams
import com.seamlesstexture.studio.model.SavedProjectRecord
import com.seamlesstexture.studio.model.SeamlessParams
import com.seamlesstexture.studio.model.WipManifest
import com.seamlesstexture.studio.model.WipStage
import com.seamlesstexture.studio.model.WorkspaceTab
import com.seamlesstexture.studio.processing.android.BitmapBridge
import com.seamlesstexture.studio.processing.android.ImageDecodeResult
import com.seamlesstexture.studio.processing.core.CropEngine
import com.seamlesstexture.studio.processing.core.EditLayer
import com.seamlesstexture.studio.processing.core.EditLayerStack
import com.seamlesstexture.studio.processing.core.ImageTransformEngine
import com.seamlesstexture.studio.processing.core.PerspectivePinEngine
import com.seamlesstexture.studio.processing.core.PixelBuffer
import com.seamlesstexture.studio.processing.core.RevisionGuard
import com.seamlesstexture.studio.processing.core.SeamlessProcessor
import com.seamlesstexture.studio.processing.pbr.GeneratedPbrSet
import com.seamlesstexture.studio.processing.pbr.PbrPipeline
import com.seamlesstexture.studio.processing.pbr.PbrPreTilingQa
import com.seamlesstexture.studio.processing.pbr.PbrQaReport
import com.seamlesstexture.studio.storage.ProjectRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

data class StudioUiState(
    val activeTab: WorkspaceTab = WorkspaceTab.CAPTURE,
    val cameraSettings: CameraSettingsState = CameraSettingsState(),
    val seamlessParams: SeamlessParams = SeamlessParams(),
    val pauseInspect: PauseInspectState = PauseInspectState(),
    val beforeAfterSplit: Float = 1.0f,
    val isSeamlessPanelExpanded: Boolean = false,
    val showCameraSettingsDialog: Boolean = false,
    val showBlendLevelDialog: Boolean = false,
    val countdownRemaining: Int = 0,
    val hasFlashUnit: Boolean = false,
    val isAwaitingCaptureConfirmation: Boolean = false,
    val pendingCapturePreviewBitmap: Bitmap? = null,
    val pendingCaptureAspectRatio: Float = 1.0f,
    val captureTransformSpec: ImageTransformSpec = ImageTransformSpec(),
    val isCaptureTransformPanelExpanded: Boolean = false,

    // Edit workspace state
    val hasImportedSource: Boolean = false,
    val hasSourceAlpha: Boolean = false,
    val isEditingCrop: Boolean = false,
    val isEditingPerspectivePins: Boolean = false,
    val editCropSpec: CropSpec = CropSpec(),
    val editTransformSpec: ImageTransformSpec = ImageTransformSpec(),
    val committedEditCropSpec: CropSpec = CropSpec(),
    val committedEditTransformSpec: ImageTransformSpec = ImageTransformSpec(),
    val draftPerspectivePins: PerspectivePinSpec = PerspectivePinSpec(),
    val committedPerspectivePins: PerspectivePinSpec = PerspectivePinSpec(),
    val perspectivePinUndoStack: List<PerspectivePinSpec> = emptyList(),
    val perspectivePinRedoStack: List<PerspectivePinSpec> = emptyList(),
    val showPerspectiveBefore: Boolean = false,
    val perspectivePinValidationError: String? = null,
    val perspectiveNoticeMessage: String? = null,
    val canCancelEditTransform: Boolean = false,
    val editTilePreviewSettings: EditTilePreviewSettings = EditTilePreviewSettings(),
    val editBrushSettings: EditBrushSettings = EditBrushSettings(),
    val editLayers: List<EditLayerUiItem> = emptyList(),
    val activeEditLayerLocked: Boolean = false,
    val canUndoEditLayer: Boolean = false,
    val canRedoEditLayer: Boolean = false,
    val hasCloneSourceSelected: Boolean = false,
    val editSourcePreviewBitmap: Bitmap? = null,
    val editTransformedPreviewBitmap: Bitmap? = null,
    val editPerspectivePreviewBitmap: Bitmap? = null,
    val editRawCroppedBitmap: Bitmap? = null,
    val editProcessedPreviewBitmap: Bitmap? = null,
    val editSourceAspectRatio: Float = 1.0f,
    val importBatchReports: List<ImportItemReport> = emptyList(),
    val showImportBatchDialog: Boolean = false,

    // Common prepared texture & PBR studio state
    val currentProjectId: String = UUID.randomUUID().toString(),
    val materialTitle: String = "SurfaceMaterial",
    val previewGeometry: PreviewGeometry = PreviewGeometry.SPHERE,
    val previewProjection: PbrProjectionMode = PbrProjectionMode.PERSPECTIVE,
    val previewFovDegrees: Float = 50f,
    val pbrUvTiling: Float = 1.0f,
    val pbrSettings: PbrMaterialSettings = PbrMaterialSettings(),
    val pbrReliefSettings: PbrReliefSettings = PbrReliefSettings(),
    val pbrPreviewHeightResolution: Pair<Int, Int>? = null,
    val expandedAccordion: PbrAccordionSlot? = null,
    val activeSurfaceSubTab: PbrMapType = PbrMapType.ROUGHNESS,
    val active2dMapEditor: PbrMapType? = null,
    val mapThumbnails: Map<PbrMapType, Bitmap> = emptyMap(),
    val generatingMaps: Set<PbrMapType> = emptySet(),
    val activeSourceRevision: Long = 0L,
    val activeCanonicalRevision: Long = 0L,
    val activePbrRevision: Long = 0L,
    val isEditCanonicalStale: Boolean = false,
    val isPbrStaleForSource: Boolean = false,
    val editSourceDimensions: Pair<Int, Int>? = null,
    val editCanonicalDimensions: Pair<Int, Int>? = null,
    val activeOriginalFilename: String = "",
    val activeDetectedFormat: String = "",
    val recoverableWipPrompt: WipManifest? = null,
    val qaReport: PbrQaReport? = null,
    val qaAtlasBitmaps: Map<String, Bitmap> = emptyMap(),
    val showPreTilingQaDialog: Boolean = false,
    val wipStage: WipStage = WipStage.NONE,

    // Export & background feedback
    val showExportDialog: Boolean = false,
    val exportConfig: ExportConfig = ExportConfig(),
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val busyProgress: Float = 0f,
    val statusMessage: String? = null,
    val savedProjects: List<SavedProjectRecord> = emptyList(),
    val projectThumbnails: Map<String, Bitmap> = emptyMap()
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProjectRepository(application)
    private val exporter = MaterialExporter(application)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val guardLock = Any()
    private var revisionGuard = RevisionGuard()
    private val userActiveOrRestored = AtomicBoolean(false)

    private var currentViewportAspect: Float = 1.0f
    private var activeWipOriginalFileName: String = ""
    private var activeOriginalFilename: String = "SurfaceMaterial"
    private var activeDetectedFormat: String = "PNG"

    // High-resolution source buffers retained off Compose state to keep UI responsive
    private var captureFullResSource: PixelBuffer? = null
    private var pausedFullResFile: File? = null
    private var pendingCaptureFile: File? = null
    private var immutableOriginalSource: PixelBuffer? = null
    private var editLayerStack: EditLayerStack? = null
    private val layerUndoStack = ArrayDeque<EditLayerStack>()
    private val layerRedoStack = ArrayDeque<EditLayerStack>()
    private val activeStrokePoints = mutableListOf<Pair<Float, Float>>()
    private var activeStrokePreStack: EditLayerStack? = null
    private var activePbrRendererRef: WeakReference<PbrMaterialRenderer>? = null

    private var editFullResSource: PixelBuffer? = null
    private var editPreviewBuffer: PixelBuffer? = null
    private var activePbrSource: PixelBuffer? = null
    private var activeSeamlessPreviewBuffer: PixelBuffer? = null
    private var activePbrSet: GeneratedPbrSet? = null

    private var importJob: Job? = null
    private var transformPreviewJob: Job? = null
    private var pbrRegenJob: Job? = null
    private var editPreviewJob: Job? = null

    init {
        refreshSavedProjects()
        restoreWipOrSeedStarter()
    }

    private fun nextSourceRevLocked(): RevisionGuard = synchronized(guardLock) {
        revisionGuard = revisionGuard.nextSource()
        revisionGuard
    }

    private fun nextCropRevLocked(): RevisionGuard = synchronized(guardLock) {
        revisionGuard = revisionGuard.nextCrop()
        revisionGuard
    }

    private fun nextSeamlessRevLocked(): RevisionGuard = synchronized(guardLock) {
        revisionGuard = revisionGuard.nextSeamless()
        revisionGuard
    }

    private fun nextPbrRevLocked(): RevisionGuard = synchronized(guardLock) {
        revisionGuard = revisionGuard.nextPbr()
        revisionGuard
    }

    private fun currentGuardSnapshot(): RevisionGuard = synchronized(guardLock) { revisionGuard }

    private fun restoreWipOrSeedStarter() {
        viewModelScope.launch(Dispatchers.IO) {
            val manifest = repository.loadWipManifest()
            val origFile = if (manifest != null && manifest.stage != WipStage.NONE) {
                repository.loadWipFile(manifest.originalSourceFileName)
            } else {
                null
            }
            if (manifest != null && origFile != null && !userActiveOrRestored.get()) {
                withContext(Dispatchers.Main) {
                    if (!userActiveOrRestored.get()) {
                        _uiState.update { it.copy(recoverableWipPrompt = manifest) }
                    }
                }
            }
            seedInitialProceduralTexture()
        }
    }

    fun resumeRecoverableWip() {
        val manifest = _uiState.value.recoverableWipPrompt ?: repository.loadWipManifest() ?: return
        userActiveOrRestored.set(true)
        editPreviewJob?.cancel()
        pbrRegenJob?.cancel()
        _uiState.update {
            it.copy(
                recoverableWipPrompt = null,
                isBusy = true,
                busyLabel = "Restoring \"${manifest.materialTitle}\"…",
                busyProgress = 0.25f
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val origFile = repository.loadWipFile(manifest.originalSourceFileName)
            val decoded = origFile?.let { BitmapBridge.decodeFileWithExif(it, maxLongSide = 3072) }
            if (decoded == null) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = "Recoverable WIP source file was missing."
                        )
                    }
                }
                return@launch
            }
            try {
                val rawBuf = BitmapBridge.fromBitmap(decoded).mirrored(manifest.mirrorX, manifest.mirrorY)
                val restoredGuard = synchronized(guardLock) {
                    revisionGuard = RevisionGuard(
                        sourceRevision = manifest.sourceRevision.coerceAtLeast(1L),
                        cropRevision = manifest.cropRevision.coerceAtLeast(1L),
                        seamlessRevision = manifest.seamlessRevision.coerceAtLeast(1L),
                        pbrRevision = manifest.pbrRevision.coerceAtLeast(1L)
                    )
                    revisionGuard
                }
                activeWipOriginalFileName = manifest.originalSourceFileName
                activeOriginalFilename = manifest.originalFilename
                activeDetectedFormat = manifest.detectedFormat
                immutableOriginalSource = rawBuf
                val restoredStack = loadLayerStackFromFiles(
                    metadataList = manifest.layers,
                    activeLayerId = manifest.activeLayerId,
                    baseWidth = rawBuf.width,
                    baseHeight = rawBuf.height,
                    fileResolver = { asset -> repository.loadWipLayerFile(asset) },
                    fallbackSource = rawBuf
                )
                editLayerStack = restoredStack
                layerUndoStack.clear()
                layerRedoStack.clear()
                activeStrokePoints.clear()
                activeStrokePreStack = null
                val compositedSource = restoredStack.flattenVisible()
                editFullResSource = compositedSource
                val previewBmp = downscaleForPreview(BitmapBridge.toBitmap(compositedSource), 1200)
                decoded.recycle()
                val workingForCrop = resolveWorkingSourceForCrop(compositedSource, manifest.perspectivePinSpec)
                val previewBufBmp = downscaleForPreview(BitmapBridge.toBitmap(workingForCrop), 512)
                editPreviewBuffer = BitmapBridge.fromBitmap(previewBufBmp).also { previewBufBmp.recycle() }
                activePbrSource = compositedSource

                val srcAspect = workingForCrop.width.toFloat() / workingForCrop.height.toFloat().coerceAtLeast(1f)
                val (prevW, prevH) = CropEngine.computeTargetDimensions(workingForCrop.width, workingForCrop.height, manifest.cropSpec, maxLongSide = 768)
                val rawCropped = ImageTransformEngine.applyTransformAndCrop(workingForCrop, manifest.editTransformSpec, manifest.cropSpec, prevW, prevH)
                val rawCroppedBmp = BitmapBridge.toBitmap(rawCropped)

                val (canonW, canonH) = CropEngine.computeTargetDimensions(workingForCrop.width, workingForCrop.height, manifest.cropSpec, maxLongSide = 1024)
                val canonicalWork = SeamlessProcessor.process(
                    source = compositedSource,
                    cropSpec = manifest.cropSpec,
                    params = manifest.seamlessParams,
                    targetWidth = canonW,
                    targetHeight = canonH,
                    transformSpec = manifest.editTransformSpec,
                    perspectivePinSpec = manifest.perspectivePinSpec
                )
                activeSeamlessPreviewBuffer = canonicalWork
                val processedBmp = BitmapBridge.toBitmap(canonicalWork)
                val xformedPreviewBmp = if (manifest.editTransformSpec.isIdentity && !(manifest.perspectivePinSpec.isApplied && !manifest.perspectivePinSpec.isIdentity())) {
                    null
                } else {
                    editPreviewBuffer?.let { BitmapBridge.toBitmap(ImageTransformEngine.applyTransform(it, manifest.editTransformSpec)) }
                }

                val pbr = PbrPipeline.generateAll(canonicalWork, manifest.pbrSettings, manifest.seamlessParams.seed)
                activePbrSet = pbr
                val thumbs = buildBitmapMap(pbr)
                val qa = PbrPreTilingQa.evaluatePbrSet(restoredGuard.sourceRevision, canonicalWork, pbr)
                val atlases = buildQaAtlasMap(canonicalWork, pbr)
                val hasAlpha = compositedSource.hasTransparency() || canonicalWork.hasTransparency()

                val restoreTab = when (manifest.stage) {
                    WipStage.IMPORTED, WipStage.CROPPING, WipStage.SEAMLESS_PREPARED -> WorkspaceTab.EDIT
                    else -> WorkspaceTab.PBR
                }

                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            activeTab = restoreTab,
                            currentProjectId = manifest.projectId,
                            materialTitle = manifest.materialTitle,
                            exportConfig = it.exportConfig.copy(materialName = manifest.materialTitle),
                            hasImportedSource = true,
                            hasSourceAlpha = hasAlpha,
                            isEditingCrop = manifest.stage == WipStage.CROPPING || manifest.stage == WipStage.IMPORTED,
                            isEditingPerspectivePins = false,
                            editCropSpec = manifest.cropSpec,
                            editTransformSpec = manifest.editTransformSpec,
                            committedEditCropSpec = manifest.cropSpec,
                            committedEditTransformSpec = manifest.editTransformSpec,
                            draftPerspectivePins = manifest.perspectivePinSpec,
                            committedPerspectivePins = manifest.perspectivePinSpec,
                            perspectivePinUndoStack = emptyList(),
                            perspectivePinRedoStack = emptyList(),
                            showPerspectiveBefore = false,
                            perspectivePinValidationError = null,
                            editTilePreviewSettings = manifest.editTilePreviewSettings.clamped(),
                            editBrushSettings = EditBrushSettings(),
                            editLayers = restoredStack.uiItems(),
                            activeEditLayerLocked = restoredStack.activeLayer?.locked == true,
                            canUndoEditLayer = false,
                            canRedoEditLayer = false,
                            hasCloneSourceSelected = false,
                            canCancelEditTransform = manifest.stage != WipStage.CROPPING && manifest.stage != WipStage.IMPORTED,
                            captureTransformSpec = manifest.captureTransformSpec,
                            editSourcePreviewBitmap = previewBmp,
                            editTransformedPreviewBitmap = xformedPreviewBmp,
                            editPerspectivePreviewBitmap = null,
                            editRawCroppedBitmap = rawCroppedBmp,
                            editProcessedPreviewBitmap = processedBmp,
                            editSourceAspectRatio = srcAspect,
                            editSourceDimensions = workingForCrop.width to workingForCrop.height,
                            editCanonicalDimensions = canonicalWork.width to canonicalWork.height,
                            activeOriginalFilename = manifest.originalFilename,
                            activeDetectedFormat = manifest.detectedFormat,
                            activeSourceRevision = restoredGuard.sourceRevision,
                            activeCanonicalRevision = restoredGuard.seamlessRevision,
                            activePbrRevision = restoredGuard.pbrRevision,
                            isEditCanonicalStale = false,
                            isPbrStaleForSource = false,
                            generatingMaps = emptySet(),
                            seamlessParams = manifest.seamlessParams,
                            pbrSettings = manifest.pbrSettings,
                            pbrReliefSettings = manifest.reliefSettings.clamped(),
                            previewGeometry = manifest.previewGeometry,
                            previewProjection = manifest.previewProjection,
                            previewFovDegrees = manifest.previewFovDegrees,
                            pbrUvTiling = manifest.pbrUvTiling,
                            cameraSettings = it.cameraSettings.copy(mirrorX = manifest.mirrorX, mirrorY = manifest.mirrorY),
                            mapThumbnails = thumbs,
                            qaReport = qa,
                            qaAtlasBitmaps = atlases,
                            wipStage = manifest.stage,
                            pauseInspect = if (restoreTab == WorkspaceTab.EDIT) {
                                PauseInspectState(isCameraPaused = true, isInspectionEnabled = false)
                            } else {
                                it.pauseInspect
                            },
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = "Restored active WIP \"${manifest.materialTitle}\"."
                        )
                    }
                }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = e.message ?: "Could not restore WIP session."
                        )
                    }
                }
            }
        }
    }

    fun discardRecoverableWip() {
        _uiState.update { it.copy(recoverableWipPrompt = null) }
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearWip()
        }
    }

    fun discardActiveWip() {
        importJob?.cancel()
        transformPreviewJob?.cancel()
        editPreviewJob?.cancel()
        pbrRegenJob?.cancel()
        userActiveOrRestored.set(false)
        synchronized(guardLock) {
            revisionGuard = RevisionGuard()
        }
        activeWipOriginalFileName = ""
        activeOriginalFilename = "SurfaceMaterial"
        activeDetectedFormat = "PNG"
        immutableOriginalSource = null
        editLayerStack = null
        layerUndoStack.clear()
        layerRedoStack.clear()
        activeStrokePoints.clear()
        activeStrokePreStack = null
        editFullResSource = null
        editPreviewBuffer = null
        activePbrSource = null
        activeSeamlessPreviewBuffer = null
        activePbrSet = null
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearWip()
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        recoverableWipPrompt = null,
                        hasImportedSource = false,
                        hasSourceAlpha = false,
                        isEditingCrop = false,
                        isEditingPerspectivePins = false,
                        draftPerspectivePins = PerspectivePinSpec(),
                        committedPerspectivePins = PerspectivePinSpec(),
                        perspectivePinUndoStack = emptyList(),
                        perspectivePinRedoStack = emptyList(),
                        showPerspectiveBefore = false,
                        perspectivePinValidationError = null,
                        perspectiveNoticeMessage = null,
                        editBrushSettings = EditBrushSettings(),
                        editLayers = emptyList(),
                        activeEditLayerLocked = false,
                        canUndoEditLayer = false,
                        canRedoEditLayer = false,
                        hasCloneSourceSelected = false,
                        editSourcePreviewBitmap = null,
                        editTransformedPreviewBitmap = null,
                        editPerspectivePreviewBitmap = null,
                        editRawCroppedBitmap = null,
                        editProcessedPreviewBitmap = null,
                        editSourceDimensions = null,
                        editCanonicalDimensions = null,
                        activeOriginalFilename = "",
                        activeDetectedFormat = "",
                        activeSourceRevision = 0L,
                        activeCanonicalRevision = 0L,
                        activePbrRevision = 0L,
                        isEditCanonicalStale = false,
                        isPbrStaleForSource = false,
                        generatingMaps = emptySet(),
                        wipStage = WipStage.NONE,
                        materialTitle = "SurfaceMaterial",
                        exportConfig = it.exportConfig.copy(materialName = "SurfaceMaterial"),
                        statusMessage = "Discarded active WIP session."
                    )
                }
                seedInitialProceduralTexture()
            }
        }
    }

    private fun seedInitialProceduralTexture() {
        viewModelScope.launch(Dispatchers.Default) {
            if (userActiveOrRestored.get() || currentGuardSnapshot().sourceRevision > 0L) return@launch
            val size = 256
            val pixels = IntArray(size * size)
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val checker = ((x / 32) + (y / 32)) % 2 == 0
                    val wave = kotlin.math.sin(x * 0.12f) * kotlin.math.cos(y * 0.12f)
                    val base = if (checker) 136 else 98
                    val v = (base + (wave * 24f).toInt()).coerceIn(30, 225)
                    pixels[y * size + x] = PixelBuffer.argb(255, v, (v * 0.96f).toInt(), (v * 0.9f).toInt())
                }
            }
            if (userActiveOrRestored.get() || currentGuardSnapshot().sourceRevision > 0L) return@launch
            val starter = PixelBuffer(size, size, pixels)
            val settings = _uiState.value.pbrSettings
            val seed = _uiState.value.seamlessParams.seed
            val pbr = PbrPipeline.generateAll(starter, settings, seed)
            val qa = PbrPreTilingQa.evaluatePbrSet(0L, starter, pbr)
            val atlases = buildQaAtlasMap(starter, pbr)
            val thumbs = buildBitmapMap(pbr)
            withContext(Dispatchers.Main) {
                // Never clobber an active imported/captured texture if user started while starter computed
                if (userActiveOrRestored.get() || currentGuardSnapshot().sourceRevision > 0L) return@withContext
                activePbrSource = starter
                activeSeamlessPreviewBuffer = starter
                activePbrSet = pbr
                _uiState.update {
                    it.copy(
                        mapThumbnails = thumbs,
                        qaReport = qa,
                        qaAtlasBitmaps = atlases
                    )
                }
            }
        }
    }

    fun selectTab(tab: WorkspaceTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == WorkspaceTab.PROJECTS) {
            refreshSavedProjects()
        }
    }

    fun updateViewportAspect(aspect: Float) {
        if (aspect.isFinite() && aspect > 0.1f) {
            currentViewportAspect = aspect
        }
    }

    fun setHasFlashUnit(hasFlash: Boolean) {
        _uiState.update { it.copy(hasFlashUnit = hasFlash) }
    }

    fun toggleCameraSettingsDialog(show: Boolean) {
        _uiState.update { it.copy(showCameraSettingsDialog = show) }
    }

    fun updateCameraSettings(transform: (CameraSettingsState) -> CameraSettingsState) {
        _uiState.update { state ->
            val updated = transform(state.cameraSettings)
            state.copy(cameraSettings = updated)
        }
    }

    fun setCaptureAspectRatio(ratio: AspectRatioOption) {
        _uiState.update { it.copy(cameraSettings = it.cameraSettings.copy(aspectRatio = ratio)) }
    }

    fun toggleCaptureTransformPanel() {
        _uiState.update { it.copy(isCaptureTransformPanelExpanded = !it.isCaptureTransformPanelExpanded) }
    }

    fun updateCaptureTransform(transform: (ImageTransformSpec) -> ImageTransformSpec) {
        nextCropRevLocked()
        _uiState.update { state ->
            state.copy(captureTransformSpec = transform(state.captureTransformSpec).clamped())
        }
    }

    fun rotateCapture90(deltaTurns: Int) {
        updateCaptureTransform { it.rotatedBy90(deltaTurns) }
    }

    fun resetCaptureTransform() {
        updateCaptureTransform { ImageTransformSpec() }
    }

    fun toggleSeamlessPanel() {
        _uiState.update { it.copy(isSeamlessPanelExpanded = !it.isSeamlessPanelExpanded) }
    }

    fun toggleBlendLevelDialog(show: Boolean) {
        _uiState.update { it.copy(showBlendLevelDialog = show) }
    }

    fun updateSeamlessParams(transform: (SeamlessParams) -> SeamlessParams) {
        _uiState.update { state ->
            val next = transform(state.seamlessParams).clamped()
            val markEditStale = state.activeTab == WorkspaceTab.EDIT && !state.isEditingCrop && state.hasImportedSource
            state.copy(
                seamlessParams = next,
                isEditCanonicalStale = if (markEditStale) true else state.isEditCanonicalStale,
                isPbrStaleForSource = if (markEditStale && (state.wipStage == WipStage.PBR_READY || state.wipStage == WipStage.SAVED)) true else state.isPbrStaleForSource
            )
        }
        val st = _uiState.value
        if (st.activeTab == WorkspaceTab.EDIT && !st.isEditingCrop && st.hasImportedSource) {
            refreshEditPreviewBuffer()
        }
    }

    fun randomiseSeed() {
        val nextSeed = Random.nextLong(1L, 999_999L)
        updateSeamlessParams { it.copy(seed = nextSeed, seedLocked = false) }
    }

    fun toggleSeedLocked() {
        updateSeamlessParams { it.copy(seedLocked = !it.seedLocked) }
    }

    fun resetSeamlessParams() {
        _uiState.update { state ->
            val preservedSeed = if (state.seamlessParams.seedLocked) state.seamlessParams.seed else 1337L
            val markEditStale = state.activeTab == WorkspaceTab.EDIT && !state.isEditingCrop && state.hasImportedSource
            state.copy(
                seamlessParams = SeamlessParams(seed = preservedSeed, seedLocked = state.seamlessParams.seedLocked),
                beforeAfterSplit = 1.0f,
                isEditCanonicalStale = if (markEditStale) true else state.isEditCanonicalStale,
                isPbrStaleForSource = if (markEditStale && (state.wipStage == WipStage.PBR_READY || state.wipStage == WipStage.SAVED)) true else state.isPbrStaleForSource
            )
        }
        val st = _uiState.value
        if (st.activeTab == WorkspaceTab.EDIT && !st.isEditingCrop && st.hasImportedSource) {
            refreshEditPreviewBuffer()
        }
    }

    fun updateBeforeAfterSplit(value: Float) {
        _uiState.update { it.copy(beforeAfterSplit = value.coerceIn(0f, 1f)) }
    }

    // ---- Pause & Seamless Inspection State Machine ----

    private fun currentTileAspect(state: StudioUiState): Float =
        if (state.activeTab == WorkspaceTab.EDIT) {
            state.editCropSpec.aspectRatio.aspectRatio
        } else {
            state.cameraSettings.aspectRatio.aspectRatio
        }

    fun pauseCameraAndPreserveFrame(onNeedFullResSnapshot: ((File) -> Unit)? = null) {
        _uiState.update { state ->
            state.copy(
                pauseInspect = state.pauseInspect.copy(
                    isCameraPaused = true
                )
            )
        }
        if (onNeedFullResSnapshot != null && _uiState.value.activeTab == WorkspaceTab.CAPTURE) {
            val tempFile = File(getApplication<Application>().cacheDir, "paused_fullres_${System.currentTimeMillis()}.jpg")
            pausedFullResFile = tempFile
            onNeedFullResSnapshot(tempFile)
        }
    }

    fun onPausedFullResCaptured(file: File) {
        pausedFullResFile = file
    }

    fun resumeLiveCamera() {
        pausedFullResFile?.delete()
        pausedFullResFile = null
        _uiState.update { state ->
            state.copy(pauseInspect = state.pauseInspect.resumeLiveCamera())
        }
    }

    fun setInspectionEnabled(enabled: Boolean, viewportAspect: Float = currentViewportAspect) {
        updateViewportAspect(viewportAspect)
        _uiState.update { state ->
            val tileAspect = currentTileAspect(state)
            val next = if (enabled) {
                state.pauseInspect.enableInspection(viewportAspect = viewportAspect, tileAspect = tileAspect)
            } else {
                state.pauseInspect.exitInspectionInstantRestore()
            }
            state.copy(pauseInspect = next)
        }
    }

    fun setInspectionRepetitionCount(count: Int) {
        _uiState.update { state ->
            state.copy(
                pauseInspect = state.pauseInspect.copy(
                    repetitionCount = count.coerceIn(3, 13),
                    isInspectionEnabled = true,
                    isCameraPaused = true
                )
            )
        }
    }

    fun adjustInspectionZoom(delta: Float, viewportAspect: Float = currentViewportAspect) {
        updateViewportAspect(viewportAspect)
        _uiState.update { state ->
            val tileAspect = currentTileAspect(state)
            val cur = state.pauseInspect
            val targetZoom = (cur.zoom + delta).coerceIn(0.18f, 4.0f)
            val next = cur.applyZoomAndPan(
                zoom = targetZoom,
                panX = cur.panX,
                panY = cur.panY,
                viewportAspect = viewportAspect,
                tileAspect = tileAspect,
                minRepetitions = if (cur.isInspectionEnabled) 5 else 3
            ).copy(isInspectionEnabled = cur.isInspectionEnabled || targetZoom < 0.99f)
            state.copy(pauseInspect = next)
        }
    }

    fun setInspectionZoomAndPan(
        zoom: Float,
        panX: Float,
        panY: Float,
        viewportAspect: Float = currentViewportAspect
    ) {
        updateViewportAspect(viewportAspect)
        _uiState.update { state ->
            val tileAspect = currentTileAspect(state)
            val cur = state.pauseInspect
            val next = cur.applyZoomAndPan(
                zoom = zoom,
                panX = panX,
                panY = panY,
                viewportAspect = viewportAspect,
                tileAspect = tileAspect,
                minRepetitions = if (cur.isInspectionEnabled) 5 else 3
            ).copy(isInspectionEnabled = cur.isInspectionEnabled || zoom < 0.99f)
            state.copy(pauseInspect = next)
        }
    }

    fun fitInspectionGrid(viewportAspect: Float = currentViewportAspect) {
        updateViewportAspect(viewportAspect)
        _uiState.update { state ->
            val tileAspect = currentTileAspect(state)
            state.copy(
                pauseInspect = state.pauseInspect.fitGrid(
                    viewportAspect = viewportAspect,
                    tileAspect = tileAspect
                )
            )
        }
    }

    fun resetInspectionView() {
        _uiState.update { state ->
            val tileAspect = currentTileAspect(state)
            state.copy(
                pauseInspect = state.pauseInspect.resetView(
                    viewportAspect = currentViewportAspect,
                    tileAspect = tileAspect
                )
            )
        }
    }

    fun updateCountdown(seconds: Int) {
        _uiState.update { it.copy(countdownRemaining = seconds) }
    }

    fun stageCapturedFileForReview(file: File) {
        viewModelScope.launch(Dispatchers.Default) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isBusy = true, busyLabel = "Preparing capture preview…", busyProgress = 0.35f) }
            }
            try {
                val previewBmp = BitmapBridge.decodeFileWithExif(file, maxLongSide = 1280)
                    ?: throw IllegalStateException("Captured photo could not be decoded.")
                pendingCaptureFile = file
                val aspect = previewBmp.width.toFloat() / previewBmp.height.toFloat().coerceAtLeast(1f)
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isAwaitingCaptureConfirmation = true,
                            pendingCapturePreviewBitmap = previewBmp,
                            pendingCaptureAspectRatio = aspect,
                            pauseInspect = it.pauseInspect.copy(isCameraPaused = true),
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = "Capture paused for review. Zoom out/inspect 3×3 or tap Proceed to PBR."
                        )
                    }
                }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            statusMessage = e.message ?: "Could not stage captured photo."
                        )
                    }
                }
            }
        }
    }

    fun retakePendingCapture() {
        pendingCaptureFile?.delete()
        pendingCaptureFile = null
        pausedFullResFile?.delete()
        pausedFullResFile = null
        _uiState.update {
            it.copy(
                isAwaitingCaptureConfirmation = false,
                pendingCapturePreviewBitmap = null,
                pauseInspect = it.pauseInspect.resumeLiveCamera()
            )
        }
    }

    fun confirmPendingCaptureToPbr() {
        val file = pendingCaptureFile ?: pausedFullResFile ?: return
        processFullResolutionCaptureFile(file)
    }

    // ---- Full-Resolution Capture Processing ----

    fun processFullResolutionCaptureFile(file: File) {
        userActiveOrRestored.set(true)
        editPreviewJob?.cancel()
        pbrRegenJob?.cancel()
        val rev = nextSourceRevLocked()

        viewModelScope.launch(Dispatchers.Default) {
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        recoverableWipPrompt = null,
                        isBusy = true,
                        busyLabel = "Processing full-resolution capture…",
                        busyProgress = 0.05f,
                        wipStage = WipStage.IMPORTED
                    )
                }
            }
            try {
                val bmp = BitmapBridge.decodeFileWithExif(file, maxLongSide = 4096)
                    ?: throw IllegalStateException("Captured photo could not be decoded.")
                val state = _uiState.value
                val rawBuffer = BitmapBridge.fromBitmap(bmp)
                bmp.recycle()

                val origWipName = "wip_capture_${rev.sourceRevision}.jpg"
                repository.saveWipOriginalStream(origWipName) { FileInputStream(file) }
                activeWipOriginalFileName = origWipName
                activeOriginalFilename = file.name
                activeDetectedFormat = "JPEG"

                val fullBuffer = rawBuffer.mirrored(
                    mirrorX = state.cameraSettings.mirrorX,
                    mirrorY = state.cameraSettings.mirrorY
                )
                val initialStack = EditLayerStack.fromSource(fullBuffer, "Background")
                immutableOriginalSource = fullBuffer
                editLayerStack = initialStack
                layerUndoStack.clear()
                layerRedoStack.clear()
                activeStrokePoints.clear()
                activeStrokePreStack = null
                captureFullResSource = fullBuffer
                activePbrSource = fullBuffer
                editFullResSource = fullBuffer
                val previewBufBmp = downscaleForPreview(BitmapBridge.toBitmap(fullBuffer), 512)
                editPreviewBuffer = BitmapBridge.fromBitmap(previewBufBmp).also { previewBufBmp.recycle() }

                val cropSpec = CropSpec(aspectRatio = state.cameraSettings.aspectRatio)
                val transformSpec = state.captureTransformSpec.clamped()
                val (workW, workH) = CropEngine.computeTargetDimensions(fullBuffer.width, fullBuffer.height, cropSpec, maxLongSide = 1024)

                val processed = SeamlessProcessor.process(
                    source = fullBuffer,
                    cropSpec = cropSpec,
                    params = state.seamlessParams,
                    targetWidth = workW,
                    targetHeight = workH,
                    onProgress = { p -> _uiState.update { it.copy(busyProgress = p * 0.55f) } },
                    isCancelled = { !currentGuardSnapshot().matchesSource(rev.sourceRevision) },
                    transformSpec = transformSpec
                )
                activeSeamlessPreviewBuffer = processed
                val pbr = PbrPipeline.generateAll(
                    seamlessBase = processed,
                    settings = state.pbrSettings,
                    seed = state.seamlessParams.seed,
                    onProgress = { p -> _uiState.update { it.copy(busyProgress = 0.55f + p * 0.35f) } }
                )
                activePbrSet = pbr
                val thumbs = buildBitmapMap(pbr)
                val qa = PbrPreTilingQa.evaluatePbrSet(rev.sourceRevision, processed, pbr)
                val atlases = buildQaAtlasMap(processed, pbr)
                val rawCroppedBmp = BitmapBridge.toBitmap(
                    ImageTransformEngine.applyTransformAndCrop(fullBuffer, transformSpec, cropSpec, workW, workH)
                )
                val processedBmp = BitmapBridge.toBitmap(processed)
                val srcPreviewBmp = downscaleForPreview(BitmapBridge.toBitmap(fullBuffer), 1200)
                val xformedPreviewBmp = if (transformSpec.isIdentity) {
                    null
                } else {
                    editPreviewBuffer?.let { BitmapBridge.toBitmap(ImageTransformEngine.applyTransform(it, transformSpec)) }
                }

                val newId = UUID.randomUUID().toString()
                val title = "Capture_${SimpleDateFormat("HHmmss", Locale.US).format(Date())}"
                pendingCaptureFile = null
                pausedFullResFile = null

                if (!currentGuardSnapshot().matchesSource(rev.sourceRevision)) return@launch

                val updatedState = state.copy(
                    editCropSpec = cropSpec,
                    editTransformSpec = transformSpec,
                    committedEditCropSpec = cropSpec,
                    committedEditTransformSpec = transformSpec
                )
                persistWipCheckpoint(
                    projectId = newId,
                    rev = rev,
                    stage = WipStage.PBR_READY,
                    title = title,
                    source = fullBuffer,
                    cropSpec = cropSpec,
                    state = updatedState
                )

                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            currentProjectId = newId,
                            materialTitle = title,
                            exportConfig = it.exportConfig.copy(materialName = title),
                            editCropSpec = cropSpec,
                            editTransformSpec = transformSpec,
                            committedEditCropSpec = cropSpec,
                            committedEditTransformSpec = transformSpec,
                            editBrushSettings = EditBrushSettings(),
                            editLayers = initialStack.uiItems(),
                            activeEditLayerLocked = false,
                            canUndoEditLayer = false,
                            canRedoEditLayer = false,
                            hasCloneSourceSelected = false,
                            canCancelEditTransform = true,
                            editSourcePreviewBitmap = srcPreviewBmp,
                            editTransformedPreviewBitmap = xformedPreviewBmp,
                            editSourceAspectRatio = fullBuffer.width.toFloat() / fullBuffer.height.toFloat().coerceAtLeast(1f),
                            editRawCroppedBitmap = rawCroppedBmp,
                            editProcessedPreviewBitmap = processedBmp,
                            editSourceDimensions = fullBuffer.width to fullBuffer.height,
                            editCanonicalDimensions = processed.width to processed.height,
                            activeOriginalFilename = file.name,
                            activeDetectedFormat = "JPEG",
                            activeSourceRevision = rev.sourceRevision,
                            activeCanonicalRevision = rev.seamlessRevision,
                            activePbrRevision = rev.pbrRevision,
                            isEditCanonicalStale = false,
                            isPbrStaleForSource = false,
                            generatingMaps = emptySet(),
                            hasImportedSource = true,
                            hasSourceAlpha = false,
                            isEditingCrop = false,
                            isEditingPerspectivePins = false,
                            draftPerspectivePins = PerspectivePinSpec(),
                            committedPerspectivePins = PerspectivePinSpec(),
                            perspectivePinUndoStack = emptyList(),
                            perspectivePinRedoStack = emptyList(),
                            perspectivePinValidationError = null,
                            perspectiveNoticeMessage = null,
                            editPerspectivePreviewBitmap = null,
                            mapThumbnails = thumbs,
                            qaReport = qa,
                            qaAtlasBitmaps = atlases,
                            showPreTilingQaDialog = !qa.allPassed,
                            wipStage = WipStage.PBR_READY,
                            activeTab = WorkspaceTab.PBR,
                            isAwaitingCaptureConfirmation = false,
                            pendingCapturePreviewBitmap = null,
                            pauseInspect = it.pauseInspect.resumeLiveCamera(),
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = if (qa.allPassed) {
                                "Material generated (${processed.width}×${processed.height}); 3×3 QA passed."
                            } else {
                                "Material generated; 3×3 QA flagged ${qa.failedItems.firstOrNull() ?: "seam warning"}."
                            }
                        )
                    }
                }
                saveCurrentProjectInternal()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            statusMessage = e.message ?: "Capture processing failed."
                        )
                    }
                }
            }
        }
    }

    fun usePausedFrameIfAvailable(onTriggerFallbackCapture: () -> Unit) {
        val staged = pendingCaptureFile ?: pausedFullResFile
        if (staged != null && staged.exists() && staged.length() > 0L) {
            processFullResolutionCaptureFile(staged)
        } else {
            onTriggerFallbackCapture()
        }
    }

    // ---- Edit Workspace: Single & Multi-Import + Non-Destructive Cropping ----

    fun importPhotoFromUri(uri: Uri) {
        importMultiplePhotos(listOf(uri))
    }

    fun dismissImportBatchDialog() {
        _uiState.update { it.copy(showImportBatchDialog = false) }
    }

    fun importMultiplePhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        userActiveOrRestored.set(true)
        val boundedUris = uris.take(10)
        importJob?.cancel()
        editPreviewJob?.cancel()
        pbrRegenJob?.cancel()

        importJob = viewModelScope.launch(Dispatchers.IO) {
            val reports = mutableListOf<ImportItemReport>()
            val total = boundedUris.size
            val app = getApplication<Application>()

            var pendingActiveUri: Uri? = null
            var pendingActiveResult: ImageDecodeResult.Success? = null
            var pendingActiveRaw: PixelBuffer? = null
            var pendingActivePreview: Bitmap? = null

            fun flushPendingToSavedProjects() {
                val prevResult = pendingActiveResult ?: return
                val prevRaw = pendingActiveRaw ?: return
                val prevPreview = pendingActivePreview ?: return
                val cleanPrevName = prevResult.displayName.substringBeforeLast('.').ifBlank { "ImportedTexture" }
                val cropSpec = CropSpec(aspectRatio = _uiState.value.cameraSettings.aspectRatio)
                val savedBmp = BitmapBridge.toBitmap(prevRaw)
                val rec = SavedProjectRecord(
                    id = UUID.randomUUID().toString(),
                    name = cleanPrevName,
                    updatedAtEpochMs = System.currentTimeMillis(),
                    sourceWidth = prevRaw.width,
                    sourceHeight = prevRaw.height,
                    cropSpec = cropSpec,
                    seamlessParams = _uiState.value.seamlessParams,
                    pbrSettings = _uiState.value.pbrSettings,
                    previewGeometry = _uiState.value.previewGeometry
                )
                repository.saveProject(rec, savedBmp, prevPreview)
                savedBmp.recycle()
                prevPreview.recycle()
                pendingActiveUri = null
                pendingActiveResult = null
                pendingActiveRaw = null
                pendingActivePreview = null
            }

            for ((index, uri) in boundedUris.withIndex()) {
                coroutineContext.ensureActive()
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = true,
                            busyLabel = if (total == 1) "Importing photograph…" else "Importing ${index + 1} / $total…",
                            busyProgress = (index + 0.25f) / total.toFloat()
                        )
                    }
                }

                BitmapBridge.tryTakePersistableReadPermission(app, uri)
                when (val result = BitmapBridge.decodeUriDetailed(app, uri, maxLongSide = 3072)) {
                    is ImageDecodeResult.Failure -> {
                        reports += ImportItemReport(
                            displayName = result.displayName,
                            formatLabel = result.format.label,
                            succeeded = false,
                            message = result.message
                        )
                    }
                    is ImageDecodeResult.Success -> {
                        // Persist any earlier candidate to Saved Projects before holding this one (bounds RAM to 1 image)
                        flushPendingToSavedProjects()

                        val bmp = result.bitmap
                        val rawBuffer = BitmapBridge.fromBitmap(bmp)
                        val previewBmp = downscaleForPreview(bmp, 1200)
                        if (previewBmp !== bmp) bmp.recycle()

                        pendingActiveUri = uri
                        pendingActiveResult = result
                        pendingActiveRaw = rawBuffer
                        pendingActivePreview = previewBmp

                        reports += ImportItemReport(
                            displayName = result.displayName,
                            formatLabel = result.format.label,
                            succeeded = true,
                            message = "${result.originalWidth}×${result.originalHeight}"
                        )
                    }
                }
            }

            val finalUri = pendingActiveUri
            val finalResult = pendingActiveResult
            val finalRaw = pendingActiveRaw
            val finalPreview = pendingActivePreview
            if (finalUri != null && finalResult != null && finalRaw != null && finalPreview != null) {
                val cleanBaseName = finalResult.displayName.substringBeforeLast('.').ifBlank { "ImportedTexture" }
                val rev = nextSourceRevLocked()
                val wipName = "wip_import_${rev.sourceRevision}.${finalResult.format.extension}"
                val storedWipFile = repository.saveWipOriginalStream(wipName) {
                    app.contentResolver.openInputStream(finalUri)
                } ?: run {
                    val fallbackBmp = BitmapBridge.toBitmap(finalRaw)
                    val savedFallback = repository.saveWipBitmapPng("wip_import_${rev.sourceRevision}.png", fallbackBmp)
                    fallbackBmp.recycle()
                    savedFallback
                }

                activeWipOriginalFileName = storedWipFile.name
                activeOriginalFilename = finalResult.displayName
                activeDetectedFormat = finalResult.format.label
                immutableOriginalSource = finalRaw
                val initialStack = EditLayerStack.fromSource(finalRaw, "Background")
                editLayerStack = initialStack
                layerUndoStack.clear()
                layerRedoStack.clear()
                activeStrokePoints.clear()
                activeStrokePreStack = null
                editFullResSource = finalRaw
                val fastBmp = downscaleForPreview(finalPreview, 512)
                editPreviewBuffer = BitmapBridge.fromBitmap(fastBmp).also {
                    if (fastBmp !== finalPreview) fastBmp.recycle()
                }
                activePbrSource = finalRaw

                val cropSpec = CropSpec(aspectRatio = _uiState.value.cameraSettings.aspectRatio)
                val identityTransform = ImageTransformSpec()
                val identityPins = PerspectivePinSpec(
                    outputWidth = finalRaw.width.coerceIn(64, 4096),
                    outputHeight = finalRaw.height.coerceIn(64, 4096),
                    fillTransparentOutside = finalRaw.hasTransparency()
                )
                val hasAlpha = finalRaw.hasTransparency()
                val projectId = UUID.randomUUID().toString()
                val aspect = finalRaw.width.toFloat() / finalRaw.height.toFloat().coerceAtLeast(1f)
                val st = _uiState.value
                persistWipCheckpoint(
                    projectId = projectId,
                    rev = rev,
                    stage = WipStage.CROPPING,
                    title = cleanBaseName,
                    source = finalRaw,
                    cropSpec = cropSpec,
                    state = st.copy(
                        editTransformSpec = identityTransform,
                        committedPerspectivePins = identityPins,
                        cameraSettings = st.cameraSettings.copy(mirrorX = false, mirrorY = false)
                    )
                )

                withContext(Dispatchers.Main) {
                    _uiState.update { cur ->
                        cur.copy(
                            recoverableWipPrompt = null,
                            activeTab = WorkspaceTab.EDIT,
                            currentProjectId = projectId,
                            materialTitle = cleanBaseName,
                            exportConfig = cur.exportConfig.copy(materialName = cleanBaseName),
                            hasImportedSource = true,
                            hasSourceAlpha = hasAlpha,
                            isEditingCrop = true,
                            isEditingPerspectivePins = false,
                            editCropSpec = cropSpec,
                            editTransformSpec = identityTransform,
                            committedEditCropSpec = cropSpec,
                            committedEditTransformSpec = identityTransform,
                            draftPerspectivePins = identityPins,
                            committedPerspectivePins = identityPins,
                            perspectivePinUndoStack = emptyList(),
                            perspectivePinRedoStack = emptyList(),
                            showPerspectiveBefore = false,
                            perspectivePinValidationError = null,
                            perspectiveNoticeMessage = null,
                            editBrushSettings = EditBrushSettings(),
                            editLayers = initialStack.uiItems(),
                            activeEditLayerLocked = false,
                            canUndoEditLayer = false,
                            canRedoEditLayer = false,
                            hasCloneSourceSelected = false,
                            canCancelEditTransform = false,
                            editSourcePreviewBitmap = finalPreview,
                            editTransformedPreviewBitmap = null,
                            editPerspectivePreviewBitmap = null,
                            editRawCroppedBitmap = null,
                            editProcessedPreviewBitmap = null,
                            editSourceAspectRatio = aspect,
                            editSourceDimensions = finalRaw.width to finalRaw.height,
                            editCanonicalDimensions = null,
                            activeOriginalFilename = finalResult.displayName,
                            activeDetectedFormat = finalResult.format.label,
                            activeSourceRevision = rev.sourceRevision,
                            activeCanonicalRevision = 0L,
                            isEditCanonicalStale = true,
                            isPbrStaleForSource = true,
                            wipStage = WipStage.CROPPING,
                            pauseInspect = PauseInspectState(isCameraPaused = true, isInspectionEnabled = false)
                        )
                    }
                }
            }

            val okCount = reports.count { it.succeeded }
            if (okCount > 1) {
                refreshSavedProjects()
            }

            withContext(Dispatchers.Main) {
                val failMsg = reports.firstOrNull { !it.succeeded }?.message
                val summary = when {
                    total == 1 && okCount == 1 ->
                        "Loaded ${reports.first().displayName} (${reports.first().formatLabel}, ${reports.first().message}). Adjust transform/crop and confirm."
                    total == 1 && okCount == 0 ->
                        failMsg ?: "Could not import image."
                    okCount > 0 ->
                        "Imported $okCount of $total images.${if (okCount > 1) " Extra items saved to Projects." else ""}"
                    else ->
                        failMsg ?: "No selected images could be decoded."
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyLabel = "",
                        busyProgress = 0f,
                        importBatchReports = reports,
                        showImportBatchDialog = total > 1,
                        statusMessage = summary
                    )
                }
            }
        }
    }

    fun updateEditCrop(transform: (CropSpec) -> CropSpec) {
        nextCropRevLocked()
        _uiState.update { state ->
            val next = transform(state.editCropSpec).let {
                it.copy(
                    zoom = it.zoom.coerceIn(1.0f, 8.0f),
                    panX = it.panX.coerceIn(-1.0f, 1.0f),
                    panY = it.panY.coerceIn(-1.0f, 1.0f)
                )
            }
            state.copy(
                editCropSpec = next,
                isEditCanonicalStale = true,
                isPbrStaleForSource = if (state.wipStage == WipStage.PBR_READY || state.wipStage == WipStage.SAVED) true else state.isPbrStaleForSource
            )
        }
    }

    fun updateEditTransform(transform: (ImageTransformSpec) -> ImageTransformSpec) {
        val rev = nextCropRevLocked()
        _uiState.update { state ->
            state.copy(
                editTransformSpec = transform(state.editTransformSpec).clamped(),
                isEditCanonicalStale = true,
                isPbrStaleForSource = if (state.wipStage == WipStage.PBR_READY || state.wipStage == WipStage.SAVED) true else state.isPbrStaleForSource
            )
        }
        refreshEditTransformOverlayPreview(rev.cropRevision)
    }

    fun rotateEdit90(deltaTurns: Int) {
        updateEditTransform { it.rotatedBy90(deltaTurns) }
    }

    fun resetEditTransform() {
        updateEditTransform { ImageTransformSpec() }
    }

    private fun refreshEditTransformOverlayPreview(targetCropRev: Long) {
        val previewBuf = editPreviewBuffer ?: return
        val spec = _uiState.value.editTransformSpec.clamped()
        transformPreviewJob?.cancel()
        if (spec.isIdentity) {
            _uiState.update { it.copy(editTransformedPreviewBitmap = null) }
            return
        }
        transformPreviewJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val activeJob = coroutineContext.job
                val xformed = ImageTransformEngine.applyTransform(
                    source = previewBuf,
                    spec = spec,
                    isCancelled = { !activeJob.isActive || currentGuardSnapshot().cropRevision != targetCropRev }
                )
                coroutineContext.ensureActive()
                if (currentGuardSnapshot().cropRevision != targetCropRev) return@launch
                val bmp = BitmapBridge.toBitmap(xformed)
                withContext(Dispatchers.Main) {
                    if (currentGuardSnapshot().cropRevision != targetCropRev) {
                        bmp.recycle()
                        return@withContext
                    }
                    _uiState.update { it.copy(editTransformedPreviewBitmap = bmp) }
                }
            } catch (_: CancellationException) {
            }
        }
    }

    fun resetEditCrop() {
        val rev = nextCropRevLocked()
        _uiState.update {
            it.copy(
                editCropSpec = CropSpec(),
                editTransformSpec = ImageTransformSpec(),
                editTransformedPreviewBitmap = null
            )
        }
        refreshEditTransformOverlayPreview(rev.cropRevision)
    }

    fun cancelEditTransformAndCrop() {
        val rev = nextCropRevLocked()
        val state = _uiState.value
        val revertedCrop = state.committedEditCropSpec
        val revertedTransform = state.committedEditTransformSpec
        if (state.canCancelEditTransform) {
            _uiState.update {
                it.copy(
                    isEditingCrop = false,
                    editCropSpec = revertedCrop,
                    editTransformSpec = revertedTransform,
                    wipStage = WipStage.SEAMLESS_PREPARED,
                    pauseInspect = PauseInspectState(isCameraPaused = true, isInspectionEnabled = false)
                )
            }
            refreshEditTransformOverlayPreview(rev.cropRevision)
            refreshEditPreviewBuffer()
        } else {
            _uiState.update {
                it.copy(
                    editCropSpec = revertedCrop,
                    editTransformSpec = revertedTransform,
                    editTransformedPreviewBitmap = null
                )
            }
        }
    }

    fun returnToOriginalCrop() {
        nextCropRevLocked()
        _uiState.update { state ->
            val aspect = state.editSourceAspectRatio
            val closestRatio = AspectRatioOption.entries.minByOrNull {
                kotlin.math.abs(it.aspectRatio - aspect)
            } ?: AspectRatioOption.SQUARE_1_1
            state.copy(
                editCropSpec = CropSpec(aspectRatio = closestRatio, zoom = 1f, panX = 0f, panY = 0f),
                editTransformSpec = ImageTransformSpec(),
                editTransformedPreviewBitmap = null
            )
        }
    }

    fun confirmEditCrop() {
        nextCropRevLocked()
        _uiState.update {
            it.copy(
                isEditingCrop = false,
                committedEditCropSpec = it.editCropSpec,
                committedEditTransformSpec = it.editTransformSpec,
                canCancelEditTransform = true,
                isEditCanonicalStale = true,
                wipStage = WipStage.SEAMLESS_PREPARED,
                pauseInspect = PauseInspectState(isCameraPaused = true, isInspectionEnabled = false)
            )
        }
        refreshEditPreviewBuffer()
    }

    fun reopenEditCrop() {
        editPreviewJob?.cancel()
        val rev = currentGuardSnapshot().cropRevision
        _uiState.update {
            it.copy(
                isEditingCrop = true,
                wipStage = WipStage.CROPPING,
                pauseInspect = it.pauseInspect.exitInspectionInstantRestore()
            )
        }
        refreshEditTransformOverlayPreview(rev)
    }

    private fun resolveWorkingSourceForCrop(
        rawSource: PixelBuffer,
        pinSpec: PerspectivePinSpec
    ): PixelBuffer {
        if (!pinSpec.isApplied || pinSpec.isIdentity()) return rawSource
        val (rectW, rectH) = PerspectivePinEngine.estimateOutputDimensions(
            sourceWidth = rawSource.width,
            sourceHeight = rawSource.height,
            spec = pinSpec,
            maxLongSide = maxOf(rawSource.width, rawSource.height).coerceIn(256, 4096)
        )
        val outW = if (pinSpec.lockAspectRatio) rectW else pinSpec.outputWidth
        val outH = if (pinSpec.lockAspectRatio) rectH else pinSpec.outputHeight
        return PerspectivePinEngine.rectify(
            source = rawSource,
            spec = pinSpec,
            targetWidth = outW,
            targetHeight = outH,
            highQualityBicubic = true
        )
    }

    // ---- Edit-Only Tile Repeat & Transparency Preview Settings ----

    fun updateEditTilePreviewSettings(transform: (EditTilePreviewSettings) -> EditTilePreviewSettings) {
        _uiState.update { state ->
            val next = transform(state.editTilePreviewSettings).clamped()
            state.copy(editTilePreviewSettings = next)
        }
    }

    fun resetEditTilePreviewSettings() {
        _uiState.update { it.copy(editTilePreviewSettings = EditTilePreviewSettings()) }
    }

    // ---- Edit-Mode Layer Stack, Layer Lock, Eraser, Clone Stamp ----

    private fun pushLayerUndoSnapshot(snapshot: EditLayerStack) {
        layerUndoStack.addLast(snapshot.deepCopyBuffers())
        while (layerUndoStack.size > 12) layerUndoStack.removeFirst()
        layerRedoStack.clear()
    }

    private fun commitLayerStackChange(
        nextStack: EditLayerStack,
        recomputePreviews: Boolean = true,
        statusNotice: String? = null
    ) {
        editLayerStack = nextStack
        val flattened = nextStack.flattenVisible()
        editFullResSource = flattened
        val hasAlpha = flattened.hasTransparency()
        val fastBmp = downscaleForPreview(BitmapBridge.toBitmap(flattened), 512)
        editPreviewBuffer = BitmapBridge.fromBitmap(fastBmp).also { fastBmp.recycle() }
        val srcPreviewBmp = downscaleForPreview(BitmapBridge.toBitmap(flattened), 1200)
        val rawCroppedBmp = if (!recomputePreviews) BitmapBridge.toBitmap(flattened) else null

        _uiState.update { cur ->
            val markStale = cur.hasImportedSource
            cur.copy(
                editLayers = nextStack.uiItems(),
                activeEditLayerLocked = nextStack.activeLayer?.locked == true,
                canUndoEditLayer = layerUndoStack.isNotEmpty(),
                canRedoEditLayer = layerRedoStack.isNotEmpty(),
                hasSourceAlpha = hasAlpha,
                editSourcePreviewBitmap = srcPreviewBmp,
                editRawCroppedBitmap = rawCroppedBmp ?: cur.editRawCroppedBitmap,
                isEditCanonicalStale = if (recomputePreviews && markStale) true else cur.isEditCanonicalStale,
                isPbrStaleForSource = if (recomputePreviews && (cur.wipStage == WipStage.PBR_READY || cur.wipStage == WipStage.SAVED)) true else cur.isPbrStaleForSource,
                statusMessage = statusNotice ?: cur.statusMessage
            )
        }
        if (recomputePreviews && _uiState.value.hasImportedSource && !_uiState.value.isEditingCrop) {
            refreshEditPreviewBuffer()
        }
    }

    fun selectEditLayer(layerId: String) {
        val cur = editLayerStack ?: return
        val next = cur.selectLayer(layerId)
        editLayerStack = next
        _uiState.update {
            it.copy(
                editLayers = next.uiItems(),
                activeEditLayerLocked = next.activeLayer?.locked == true
            )
        }
    }

    fun addEditLayer() {
        val cur = editLayerStack ?: return
        pushLayerUndoSnapshot(cur)
        val res = cur.addEmptyLayer()
        if (res.changed) {
            commitLayerStackChange(res.stack, recomputePreviews = true)
        }
    }

    fun renameEditLayer(layerId: String, newName: String) {
        val cur = editLayerStack ?: return
        val res = cur.renameLayer(layerId, newName)
        if (!res.changed) {
            _uiState.update { it.copy(statusMessage = res.message ?: "Unable to rename layer.") }
            return
        }
        pushLayerUndoSnapshot(cur)
        commitLayerStackChange(res.stack, recomputePreviews = false)
    }

    fun duplicateEditLayer(layerId: String) {
        val cur = editLayerStack ?: return
        val res = cur.duplicateLayer(layerId)
        if (!res.changed) {
            _uiState.update { it.copy(statusMessage = res.message ?: "Unable to duplicate layer.") }
            return
        }
        pushLayerUndoSnapshot(cur)
        commitLayerStackChange(res.stack, recomputePreviews = true)
    }

    fun deleteEditLayer(layerId: String) {
        val cur = editLayerStack ?: return
        val res = cur.deleteLayer(layerId)
        if (!res.changed) {
            _uiState.update { it.copy(statusMessage = res.message ?: "Unable to delete layer.") }
            return
        }
        pushLayerUndoSnapshot(cur)
        commitLayerStackChange(res.stack, recomputePreviews = true)
    }

    fun moveEditLayer(layerId: String, delta: Int) {
        val cur = editLayerStack ?: return
        val res = cur.moveLayer(layerId, delta)
        if (!res.changed) {
            res.message?.let { msg -> _uiState.update { it.copy(statusMessage = msg) } }
            return
        }
        pushLayerUndoSnapshot(cur)
        commitLayerStackChange(res.stack, recomputePreviews = true)
    }

    fun toggleEditLayerVisibility(layerId: String) {
        val cur = editLayerStack ?: return
        val res = cur.toggleVisibility(layerId)
        if (!res.changed) return
        pushLayerUndoSnapshot(cur)
        commitLayerStackChange(res.stack, recomputePreviews = true)
    }

    fun toggleEditLayerLock(layerId: String) {
        val cur = editLayerStack ?: return
        val res = cur.toggleLock(layerId)
        if (!res.changed) return
        pushLayerUndoSnapshot(cur)
        commitLayerStackChange(res.stack, recomputePreviews = false)
    }

    fun updateEditBrushSettings(transform: (EditBrushSettings) -> EditBrushSettings) {
        _uiState.update { state ->
            val next = transform(state.editBrushSettings).clamped()
            state.copy(
                editBrushSettings = next,
                hasCloneSourceSelected = next.cloneSourceX != null && next.cloneSourceY != null
            )
        }
    }

    fun pickCloneSourceAtNormalized(nx: Float, ny: Float) {
        val stack = editLayerStack ?: return
        val px = (nx.coerceIn(0f, 1f) * (stack.width - 1).coerceAtLeast(1))
        val py = (ny.coerceIn(0f, 1f) * (stack.height - 1).coerceAtLeast(1))
        _uiState.update { state ->
            val next = state.editBrushSettings.copy(
                cloneSourceX = px,
                cloneSourceY = py,
                isPickingCloneSource = false
            )
            state.copy(
                editBrushSettings = next,
                hasCloneSourceSelected = true,
                statusMessage = "Clone source set (${px.toInt()}, ${py.toInt()})."
            )
        }
    }

    fun beginEditLayerStroke(nx: Float, ny: Float): Boolean {
        val stack = editLayerStack ?: return false
        val brush = _uiState.value.editBrushSettings
        if (brush.tool == EditBrushTool.NONE) return false
        if (brush.tool == EditBrushTool.CLONE_STAMP && brush.isPickingCloneSource) {
            pickCloneSourceAtNormalized(nx, ny)
            return false
        }
        val active = stack.activeLayer ?: return false
        if (active.locked) {
            _uiState.update { it.copy(statusMessage = "Layer \"${active.name}\" is locked; unlock before painting.") }
            return false
        }
        if (brush.tool == EditBrushTool.CLONE_STAMP &&
            (brush.cloneSourceX == null || brush.cloneSourceY == null)
        ) {
            _uiState.update {
                it.copy(
                    editBrushSettings = it.editBrushSettings.copy(isPickingCloneSource = true),
                    statusMessage = "Tap canvas to pick a Clone Stamp source point first."
                )
            }
            return false
        }
        activeStrokePreStack = stack.deepCopyBuffers()
        activeStrokePoints.clear()
        val px = nx.coerceIn(0f, 1f) * (stack.width - 1).coerceAtLeast(1)
        val py = ny.coerceIn(0f, 1f) * (stack.height - 1).coerceAtLeast(1)
        activeStrokePoints.add(px to py)
        applyStrokePointsToPreview(listOf(px to py))
        return true
    }

    fun appendEditLayerStroke(nx: Float, ny: Float) {
        val pre = activeStrokePreStack ?: return
        val px = nx.coerceIn(0f, 1f) * (pre.width - 1).coerceAtLeast(1)
        val py = ny.coerceIn(0f, 1f) * (pre.height - 1).coerceAtLeast(1)
        activeStrokePoints.add(px to py)
        applyStrokePointsToPreview(activeStrokePoints.toList())
    }

    private fun applyStrokePointsToPreview(points: List<Pair<Float, Float>>) {
        val base = activeStrokePreStack ?: return
        val brush = _uiState.value.editBrushSettings
        val res = when (brush.tool) {
            EditBrushTool.ERASER -> base.applyEraserStroke(points, brush)
            EditBrushTool.CLONE_STAMP -> {
                val sx = brush.cloneSourceX ?: return
                val sy = brush.cloneSourceY ?: return
                base.applyCloneStampStroke(points, sx, sy, brush)
            }
            EditBrushTool.NONE -> return
        }
        if (!res.changed) return
        editLayerStack = res.stack
        val flat = res.stack.flattenVisible()
        editFullResSource = flat
        val previewBmp = downscaleForPreview(BitmapBridge.toBitmap(flat), 768)
        _uiState.update {
            it.copy(
                editSourcePreviewBitmap = previewBmp,
                editRawCroppedBitmap = previewBmp,
                hasSourceAlpha = flat.hasTransparency()
            )
        }
    }

    fun commitEditLayerStroke() {
        val pre = activeStrokePreStack ?: return
        val pts = activeStrokePoints.toList()
        activeStrokePreStack = null
        activeStrokePoints.clear()
        val brush = _uiState.value.editBrushSettings
        val res = when (brush.tool) {
            EditBrushTool.ERASER -> pre.applyEraserStroke(pts, brush)
            EditBrushTool.CLONE_STAMP -> {
                val sx = brush.cloneSourceX
                val sy = brush.cloneSourceY
                if (sx != null && sy != null) pre.applyCloneStampStroke(pts, sx, sy, brush)
                else return
            }
            EditBrushTool.NONE -> return
        }
        if (res.changed) {
            pushLayerUndoSnapshot(pre)
            commitLayerStackChange(res.stack, recomputePreviews = true)
        } else if (res.message != null) {
            editLayerStack = pre
            _uiState.update { it.copy(statusMessage = res.message) }
        }
    }

    fun cancelEditLayerStroke() {
        val pre = activeStrokePreStack ?: return
        activeStrokePreStack = null
        activeStrokePoints.clear()
        commitLayerStackChange(pre, recomputePreviews = false)
    }

    fun undoEditLayer() {
        val cur = editLayerStack ?: return
        if (layerUndoStack.isEmpty()) return
        val prev = layerUndoStack.removeLast()
        layerRedoStack.addLast(cur.deepCopyBuffers())
        while (layerRedoStack.size > 12) layerRedoStack.removeFirst()
        commitLayerStackChange(prev, recomputePreviews = true)
    }

    fun redoEditLayer() {
        val cur = editLayerStack ?: return
        if (layerRedoStack.isEmpty()) return
        val next = layerRedoStack.removeLast()
        layerUndoStack.addLast(cur.deepCopyBuffers())
        while (layerUndoStack.size > 12) layerUndoStack.removeFirst()
        commitLayerStackChange(next, recomputePreviews = true)
    }

    fun resetToImmutableOriginal() {
        val orig = immutableOriginalSource ?: return
        val cur = editLayerStack
        if (cur != null) pushLayerUndoSnapshot(cur)
        val fresh = EditLayerStack.fromSource(orig, "Background")
        commitLayerStackChange(fresh, recomputePreviews = true, statusNotice = "Restored original immutable source layer.")
    }

    // ---- 4-Corner Planar Perspective Pin Rectification ----

    fun enterPerspectivePinMode() {
        val raw = editFullResSource ?: return
        val committed = _uiState.value.committedPerspectivePins
        val initialDraft = if (committed.isApplied) {
            committed
        } else {
            val defaultInset = PerspectivePinSpec(
                topLeft = NormalizedPoint2D(0.08f, 0.08f),
                topRight = NormalizedPoint2D(0.92f, 0.08f),
                bottomRight = NormalizedPoint2D(0.92f, 0.92f),
                bottomLeft = NormalizedPoint2D(0.08f, 0.92f),
                lockAspectRatio = true,
                fillTransparentOutside = raw.hasTransparency(),
                isApplied = false
            )
            val (ew, eh) = PerspectivePinEngine.estimateOutputDimensions(raw.width, raw.height, defaultInset)
            defaultInset.copy(outputWidth = ew, outputHeight = eh)
        }
        val err = PerspectivePinEngine.validateQuad(initialDraft).reason
        _uiState.update {
            it.copy(
                isEditingCrop = true,
                isEditingPerspectivePins = true,
                draftPerspectivePins = initialDraft,
                perspectivePinUndoStack = emptyList(),
                perspectivePinRedoStack = emptyList(),
                showPerspectiveBefore = false,
                perspectivePinValidationError = err
            )
        }
    }

    fun updateDraftPerspectivePinCorner(
        corner: PerspectivePinCorner,
        point: NormalizedPoint2D,
        recordUndo: Boolean = false
    ) {
        _uiState.update { state ->
            val cur = state.draftPerspectivePins
            val prevStack = if (recordUndo) {
                (state.perspectivePinUndoStack + cur).takeLast(24)
            } else {
                state.perspectivePinUndoStack
            }
            var updated = cur.withCorner(corner, point)
            val raw = editFullResSource
            if (raw != null && updated.lockAspectRatio) {
                val (ew, eh) = PerspectivePinEngine.estimateOutputDimensions(raw.width, raw.height, updated)
                updated = updated.copy(outputWidth = ew, outputHeight = eh)
            }
            val validation = PerspectivePinEngine.validateQuad(updated)
            state.copy(
                draftPerspectivePins = updated,
                perspectivePinUndoStack = prevStack,
                perspectivePinRedoStack = if (recordUndo) emptyList() else state.perspectivePinRedoStack,
                perspectivePinValidationError = validation.reason
            )
        }
    }

    fun snapshotPerspectiveUndoState(previous: PerspectivePinSpec) {
        _uiState.update { state ->
            if (previous == state.draftPerspectivePins) state
            else state.copy(
                perspectivePinUndoStack = (state.perspectivePinUndoStack + previous).takeLast(24),
                perspectivePinRedoStack = emptyList()
            )
        }
    }

    fun updateDraftPerspectiveOptions(transform: (PerspectivePinSpec) -> PerspectivePinSpec) {
        _uiState.update { state ->
            val prev = state.draftPerspectivePins
            var updated = transform(prev).clamped()
            val raw = editFullResSource
            if (raw != null && updated.lockAspectRatio) {
                val (ew, eh) = PerspectivePinEngine.estimateOutputDimensions(raw.width, raw.height, updated)
                updated = updated.copy(outputWidth = ew, outputHeight = eh)
            }
            val validation = PerspectivePinEngine.validateQuad(updated)
            state.copy(
                draftPerspectivePins = updated,
                perspectivePinUndoStack = (state.perspectivePinUndoStack + prev).takeLast(24),
                perspectivePinRedoStack = emptyList(),
                perspectivePinValidationError = validation.reason
            )
        }
    }

    fun undoPerspectivePin() {
        _uiState.update { state ->
            val prev = state.perspectivePinUndoStack.lastOrNull() ?: return@update state
            val nextUndo = state.perspectivePinUndoStack.dropLast(1)
            val nextRedo = (state.perspectivePinRedoStack + state.draftPerspectivePins).takeLast(24)
            val validation = PerspectivePinEngine.validateQuad(prev)
            state.copy(
                draftPerspectivePins = prev,
                perspectivePinUndoStack = nextUndo,
                perspectivePinRedoStack = nextRedo,
                perspectivePinValidationError = validation.reason
            )
        }
    }

    fun redoPerspectivePin() {
        _uiState.update { state ->
            val redo = state.perspectivePinRedoStack.lastOrNull() ?: return@update state
            val nextRedo = state.perspectivePinRedoStack.dropLast(1)
            val nextUndo = (state.perspectivePinUndoStack + state.draftPerspectivePins).takeLast(24)
            val validation = PerspectivePinEngine.validateQuad(redo)
            state.copy(
                draftPerspectivePins = redo,
                perspectivePinUndoStack = nextUndo,
                perspectivePinRedoStack = nextRedo,
                perspectivePinValidationError = validation.reason
            )
        }
    }

    fun fitPerspectivePinsToSource() {
        val raw = editFullResSource ?: return
        _uiState.update { state ->
            val prev = state.draftPerspectivePins
            val fitted = prev.copy(
                topLeft = NormalizedPoint2D(0f, 0f),
                topRight = NormalizedPoint2D(1f, 0f),
                bottomRight = NormalizedPoint2D(1f, 1f),
                bottomLeft = NormalizedPoint2D(0f, 1f),
                outputWidth = raw.width.coerceIn(64, 4096),
                outputHeight = raw.height.coerceIn(64, 4096)
            )
            state.copy(
                draftPerspectivePins = fitted,
                perspectivePinUndoStack = (state.perspectivePinUndoStack + prev).takeLast(24),
                perspectivePinRedoStack = emptyList(),
                perspectivePinValidationError = null
            )
        }
    }

    fun resetPerspectivePins() {
        val raw = editFullResSource ?: return
        _uiState.update { state ->
            val prev = state.draftPerspectivePins
            val reset = PerspectivePinSpec(
                outputWidth = raw.width.coerceIn(64, 4096),
                outputHeight = raw.height.coerceIn(64, 4096),
                fillTransparentOutside = raw.hasTransparency(),
                isApplied = false
            )
            state.copy(
                draftPerspectivePins = reset,
                perspectivePinUndoStack = (state.perspectivePinUndoStack + prev).takeLast(24),
                perspectivePinRedoStack = emptyList(),
                perspectivePinValidationError = null
            )
        }
    }

    fun togglePerspectiveBeforeAfter() {
        _uiState.update { it.copy(showPerspectiveBefore = !it.showPerspectiveBefore) }
    }

    fun dismissPerspectiveNotice() {
        _uiState.update { it.copy(perspectiveNoticeMessage = null) }
    }

    fun cancelPerspectivePins() {
        _uiState.update { state ->
            state.copy(
                isEditingPerspectivePins = false,
                draftPerspectivePins = state.committedPerspectivePins,
                showPerspectiveBefore = false,
                perspectivePinValidationError = null
            )
        }
    }

    fun applyPerspectivePins() {
        val raw = editFullResSource ?: return
        val draft = _uiState.value.draftPerspectivePins
        val validation = PerspectivePinEngine.validateQuad(draft)
        if (!validation.isValid) {
            _uiState.update { it.copy(perspectivePinValidationError = validation.reason) }
            return
        }
        val rev = nextCropRevLocked()
        val appliedSpec = draft.copy(isApplied = !draft.isIdentity())
        editPreviewJob?.cancel()

        viewModelScope.launch(Dispatchers.Default) {
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isBusy = true,
                        busyLabel = "Rectifying planar perspective…",
                        busyProgress = 0.25f
                    )
                }
            }
            try {
                val workingRectified = resolveWorkingSourceForCrop(raw, appliedSpec)
                val rectAspect = workingRectified.width.toFloat() / workingRectified.height.toFloat().coerceAtLeast(1f)
                val matchedRatio = AspectRatioOption.entries.minByOrNull {
                    kotlin.math.abs(it.aspectRatio - rectAspect)
                } ?: _uiState.value.editCropSpec.aspectRatio
                val nextCrop = _uiState.value.editCropSpec.copy(aspectRatio = matchedRatio, zoom = 1f, panX = 0f, panY = 0f)
                val previewBufBmp = downscaleForPreview(BitmapBridge.toBitmap(workingRectified), 512)
                val nextPreviewBuffer = BitmapBridge.fromBitmap(previewBufBmp).also { previewBufBmp.recycle() }
                val rectPreviewBmp = downscaleForPreview(BitmapBridge.toBitmap(workingRectified), 1200)
                val edgeQa = PbrPreTilingQa.evaluateBuffer("Rectified Tile", null, workingRectified)
                val hasAlpha = raw.hasTransparency() || workingRectified.hasTransparency()

                // Rectification never silently changes blend levels or runs silent seamless blending:
                // inform the user if edges are still non-seamless.
                val seamNote = if (edgeQa.passed) {
                    "Planar homography rectified (${workingRectified.width}×${workingRectified.height}). Check repeat switches."
                } else {
                    "Planar homography applied (${workingRectified.width}×${workingRectified.height}). Edges are not automatically seamless — inspect repeat and refine blend if needed."
                }

                withContext(Dispatchers.Main) {
                    editPreviewBuffer = nextPreviewBuffer
                    _uiState.update { st ->
                        st.copy(
                            isEditingCrop = false,
                            isEditingPerspectivePins = false,
                            hasSourceAlpha = hasAlpha,
                            committedPerspectivePins = appliedSpec,
                            draftPerspectivePins = appliedSpec,
                            editCropSpec = nextCrop,
                            committedEditCropSpec = nextCrop,
                            editPerspectivePreviewBitmap = rectPreviewBmp,
                            editSourceAspectRatio = rectAspect,
                            editSourceDimensions = workingRectified.width to workingRectified.height,
                            canCancelEditTransform = true,
                            isEditCanonicalStale = true,
                            isPbrStaleForSource = true,
                            showPerspectiveBefore = false,
                            perspectivePinValidationError = null,
                            perspectiveNoticeMessage = seamNote,
                            wipStage = WipStage.SEAMLESS_PREPARED,
                            pauseInspect = PauseInspectState(isCameraPaused = true, isInspectionEnabled = false),
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = seamNote
                        )
                    }
                    refreshEditTransformOverlayPreview(rev.cropRevision)
                    refreshEditPreviewBuffer()
                }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = e.message ?: "Perspective rectification failed."
                        )
                    }
                }
            }
        }
    }

    private fun refreshEditPreviewBuffer() {
        val raw = editFullResSource ?: return
        editPreviewJob?.cancel()
        val rev = nextSeamlessRevLocked()
        val state = _uiState.value

        editPreviewJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val activeJob = coroutineContext.job
                val workingSource = resolveWorkingSourceForCrop(raw, state.committedPerspectivePins)
                val (w, h) = CropEngine.computeTargetDimensions(workingSource.width, workingSource.height, state.editCropSpec, maxLongSide = 768)
                val rawCropped = ImageTransformEngine.applyTransformAndCrop(
                    source = workingSource,
                    transformSpec = state.editTransformSpec,
                    cropSpec = state.editCropSpec,
                    targetWidth = w,
                    targetHeight = h,
                    isCancelled = {
                        !activeJob.isActive ||
                            !currentGuardSnapshot().matchesCanonical(rev.sourceRevision, rev.seamlessRevision)
                    }
                )
                val processed = SeamlessProcessor.process(
                    source = raw,
                    cropSpec = state.editCropSpec,
                    params = state.seamlessParams,
                    targetWidth = w,
                    targetHeight = h,
                    isCancelled = {
                        !activeJob.isActive ||
                            !currentGuardSnapshot().matchesCanonical(rev.sourceRevision, rev.seamlessRevision)
                    },
                    transformSpec = state.editTransformSpec,
                    perspectivePinSpec = state.committedPerspectivePins
                )
                coroutineContext.ensureActive()
                if (!currentGuardSnapshot().matchesCanonical(rev.sourceRevision, rev.seamlessRevision)) return@launch

                val rawBmp = BitmapBridge.toBitmap(rawCropped)
                val processedBmp = BitmapBridge.toBitmap(processed)
                val hasAlpha = raw.hasTransparency() || processed.hasTransparency()

                persistWipCheckpoint(
                    projectId = state.currentProjectId,
                    rev = rev,
                    stage = WipStage.SEAMLESS_PREPARED,
                    title = state.materialTitle,
                    source = raw,
                    cropSpec = state.editCropSpec,
                    state = state
                )

                withContext(Dispatchers.Main) {
                    if (!currentGuardSnapshot().matchesCanonical(rev.sourceRevision, rev.seamlessRevision)) {
                        rawBmp.recycle()
                        processedBmp.recycle()
                        return@withContext
                    }
                    activeSeamlessPreviewBuffer = processed
                    _uiState.update {
                        it.copy(
                            hasSourceAlpha = hasAlpha,
                            editRawCroppedBitmap = rawBmp,
                            editProcessedPreviewBitmap = processedBmp,
                            editCanonicalDimensions = processed.width to processed.height,
                            activeCanonicalRevision = rev.seamlessRevision,
                            isEditCanonicalStale = false,
                            wipStage = WipStage.SEAMLESS_PREPARED
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep previous valid Edit preview on transient error
            }
        }
    }

    fun sendEditTextureToPbrStudio() {
        val flattenedLayerSource = editLayerStack?.flattenVisible() ?: editFullResSource ?: return
        editFullResSource = flattenedLayerSource
        userActiveOrRestored.set(true)
        editPreviewJob?.cancel()
        pbrRegenJob?.cancel()
        val rev = nextSeamlessRevLocked()

        viewModelScope.launch(Dispatchers.Default) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isBusy = true, busyLabel = "Running canonical seamless & 3×3 PBR QA…", busyProgress = 0.08f) }
            }
            try {
                val state = _uiState.value
                val raw = flattenedLayerSource
                activePbrSource = raw
                val workingSource = resolveWorkingSourceForCrop(raw, state.committedPerspectivePins)
                val (w, h) = CropEngine.computeTargetDimensions(workingSource.width, workingSource.height, state.editCropSpec, maxLongSide = 1024)
                val rawCropped = ImageTransformEngine.applyTransformAndCrop(
                    source = workingSource,
                    transformSpec = state.editTransformSpec,
                    cropSpec = state.editCropSpec,
                    targetWidth = w,
                    targetHeight = h,
                    isCancelled = { !currentGuardSnapshot().matchesCanonical(rev.sourceRevision, rev.seamlessRevision) }
                )
                val processed = SeamlessProcessor.process(
                    source = raw,
                    cropSpec = state.editCropSpec,
                    params = state.seamlessParams,
                    targetWidth = w,
                    targetHeight = h,
                    onProgress = { p -> _uiState.update { it.copy(busyProgress = p * 0.5f) } },
                    isCancelled = { !currentGuardSnapshot().matchesCanonical(rev.sourceRevision, rev.seamlessRevision) },
                    transformSpec = state.editTransformSpec,
                    perspectivePinSpec = state.committedPerspectivePins
                )
                if (!currentGuardSnapshot().matchesCanonical(rev.sourceRevision, rev.seamlessRevision)) return@launch

                activeSeamlessPreviewBuffer = processed
                val pbr = PbrPipeline.generateAll(
                    seamlessBase = processed,
                    settings = state.pbrSettings,
                    seed = state.seamlessParams.seed,
                    onProgress = { p -> _uiState.update { it.copy(busyProgress = 0.5f + p * 0.4f) } }
                )
                activePbrSet = pbr
                val thumbs = buildBitmapMap(pbr)
                val qa = PbrPreTilingQa.evaluatePbrSet(rev.sourceRevision, processed, pbr)
                val atlases = buildQaAtlasMap(processed, pbr)
                val rawBmp = BitmapBridge.toBitmap(rawCropped)
                val processedBmp = BitmapBridge.toBitmap(processed)

                val projectId = state.currentProjectId.ifBlank { UUID.randomUUID().toString() }
                val title = if (state.materialTitle.isBlank() || state.materialTitle == "SurfaceMaterial") {
                    "Edited_${SimpleDateFormat("HHmmss", Locale.US).format(Date())}"
                } else {
                    state.materialTitle
                }

                persistWipCheckpoint(
                    projectId = projectId,
                    rev = rev,
                    stage = WipStage.PBR_READY,
                    title = title,
                    source = raw,
                    cropSpec = state.editCropSpec,
                    state = state
                )

                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            currentProjectId = projectId,
                            materialTitle = title,
                            exportConfig = it.exportConfig.copy(materialName = title),
                            editRawCroppedBitmap = rawBmp,
                            editProcessedPreviewBitmap = processedBmp,
                            editCanonicalDimensions = processed.width to processed.height,
                            activeSourceRevision = rev.sourceRevision,
                            activeCanonicalRevision = rev.seamlessRevision,
                            activePbrRevision = rev.pbrRevision,
                            isEditCanonicalStale = false,
                            isPbrStaleForSource = false,
                            generatingMaps = emptySet(),
                            mapThumbnails = thumbs,
                            qaReport = qa,
                            qaAtlasBitmaps = atlases,
                            showPreTilingQaDialog = !qa.allPassed,
                            wipStage = WipStage.PBR_READY,
                            activeTab = WorkspaceTab.PBR,
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = if (qa.allPassed) {
                                "PBR ready (${processed.width}×${processed.height}); 3×3 wrap QA passed."
                            } else {
                                "3×3 QA flagged ${qa.failedItems.firstOrNull() ?: "edge mismatch"}; review or Regenerate."
                            }
                        )
                    }
                }
                saveCurrentProjectInternal()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            statusMessage = e.message ?: "PBR generation failed."
                        )
                    }
                }
            }
        }
    }

    // ---- PBR Studio & 3x3 Pre-Tile QA Interactions ----

    fun togglePreTilingQaDialog(show: Boolean) {
        _uiState.update { it.copy(showPreTilingQaDialog = show) }
    }

    fun regenerateAllPbrWithQa() {
        val base = activeSeamlessPreviewBuffer ?: return
        pbrRegenJob?.cancel()
        val rev = nextPbrRevLocked()
        pbrRegenJob = viewModelScope.launch(Dispatchers.Default) {
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isBusy = true,
                        busyLabel = "Regenerating PBR & 3×3 QA…",
                        busyProgress = 0.25f,
                        generatingMaps = PbrMapType.entries.toSet()
                    )
                }
            }
            try {
                val state = _uiState.value
                val pbr = PbrPipeline.generateAll(base, state.pbrSettings, state.seamlessParams.seed)
                if (!currentGuardSnapshot().matchesPbr(rev.sourceRevision, rev.pbrRevision)) return@launch
                activePbrSet = pbr
                val thumbs = buildBitmapMap(pbr)
                val qa = PbrPreTilingQa.evaluatePbrSet(rev.sourceRevision, base, pbr)
                val atlases = buildQaAtlasMap(base, pbr)
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            mapThumbnails = thumbs,
                            qaReport = qa,
                            qaAtlasBitmaps = atlases,
                            activePbrRevision = rev.pbrRevision,
                            isPbrStaleForSource = false,
                            generatingMaps = emptySet(),
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f
                        )
                    }
                }
            } catch (ce: CancellationException) {
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(generatingMaps = emptySet()) }
                }
                throw ce
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            generatingMaps = emptySet(),
                            isBusy = false,
                            busyLabel = "",
                            statusMessage = e.message ?: "Regeneration failed."
                        )
                    }
                }
            }
        }
    }

    fun updateMaterialTitle(title: String) {
        _uiState.update {
            it.copy(
                materialTitle = title,
                exportConfig = it.exportConfig.copy(materialName = title)
            )
        }
    }

    fun setPreviewGeometry(geometry: PreviewGeometry) {
        _uiState.update { it.copy(previewGeometry = geometry) }
    }

    fun setPreviewProjection(mode: PbrProjectionMode) {
        _uiState.update { it.copy(previewProjection = mode) }
    }

    fun setPreviewFovDegrees(value: Float) {
        _uiState.update { it.copy(previewFovDegrees = value.coerceIn(25f, 85f)) }
    }

    fun setPbrUvTiling(tiling: Float) {
        _uiState.update { it.copy(pbrUvTiling = tiling.coerceIn(1f, 4f)) }
    }

    /**
     * Live 3D POM preview relief updates ONLY GL renderer uniforms without regenerating map bitmaps.
     */
    fun updatePbrReliefSettings(transform: (PbrReliefSettings) -> PbrReliefSettings) {
        _uiState.update { state ->
            state.copy(pbrReliefSettings = transform(state.pbrReliefSettings).clamped())
        }
    }

    fun resetPbrReliefSettings() {
        _uiState.update { it.copy(pbrReliefSettings = PbrReliefSettings()) }
    }

    fun updatePreviewHeightResolution(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val next = width to height
        if (_uiState.value.pbrPreviewHeightResolution != next) {
            _uiState.update { it.copy(pbrPreviewHeightResolution = next) }
        }
    }

    fun toggleAccordion(slot: PbrAccordionSlot) {
        _uiState.update { state ->
            state.copy(
                expandedAccordion = if (state.expandedAccordion == slot) null else slot,
                active2dMapEditor = null
            )
        }
    }

    fun openLightboxForMap(mapType: PbrMapType) {
        val slot = when (mapType) {
            PbrMapType.ALBEDO -> PbrAccordionSlot.TOP_LEFT_ALBEDO
            PbrMapType.NORMAL -> PbrAccordionSlot.TOP_RIGHT_NORMAL
            PbrMapType.DISPLACEMENT -> PbrAccordionSlot.BOTTOM_LEFT_DISPLACEMENT
            PbrMapType.ROUGHNESS, PbrMapType.METALLIC -> PbrAccordionSlot.BOTTOM_RIGHT_SURFACE
        }
        _uiState.update {
            it.copy(
                expandedAccordion = slot,
                activeSurfaceSubTab = if (mapType == PbrMapType.ROUGHNESS || mapType == PbrMapType.METALLIC) mapType else it.activeSurfaceSubTab,
                active2dMapEditor = null
            )
        }
    }

    fun selectSurfaceSubTab(mapType: PbrMapType) {
        if (mapType == PbrMapType.ROUGHNESS || mapType == PbrMapType.METALLIC) {
            _uiState.update { it.copy(activeSurfaceSubTab = mapType) }
        }
    }

    fun closeLightbox() {
        _uiState.update {
            it.copy(
                expandedAccordion = null,
                active2dMapEditor = null
            )
        }
    }

    fun open2dMapEditor(mapType: PbrMapType) {
        openLightboxForMap(mapType)
    }

    fun close2dMapEditor() {
        closeLightbox()
    }

    fun updateAlbedoParams(transform: (AlbedoParams) -> AlbedoParams) {
        updatePbrSingleMap(PbrMapType.ALBEDO) { it.copy(albedo = transform(it.albedo)) }
    }

    fun updateNormalParams(transform: (NormalParams) -> NormalParams) {
        updatePbrSingleMap(PbrMapType.NORMAL) { it.copy(normal = transform(it.normal)) }
    }

    fun updateHeightParams(transform: (HeightParams) -> HeightParams) {
        updatePbrSingleMap(PbrMapType.DISPLACEMENT) { it.copy(height = transform(it.height)) }
    }

    fun updateRoughnessParams(transform: (RoughnessParams) -> RoughnessParams) {
        updatePbrSingleMap(PbrMapType.ROUGHNESS) { it.copy(roughness = transform(it.roughness)) }
    }

    fun updateMetallicParams(transform: (MetallicParams) -> MetallicParams) {
        updatePbrSingleMap(PbrMapType.METALLIC) { it.copy(metallic = transform(it.metallic)) }
    }

    fun resetMapParams(type: PbrMapType) {
        when (type) {
            PbrMapType.ALBEDO -> updateAlbedoParams { AlbedoParams() }
            PbrMapType.NORMAL -> updateNormalParams { NormalParams() }
            PbrMapType.DISPLACEMENT -> updateHeightParams { HeightParams() }
            PbrMapType.ROUGHNESS -> updateRoughnessParams { RoughnessParams() }
            PbrMapType.METALLIC -> updateMetallicParams { MetallicParams() }
        }
    }

    fun regenerateMap(type: PbrMapType) {
        updatePbrSingleMap(type) { it }
    }

    private fun updatePbrSingleMap(
        mapType: PbrMapType,
        transform: (PbrMaterialSettings) -> PbrMaterialSettings
    ) {
        val rev = nextPbrRevLocked()
        _uiState.update { state ->
            state.copy(
                pbrSettings = transform(state.pbrSettings),
                generatingMaps = state.generatingMaps + mapType
            )
        }
        val base = activeSeamlessPreviewBuffer ?: run {
            _uiState.update { it.copy(generatingMaps = it.generatingMaps - mapType) }
            return
        }
        pbrRegenJob?.cancel()
        pbrRegenJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val state = _uiState.value
                val updatedMap = PbrPipeline.generateSingle(base, mapType, state.pbrSettings, state.seamlessParams.seed)
                coroutineContext.ensureActive()
                if (!currentGuardSnapshot().matchesPbr(rev.sourceRevision, rev.pbrRevision)) return@launch

                val currentSet = (activePbrSet ?: PbrPipeline.generateAll(base, state.pbrSettings, state.seamlessParams.seed))
                    .withUpdatedMap(mapType, updatedMap)
                activePbrSet = currentSet
                val updatedBmp = BitmapBridge.toBitmap(updatedMap)
                val qa = PbrPreTilingQa.evaluatePbrSet(rev.sourceRevision, base, currentSet)
                val updatedAtlas = BitmapBridge.toBitmap(PbrPreTilingQa.build3x3Atlas(updatedMap, maxLongSide = 384))

                withContext(Dispatchers.Main) {
                    if (!currentGuardSnapshot().matchesPbr(rev.sourceRevision, rev.pbrRevision)) {
                        updatedBmp.recycle()
                        updatedAtlas.recycle()
                        return@withContext
                    }
                    _uiState.update { st ->
                        val nextMap = st.mapThumbnails.toMutableMap().apply { put(mapType, updatedBmp) }
                        val nextAtlases = st.qaAtlasBitmaps.toMutableMap().apply { put(mapType.title, updatedAtlas) }
                        st.copy(
                            mapThumbnails = nextMap,
                            qaReport = qa,
                            qaAtlasBitmaps = nextAtlases,
                            activePbrRevision = rev.pbrRevision,
                            generatingMaps = emptySet()
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(generatingMaps = it.generatingMaps - mapType) }
                }
            }
        }
    }

    // ---- Export Operations ----

    fun toggleExportDialog(show: Boolean) {
        _uiState.update { it.copy(showExportDialog = show) }
    }

    fun updateExportConfig(transform: (ExportConfig) -> ExportConfig) {
        _uiState.update { it.copy(exportConfig = transform(it.exportConfig)) }
    }

    fun exportIndividualMap(mapType: PbrMapType, destinationUri: Uri? = null) {
        val source = activePbrSource ?: activeSeamlessPreviewBuffer ?: return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isBusy = true, busyLabel = "Exporting ${mapType.title} map…", busyProgress = 0.2f) }
            }
            try {
                val state = _uiState.value
                val workingSource = resolveWorkingSourceForCrop(source, state.committedPerspectivePins)
                val (outW, outH) = exporter.resolveTargetDimensions(
                    workingSource.width, workingSource.height, state.editCropSpec, state.exportConfig.resolution
                )
                val base = SeamlessProcessor.process(
                    source = source,
                    cropSpec = state.editCropSpec,
                    params = state.seamlessParams,
                    targetWidth = outW,
                    targetHeight = outH,
                    transformSpec = state.editTransformSpec,
                    perspectivePinSpec = state.committedPerspectivePins
                )
                val mapBuf = PbrPipeline.generateSingle(base, mapType, state.pbrSettings, state.seamlessParams.seed)
                val location = if (destinationUri != null) {
                    exporter.exportSingleMapToUri(destinationUri, mapType, mapBuf, state.exportConfig.albedoFormat)
                    "selected location"
                } else {
                    exporter.exportSingleMapToMediaStore(state.materialTitle, mapType, mapBuf)
                }
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            statusMessage = "Exported ${mapType.title} (${mapBuf.width}×${mapBuf.height}) to $location"
                        )
                    }
                }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(isBusy = false, busyLabel = "", statusMessage = e.message ?: "Map export failed.")
                    }
                }
            }
        }
    }

    fun registerActivePbrRenderer(renderer: PbrMaterialRenderer?) {
        activePbrRendererRef = if (renderer != null) WeakReference(renderer) else null
    }

    private suspend fun captureSphereThumbnailIfMounted(): SphereThumbnailResult? {
        val renderer = activePbrRendererRef?.get() ?: return null
        val deferred = CompletableDeferred<SphereThumbnailResult>()
        renderer.requestSphereThumbnailCapture(512) { result ->
            deferred.complete(result)
        }
        return withTimeoutOrNull(1800L) { deferred.await() }
    }

    fun exportCompletePackage(destinationUri: Uri? = null) {
        val source = activePbrSource ?: activeSeamlessPreviewBuffer ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            val extLabel = state.exportConfig.packageFormat.extension.uppercase()
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        showExportDialog = false,
                        isBusy = true,
                        busyLabel = "Capturing sphere preview & building $extLabel package…",
                        busyProgress = 0.05f
                    )
                }
            }
            try {
                val thumbResult = captureSphereThumbnailIfMounted()
                val destMessage = if (destinationUri != null) {
                    getApplication<Application>().contentResolver.openOutputStream(destinationUri)?.use { out ->
                        exporter.exportPackageToStream(
                            outputStream = out,
                            config = state.exportConfig,
                            fullSource = source,
                            cropSpec = state.editCropSpec,
                            seamlessParams = state.seamlessParams,
                            pbrSettings = state.pbrSettings,
                            sourceRevision = state.activeSourceRevision,
                            pbrRevision = state.activePbrRevision,
                            transformSpec = state.editTransformSpec,
                            perspectivePinSpec = state.committedPerspectivePins,
                            sphereThumbnailPng = thumbResult?.pngBytes,
                            sphereThumbnailWidth = thumbResult?.width?.takeIf { it > 0 },
                            sphereThumbnailHeight = thumbResult?.height?.takeIf { it > 0 },
                            onProgress = { p -> _uiState.update { it.copy(busyProgress = p) } }
                        )
                    } ?: throw IllegalStateException("Unable to write to chosen $extLabel file.")
                    "chosen archive"
                } else {
                    exporter.exportPackageToMediaStoreDownloads(
                        config = state.exportConfig,
                        fullSource = source,
                        cropSpec = state.editCropSpec,
                        seamlessParams = state.seamlessParams,
                        pbrSettings = state.pbrSettings,
                        sourceRevision = state.activeSourceRevision,
                        pbrRevision = state.activePbrRevision,
                        transformSpec = state.editTransformSpec,
                        perspectivePinSpec = state.committedPerspectivePins,
                        sphereThumbnailPng = thumbResult?.pngBytes,
                        sphereThumbnailWidth = thumbResult?.width?.takeIf { it > 0 },
                        sphereThumbnailHeight = thumbResult?.height?.takeIf { it > 0 },
                        onProgress = { p -> _uiState.update { it.copy(busyProgress = p) } }
                    )
                }
                val thumbNote = if (thumbResult?.pngBytes != null) "" else " (without sphere thumbnail)"
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = "Material package exported to $destMessage$thumbNote"
                        )
                    }
                }
                saveCurrentProjectInternal()
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            statusMessage = e.message ?: "Package export failed."
                        )
                    }
                }
            }
        }
    }

    fun importMaterialPackageArchive(uri: Uri) {
        userActiveOrRestored.set(true)
        importJob?.cancel()
        editPreviewJob?.cancel()
        pbrRegenJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val displayName = BitmapBridge.queryDisplayName(app, uri).substringBeforeLast('.').ifBlank { "ImportedMaterial" }
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(isBusy = true, busyLabel = "Importing $displayName package…", busyProgress = 0.25f)
                }
            }
            try {
                val archive = app.contentResolver.openInputStream(uri)?.use { stream ->
                    CanonicalPackageCodec.readPackage(stream, fallbackName = displayName)
                } ?: throw IllegalStateException("Could not open package file.")

                val albedoBytes = archive.mapBytes["baseColor"]
                    ?: archive.mapBytes.values.firstOrNull()
                    ?: throw IllegalStateException("Package contains no base color or map images.")

                val baseBmp = BitmapBridge.decodeByteArraySafely(albedoBytes, maxLongSide = 3072)
                    ?: throw IllegalStateException("Failed to decode baseColor image from archive.")
                val baseBuf = BitmapBridge.fromBitmap(baseBmp)
                val previewBmp = downscaleForPreview(baseBmp, 1200)
                if (previewBmp !== baseBmp) baseBmp.recycle()

                val origSourceBuf = archive.sourceOriginalBytes?.let { bytes ->
                    BitmapBridge.decodeByteArraySafely(bytes, maxLongSide = 3072)?.let { bmp ->
                        BitmapBridge.fromBitmap(bmp).also { bmp.recycle() }
                    }
                } ?: baseBuf

                fun decodeOrSynth(key: String, mapType: PbrMapType, settings: PbrMaterialSettings, seed: Long): PixelBuffer {
                    val bytes = archive.mapBytes[key]
                    if (bytes != null) {
                        val decoded = BitmapBridge.decodeByteArraySafely(bytes, maxLongSide = 3072)
                        if (decoded != null) {
                            return BitmapBridge.fromBitmap(decoded).also { decoded.recycle() }
                        }
                    }
                    return PbrPipeline.generateSingle(baseBuf, mapType, settings, seed)
                }

                val settings = archive.settings
                val pbrSettings = settings?.pbrSettings ?: _uiState.value.pbrSettings
                val seamlessParams = settings?.seamlessParams ?: SeamlessParams(seamBlendLevel = 0)
                val cropSpec = settings?.cropSpec ?: CropSpec()
                val transformSpec = settings?.transformSpec ?: ImageTransformSpec()
                val pinSpec = settings?.perspectivePinSpec ?: PerspectivePinSpec()

                val generatedSet = GeneratedPbrSet(
                    albedo = baseBuf,
                    normal = decodeOrSynth("normal", PbrMapType.NORMAL, pbrSettings, seamlessParams.seed),
                    displacement = decodeOrSynth("height", PbrMapType.DISPLACEMENT, pbrSettings, seamlessParams.seed),
                    roughness = decodeOrSynth("roughness", PbrMapType.ROUGHNESS, pbrSettings, seamlessParams.seed),
                    metallic = decodeOrSynth("metallic", PbrMapType.METALLIC, pbrSettings, seamlessParams.seed)
                )

                val rev = nextSourceRevLocked()
                val projectId = UUID.randomUUID().toString()
                val stack = EditLayerStack.fromSource(origSourceBuf, "Imported Source")
                immutableOriginalSource = origSourceBuf
                editLayerStack = stack
                layerUndoStack.clear()
                layerRedoStack.clear()
                activeStrokePoints.clear()
                activeStrokePreStack = null

                val origBmp = BitmapBridge.toBitmap(origSourceBuf)
                val wipName = "wip_pkg_${rev.sourceRevision}.png"
                repository.saveWipBitmapPng(wipName, origBmp)
                origBmp.recycle()

                activeWipOriginalFileName = wipName
                activeOriginalFilename = archive.materialName
                activeDetectedFormat = if (archive.layoutKind == "legacy_android") "ZIP (Legacy)" else "SSMAT/ZIP"
                editFullResSource = origSourceBuf
                val fastBmp = downscaleForPreview(previewBmp, 512)
                editPreviewBuffer = BitmapBridge.fromBitmap(fastBmp).also { if (fastBmp !== previewBmp) fastBmp.recycle() }
                activePbrSource = baseBuf
                activeSeamlessPreviewBuffer = baseBuf
                activePbrSet = generatedSet

                val thumbs = buildBitmapMap(generatedSet)
                val qa = PbrPreTilingQa.evaluatePbrSet(rev.sourceRevision, baseBuf, generatedSet)
                val atlases = buildQaAtlasMap(baseBuf, generatedSet)
                val baseImgBmp = BitmapBridge.toBitmap(baseBuf)
                val hasAlpha = baseBuf.hasTransparency()
                val warnNote = archive.warnings.joinToString(" ").trim()

                withContext(Dispatchers.Main) {
                    _uiState.update { cur ->
                        cur.copy(
                            recoverableWipPrompt = null,
                            activeTab = WorkspaceTab.PBR,
                            currentProjectId = projectId,
                            materialTitle = archive.materialName,
                            exportConfig = cur.exportConfig.copy(materialName = archive.materialName),
                            hasImportedSource = true,
                            hasSourceAlpha = hasAlpha,
                            isEditingCrop = false,
                            isEditingPerspectivePins = false,
                            editCropSpec = cropSpec,
                            editTransformSpec = transformSpec,
                            committedEditCropSpec = cropSpec,
                            committedEditTransformSpec = transformSpec,
                            draftPerspectivePins = pinSpec,
                            committedPerspectivePins = pinSpec,
                            editLayers = stack.uiItems(),
                            activeEditLayerLocked = false,
                            canUndoEditLayer = false,
                            canRedoEditLayer = false,
                            editSourcePreviewBitmap = previewBmp,
                            editRawCroppedBitmap = baseImgBmp,
                            editProcessedPreviewBitmap = baseImgBmp,
                            editSourceAspectRatio = baseBuf.width.toFloat() / baseBuf.height.toFloat().coerceAtLeast(1f),
                            editSourceDimensions = origSourceBuf.width to origSourceBuf.height,
                            editCanonicalDimensions = baseBuf.width to baseBuf.height,
                            activeOriginalFilename = archive.materialName,
                            activeDetectedFormat = activeDetectedFormat,
                            activeSourceRevision = rev.sourceRevision,
                            activeCanonicalRevision = rev.seamlessRevision,
                            activePbrRevision = rev.pbrRevision,
                            isEditCanonicalStale = false,
                            isPbrStaleForSource = false,
                            seamlessParams = seamlessParams,
                            pbrSettings = pbrSettings,
                            mapThumbnails = thumbs,
                            qaReport = qa,
                            qaAtlasBitmaps = atlases,
                            wipStage = WipStage.PBR_READY,
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = if (warnNote.isNotEmpty()) {
                                "Imported \"${archive.materialName}\" ($warnNote)"
                            } else {
                                "Imported canonical material package \"${archive.materialName}\"."
                            }
                        )
                    }
                }
                saveCurrentProjectInternal()
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = e.message ?: "Failed to import material archive."
                        )
                    }
                }
            }
        }
    }

    // ---- Local Saved Projects & Active WIP Persistence ----

    fun refreshSavedProjects() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = repository.listProjects()
            val thumbs = list.mapNotNull { rec ->
                repository.loadThumbnail(rec.id)?.let { rec.id to it }
            }.toMap()
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(savedProjects = list, projectThumbnails = thumbs) }
            }
        }
    }

    fun saveCurrentProject() {
        viewModelScope.launch(Dispatchers.IO) {
            saveCurrentProjectInternal()
            val rev = currentGuardSnapshot()
            val st = _uiState.value
            val src = immutableOriginalSource ?: activePbrSource
            if (src != null) {
                persistWipCheckpoint(
                    projectId = st.currentProjectId,
                    rev = rev,
                    stage = WipStage.SAVED,
                    title = st.materialTitle,
                    source = src,
                    cropSpec = st.editCropSpec,
                    state = st
                )
            }
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(wipStage = WipStage.SAVED, statusMessage = "Saved project \"${it.materialTitle}\" locally.") }
            }
        }
    }

    private fun saveCurrentProjectInternal() {
        val state = _uiState.value
        val src = immutableOriginalSource ?: activePbrSource ?: return
        val srcBmp = BitmapBridge.toBitmap(src)
        val thumbBmp = state.mapThumbnails[PbrMapType.ALBEDO]
        val layerMeta = editLayerStack?.let { persistLayerStackToProject(state.currentProjectId, it) }.orEmpty()
        val record = SavedProjectRecord(
            id = state.currentProjectId,
            name = state.materialTitle,
            updatedAtEpochMs = System.currentTimeMillis(),
            sourceWidth = src.width,
            sourceHeight = src.height,
            cropSpec = state.editCropSpec,
            seamlessParams = state.seamlessParams,
            pbrSettings = state.pbrSettings,
            previewGeometry = state.previewGeometry,
            transformSpec = state.editTransformSpec,
            previewProjection = state.previewProjection,
            previewFovDegrees = state.previewFovDegrees,
            perspectivePinSpec = state.committedPerspectivePins,
            reliefSettings = state.pbrReliefSettings,
            editTilePreviewSettings = state.editTilePreviewSettings,
            layers = layerMeta,
            activeLayerId = editLayerStack?.activeLayerId
        )
        repository.saveProject(record, srcBmp, thumbBmp)
        srcBmp.recycle()
        refreshSavedProjects()
    }

    fun openSavedProject(record: SavedProjectRecord) {
        userActiveOrRestored.set(true)
        editPreviewJob?.cancel()
        pbrRegenJob?.cancel()
        val rev = nextSourceRevLocked()

        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isBusy = true, busyLabel = "Loading ${record.name}…", busyProgress = 0.2f) }
            }
            val file = repository.loadSourceFile(record.id)
            val bmp = file?.let { BitmapBridge.decodeFileWithExif(it, 3072) }
            if (bmp == null) {
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(isBusy = false, statusMessage = "Source image missing for ${record.name}.") }
                }
                return@launch
            }
            val rawOrigBuf = BitmapBridge.fromBitmap(bmp)
            immutableOriginalSource = rawOrigBuf
            val restoredStack = loadLayerStackFromFiles(
                metadataList = record.layers,
                activeLayerId = record.activeLayerId,
                baseWidth = rawOrigBuf.width,
                baseHeight = rawOrigBuf.height,
                fileResolver = { asset -> repository.loadProjectLayerFile(record.id, asset) },
                fallbackSource = rawOrigBuf
            )
            editLayerStack = restoredStack
            layerUndoStack.clear()
            layerRedoStack.clear()
            activeStrokePoints.clear()
            activeStrokePreStack = null

            val buf = restoredStack.flattenVisible()
            val previewBmp = downscaleForPreview(BitmapBridge.toBitmap(buf), 1200)
            bmp.recycle()
            val workingForCrop = resolveWorkingSourceForCrop(buf, record.perspectivePinSpec)
            val fastBmp = downscaleForPreview(BitmapBridge.toBitmap(workingForCrop), 512)
            editPreviewBuffer = BitmapBridge.fromBitmap(fastBmp).also { fastBmp.recycle() }

            val wipName = "wip_project_${rev.sourceRevision}.png"
            repository.saveWipOriginalStream(wipName) { FileInputStream(file) }
            activeWipOriginalFileName = wipName
            activeOriginalFilename = record.name
            activeDetectedFormat = "PNG"

            activePbrSource = buf
            editFullResSource = buf

            val (w, h) = CropEngine.computeTargetDimensions(workingForCrop.width, workingForCrop.height, record.cropSpec, maxLongSide = 1024)
            val rawCropped = ImageTransformEngine.applyTransformAndCrop(workingForCrop, record.transformSpec, record.cropSpec, w, h)
            val processed = SeamlessProcessor.process(
                source = buf,
                cropSpec = record.cropSpec,
                params = record.seamlessParams,
                targetWidth = w,
                targetHeight = h,
                transformSpec = record.transformSpec,
                perspectivePinSpec = record.perspectivePinSpec
            )
            activeSeamlessPreviewBuffer = processed
            val pbr = PbrPipeline.generateAll(processed, record.pbrSettings, record.seamlessParams.seed)
            activePbrSet = pbr
            val thumbs = buildBitmapMap(pbr)
            val qa = PbrPreTilingQa.evaluatePbrSet(rev.sourceRevision, processed, pbr)
            val atlases = buildQaAtlasMap(processed, pbr)
            val rawBmp = BitmapBridge.toBitmap(rawCropped)
            val processedBmp = BitmapBridge.toBitmap(processed)
            val xformedPreviewBmp = if (record.transformSpec.isIdentity && !(record.perspectivePinSpec.isApplied && !record.perspectivePinSpec.isIdentity())) {
                null
            } else {
                editPreviewBuffer?.let { BitmapBridge.toBitmap(ImageTransformEngine.applyTransform(it, record.transformSpec)) }
            }
            val srcAspect = workingForCrop.width.toFloat() / workingForCrop.height.toFloat().coerceAtLeast(1f)
            val hasAlpha = buf.hasTransparency() || processed.hasTransparency()

            val st = _uiState.value
            persistWipCheckpoint(
                projectId = record.id,
                rev = rev,
                stage = WipStage.PBR_READY,
                title = record.name,
                source = rawOrigBuf,
                cropSpec = record.cropSpec,
                state = st.copy(
                    editTransformSpec = record.transformSpec,
                    committedPerspectivePins = record.perspectivePinSpec,
                    seamlessParams = record.seamlessParams,
                    pbrSettings = record.pbrSettings,
                    pbrReliefSettings = record.reliefSettings,
                    editTilePreviewSettings = record.editTilePreviewSettings,
                    previewGeometry = record.previewGeometry,
                    previewProjection = record.previewProjection,
                    previewFovDegrees = record.previewFovDegrees,
                    cameraSettings = st.cameraSettings.copy(mirrorX = false, mirrorY = false)
                )
            )

            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        recoverableWipPrompt = null,
                        currentProjectId = record.id,
                        materialTitle = record.name,
                        exportConfig = it.exportConfig.copy(materialName = record.name),
                        hasImportedSource = true,
                        hasSourceAlpha = hasAlpha,
                        isEditingCrop = false,
                        isEditingPerspectivePins = false,
                        editSourcePreviewBitmap = previewBmp,
                        editTransformedPreviewBitmap = xformedPreviewBmp,
                        editPerspectivePreviewBitmap = null,
                        editRawCroppedBitmap = rawBmp,
                        editProcessedPreviewBitmap = processedBmp,
                        editSourceAspectRatio = srcAspect,
                        editSourceDimensions = workingForCrop.width to workingForCrop.height,
                        editCanonicalDimensions = processed.width to processed.height,
                        activeOriginalFilename = record.name,
                        activeDetectedFormat = "PNG",
                        activeSourceRevision = rev.sourceRevision,
                        activeCanonicalRevision = rev.seamlessRevision,
                        activePbrRevision = rev.pbrRevision,
                        isEditCanonicalStale = false,
                        isPbrStaleForSource = false,
                        generatingMaps = emptySet(),
                        editCropSpec = record.cropSpec,
                        editTransformSpec = record.transformSpec,
                        committedEditCropSpec = record.cropSpec,
                        committedEditTransformSpec = record.transformSpec,
                        draftPerspectivePins = record.perspectivePinSpec,
                        committedPerspectivePins = record.perspectivePinSpec,
                        perspectivePinUndoStack = emptyList(),
                        perspectivePinRedoStack = emptyList(),
                        showPerspectiveBefore = false,
                        perspectivePinValidationError = null,
                        editTilePreviewSettings = record.editTilePreviewSettings.clamped(),
                        editBrushSettings = EditBrushSettings(),
                        editLayers = restoredStack.uiItems(),
                        activeEditLayerLocked = restoredStack.activeLayer?.locked == true,
                        canUndoEditLayer = false,
                        canRedoEditLayer = false,
                        hasCloneSourceSelected = false,
                        canCancelEditTransform = true,
                        seamlessParams = record.seamlessParams,
                        pbrSettings = record.pbrSettings,
                        pbrReliefSettings = record.reliefSettings.clamped(),
                        previewGeometry = record.previewGeometry,
                        previewProjection = record.previewProjection,
                        previewFovDegrees = record.previewFovDegrees,
                        mapThumbnails = thumbs,
                        qaReport = qa,
                        qaAtlasBitmaps = atlases,
                        wipStage = WipStage.PBR_READY,
                        activeTab = WorkspaceTab.PBR,
                        isBusy = false,
                        busyLabel = "",
                        statusMessage = "Reopened \"${record.name}\"."
                    )
                }
            }
        }
    }

    fun deleteSavedProject(projectId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteProject(projectId)
            refreshSavedProjects()
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun loadLayerStackFromFiles(
        metadataList: List<EditLayerMetadata>,
        activeLayerId: String?,
        baseWidth: Int,
        baseHeight: Int,
        fileResolver: (String) -> File?,
        fallbackSource: PixelBuffer
    ): EditLayerStack {
        if (metadataList.isEmpty()) {
            return EditLayerStack.fromSource(fallbackSource, "Background")
        }
        val decodedLayers = metadataList.mapNotNull { meta ->
            val assetName = meta.assetFileName.ifBlank { "${meta.id}.png" }
            val file = fileResolver(assetName) ?: return@mapNotNull null
            val bmp = BitmapBridge.decodeFileWithExif(file, maxLongSide = 3072) ?: return@mapNotNull null
            val rawBuf = BitmapBridge.fromBitmap(bmp).also { bmp.recycle() }
            val sizedBuf = if (rawBuf.width != baseWidth || rawBuf.height != baseHeight) {
                rawBuf.resized(baseWidth, baseHeight)
            } else {
                rawBuf
            }
            EditLayer(
                id = meta.id,
                name = meta.name,
                visible = meta.visible,
                locked = meta.locked,
                buffer = sizedBuf
            )
        }
        if (decodedLayers.isEmpty()) {
            return EditLayerStack.fromSource(fallbackSource, "Background")
        }
        val validActive = activeLayerId?.takeIf { id -> decodedLayers.any { it.id == id } }
            ?: decodedLayers.last().id
        return EditLayerStack(
            width = baseWidth,
            height = baseHeight,
            layers = decodedLayers,
            activeLayerId = validActive
        )
    }

    private fun persistLayerStackToWip(stack: EditLayerStack): List<EditLayerMetadata> {
        val keep = hashSetOf<String>()
        val metas = stack.layers.map { layer ->
            val fileName = "${layer.id}.png"
            keep += fileName
            val bmp = BitmapBridge.toBitmap(layer.buffer)
            repository.saveWipLayerPng(fileName, bmp)
            bmp.recycle()
            layer.toMetadata(assetFileName = fileName)
        }
        repository.pruneWipLayersExcept(keep)
        return metas
    }

    private fun persistLayerStackToProject(projectId: String, stack: EditLayerStack): List<EditLayerMetadata> {
        val keep = hashSetOf<String>()
        val metas = stack.layers.map { layer ->
            val fileName = "${layer.id}.png"
            keep += fileName
            val bmp = BitmapBridge.toBitmap(layer.buffer)
            repository.saveProjectLayerPng(projectId, fileName, bmp)
            bmp.recycle()
            layer.toMetadata(assetFileName = fileName)
        }
        repository.pruneProjectLayersExcept(projectId, keep)
        return metas
    }

    private fun persistWipCheckpoint(
        projectId: String,
        rev: RevisionGuard,
        stage: WipStage,
        title: String,
        source: PixelBuffer,
        cropSpec: CropSpec,
        state: StudioUiState
    ) {
        if (activeWipOriginalFileName.isBlank()) return
        val immutableSrc = immutableOriginalSource ?: source
        val layerMeta = editLayerStack?.let { runCatching { persistLayerStackToWip(it) }.getOrNull() }.orEmpty()
        val manifest = WipManifest(
            projectId = projectId,
            sourceRevision = rev.sourceRevision,
            cropRevision = rev.cropRevision,
            seamlessRevision = rev.seamlessRevision,
            pbrRevision = rev.pbrRevision,
            stage = stage,
            materialTitle = title,
            originalFilename = activeOriginalFilename,
            detectedFormat = activeDetectedFormat,
            originalSourceFileName = activeWipOriginalFileName,
            sourceWidth = immutableSrc.width,
            sourceHeight = immutableSrc.height,
            cropSpec = cropSpec,
            seamlessParams = state.seamlessParams,
            pbrSettings = state.pbrSettings,
            previewGeometry = state.previewGeometry,
            previewProjection = state.previewProjection,
            previewFovDegrees = state.previewFovDegrees,
            pbrUvTiling = state.pbrUvTiling,
            mirrorX = state.cameraSettings.mirrorX,
            mirrorY = state.cameraSettings.mirrorY,
            captureTransformSpec = state.captureTransformSpec,
            editTransformSpec = state.editTransformSpec,
            perspectivePinSpec = state.committedPerspectivePins,
            reliefSettings = state.pbrReliefSettings,
            editTilePreviewSettings = state.editTilePreviewSettings,
            layers = layerMeta,
            activeLayerId = editLayerStack?.activeLayerId
        )
        runCatching { repository.saveWipManifest(manifest) }
    }

    private fun downscaleForPreview(bmp: Bitmap, maxSide: Int): Bitmap {
        val longSide = maxOf(bmp.width, bmp.height)
        if (longSide <= maxSide) return bmp
        val scale = maxSide.toFloat() / longSide.toFloat()
        return Bitmap.createScaledBitmap(
            bmp,
            (bmp.width * scale).toInt().coerceAtLeast(1),
            (bmp.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun buildBitmapMap(set: GeneratedPbrSet): Map<PbrMapType, Bitmap> = mapOf(
        PbrMapType.ALBEDO to BitmapBridge.toBitmap(set.albedo),
        PbrMapType.NORMAL to BitmapBridge.toBitmap(set.normal),
        PbrMapType.DISPLACEMENT to BitmapBridge.toBitmap(set.displacement),
        PbrMapType.ROUGHNESS to BitmapBridge.toBitmap(set.roughness),
        PbrMapType.METALLIC to BitmapBridge.toBitmap(set.metallic)
    )

    private fun buildQaAtlasMap(canonicalBase: PixelBuffer, set: GeneratedPbrSet): Map<String, Bitmap> = linkedMapOf(
        "Canonical Base" to BitmapBridge.toBitmap(PbrPreTilingQa.build3x3Atlas(canonicalBase, maxLongSide = 384)),
        PbrMapType.ALBEDO.title to BitmapBridge.toBitmap(PbrPreTilingQa.build3x3Atlas(set.albedo, maxLongSide = 384)),
        PbrMapType.NORMAL.title to BitmapBridge.toBitmap(PbrPreTilingQa.build3x3Atlas(set.normal, maxLongSide = 384)),
        PbrMapType.DISPLACEMENT.title to BitmapBridge.toBitmap(PbrPreTilingQa.build3x3Atlas(set.displacement, maxLongSide = 384)),
        PbrMapType.ROUGHNESS.title to BitmapBridge.toBitmap(PbrPreTilingQa.build3x3Atlas(set.roughness, maxLongSide = 384)),
        PbrMapType.METALLIC.title to BitmapBridge.toBitmap(PbrPreTilingQa.build3x3Atlas(set.metallic, maxLongSide = 384))
    )
}
