package com.seamlesstexture.studio.model

import kotlinx.serialization.Serializable

enum class WorkspaceTab(val label: String) {
    CAPTURE("Capture"),
    EDIT("Edit"),
    PBR("PBR"),
    PROJECTS("Projects")
}

@Serializable
enum class AspectRatioOption(
    val label: String,
    val ratioWidth: Int,
    val ratioHeight: Int
) {
    SQUARE_1_1("1:1", 1, 1),
    RATIO_3_2("3:2", 3, 2),
    RATIO_2_3("2:3", 2, 3),
    RATIO_5_4("5:4", 5, 4),
    RATIO_4_5("4:5", 4, 5),
    RATIO_4_3("4:3", 4, 3),
    RATIO_16_9("16:9", 16, 9),
    RATIO_9_16("9:16", 9, 16);

    val aspectRatio: Float
        get() = ratioWidth.toFloat() / ratioHeight.toFloat()
}

@Serializable
enum class FlashPreference(val label: String) {
    OFF("Off"),
    ON("On"),
    AUTO("Auto")
}

@Serializable
enum class CaptureQuality(val label: String) {
    HIGH_QUALITY("Max Quality"),
    BALANCED("Balanced")
}

@Serializable
data class CameraSettingsState(
    val touchToCapture: Boolean = false,
    val quality: CaptureQuality = CaptureQuality.HIGH_QUALITY,
    val aspectRatio: AspectRatioOption = AspectRatioOption.SQUARE_1_1,
    val flash: FlashPreference = FlashPreference.OFF,
    val surroundingTileOpacity: Float = 0.62f,
    val borderWidthPx: Float = 1.5f,
    val borderOpacity: Float = 0.55f,
    val mirrorX: Boolean = false,
    val mirrorY: Boolean = false,
    val countdownSeconds: Int = 0
) {
    val showTileBoundaries: Boolean
        get() = borderWidthPx > 0.05f
}

@Serializable
data class CropSpec(
    val aspectRatio: AspectRatioOption = AspectRatioOption.SQUARE_1_1,
    val zoom: Float = 1.0f,
    val panX: Float = 0.0f,
    val panY: Float = 0.0f
)

@Serializable
enum class TransformFillPolicy(val label: String) {
    COVER_FILL("Cover"),
    FIT_MIRROR("Fit Mirror"),
    FIT_CLAMP("Edge Clamp")
}

@Serializable
data class ImageTransformSpec(
    val scale: Float = 1.0f,
    val rotationDegrees: Float = 0.0f,
    val offsetX: Float = 0.0f,
    val offsetY: Float = 0.0f,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    val fillPolicy: TransformFillPolicy = TransformFillPolicy.COVER_FILL
) {
    val isIdentity: Boolean
        get() = kotlin.math.abs(scale - 1.0f) < 1e-4f &&
            kotlin.math.abs(normalizeAngleDegrees(rotationDegrees)) < 1e-3f &&
            kotlin.math.abs(offsetX) < 1e-4f &&
            kotlin.math.abs(offsetY) < 1e-4f

    fun clamped(): ImageTransformSpec = copy(
        scale = scale.coerceIn(0.25f, 4.0f),
        rotationDegrees = normalizeAngleDegrees(rotationDegrees),
        offsetX = offsetX.coerceIn(-1.0f, 1.0f),
        offsetY = offsetY.coerceIn(-1.0f, 1.0f),
        pivotX = pivotX.coerceIn(0.0f, 1.0f),
        pivotY = pivotY.coerceIn(0.0f, 1.0f)
    )

    fun rotatedBy90(deltaTurns: Int): ImageTransformSpec =
        copy(rotationDegrees = normalizeAngleDegrees(rotationDegrees + deltaTurns * 90.0f)).clamped()

    companion object {
        fun normalizeAngleDegrees(degrees: Float): Float {
            if (!degrees.isFinite()) return 0.0f
            var d = ((degrees % 360.0f) + 360.0f) % 360.0f
            if (d > 180.0f) d -= 360.0f
            if (kotlin.math.abs(d + 180.0f) < 1e-4f) d = 180.0f
            if (kotlin.math.abs(d) < 1e-4f) d = 0.0f
            return d
        }
    }
}

