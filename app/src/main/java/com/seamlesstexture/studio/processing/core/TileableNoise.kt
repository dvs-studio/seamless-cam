package com.seamlesstexture.studio.processing.core

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Deterministic, strictly periodic 2D value/gradient noise on [0, 1) x [0, 1).
 * Because lattice coordinates wrap modulo period, f(0, v) == f(1, v) and f(u, 0) == f(u, 1).
 */
object TileableNoise {

    fun samplePeriodicValue(u: Float, v: Float, scale: Float, seed: Long): Float {
        val period = max(2, scale.roundToInt())
        val wu = PixelBuffer.wrapUnit(u) * period
        val wv = PixelBuffer.wrapUnit(v) * period

        val ix0 = floor(wu).toInt()
        val iy0 = floor(wv).toInt()
        val fx = wu - ix0
        val fy = wv - iy0

        val x0 = PixelBuffer.wrapIndex(ix0, period)
        val x1 = PixelBuffer.wrapIndex(ix0 + 1, period)
        val y0 = PixelBuffer.wrapIndex(iy0, period)
        val y1 = PixelBuffer.wrapIndex(iy0 + 1, period)

        val sx = quintic(fx)
        val sy = quintic(fy)

        val n00 = hash01(x0, y0, seed)
        val n10 = hash01(x1, y0, seed)
        val n01 = hash01(x0, y1, seed)
        val n11 = hash01(x1, y1, seed)

        val nx0 = n00 + (n10 - n00) * sx
        val nx1 = n01 + (n11 - n01) * sx
        return nx0 + (nx1 - nx0) * sy
    }

    fun samplePeriodicFbm(
        u: Float,
        v: Float,
        baseScale: Float,
        seed: Long,
        octaves: Int = 3
    ): Float {
        var total = 0f
        var amplitude = 0.5f
        var norm = 0f
        var freq = max(2f, baseScale)
        for (o in 0 until octaves) {
            total += amplitude * samplePeriodicValue(u, v, freq, seed + o * 7919L)
            norm += amplitude
            amplitude *= 0.5f
            freq *= 2f
        }
        return if (norm > 0f) total / norm else 0.5f
    }

    private fun quintic(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

    private const val HASH_COORDINATE_MULTIPLIER = -7046029254386353131L

    private fun hash01(x: Int, y: Int, seed: Long): Float {
        var h = seed xor
            (x.toLong() * HASH_COORDINATE_MULTIPLIER) xor
            (y.toLong() * HASH_COORDINATE_MULTIPLIER)
        h = (h xor (h ushr 30)) * -0x40A7B892E31B1A47L
        h = (h xor (h ushr 27)) * -0x6B2FB644ECACE571L
        h = h xor (h ushr 31)
        val positive = (h ushr 40) and 0xFFFFFFL
        return positive.toFloat() / 16777215.0f
    }
}
