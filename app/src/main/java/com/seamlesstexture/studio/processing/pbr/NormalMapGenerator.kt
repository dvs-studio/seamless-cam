package com.seamlesstexture.studio.processing.pbr

import com.seamlesstexture.studio.model.NormalConvention
import com.seamlesstexture.studio.model.NormalOperator
import com.seamlesstexture.studio.model.NormalParams
import com.seamlesstexture.studio.processing.core.PixelBuffer
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

object NormalMapGenerator {

    fun generate(baseTexture: PixelBuffer, params: NormalParams): PixelBuffer {
        val w = baseTexture.width
        val h = baseTexture.height
        val lum = FloatArray(w * h) { i -> PixelBuffer.luminance01(baseTexture.pixels[i]) }

        // Apply optional smoothing and fine-detail high-pass boost on periodic wrapped scalar field
        val smoothRadius = (params.smoothing * 3.0f).roundToInt().coerceIn(0, 4)
        val smoothed = if (smoothRadius > 0) PbrScalarFilters.periodicBoxBlur(lum, w, h, smoothRadius) else lum
        val fineBase = if (params.fineDetail > 0.001f) {
            val coarse = PbrScalarFilters.periodicBoxBlur(smoothed, w, h, 2)
            FloatArray(w * h) { i ->
                val detail = smoothed[i] - coarse[i]
                val contrasted = ((smoothed[i] - 0.5f) * params.contrast.coerceIn(0.2f, 3.0f) + 0.5f)
                (contrasted + detail * params.fineDetail * 2.2f).coerceIn(0f, 1f)
            }
        } else {
            FloatArray(w * h) { i ->
                ((smoothed[i] - 0.5f) * params.contrast.coerceIn(0.2f, 3.0f) + 0.5f).coerceIn(0f, 1f)
            }
        }

        val out = IntArray(w * h)
        val strength = params.strength.coerceIn(0.05f, 10.0f)
        val flipY = (params.convention == NormalConvention.DIRECTX) xor params.invertGreen
        val ySign = if (flipY) -1.0f else 1.0f
        val minDim = kotlin.math.min(w, h).toFloat().coerceAtLeast(1f)
        val scaleX = w.toFloat() / minDim
        val scaleY = h.toFloat() / minDim

        for (y in 0 until h) {
            val ym1 = PixelBuffer.wrapIndex(y - 1, h)
            val yp1 = PixelBuffer.wrapIndex(y + 1, h)
            for (x in 0 until w) {
                val xm1 = PixelBuffer.wrapIndex(x - 1, w)
                val xp1 = PixelBuffer.wrapIndex(x + 1, w)

                val tl = fineBase[ym1 * w + xm1]
                val tc = fineBase[ym1 * w + x]
                val tr = fineBase[ym1 * w + xp1]
                val ml = fineBase[y * w + xm1]
                val mr = fineBase[y * w + xp1]
                val bl = fineBase[yp1 * w + xm1]
                val bc = fineBase[yp1 * w + x]
                val br = fineBase[yp1 * w + xp1]

                val dx: Float
                val dy: Float
                if (params.operator == NormalOperator.SCHARR) {
                    dx = ((3f * tr + 10f * mr + 3f * br - 3f * tl - 10f * ml - 3f * bl) / 16f) * scaleX
                    dy = ((3f * bl + 10f * bc + 3f * br - 3f * tl - 10f * tc - 3f * tr) / 16f) * scaleY
                } else {
                    dx = ((tr + 2f * mr + br - tl - 2f * ml - bl) / 4f) * scaleX
                    dy = ((bl + 2f * bc + br - tl - 2f * tc - tr) / 4f) * scaleY
                }

                var nx = -dx * strength
                var ny = -dy * strength * ySign
                var nz = 1.0f
                val invLen = 1.0f / max(1e-5f, sqrt(nx * nx + ny * ny + nz * nz))
                nx *= invLen
                ny *= invLen
                nz *= invLen

                val r = ((nx * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255)
                val g = ((ny * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255)
                val b = ((nz * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255)
                out[y * w + x] = PixelBuffer.argb(255, r, g, b)
            }
        }

        // Match opposite normal-map boundary values while preserving each pair's average vector.
        // This prevents small source-gradient differences from becoming visible colour jumps at the tile wrap.
        enforcePeriodicBoundaryEquality(out, w, h)
        return PixelBuffer(w, h, out)
    }

    private fun enforcePeriodicBoundaryEquality(pixels: IntArray, width: Int, height: Int) {
        for (y in 0 until height) {
            val left = y * width
            val right = left + width - 1
            val a = pixels[left]
            val b = pixels[right]
            val r = (PixelBuffer.red(a) + PixelBuffer.red(b)) / 2
            val g = (PixelBuffer.green(a) + PixelBuffer.green(b)) / 2
            val blue = (PixelBuffer.blue(a) + PixelBuffer.blue(b)) / 2
            val matched = PixelBuffer.argb(255, r, g, blue)
            pixels[left] = matched
            pixels[right] = matched
        }
        for (x in 0 until width) {
            val top = x
            val bottom = (height - 1) * width + x
            val a = pixels[top]
            val b = pixels[bottom]
            val r = (PixelBuffer.red(a) + PixelBuffer.red(b)) / 2
            val g = (PixelBuffer.green(a) + PixelBuffer.green(b)) / 2
            val blue = (PixelBuffer.blue(a) + PixelBuffer.blue(b)) / 2
            val matched = PixelBuffer.argb(255, r, g, blue)
            pixels[top] = matched
            pixels[bottom] = matched
        }
    }
}

internal object PbrScalarFilters {
    fun periodicBoxBlur(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        if (radius <= 0) return src.copyOf()
        val temp = FloatArray(w * h)
        val out = FloatArray(w * h)
        val inv = 1f / (radius * 2 + 1).toFloat()

        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (k in -radius..radius) sum += src[row + PixelBuffer.wrapIndex(k, w)]
            for (x in 0 until w) {
                temp[row + x] = sum * inv
                sum += src[row + PixelBuffer.wrapIndex(x + radius + 1, w)] -
                    src[row + PixelBuffer.wrapIndex(x - radius, w)]
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (k in -radius..radius) sum += temp[PixelBuffer.wrapIndex(k, h) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = sum * inv
                sum += temp[PixelBuffer.wrapIndex(y + radius + 1, h) * w + x] -
                    temp[PixelBuffer.wrapIndex(y - radius, h) * w + x]
            }
        }
        return out
    }
}