@Serializable
enum class SeamAlgorithm(val label: String) {
    MULTISCALE("Multiscale / Frequency Blend"),
    MIRRORED_OPPOSITE_EDGES("Mirror Opposite Edges")
}

@Serializable
data class SeamlessParams(
    val curlFrequency: Float = 2.0f,
    val curlIntensity: Float = 0.0f,
    val noiseAmount: Float = 0.0f,
    val noiseScale: Float = 4.0f,
    val seed: Long = 1337L,
    val seedLocked: Boolean = false,
    val seamBlendLevel: Int = 2,
    val blendWidth: Float = 0.18f,
    val blendSoftness: Float = 0.65f,
    val seamAlgorithm: SeamAlgorithm = SeamAlgorithm.MULTISCALE,
    val mirrorSourceOffsetPx: Int = 30,
    val mirrorBlendDistancePx: Int = 30,
    val mirrorOpacity: Float = 1.0f
) {
    fun clamped(): SeamlessParams = copy(
        curlFrequency = curlFrequency.coerceIn(1.0f, 12.0f),
        curlIntensity = curlIntensity.coerceIn(0.0f, 1.0f),
        noiseAmount = noiseAmount.coerceIn(0.0f, 1.0f),
        noiseScale = noiseScale.coerceIn(1.0f, 24.0f),
        seamBlendLevel = seamBlendLevel.coerceIn(0, 5),
        blendWidth = blendWidth.coerceIn(0.02f, 0.45f),
        blendSoftness = blendSoftness.coerceIn(0.05f, 1.0f),
        mirrorSourceOffsetPx = mirrorSourceOffsetPx.coerceIn(0, 4096),
        mirrorBlendDistancePx = mirrorBlendDistancePx.coerceIn(1, 4096),
        mirrorOpacity = mirrorOpacity.coerceIn(0.0f, 1.0f)
    )
}

