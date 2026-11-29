package com.seamlesstexture.studio.processing.core

import com.seamlesstexture.studio.model.AspectRatioOption
import com.seamlesstexture.studio.model.CropSpec
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin ARGB pixel buffer enabling deterministic unit testing on JVM
 * as well as zero-dependency image processing across Android API 24-36.
 */
class PixelBuffer(
    val width: Int,
    val height: Int,
    val pixels: IntArray = IntArray(width * height)
) {
    init {
        require(width > 0 && height > 0) { "PixelBuffer dimensions must be positive ($width x $height)" }
        require(pixels.size == width * height) {
            "Pixel array size ${pixels.size} does not match ${width}x${height}"
        }
    }

    fun copy(): PixelBuffer = PixelBuffer(width, height, pixels.copyOf())

    fun mirrored(mirrorX: Boolean, mirrorY: Boolean): PixelBuffer {
        if (!mirrorX && !mirrorY) return copy()
        val out = IntArray(width * height)
        for (y in 0 until height) {
            val srcY = if (mirrorY) height - 1 - y else y
            for (x in 0 until width) {
                val srcX = if (mirrorX) width - 1 - x else x
                out[y * width + x] = pixels[srcY * width + srcX]
            }
        }
        return PixelBuffer(width, height, out)
    }

    fun getWrapped(x: Int, y: Int): Int {
        val wx = wrapIndex(x, width)
        val wy = wrapIndex(y, height)
        return pixels[wy * width + wx]
    }

    fun getClamped(x: Int, y: Int): Int {
        val cx = x.coerceIn(0, width - 1)
        val cy = y.coerceIn(0, height - 1)
        return pixels[cy * width + cx]
    }

    /**
     * Bilinear sample using strictly periodic UV coordinates in [0, 1).
     */
    fun samplePeriodicBilinear(u: Float, v: Float): Int {
        val wu = wrapUnit(u) * width
        val wv = wrapUnit(v) * height
        val x0 = floor(wu).toInt()
        val y0 = floor(wv).toInt()
        val fx = wu - x0
        val fy = wv - y0
        val x1 = x0 + 1
        val y1 = y0 + 1

        val c00 = getWrapped(x0, y0)
        val c10 = getWrapped(x1, y0)
        val c01 = getWrapped(x0, y1)
        val c11 = getWrapped(x1, y1)

        return bilerpArgb(c00, c10, c01, c11, fx, fy)
    }

    /**
     * Bilinear sample with clamped boundary coordinates for cropping from raw photos.
     */
    fun sampleClampedBilinear(u: Float, v: Float): Int {
        val px = (u.coerceIn(0f, 1f) * (width - 1))
        val py = (v.coerceIn(0f, 1f) * (height - 1))
        val x0 = floor(px).toInt()
        val y0 = floor(py).toInt()
        val fx = px - x0
        val fy = py - y0
        val c00 = getClamped(x0, y0)
        val c10 = getClamped(x0 + 1, y0)
        val c01 = getClamped(x0, y0 + 1)
        val c11 = getClamped(x0 + 1, y0 + 1)
        return bilerpArgb(c00, c10, c01, c11, fx, fy)
    }

    fun resizeBilinear(targetWidth: Int, targetHeight: Int): PixelBuffer {
        if (targetWidth == width && targetHeight == height) return copy()
        val out = IntArray(targetWidth * targetHeight)
        for (y in 0 until targetHeight) {
            val v = (y + 0.5f) / targetHeight.toFloat()
            for (x in 0 until targetWidth) {
                val u = (x + 0.5f) / targetWidth.toFloat()
                out[y * targetWidth + x] = samplePeriodicBilinear(u, v)
            }
        }
        return PixelBuffer(targetWidth, targetHeight, out)
    }

    companion object {
        fun wrapIndex(i: Int, size: Int): Int {
            val m = i % size
            return if (m < 0) m + size else m
        }

        fun wrapUnit(value: Float): Float {
            val f = value - floor(value)
            return if (f >= 1.0f) 0.0f else if (f < 0.0f) f + 1.0f else f
        }

        fun argb(a: Int, r: Int, g: Int, b: Int): Int {
            return ((a.coerceIn(0, 255) shl 24)
                or (r.coerceIn(0, 255) shl 16)
                or (g.coerceIn(0, 255) shl 8)
                or b.coerceIn(0, 255))
        }

        fun alpha(c: Int): Int = (c ushr 24) and 0xFF
        fun red(c: Int): Int = (c ushr 16) and 0xFF
        fun green(c: Int): Int = (c ushr 8) and 0xFF
        fun blue(c: Int): Int = c and 0xFF

        fun luminance01(c: Int): Float {
            val r = red(c) / 255f
            val g = green(c) / 255f
            val b = blue(c) / 255f
            return 0.2126f * r + 0.7152f * g + 0.0722f * b
        }

        fun bilerpArgb(c00: Int, c10: Int, c01: Int, c11: Int, fx: Float, fy: Float): Int {
            val w00 = (1f - fx) * (1f - fy)
            val w10 = fx * (1f - fy)
            val w01 = (1f - fx) * fy
            val w11 = fx * fy

            val a = (alpha(c00) * w00 + alpha(c10) * w10 + alpha(c01) * w01 + alpha(c11) * w11).roundToInt()
            val r = (red(c00) * w00 + red(c10) * w10 + red(c01) * w01 + red(c11) * w11).roundToInt()
            val g = (green(c00) * w00 + green(c10) * w10 + green(c01) * w01 + green(c11) * w11).roundToInt()
            val b = (blue(c00) * w00 + blue(c10) * w10 + blue(c01) * w01 + blue(c11) * w11).roundToInt()
            return argb(a, r, g, b)
        }
    }
}

