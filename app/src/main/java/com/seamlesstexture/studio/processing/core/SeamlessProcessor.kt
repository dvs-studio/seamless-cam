package com.seamlesstexture.studio.processing.core

import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.SeamlessParams
import java.util.concurrent.CancellationException

/**
 * Shared seamless-processing pipeline used by both Capture and Edit workspaces.
 * Order: Immutable Source -> Non-destructive User Transform + Crop -> Periodic Deformation + Noise -> Seam Blend (Levels 0-5).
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
        transformSpec: ImageTransformSpec = ImageTransformSpec()
    ): PixelBuffer {
        if (isCancelled?.invoke() == true) throw CancellationException("Seamless processing cancelled")
        val clampedParams = params.clamped()
        onProgress?.invoke(0.05f)
        val cropped = ImageTransformEngine.applyTransformAndCrop(
            source = source,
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
            wrapEdges = (clampedParams.seamBlendLevel == 0),
            onProgress = { p -> onProgress?.invoke(0.25f + p * 0.35f) },
            isCancelled = isCancelled
        )
        if (isCancelled?.invoke() == true) throw CancellationException("Seamless processing cancelled")

        val blended = SeamBlender.blendSeams(
            source = deformed,
            params = clampedParams,
            onProgress = { p -> onProgress?.invoke(0.60f + p * 0.40f) },
            isCancelled = isCancelled
        )
        onProgress?.invoke(1.0f)
        return blended
    }
}