data class PauseInspectState(
    val isCameraPaused: Boolean = false,
    val isInspectionEnabled: Boolean = false,
    val repetitionCount: Int = 3,
    val zoom: Float = 1.0f,
    val panX: Float = 0.0f,
    val panY: Float = 0.0f
) {
    companion object {
        val AVAILABLE_REPETITIONS = listOf(3, 5, 7, 9, 11, 13)

        fun computeRequiredRepetitionCount(
            zoom: Float,
            viewportAspect: Float = 1.0f,
            tileAspect: Float = 1.0f
        ): Int {
            val safeZoom = zoom.coerceIn(0.15f, 4.0f)
            val safeViewAspect = viewportAspect.coerceIn(0.3f, 3.5f)
            val safeTileAspect = tileAspect.coerceIn(0.3f, 3.5f)
            val baseFrac = 0.70f
            val tileW: Float
            val tileH: Float
            if (safeViewAspect / safeTileAspect > 1.0f) {
                tileH = baseFrac
                tileW = baseFrac * (safeTileAspect / safeViewAspect)
            } else {
                tileW = baseFrac
                tileH = baseFrac * (safeViewAspect / safeTileAspect)
            }
            val tilesAcrossX = 1.0f / (tileW * safeZoom).coerceAtLeast(0.02f)
            val tilesAcrossY = 1.0f / (tileH * safeZoom).coerceAtLeast(0.02f)
            val needed = kotlin.math.ceil(kotlin.math.max(tilesAcrossX, tilesAcrossY).toDouble()).toInt() + 1
            val oddNeeded = if (needed % 2 == 0) needed + 1 else needed
            return oddNeeded.coerceIn(3, 13)
        }
    }

    fun applyZoomAndPan(
        zoom: Float,
        panX: Float,
        panY: Float,
        viewportAspect: Float = 1.0f,
        tileAspect: Float = 1.0f,
        minRepetitions: Int = 3
    ): PauseInspectState {
        val clampedZoom = zoom.coerceIn(0.18f, 4.0f)
        val requiredRep = computeRequiredRepetitionCount(clampedZoom, viewportAspect, tileAspect)
        val effectiveRep = maxOf(minRepetitions, requiredRep).coerceIn(3, 13)
        val maxPan = ((effectiveRep - 1) * 0.5f).coerceAtLeast(0.75f)
        return copy(
            isCameraPaused = true,
            zoom = clampedZoom,
            panX = panX.coerceIn(-maxPan, maxPan),
            panY = panY.coerceIn(-maxPan, maxPan),
            repetitionCount = effectiveRep
        )
    }

    fun fitGrid(viewportAspect: Float = 1.0f, tileAspect: Float = 1.0f): PauseInspectState {
        return applyZoomAndPan(
            zoom = 0.42f,
            panX = 0.0f,
            panY = 0.0f,
            viewportAspect = viewportAspect,
            tileAspect = tileAspect,
            minRepetitions = 5
        ).copy(isInspectionEnabled = true)
    }

    fun enableInspection(viewportAspect: Float = 1.0f, tileAspect: Float = 1.0f): PauseInspectState {
        val nextZoom = if (zoom >= 1.0f) 0.58f else zoom
        return applyZoomAndPan(
            zoom = nextZoom,
            panX = panX,
            panY = panY,
            viewportAspect = viewportAspect,
            tileAspect = tileAspect,
            minRepetitions = 5
        ).copy(isCameraPaused = true, isInspectionEnabled = true)
    }

    fun exitInspectionInstantRestore(): PauseInspectState = copy(
        isInspectionEnabled = false,
        repetitionCount = 3,
        zoom = 1.0f,
        panX = 0.0f,
        panY = 0.0f
        // Note: isCameraPaused intentionally preserved so exiting inspection never auto-resumes camera
    )

    fun resetView(viewportAspect: Float = 1.0f, tileAspect: Float = 1.0f): PauseInspectState {
        val targetZoom = if (isInspectionEnabled) 0.65f else 1.0f
        val minReps = if (isInspectionEnabled) 5 else 3
        return applyZoomAndPan(
            zoom = targetZoom,
            panX = 0.0f,
            panY = 0.0f,
            viewportAspect = viewportAspect,
            tileAspect = tileAspect,
            minRepetitions = minReps
        ).copy(
            isCameraPaused = isCameraPaused,
            isInspectionEnabled = isInspectionEnabled
        )
    }

    fun resumeLiveCamera(): PauseInspectState = copy(
        isCameraPaused = false,
        isInspectionEnabled = false,
        repetitionCount = 3,
        zoom = 1.0f,
        panX = 0.0f,
        panY = 0.0f
    )
}

@Serializable
enum class PreviewGeometry(val label: String) {
    CUBE("Cube"),
    SPHERE("Sphere"),
    PLANE("Plane")
}

@Serializable
enum class PbrProjectionMode(val label: String) {
    PERSPECTIVE("Perspective"),
    ORTHOGRAPHIC("Orthographic")
}

enum class PbrMapType(val title: String, val fileBaseName: String) {
    ALBEDO("Albedo", "Albedo"),
    NORMAL("Normal", "Normal"),
    DISPLACEMENT("Displacement", "Displacement"),
    ROUGHNESS("Roughness", "Roughness"),
    METALLIC("Metallic", "Metallic")
}

enum class PbrAccordionSlot(val title: String) {
    TOP_LEFT_ALBEDO("Albedo"),
    TOP_RIGHT_NORMAL("Normal"),
    BOTTOM_LEFT_DISPLACEMENT("Displacement"),
    BOTTOM_RIGHT_SURFACE("Roughness / Metallic")
}

@Serializable
enum class NormalConvention(val label: String) {
    OPENGL("OpenGL (+Y)"),
    DIRECTX("DirectX (-Y)")
}

@Serializable
enum class NormalOperator(val label: String) {
    SOBEL("Sobel"),
    SCHARR("Scharr")
}

@Serializable
data class AlbedoParams(
    val hueShift: Float = 0.0f,
    val saturation: Float = 1.0f,
    val lightness: Float = 0.0f,
    val inputBlack: Float = 0.0f,
    val inputWhite: Float = 1.0f,
    val gamma: Float = 1.0f,
    val outputBlack: Float = 0.0f,
    val outputWhite: Float = 1.0f
)