object CropEngine {
    data class NormalizedCropRect(
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float
    )

    /**
     * Computes a non-destructive normalized crop rectangle in [0, 1] x [0, 1]
     * respecting the source aspect ratio, target AspectRatioOption, zoom >= 1, and pan offsets.
     */
    fun computeNormalizedCropRect(
        sourceWidth: Int,
        sourceHeight: Int,
        cropSpec: CropSpec
    ): NormalizedCropRect {
        val srcAspect = sourceWidth.toFloat() / sourceHeight.toFloat()
        val dstAspect = cropSpec.aspectRatio.aspectRatio

        var baseW: Float
        var baseH: Float
        if (srcAspect > dstAspect) {
            baseH = 1.0f
            baseW = (dstAspect / srcAspect).coerceIn(0.05f, 1.0f)
        } else {
            baseW = 1.0f
            baseH = (srcAspect / dstAspect).coerceIn(0.05f, 1.0f)
        }

        val zoom = cropSpec.zoom.coerceIn(1.0f, 8.0f)
        val cropW = (baseW / zoom).coerceIn(0.02f, 1.0f)
        val cropH = (baseH / zoom).coerceIn(0.02f, 1.0f)

        val maxOffsetX = max(0f, (1.0f - cropW) * 0.5f)
        val maxOffsetY = max(0f, (1.0f - cropH) * 0.5f)

        val centerX = 0.5f + cropSpec.panX.coerceIn(-1f, 1f) * maxOffsetX
        val centerY = 0.5f + cropSpec.panY.coerceIn(-1f, 1f) * maxOffsetY

        val left = (centerX - cropW * 0.5f).coerceIn(0f, 1.0f - cropW)
        val top = (centerY - cropH * 0.5f).coerceIn(0f, 1.0f - cropH)
        return NormalizedCropRect(left, top, cropW, cropH)
    }

    /**
     * Computes exact pixel dimensions for a crop at the requested maxDimension while matching aspectRatio.
     */
    fun computeTargetDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        cropSpec: CropSpec,
        maxLongSide: Int? = null
    ): Pair<Int, Int> {
        val rect = computeNormalizedCropRect(sourceWidth, sourceHeight, cropSpec)
        val rawW = max(1, (rect.width * sourceWidth).roundToInt())
        val rawH = max(1, (rect.height * sourceHeight).roundToInt())
        if (maxLongSide == null || (rawW <= maxLongSide && rawH <= maxLongSide)) {
            return rawW to rawH
        }
        val scale = maxLongSide.toFloat() / max(rawW, rawH).toFloat()
        return max(1, (rawW * scale).roundToInt()) to max(1, (rawH * scale).roundToInt())
    }

    fun applyCrop(
        source: PixelBuffer,
        cropSpec: CropSpec,
        targetWidth: Int? = null,
        targetHeight: Int? = null
    ): PixelBuffer {
        val rect = computeNormalizedCropRect(source.width, source.height, cropSpec)
        val outW = targetWidth ?: max(1, (rect.width * source.width).roundToInt())
        val outH = targetHeight ?: max(1, (rect.height * source.height).roundToInt())
        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            val v = rect.top + ((y + 0.5f) / outH.toFloat()) * rect.height
            for (x in 0 until outW) {
                val u = rect.left + ((x + 0.5f) / outW.toFloat()) * rect.width
                out[y * outW + x] = source.sampleClampedBilinear(u, v)
            }
        }
        return PixelBuffer(outW, outH, out)
    }

    fun fitDimensionsForAspect(baseSize: Int, ratio: AspectRatioOption): Pair<Int, Int> {
        return if (ratio.ratioWidth >= ratio.ratioHeight) {
            val h = max(1, (baseSize / ratio.aspectRatio).roundToInt())
            baseSize to h
        } else {
            val w = max(1, (baseSize * ratio.aspectRatio).roundToInt())
            w to baseSize
        }
    }
}
