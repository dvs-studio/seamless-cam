package com.seamlesstexture.studio.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.seamlesstexture.studio.export.MaterialExporter
import com.seamlesstexture.studio.model.AlbedoParams
import com.seamlesstexture.studio.model.AspectRatioOption
import com.seamlesstexture.studio.model.CameraSettingsState
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.ExportConfig
import com.seamlesstexture.studio.model.HeightParams
import com.seamlesstexture.studio.model.MetallicParams
import com.seamlesstexture.studio.model.NormalParams
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.model.PbrAccordionSlot
import com.seamlesstexture.studio.model.PbrMapType
import com.seamlesstexture.studio.model.PbrMaterialSettings
import com.seamlesstexture.studio.model.PreviewGeometry
import com.seamlesstexture.studio.model.RoughnessParams
import com.seamlesstexture.studio.model.SavedProjectRecord
import com.seamlesstexture.studio.model.SeamlessParams
import com.seamlesstexture.studio.model.WorkspaceTab
import com.seamlesstexture.studio.processing.android.BitmapBridge
import com.seamlesstexture.studio.processing.core.CropEngine
import com.seamlesstexture.studio.processing.core.PixelBuffer
import com.seamlesstexture.studio.processing.core.SeamlessProcessor
import com.seamlesstexture.studio.processing.pbr.GeneratedPbrSet
import com.seamlesstexture.studio.processing.pbr.PbrPipeline
import com.seamlesstexture.studio.storage.ProjectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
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

    // Edit workspace state
    val hasImportedSource: Boolean = false,
    val isEditingCrop: Boolean = false,
    val editCropSpec: CropSpec = CropSpec(),
    val editSourcePreviewBitmap: Bitmap? = null,
    val editSourceAspectRatio: Float = 1.0f,

    // Common prepared texture & PBR studio state
    val currentProjectId: String = UUID.randomUUID().toString(),
    val materialTitle: String = "SurfaceMaterial",
    val previewGeometry: PreviewGeometry = PreviewGeometry.SPHERE,
    val pbrUvTiling: Float = 1.0f,
    val pbrSettings: PbrMaterialSettings = PbrMaterialSettings(),
    val expandedAccordion: PbrAccordionSlot? = null,
    val activeSurfaceSubTab: PbrMapType = PbrMapType.ROUGHNESS,
    val active2dMapEditor: PbrMapType? = null,
    val mapThumbnails: Map<PbrMapType, Bitmap> = emptyMap(),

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

    // High-resolution source buffers retained off Compose state to keep UI responsive
    private var captureFullResSource: PixelBuffer? = null
    private var pausedFullResFile: File? = null
    private var pendingCaptureFile: File? = null
    private var editFullResSource: PixelBuffer? = null
    private var activePbrSource: PixelBuffer? = null
    private var activeSeamlessPreviewBuffer: PixelBuffer? = null
    private var activePbrSet: GeneratedPbrSet? = null

    private var pbrRegenJob: Job? = null
    private var editPreviewJob: Job? = null

    init {
        refreshSavedProjects()
        seedInitialProceduralTexture()
    }

    private fun seedInitialProceduralTexture() {
        viewModelScope.launch(Dispatchers.Default) {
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
            val starter = PixelBuffer(size, size, pixels)
            activePbrSource = starter
            activeSeamlessPreviewBuffer = starter
            val pbr = PbrPipeline.generateAll(starter, _uiState.value.pbrSettings, _uiState.value.seamlessParams.seed)
            activePbrSet = pbr
            val thumbs = buildBitmapMap(pbr)
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(mapThumbnails = thumbs) }
            }
        }
    }

    fun selectTab(tab: WorkspaceTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == WorkspaceTab.PROJECTS) {
            refreshSavedProjects()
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

    fun toggleSeamlessPanel() {
        _uiState.update { it.copy(isSeamlessPanelExpanded = !it.isSeamlessPanelExpanded) }
    }

    fun toggleBlendLevelDialog(show: Boolean) {
        _uiState.update { it.copy(showBlendLevelDialog = show) }
    }

    fun updateSeamlessParams(transform: (SeamlessParams) -> SeamlessParams) {
        _uiState.update { state ->
            val next = transform(state.seamlessParams).clamped()
            state.copy(seamlessParams = next)
        }
        if (_uiState.value.activeTab == WorkspaceTab.EDIT && !_uiState.value.isEditingCrop) {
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
            state.copy(
                seamlessParams = SeamlessParams(seed = preservedSeed, seedLocked = state.seamlessParams.seedLocked),
                beforeAfterSplit = 1.0f
            )
        }
        if (_uiState.value.activeTab == WorkspaceTab.EDIT && !_uiState.value.isEditingCrop) {
            refreshEditPreviewBuffer()
        }
    }

    fun updateBeforeAfterSplit(value: Float) {
        _uiState.update { it.copy(beforeAfterSplit = value.coerceIn(0f, 1f)) }
    }

    // ---- Pause & Seamless Inspection State Machine ----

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

    fun setInspectionEnabled(enabled: Boolean) {
        _uiState.update { state ->
            val next = if (enabled) {
                state.pauseInspect.enableInspection()
            } else {
                // Instant restoration of 3x3 layout while keeping frozen camera frame paused
                state.pauseInspect.exitInspectionInstantRestore()
            }
            state.copy(pauseInspect = next)
        }
    }

    fun setInspectionRepetitionCount(count: Int) {
        _uiState.update { state ->
            state.copy(
                pauseInspect = state.pauseInspect.copy(
                    repetitionCount = count.coerceIn(3, 15),
                    isInspectionEnabled = true,
                    isCameraPaused = true
                )
            )
        }
    }

    fun adjustInspectionZoom(delta: Float) {
        _uiState.update { state ->
            val z = (state.pauseInspect.zoom + delta).coerceIn(0.18f, 4.0f)
            val autoRep = when {
                z <= 0.25f -> 11
                z <= 0.35f -> 9
                z <= 0.48f -> 7
                z <= 0.70f -> 5
                else -> state.pauseInspect.repetitionCount
            }
            state.copy(
                pauseInspect = state.pauseInspect.copy(
                    zoom = z,
                    repetitionCount = maxOf(3, autoRep)
                )
            )
        }
    }

    fun setInspectionZoomAndPan(zoom: Float, panX: Float, panY: Float) {
        _uiState.update { state ->
            state.copy(
                pauseInspect = state.pauseInspect.copy(
                    zoom = zoom.coerceIn(0.18f, 4.0f),
                    panX = panX.coerceIn(-2.5f, 2.5f),
                    panY = panY.coerceIn(-2.5f, 2.5f)
                )
            )
        }
    }

    fun resetInspectionView() {
        _uiState.update { state ->
            state.copy(
                pauseInspect = state.pauseInspect.copy(
                    zoom = 0.65f,
                    panX = 0f,
                    panY = 0f,
                    repetitionCount = 5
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
                            statusMessage = "Capture paused for review. Inspect 3×3 or tap Proceed to PBR."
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
        viewModelScope.launch(Dispatchers.Default) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isBusy = true, busyLabel = "Processing full-resolution capture…", busyProgress = 0.05f) }
            }
            try {
                val bmp = BitmapBridge.decodeFileWithExif(file, maxLongSide = 4096)
                    ?: throw IllegalStateException("Captured photo could not be decoded.")
                val state = _uiState.value
                val rawBuffer = BitmapBridge.fromBitmap(bmp)
                bmp.recycle()
                val fullBuffer = rawBuffer.mirrored(
                    mirrorX = state.cameraSettings.mirrorX,
                    mirrorY = state.cameraSettings.mirrorY
                )
                captureFullResSource = fullBuffer
                activePbrSource = fullBuffer

                val cropSpec = CropSpec(aspectRatio = state.cameraSettings.aspectRatio)
                val (workW, workH) = CropEngine.computeTargetDimensions(fullBuffer.width, fullBuffer.height, cropSpec, maxLongSide = 1024)

                val processed = SeamlessProcessor.process(
                    source = fullBuffer,
                    cropSpec = cropSpec,
                    params = state.seamlessParams,
                    targetWidth = workW,
                    targetHeight = workH,
                    onProgress = { p ->
                        _uiState.update { it.copy(busyProgress = p * 0.6f) }
                    }
                )
                activeSeamlessPreviewBuffer = processed
                val pbr = PbrPipeline.generateAll(
                    seamlessBase = processed,
                    settings = state.pbrSettings,
                    seed = state.seamlessParams.seed,
                    onProgress = { p ->
                        _uiState.update { it.copy(busyProgress = 0.6f + p * 0.4f) }
                    }
                )
                activePbrSet = pbr
                val thumbs = buildBitmapMap(pbr)
                val newId = UUID.randomUUID().toString()
                val title = "Capture_${java.text.SimpleDateFormat("HHmmss", java.util.Locale.US).format(java.util.Date())}"

                pendingCaptureFile = null
                pausedFullResFile = null
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            currentProjectId = newId,
                            materialTitle = title,
                            exportConfig = it.exportConfig.copy(materialName = title),
                            editCropSpec = cropSpec,
                            mapThumbnails = thumbs,
                            activeTab = WorkspaceTab.PBR,
                            isAwaitingCaptureConfirmation = false,
                            pendingCapturePreviewBitmap = null,
                            pauseInspect = it.pauseInspect.resumeLiveCamera(),
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = "Material generated from ${fullBuffer.width}×${fullBuffer.height} capture."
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

    // ---- Edit Workspace: Import & Non-Destructive Cropping ----

    fun importPhotoFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isBusy = true, busyLabel = "Importing photograph…", busyProgress = 0.1f) }
            }
            try {
                val bmp = BitmapBridge.decodeUriSafely(getApplication(), uri, maxLongSide = 3072)
                    ?: throw IllegalStateException("Unsupported or unreadable image format.")
                val rawBuffer = BitmapBridge.fromBitmap(bmp)
                editFullResSource = rawBuffer
                val previewBmp = if (bmp.width > 1200 || bmp.height > 1200) {
                    val scale = 1200f / maxOf(bmp.width, bmp.height).toFloat()
                    Bitmap.createScaledBitmap(
                        bmp,
                        (bmp.width * scale).toInt().coerceAtLeast(1),
                        (bmp.height * scale).toInt().coerceAtLeast(1),
                        true
                    ).also { bmp.recycle() }
                } else {
                    bmp
                }
                val aspect = rawBuffer.width.toFloat() / rawBuffer.height.toFloat()
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            activeTab = WorkspaceTab.EDIT,
                            hasImportedSource = true,
                            isEditingCrop = true,
                            editCropSpec = CropSpec(aspectRatio = it.cameraSettings.aspectRatio),
                            editSourcePreviewBitmap = previewBmp,
                            editSourceAspectRatio = aspect,
                            pauseInspect = PauseInspectState(isCameraPaused = true, isInspectionEnabled = false),
                            isBusy = false,
                            busyLabel = "",
                            statusMessage = "Loaded ${rawBuffer.width}×${rawBuffer.height} image. Adjust crop and confirm."
                        )
                    }
                }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            statusMessage = e.message ?: "Could not import image."
                        )
                    }
                }
            }
        }
    }

    fun updateEditCrop(transform: (CropSpec) -> CropSpec) {
        _uiState.update { state ->
            val next = transform(state.editCropSpec).let {
                it.copy(
                    zoom = it.zoom.coerceIn(1.0f, 8.0f),
                    panX = it.panX.coerceIn(-1.0f, 1.0f),
                    panY = it.panY.coerceIn(-1.0f, 1.0f)
                )
            }
            state.copy(editCropSpec = next)
        }
    }

    fun resetEditCrop() {
        _uiState.update { it.copy(editCropSpec = CropSpec()) }
    }

    fun returnToOriginalCrop() {
        _uiState.update { state ->
            val aspect = state.editSourceAspectRatio
            val closestRatio = AspectRatioOption.entries.minByOrNull {
                kotlin.math.abs(it.aspectRatio - aspect)
            } ?: AspectRatioOption.SQUARE_1_1
            state.copy(editCropSpec = CropSpec(aspectRatio = closestRatio, zoom = 1f, panX = 0f, panY = 0f))
        }
    }

    fun confirmEditCrop() {
        _uiState.update {
            it.copy(
                isEditingCrop = false,
                pauseInspect = PauseInspectState(isCameraPaused = true, isInspectionEnabled = false)
            )
        }
        refreshEditPreviewBuffer()
    }

    fun reopenEditCrop() {
        _uiState.update {
            it.copy(
                isEditingCrop = true,
                pauseInspect = it.pauseInspect.exitInspectionInstantRestore()
            )
        }
    }

    private fun refreshEditPreviewBuffer() {
        val raw = editFullResSource ?: return
        editPreviewJob?.cancel()
        editPreviewJob = viewModelScope.launch(Dispatchers.Default) {
            val state = _uiState.value
            val (w, h) = CropEngine.computeTargetDimensions(raw.width, raw.height, state.editCropSpec, maxLongSide = 768)
            val cropped = CropEngine.applyCrop(raw, state.editCropSpec, w, h)
            val bmp = BitmapBridge.toBitmap(cropped)
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(editSourcePreviewBitmap = bmp) }
            }
        }
    }

    fun sendEditTextureToPbrStudio() {
        val raw = editFullResSource ?: return
        viewModelScope.launch(Dispatchers.Default) {
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isBusy = true, busyLabel = "Generating PBR maps…", busyProgress = 0.1f) }
            }
            val state = _uiState.value
            activePbrSource = raw
            val (w, h) = CropEngine.computeTargetDimensions(raw.width, raw.height, state.editCropSpec, maxLongSide = 1024)
            val processed = SeamlessProcessor.process(
                source = raw,
                cropSpec = state.editCropSpec,
                params = state.seamlessParams,
                targetWidth = w,
                targetHeight = h,
                onProgress = { p -> _uiState.update { it.copy(busyProgress = p * 0.55f) } }
            )
            activeSeamlessPreviewBuffer = processed
            val pbr = PbrPipeline.generateAll(
                seamlessBase = processed,
                settings = state.pbrSettings,
                seed = state.seamlessParams.seed,
                onProgress = { p -> _uiState.update { it.copy(busyProgress = 0.55f + p * 0.45f) } }
            )
            activePbrSet = pbr
            val thumbs = buildBitmapMap(pbr)
            val newId = UUID.randomUUID().toString()
            val title = "Edited_${java.text.SimpleDateFormat("HHmmss", java.util.Locale.US).format(java.util.Date())}"

            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        currentProjectId = newId,
                        materialTitle = title,
                        exportConfig = it.exportConfig.copy(materialName = title),
                        mapThumbnails = thumbs,
                        activeTab = WorkspaceTab.PBR,
                        isBusy = false,
                        busyLabel = "",
                        busyProgress = 0f
                    )
                }
            }
            saveCurrentProjectInternal()
        }
    }

    // ---- PBR Studio Interactions ----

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

    fun setPbrUvTiling(tiling: Float) {
        _uiState.update { it.copy(pbrUvTiling = tiling.coerceIn(1f, 4f)) }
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
        _uiState.update { state ->
            state.copy(pbrSettings = transform(state.pbrSettings))
        }
        val base = activeSeamlessPreviewBuffer ?: return
        pbrRegenJob?.cancel()
        pbrRegenJob = viewModelScope.launch(Dispatchers.Default) {
            val state = _uiState.value
            val updatedMap = PbrPipeline.generateSingle(base, mapType, state.pbrSettings, state.seamlessParams.seed)
            val currentSet = activePbrSet ?: PbrPipeline.generateAll(base, state.pbrSettings, state.seamlessParams.seed)
            activePbrSet = currentSet.withUpdatedMap(mapType, updatedMap)
            val updatedBmp = BitmapBridge.toBitmap(updatedMap)
            withContext(Dispatchers.Main) {
                _uiState.update { st ->
                    val nextMap = st.mapThumbnails.toMutableMap().apply { put(mapType, updatedBmp) }
                    st.copy(mapThumbnails = nextMap)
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
                val (outW, outH) = exporter.resolveTargetDimensions(
                    source.width, source.height, state.editCropSpec, state.exportConfig.resolution
                )
                val base = SeamlessProcessor.process(
                    source = source,
                    cropSpec = state.editCropSpec,
                    params = state.seamlessParams,
                    targetWidth = outW,
                    targetHeight = outH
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

    fun exportCompletePackage(destinationUri: Uri? = null) {
        val source = activePbrSource ?: activeSeamlessPreviewBuffer ?: return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        showExportDialog = false,
                        isBusy = true,
                        busyLabel = "Building PBR ZIP package…",
                        busyProgress = 0.05f
                    )
                }
            }
            try {
                val state = _uiState.value
                val destMessage = if (destinationUri != null) {
                    getApplication<Application>().contentResolver.openOutputStream(destinationUri)?.use { out ->
                        exporter.exportZipPackageToStream(
                            outputStream = out,
                            config = state.exportConfig,
                            fullSource = source,
                            cropSpec = state.editCropSpec,
                            seamlessParams = state.seamlessParams,
                            pbrSettings = state.pbrSettings,
                            onProgress = { p -> _uiState.update { it.copy(busyProgress = p) } }
                        )
                    } ?: throw IllegalStateException("Unable to write to chosen ZIP file.")
                    "chosen archive"
                } else {
                    exporter.exportZipPackageToMediaStoreDownloads(
                        config = state.exportConfig,
                        fullSource = source,
                        cropSpec = state.editCropSpec,
                        seamlessParams = state.seamlessParams,
                        pbrSettings = state.pbrSettings,
                        onProgress = { p -> _uiState.update { it.copy(busyProgress = p) } }
                    )
                }
                withContext(Dispatchers.Main) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            busyProgress = 0f,
                            statusMessage = "PBR material package exported to $destMessage"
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

    // ---- Local Saved Projects ----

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
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(statusMessage = "Saved project \"${it.materialTitle}\" locally.") }
            }
        }
    }

    private fun saveCurrentProjectInternal() {
        val state = _uiState.value
        val src = activePbrSource ?: return
        val srcBmp = BitmapBridge.toBitmap(src)
        val thumbBmp = state.mapThumbnails[PbrMapType.ALBEDO]
        val record = SavedProjectRecord(
            id = state.currentProjectId,
            name = state.materialTitle,
            updatedAtEpochMs = System.currentTimeMillis(),
            sourceWidth = src.width,
            sourceHeight = src.height,
            cropSpec = state.editCropSpec,
            seamlessParams = state.seamlessParams,
            pbrSettings = state.pbrSettings,
            previewGeometry = state.previewGeometry
        )
        repository.saveProject(record, srcBmp, thumbBmp)
        srcBmp.recycle()
        refreshSavedProjects()
    }

    fun openSavedProject(record: SavedProjectRecord) {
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
            val buf = BitmapBridge.fromBitmap(bmp)
            bmp.recycle()
            activePbrSource = buf
            editFullResSource = buf

            val (w, h) = CropEngine.computeTargetDimensions(buf.width, buf.height, record.cropSpec, maxLongSide = 1024)
            val processed = SeamlessProcessor.process(buf, record.cropSpec, record.seamlessParams, w, h)
            activeSeamlessPreviewBuffer = processed
            val pbr = PbrPipeline.generateAll(processed, record.pbrSettings, record.seamlessParams.seed)
            activePbrSet = pbr
            val thumbs = buildBitmapMap(pbr)

            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        currentProjectId = record.id,
                        materialTitle = record.name,
                        exportConfig = it.exportConfig.copy(materialName = record.name),
                        editCropSpec = record.cropSpec,
                        seamlessParams = record.seamlessParams,
                        pbrSettings = record.pbrSettings,
                        previewGeometry = record.previewGeometry,
                        mapThumbnails = thumbs,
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

    private fun buildBitmapMap(set: GeneratedPbrSet): Map<PbrMapType, Bitmap> = mapOf(
        PbrMapType.ALBEDO to BitmapBridge.toBitmap(set.albedo),
        PbrMapType.NORMAL to BitmapBridge.toBitmap(set.normal),
        PbrMapType.DISPLACEMENT to BitmapBridge.toBitmap(set.displacement),
        PbrMapType.ROUGHNESS to BitmapBridge.toBitmap(set.roughness),
        PbrMapType.METALLIC to BitmapBridge.toBitmap(set.metallic)
    )
}