@Serializable
data class NormalParams(
    val strength: Float = 2.5f,
    val fineDetail: Float = 0.35f,
    val smoothing: Float = 0.15f,
    val contrast: Float = 1.0f,
    val invertGreen: Boolean = false,
    val convention: NormalConvention = NormalConvention.OPENGL,
    val operator: NormalOperator = NormalOperator.SCHARR
)

@Serializable
data class HeightParams(
    val heightScale: Float = 0.5f,
    val midpoint: Float = 0.5f,
    val contrast: Float = 1.0f,
    val brightness: Float = 0.0f,
    val blackLevel: Float = 0.0f,
    val whiteLevel: Float = 1.0f,
    val fineDetail: Float = 0.3f,
    val smoothing: Float = 0.1f,
    val invertHeight: Boolean = false
)

@Serializable
data class RoughnessParams(
    val baseRoughness: Float = 0.55f,
    val contrast: Float = 1.1f,
    val fineVariation: Float = 0.25f,
    val largeVariation: Float = 0.2f,
    val highlightBehavior: Float = 0.5f,
    val smoothing: Float = 0.1f,
    val invert: Boolean = false
)

@Serializable
data class MetallicParams(
    val metallicAmount: Float = 0.0f,
    val maskStrength: Float = 0.6f,
    val threshold: Float = 0.62f,
    val contrast: Float = 1.2f,
    val variation: Float = 0.15f
)

@Serializable
data class PbrMaterialSettings(
    val albedo: AlbedoParams = AlbedoParams(),
    val normal: NormalParams = NormalParams(),
    val height: HeightParams = HeightParams(),
    val roughness: RoughnessParams = RoughnessParams(),
    val metallic: MetallicParams = MetallicParams()
)

@Serializable
enum class ExportResolution(val label: String, val sizePx: Int?) {
    RES_512("512 × 512", 512),
    RES_1024("1024 × 1024", 1024),
    RES_2048("2048 × 2048", 2048),
    RES_4096("4096 × 4096", 4096),
    SOURCE("Source Resolution", null)
}

@Serializable
enum class AlbedoFormat(val label: String, val extension: String) {
    PNG("PNG (Lossless)", "png"),
    JPEG("JPEG (Albedo only)", "jpg")
}

@Serializable
enum class MaterialPackageFormat(val label: String, val extension: String) {
    SSMAT("Seamless Material (.ssmat)", "ssmat"),
    ZIP("Standard ZIP (.zip)", "zip")
}

data class ExportConfig(
    val materialName: String = "SurfaceMaterial",
    val packageFormat: MaterialPackageFormat = MaterialPackageFormat.SSMAT,
    val resolution: ExportResolution = ExportResolution.RES_1024,
    val albedoFormat: AlbedoFormat = AlbedoFormat.PNG,
    val includeOriginalSource: Boolean = false,
    val includeMaterialSettings: Boolean = true,
    val includePreviewImage: Boolean = true
)

@Serializable
enum class EditBrushTool(val label: String) {
    NONE("Navigate / Crop"),
    ERASER("Eraser"),
    CLONE_STAMP("Clone Stamp")
}

@Serializable
enum class CloneSampleMode(val label: String) {
    ACTIVE_LAYER("Active Layer"),
    VISIBLE_COMPOSITE("Visible Composite")
}

@Serializable
data class EditLayerMetadata(
    val id: String,
    val name: String,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val width: Int,
    val height: Int,
    val assetFileName: String = ""
)

data class EditLayerUiItem(
    val id: String,
    val name: String,
    val visible: Boolean,
    val locked: Boolean,
    val isActive: Boolean
)

@Serializable
data class EditBrushSettings(
    val tool: EditBrushTool = EditBrushTool.NONE,
    val sizePx: Float = 36f,
    val hardness: Float = 0.65f,
    val opacity: Float = 0.90f,
    val sampleMode: CloneSampleMode = CloneSampleMode.VISIBLE_COMPOSITE,
    val wrapSeamless: Boolean = true,
    val cloneSourceX: Float? = null,
    val cloneSourceY: Float? = null,
    val isPickingCloneSource: Boolean = false
) {
    fun clamped(): EditBrushSettings = copy(
        sizePx = sizePx.coerceIn(2f, 256f),
        hardness = hardness.coerceIn(0.0f, 1.0f),
        opacity = opacity.coerceIn(0.05f, 1.0f)
    )
}

