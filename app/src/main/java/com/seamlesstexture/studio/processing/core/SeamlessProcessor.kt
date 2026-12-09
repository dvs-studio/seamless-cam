package com.seamlesstexture.studio.processing.core

import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.PerspectivePinSpec
import com.seamlesstexture.studio.model.SeamlessParams
import com.seamlesstexture.studio.model.SeamAlgorithm
import java.util.concurrent.CancellationException

/**
 * Shared seamless-processing pipeline used by both Capture and Edit workspaces.
 * Order: Immutable Source -> Optional Planar Perspective Rectification -> User Transform + Crop -> Periodic Deformation + Noise -> Seam Blend (Levels 0-5).
 */
object SeamlessProcessor {

    fun process(
        source: PixelBuffer,
        cropSpec: CropSpec,
        params: SeamlessParams,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        onProgress: ((Float) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null,
        transformSpec: ImageTransformSpec = ImageTransformSpec(),
        perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec()
    ): PixelBuffer {
        if (isCancelled?.invoke() == true) throw CancellationException("Seamless processing cancelled")
        val clampedParams = params.clamped()
        onProgress?.invoke(0.05f)
        val workingSource = if (perspectivePinSpec.isApplied && !perspectivePinSpec.isIdentity()) {
            val (rectW, rectH) = PerspectivePinEngine.estimateOutputDimensions(
                sourceWidth = source.width,
                sourceHeight = source.height,
                spec = perspectivePinSpec,
                maxLongSide = maxOf(source.width, source.height).coerceIn(256, 4096)
            )
            val targetOutW = if (perspectivePinSpec.lockAspectRatio) rectW else perspectivePinSpec.outputWidth
            val targetOutH = if (perspectivePinSpec.lockAspectRatio) rectH else perspectivePinSpec.outputHeight
            PerspectivePinEngine.rectify(
                source = source,
                spec = perspectivePinSpec,
                targetWidth = targetOutW,
                targetHeight = targetOutH,
                highQualityBicubic = true,
                isCancelled = isCancelled
            )
        } else {
            source
        }
        val cropped = ImageTransformEngine.applyTransformAndCrop(
            source = workingSource,
            transformSpec = transformSpec,
            cropSpec = cropSpec,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            isCancelled = isCancelled
        )
        if (isCancelled?.invoke() == true) throw CancellationException("Seamless processing cancelled")

        onProgress?.invoke(0.25f)
        val deformed = PeriodicDeformation.applyPeriodicDeformation(
            source = cropped,
            params = clampedParams,
            wrapEdges = (clampedParams.seamAlgorithm == SeamAlgorithm.MULTISCALE && clampedParams.seamBlendLevel == 0),
            onProgress = { p -> onProgress?.invoke(0.25f + p * 0.35f) },
            isCancelled = isCancelled
        )
        if (isCancelled?.invoke() == true) throw CancellationException("Seamless processing cancelled")

        val blended = when (clampedParams.seamAlgorithm) {
            SeamAlgorithm.MULTISCALE -> SeamBlender.blendSeams(
                source = deformed,
                params = clampedParams,
                onProgress = { p -> onProgress?.invoke(0.60f + p * 0.40f) },
                isCancelled = isCancelled
            )
            SeamAlgorithm.MIRRORED_OPPOSITE_EDGES -> SeamBlender.blendMirroredEdges(
                source = deformed,
                params = clampedParams,
                onProgress = { p -> onProgress?.invoke(0.60f + p * 0.40f) },
                isCancelled = isCancelled
            )
        }
        onProgress?.invoke(1.0f)
        return blended
    }
}
