package com.seamlesstexture.studio.processing.core

import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.TransformFillPolicy
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure-JVM affine image transform and single-pass transform+crop resampler shared across
 * Capture and Edit workflows. Preserves source aspect ratio (never stretches) and avoids
 * cumulative resampling blur by sampling directly from the immutable original source.
 */
object ImageTransformEngine {

    data class SourceUvSample(
        val u: Float,
        val v: Float,
        val isInsideBounds: Boolean
    )

    /**
     * Exact minimum isotropic scale multiplier required so an aspect-preserving rotated
     * source covers all four corners of its original axis-aligned frame with zero gaps.
     */
    fun computeMinimumCoverScale(
        sourceWidth: Int,
        sourceHeight: Int,
        rotationDegrees: Float
    ): Float {
        val aspect = sourceWidth.toFloat().coerceAtLeast(1f) / sourceHeight.toFloat().coerceAtLeast(1f)
        val rad = (ImageTransformSpec.normalizeAngleDegrees(rotationDegrees) * PI / 180.0)
        val c = abs(cos(rad)).toFloat()
        val s = abs(sin(rad)).toFloat()
        return max(c + (1.0f / aspect) * s, c + aspect * s).coerceAtLeast(1.0f)
    }

    fun computeEffectiveScale(
        sourceWidth: Int,
        sourceHeight: Int,
        spec: ImageTransformSpec
    ): Float {
        val clamped = spec.clamped()
        val coverBoost = if (clamped.fillPolicy == TransformFillPolicy.COVER_FILL) {
            computeMinimumCoverScale(sourceWidth, sourceHeight, clamped.rotationDegrees)
        } else {
            1.0f
        }
        return (clamped.scale * coverBoost).coerceAtLeast(0.05f)
    }

    /**
     * Continuous triangle-wave mirror reflection mapping arbitrary R onto [0, 1] without black wedges.
     */
    fun reflectUnit(value: Float): Float {
        if (!value.isFinite()) return 0.5f
        val mod2 = ((value % 2.0f) + 2.0f) % 2.0f
        return if (mod2 <= 1.0f) mod2 else 2.0f - mod2
    }

    /**
     * Inverse mapping from transformed canvas UV [0, 1]^2 (top-left origin) to immutable source UV.
     */
    fun mapCanvasToSourceUv(
        dstU: Float,
        dstV: Float,
        sourceWidth: Int,
        sourceHeight: Int,
        spec: ImageTransformSpec
    ): SourceUvSample {
        val clamped = spec.clamped()
        val aspect = sourceWidth.toFloat().coerceAtLeast(1f) / sourceHeight.toFloat().coerceAtLeast(1f)
        val effectiveScale = computeEffectiveScale(sourceWidth, sourceHeight, clamped)

        val rad = (clamped.rotationDegrees * PI / 180.0)
        val cosT = cos(rad).toFloat()
        val sinT = sin(rad).toFloat()

        // Isotropic canvas offset relative to pivot (Y increases downward in PixelBuffer)
        val dx = (dstU - clamped.pivotX - clamped.offsetX) * aspect
        val dy = (dstV - clamped.pivotY - clamped.offsetY)

        // Inverse of forward clockwise rotation (+theta)
        val srcDx = (dx * cosT + dy * sinT) / effectiveScale
        val srcDy = (-dx * sinT + dy * cosT) / effectiveScale

        val rawU = clamped.pivotX + (srcDx / aspect)
        val rawV = clamped.pivotY + srcDy
        val inside = rawU in 0.0f..1.0f && rawV in 0.0f..1.0f

        val resolvedU: Float
        val resolvedV: Float
        when (clamped.fillPolicy) {
            TransformFillPolicy.FIT_CLAMP -> {
                resolvedU = rawU.coerceIn(0.0f, 1.0f)
                resolvedV = rawV.coerceIn(0.0f, 1.0f)
            }
            TransformFillPolicy.COVER_FILL, TransformFillPolicy.FIT_MIRROR -> {
                resolvedU = reflectUnit(rawU)
                resolvedV = reflectUnit(rawV)
            }
        }
        return SourceUvSample(resolvedU, resolvedV, inside)
    }

    fun applyTransform(
        source: PixelBuffer,
        spec: ImageTransformSpec,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        isCancelled: (() -> Boolean)? = null
    ): PixelBuffer {
        val clamped = spec.clamped()
        val outW = targetWidth ?: source.width
        val outH = targetHeight ?: source.height
        if (clamped.isIdentity && outW == source.width && outH == source.height) {
            return source.copy()
        }

        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            if (isCancelled?.invoke() == true) {
                throw CancellationException("Image transform cancelled")
            }
            val dstV = (y + 0.5f) / outH.toFloat()
            for (x in 0 until outW) {
                val dstU = (x + 0.5f) / outW.toFloat()
                val sample = mapCanvasToSourceUv(dstU, dstV, source.width, source.height, clamped)
                out[y * outW + x] = source.sampleClampedBilinear(sample.u, sample.v)
            }
        }
        return PixelBuffer(outW, outH, out)
    }

    /**
     * Composes user transform + aspect crop into one single bilinear resampling pass directly
     * from [source] to avoid cumulative blur and extra full-resolution heap allocations.
     */
    fun applyTransformAndCrop(
        source: PixelBuffer,
        transformSpec: ImageTransformSpec,
        cropSpec: CropSpec,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        isCancelled: (() -> Boolean)? = null
    ): PixelBuffer {
        val clampedTransform = transformSpec.clamped()
        if (clampedTransform.isIdentity) {
            if (isCancelled?.invoke() == true) {
                throw CancellationException("Transform and crop cancelled")
            }
            return CropEngine.applyCrop(source, cropSpec, targetWidth, targetHeight)
        }

        val rect = CropEngine.computeNormalizedCropRect(source.width, source.height, cropSpec)
        val outW = targetWidth ?: max(1, (rect.width * source.width).roundToInt())
        val outH = targetHeight ?: max(1, (rect.height * source.height).roundToInt())
        val out = IntArray(outW * outH)

        for (y in 0 until outH) {
            if (isCancelled?.invoke() == true) {
                throw CancellationException("Transform and crop cancelled")
            }
            val dstV = rect.top + ((y + 0.5f) / outH.toFloat()) * rect.height
            for (x in 0 until outW) {
                val dstU = rect.left + ((x + 0.5f) / outW.toFloat()) * rect.width
                val sample = mapCanvasToSourceUv(dstU, dstV, source.width, source.height, clampedTransform)
                out[y * outW + x] = source.sampleClampedBilinear(sample.u, sample.v)
            }
        }
        return PixelBuffer(outW, outH, out)
    }
}