@Serializable
enum class ReliefPreviewQuality(
    val label: String,
    val minSamples: Int,
    val maxSamples: Int,
    val shaderIndex: Float
) {
    LOW("Low", 6, 12, 0.0f),
    MEDIUM("Med", 10, 20, 1.0f),
    HIGH("High", 16, 32, 2.0f)
}

/**
 * Live 3D Parallax Occlusion Mapping (POM) preview settings.
 * Strictly decoupled from HeightMapGenerator pixels: tweaking relief depth/midpoint/quality
 * updates only the GLES2 preview uniform state and never regenerates the 5 PBR maps.
 */
@Serializable
data class PbrReliefSettings(
    val enabled: Boolean = true,
    val depthAmount: Float = 0.65f,
    val midpoint: Float = 0.5f,
    val quality: ReliefPreviewQuality = ReliefPreviewQuality.MEDIUM
) {
    fun clamped(): PbrReliefSettings = copy(
        depthAmount = depthAmount.coerceIn(0.0f, 2.0f),
        midpoint = midpoint.coerceIn(0.1f, 0.9f)
    )

    /**
     * Documented calibration from UI relief amount [0.0, 2.0] to normalized UV depth [0.0, 0.20].
     * Zero or disabled strictly returns 0.0f so the shader matches the non-POM baseline identically.
     */
    fun toShaderDepth(): Float {
        if (!enabled || depthAmount <= 0.001f) return 0.0f
        return (depthAmount.coerceIn(0.0f, 2.0f) * SHADER_DEPTH_PER_UNIT).coerceIn(0.0f, 0.22f)
    }

    fun adaptiveSampleBudget(ndotv: Float): Int {
        if (!enabled || depthAmount <= 0.001f) return 0
        val clampedN = ndotv.coerceIn(0f, 1f)
        return kotlin.math.round(
            quality.maxSamples - (quality.maxSamples - quality.minSamples) * clampedN
        ).toInt().coerceIn(quality.minSamples, quality.maxSamples)
    }

    companion object {
        const val SHADER_DEPTH_PER_UNIT: Float = 0.10f
    }
}

@Serializable
enum class TilePreviewBackground(val label: String, val shaderIndex: Float) {
    CHECKERBOARD("Checker", 0.0f),
    NEUTRAL_GREY("Grey", 1.0f),
    DARK("Dark", 2.0f),
    LIGHT("Light", 3.0f)
}

/**
 * Edit-workspace-only tile preview controls. Never bound to pbrUvTiling and never mutates
 * source, canonical, PBR, or exported pixels.
 */
@Serializable
data class EditTilePreviewSettings(
    val repeatHorizontal: Boolean = true,
    val repeatVertical: Boolean = true,
    val tileCountX: Int = 3,
    val tileCountY: Int = 3,
    val background: TilePreviewBackground = TilePreviewBackground.CHECKERBOARD,
    val checkerScale: Float = 1.0f
) {
    fun clamped(): EditTilePreviewSettings = copy(
        tileCountX = tileCountX.coerceIn(1, 5),
        tileCountY = tileCountY.coerceIn(1, 5),
        checkerScale = checkerScale.coerceIn(0.4f, 3.0f)
    )

    val axisSummary: String
        get() = when {
            repeatHorizontal && repeatVertical -> "${tileCountX}×${tileCountY} Grid"
            repeatHorizontal && !repeatVertical -> "${tileCountX}×1 H-Strip"
            !repeatHorizontal && repeatVertical -> "1×${tileCountY} V-Strip"
            else -> "1×1 Single"
        }
}

enum class PerspectivePinCorner(val label: String) {
    TOP_LEFT("TL"),
    TOP_RIGHT("TR"),
    BOTTOM_RIGHT("BR"),
    BOTTOM_LEFT("BL")
}

@Serializable
data class NormalizedPoint2D(
    val x: Float,
    val y: Float
) {
    fun clamped(): NormalizedPoint2D = NormalizedPoint2D(
        x = if (x.isFinite()) x.coerceIn(0f, 1f) else 0.5f,
        y = if (y.isFinite()) y.coerceIn(0f, 1f) else 0.5f
    )
}

