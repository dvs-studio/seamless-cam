package com.seamlesstexture.studio.processing.pbr

import com.seamlesstexture.studio.model.MetallicParams
import com.seamlesstexture.studio.processing.core.PixelBuffer
import com.seamlesstexture.studio.processing.core.TileableNoise
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Generates a user-controlled metallic mask map.
 * Does NOT assume bright regions are metallic automatically: compares chroma/tonal descriptors
 * against the user's Threshold, Mask Strength, Contrast, Variation, and Metallic Amount.
 */
object MetallicMapGenerator {

    fun generate(baseTexture: PixelBuffer, params: MetallicParams, seed: Long): PixelBuffer {
        val w = baseTexture.width
        val h = baseTexture.height
        val out = IntArray(w * h)

        val amount = params.metallicAmount.coerceIn(0f, 1f)
        val maskStrength = params.maskStrength.coerceIn(0f, 1f)
        val threshold = params.threshold.coerceIn(0.02f, 0.98f)
        val contrast = params.contrast.coerceIn(0.2f, 4.0f)
        val variation = params.variation.coerceIn(0f, 1f)

        for (y in 0 until h) {
            val vCoord = (y + 0.5f) / h.toFloat()
            for (x in 0 until w) {
                val uCoord = (x + 0.5f) / w.toFloat()
                val idx = y * w + x
                val c = baseTexture.pixels[idx]

                val r = PixelBuffer.red(c) / 255f
                val g = PixelBuffer.green(c) / 255f
                val b = PixelBuffer.blue(c) / 255f
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val sat = max(r, max(g, b)) - min(r, min(g, b))

                // Combined surface descriptor (neutral/reflective regions vs saturated non-metallic pigments)
                val descriptor = (lum * 0.7f + (1f - sat) * 0.3f).coerceIn(0f, 1f)
                val noiseVar = if (variation > 0.001f) {
                    (TileableNoise.samplePeriodicFbm(uCoord, vCoord, 6f, seed + 1201L, octaves = 2) - 0.5f) *
                        variation
                } else 0f

                // User threshold + contrast defines the binary/soft mask
                val shifted = ((descriptor + noiseVar - threshold) * (contrast * 4.0f) + 0.5f).coerceIn(0f, 1f)
                val blendedMask = (amount * (1.0f - maskStrength) + (amount * shifted) * maskStrength)
                    .coerceIn(0f, 1f)

                val byteVal = (blendedMask * 255f).roundToInt().coerceIn(0, 255)
                out[idx] = PixelBuffer.argb(255, byteVal, byteVal, byteVal)
            }
        }
        return PixelBuffer(w, h, out)
    }
}
