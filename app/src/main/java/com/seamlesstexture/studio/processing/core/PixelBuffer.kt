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

    fun deepCopy(): PixelBuffer = copy()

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

    fun hasTransparency(): Boolean {
        for (px in pixels) {
            if (alpha(px) < 255) return true
        }
        return false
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
     * Bilinear sample with clamped boundary coordinates for cropping and planar warps.
     * Uses premultiplied-alpha blending automatically when any corner pixel has alpha < 255.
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

    fun sampleClampedBilinearPremul(u: Float, v: Float): Int = sampleClampedBilinear(u, v)

    /**
     * High-quality Catmull-Rom bicubic sampling in premultiplied-alpha space with clamped overshoot
     * so sharp perspective corners stay crisp without halo ringing or dark alpha fringes.
     */
    fun sampleClampedBicubicPremul(u: Float, v: Float): Int {
        val px = u.coerceIn(0f, 1f) * (width - 1)
        val py = v.coerceIn(0f, 1f) * (height - 1)
        val ix = floor(px).toInt()
        val iy = floor(py).toInt()
        val fx = px - ix
        val fy = py - iy

        var allOpaque = true
        var allZeroAlpha = true
        var sumA = 0.0f
        var sumPr = 0.0f
        var sumPg = 0.0f
        var sumPb = 0.0f
        var sumRawR = 0.0f
        var sumRawG = 0.0f
        var sumRawB = 0.0f

        for (j in -1..2) {
            val wy = cubicWeightCatmullRom(fy - j)
            val sy = (iy + j).coerceIn(0, height - 1)
            for (i in -1..2) {
                val wx = cubicWeightCatmullRom(fx - i)
                val w = wx * wy
                val sx = (ix + i).coerceIn(0, width - 1)
                val c = pixels[sy * width + sx]
                val a = alpha(c)
                if (a < 255) allOpaque = false
                if (a > 0) allZeroAlpha = false
                val aNorm = a / 255f
                val r = red(c).toFloat()
                val g = green(c).toFloat()
                val b = blue(c).toFloat()
                sumA += a * w
                sumPr += (r * aNorm) * w
                sumPg += (g * aNorm) * w
                sumPb += (b * aNorm) * w
                sumRawR += r * w
                sumRawG += g * w
                sumRawB += b * w
            }
        }

        if (allOpaque) {
            return argb(
                255,
                sumRawR.roundToInt().coerceIn(0, 255),
                sumRawG.roundToInt().coerceIn(0, 255),
                sumRawB.roundToInt().coerceIn(0, 255)
            )
        }
        if (allZeroAlpha) {
            return argb(
                0,
                sumRawR.roundToInt().coerceIn(0, 255),
                sumRawG.roundToInt().coerceIn(0, 255),
                sumRawB.roundToInt().coerceIn(0, 255)
            )
        }
        val clampedA = sumA.coerceIn(0f, 255f)
        val outA = clampedA.roundToInt().coerceIn(0, 255)
        if (outA == 0 || clampedA <= 1e-4f) {
            return argb(0, 0, 0, 0)
        }
        val invANorm = 255f / clampedA
        val outR = (sumPr * invANorm).roundToInt().coerceIn(0, 255)
        val outG = (sumPg * invANorm).roundToInt().coerceIn(0, 255)
        val outB = (sumPb * invANorm).roundToInt().coerceIn(0, 255)
        return argb(outA, outR, outG, outB)
    }

    fun resizeBilinear(targetWidth: Int, targetHeight: Int): PixelBuffer {
        require(targetWidth > 0 && targetHeight > 0) {
            "Resize target dimensions must be positive ($targetWidth x $targetHeight)"
        }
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

    fun resized(targetWidth: Int, targetHeight: Int): PixelBuffer =
        resizeBilinear(targetWidth, targetHeight)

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

        private fun cubicWeightCatmullRom(t: Float): Float {
            val x = kotlin.math.abs(t)
            return when {
                x < 1f -> (1.5f * x - 2.5f) * x * x + 1f
                x < 2f -> ((-0.5f * x + 2.5f) * x - 4f) * x + 2f
                else -> 0f
            }
        }

        fun bilerpArgb(c00: Int, c10: Int, c01: Int, c11: Int, fx: Float, fy: Float): Int {
            val a00 = alpha(c00)
            val a10 = alpha(c10)
            val a01 = alpha(c01)
            val a11 = alpha(c11)

            val w00 = (1f - fx) * (1f - fy)
            val w10 = fx * (1f - fy)
            val w01 = (1f - fx) * fy
            val w11 = fx * fy

            if (a00 == 255 && a10 == 255 && a01 == 255 && a11 == 255) {
                val r = (red(c00) * w00 + red(c10) * w10 + red(c01) * w01 + red(c11) * w11).roundToInt()
                val g = (green(c00) * w00 + green(c10) * w10 + green(c01) * w01 + green(c11) * w11).roundToInt()
                val b = (blue(c00) * w00 + blue(c10) * w10 + blue(c01) * w01 + blue(c11) * w11).roundToInt()
                return argb(255, r, g, b)
            }
            if (a00 == 0 && a10 == 0 && a01 == 0 && a11 == 0) {
                val r = (red(c00) * w00 + red(c10) * w10 + red(c01) * w01 + red(c11) * w11).roundToInt()
                val g = (green(c00) * w00 + green(c10) * w10 + green(c01) * w01 + green(c11) * w11).roundToInt()
                val b = (blue(c00) * w00 + blue(c10) * w10 + blue(c01) * w01 + blue(c11) * w11).roundToInt()
                return argb(0, r, g, b)
            }

            // Premultiplied-alpha interpolation avoids bleeding hidden RGB from fully transparent pixels
            val aFloat = a00 * w00 + a10 * w10 + a01 * w01 + a11 * w11
            val outA = aFloat.roundToInt().coerceIn(0, 255)
            if (outA == 0 || aFloat <= 1e-4f) {
                return argb(0, 0, 0, 0)
            }
            val wa00 = (a00 / 255f) * w00
            val wa10 = (a10 / 255f) * w10
            val wa01 = (a01 / 255f) * w01
            val wa11 = (a11 / 255f) * w11
            val invA = 255f / aFloat
            val r = ((red(c00) * wa00 + red(c10) * wa10 + red(c01) * wa01 + red(c11) * wa11) * invA).roundToInt()
            val g = ((green(c00) * wa00 + green(c10) * wa10 + green(c01) * wa01 + green(c11) * wa11) * invA).roundToInt()
            val b = ((blue(c00) * wa00 + blue(c10) * wa10 + blue(c01) * wa01 + blue(c11) * wa11) * invA).roundToInt()
            return argb(outA, r, g, b)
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