@Serializable
data class PerspectivePinSpec(
    val topLeft: NormalizedPoint2D = NormalizedPoint2D(0f, 0f),
    val topRight: NormalizedPoint2D = NormalizedPoint2D(1f, 0f),
    val bottomRight: NormalizedPoint2D = NormalizedPoint2D(1f, 1f),
    val bottomLeft: NormalizedPoint2D = NormalizedPoint2D(0f, 1f),
    val lockAspectRatio: Boolean = true,
    val outputWidth: Int = 1024,
    val outputHeight: Int = 1024,
    val fillTransparentOutside: Boolean = true,
    val isApplied: Boolean = false
) {
    fun corners(): List<NormalizedPoint2D> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun withCorner(corner: PerspectivePinCorner, point: NormalizedPoint2D): PerspectivePinSpec {
        val c = point.clamped()
        return when (corner) {
            PerspectivePinCorner.TOP_LEFT -> copy(topLeft = c)
            PerspectivePinCorner.TOP_RIGHT -> copy(topRight = c)
            PerspectivePinCorner.BOTTOM_RIGHT -> copy(bottomRight = c)
            PerspectivePinCorner.BOTTOM_LEFT -> copy(bottomLeft = c)
        }
    }

    fun isIdentity(): Boolean =
        kotlin.math.abs(topLeft.x) < 1e-4f && kotlin.math.abs(topLeft.y) < 1e-4f &&
            kotlin.math.abs(topRight.x - 1f) < 1e-4f && kotlin.math.abs(topRight.y) < 1e-4f &&
            kotlin.math.abs(bottomRight.x - 1f) < 1e-4f && kotlin.math.abs(bottomRight.y - 1f) < 1e-4f &&
            kotlin.math.abs(bottomLeft.x) < 1e-4f && kotlin.math.abs(bottomLeft.y - 1f) < 1e-4f

    fun clamped(maxDim: Int = 4096): PerspectivePinSpec = copy(
        topLeft = topLeft.clamped(),
        topRight = topRight.clamped(),
        bottomRight = bottomRight.clamped(),
        bottomLeft = bottomLeft.clamped(),
        outputWidth = outputWidth.coerceIn(64, maxDim),
        outputHeight = outputHeight.coerceIn(64, maxDim)
    )
}

@Serializable
data class CanonicalFormatVersion(
    val major: Int = 1,
    val minor: Int = 0
)

@Serializable
data class CanonicalApplicationInfo(
    val name: String = "Seamless Texture Studio",
    val version: String = "1.0.0",
    val platform: String = "android"
)

@Serializable
data class CanonicalMaterialMetadata(
    val name: String,
    val createdAt: String = "",
    val updatedAt: String = "",
    val notes: String = ""
)

@Serializable
data class CanonicalSourceMetadata(
    val width: Int,
    val height: Int,
    val originalPath: String? = null,
    val sourceRevision: Long = 0L,
    val cropSpec: CropSpec = CropSpec(),
    val transformSpec: ImageTransformSpec = ImageTransformSpec(),
    val perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec()
)

@Serializable
data class CanonicalSeamlessMetadata(
    val algorithm: String = "seamless-frequency-band-blend",
    val version: Int = 1,
    val params: SeamlessParams = SeamlessParams()
)

@Serializable
data class CanonicalMapDescriptor(
    val path: String,
    val width: Int,
    val height: Int,
    val bitDepth: Int = 8,
    val pixelFormat: String = "RGBA8",
    val colorSpace: String,
    val normalConvention: String? = null,
    val heightScale: Float? = null,
    val heightMidpoint: Float? = null,
    val wrapMode: String = "repeat",
    val sourceRevision: Long = 0L,
    val sha256: String
)

@Serializable
data class CanonicalPreviewInfo(
    val thumbnailPath: String? = null,
    val thumbnailWidth: Int? = null,
    val thumbnailHeight: Int? = null,
    val thumbnailSha256: String? = null,
    val transparentBackground: Boolean = true,
    val geometry: String = "sphere",
    val projection: String = "perspective",
    val pbrRevision: Long = 0L,
    val tiledPreviewPath: String? = null
)

@Serializable
data class CanonicalEnvironmentInfo(
    val mode: String = "studio"
)

@Serializable
data class CanonicalPortabilityInfo(
    val relativePathsOnly: Boolean = true
)

@Serializable
data class CanonicalMaterialManifest(
    val format: String = "seamless-studio-material",
    val formatVersion: CanonicalFormatVersion = CanonicalFormatVersion(),
    val application: CanonicalApplicationInfo = CanonicalApplicationInfo(),
    val material: CanonicalMaterialMetadata,
    val source: CanonicalSourceMetadata,
    val seamless: CanonicalSeamlessMetadata = CanonicalSeamlessMetadata(),
    val maps: Map<String, CanonicalMapDescriptor>,
    val preview: CanonicalPreviewInfo = CanonicalPreviewInfo(),
    val environment: CanonicalEnvironmentInfo = CanonicalEnvironmentInfo(),
    val portability: CanonicalPortabilityInfo = CanonicalPortabilityInfo(),
    val pbrSettings: PbrMaterialSettings = PbrMaterialSettings()
)

@Serializable
data class MaterialSettingsPackage(
    val materialName: String,
    val outputWidth: Int,
    val outputHeight: Int,
    val cropSpec: CropSpec,
    val seamlessParams: SeamlessParams,
    val pbrSettings: PbrMaterialSettings,
    val exportedAtEpochMs: Long,
    val transformSpec: ImageTransformSpec = ImageTransformSpec(),
    val perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec()
)

@Serializable
data class SavedProjectRecord(
    val id: String,
    val name: String,
    val updatedAtEpochMs: Long,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val cropSpec: CropSpec,
    val seamlessParams: SeamlessParams,
    val pbrSettings: PbrMaterialSettings,
    val previewGeometry: PreviewGeometry = PreviewGeometry.SPHERE,
    val transformSpec: ImageTransformSpec = ImageTransformSpec(),
    val previewProjection: PbrProjectionMode = PbrProjectionMode.PERSPECTIVE,
    val previewFovDegrees: Float = 50f,
    val perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec(),
    val reliefSettings: PbrReliefSettings = PbrReliefSettings(),
    val editTilePreviewSettings: EditTilePreviewSettings = EditTilePreviewSettings(),
    val layers: List<EditLayerMetadata> = emptyList(),
    val activeLayerId: String? = null
)

@Serializable
enum class WipStage {
    NONE,
    IMPORTED,
    CROPPING,
    SEAMLESS_PREPARED,
    PBR_READY,
    SAVED
}

@Serializable
data class WipManifest(
    val projectId: String,
    val sourceRevision: Long,
    val cropRevision: Long,
    val seamlessRevision: Long,
    val pbrRevision: Long,
    val stage: WipStage,
    val materialTitle: String,
    val originalFilename: String,
    val detectedFormat: String,
    val originalSourceFileName: String,
    val canonicalFileName: String? = null,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val cropSpec: CropSpec = CropSpec(),
    val seamlessParams: SeamlessParams = SeamlessParams(),
    val pbrSettings: PbrMaterialSettings = PbrMaterialSettings(),
    val previewGeometry: PreviewGeometry = PreviewGeometry.SPHERE,
    val previewProjection: PbrProjectionMode = PbrProjectionMode.PERSPECTIVE,
    val previewFovDegrees: Float = 50f,
    val pbrUvTiling: Float = 1.0f,
    val mirrorX: Boolean = false,
    val mirrorY: Boolean = false,
    val captureTransformSpec: ImageTransformSpec = ImageTransformSpec(),
    val editTransformSpec: ImageTransformSpec = ImageTransformSpec(),
    val perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec(),
    val reliefSettings: PbrReliefSettings = PbrReliefSettings(),
    val editTilePreviewSettings: EditTilePreviewSettings = EditTilePreviewSettings(),
    val layers: List<EditLayerMetadata> = emptyList(),
    val activeLayerId: String? = null,
    val isProcessingInProgress: Boolean = false,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

data class ImportItemReport(
    val displayName: String,
    val formatLabel: String,
    val succeeded: Boolean,
    val message: String
)
