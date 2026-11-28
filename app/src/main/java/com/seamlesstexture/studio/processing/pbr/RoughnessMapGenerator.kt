package com.seamlesstexture.studio.processing.pbr

import com.seamlesstexture.studio.model.RoughnessParams
import com.seamlesstexture.studio.processing.core.PixelBuffer
import com.seamlesstexture.studio.processing.core.TileableNoise
import kotlin.math.pow
import kotlin.math.roundToInt

object RoughnessMapGenerator {

    fun generate(baseTexture: PixelBuffer, params: RoughnessParams, seed: Long): PixelBuffer {
        val w = baseTexture.width
        val h = baseTexture.height
        val lum = FloatArray(w * h) { i -> PixelBuffer.luminance01(baseTexture.pixels[i]) }

        val smoothRadius = (params.smoothing * 3.0f).roundToInt().coerceIn(0, 4)
        val baseField = if (smoothRadius > 0) PbrScalarFilters.periodicBoxBlur(lum, w, h, smoothRadius) else lum
        val out = IntArray(w * h)

        for (y in 0 until h) {
            val vCoord = (y + 0.5f) / h.toFloat()
            for (x in 0 until w) {
                val uCoord = (x + 0.5f) / w.toFloat()
                val idx = y * w + x

                // Invert luminance slightly so crevices/darker pores trend rougher by default
                val surfaceMicro = 1.0f - baseField[idx]
                val fineNoise = if (params.fineVariation > 0.001f) {
                    (TileableNoise.samplePeriodicFbm(uCoord, vCoord, 16f, seed + 503L, octaves = 2) - 0.5f) *
                        params.fineVariation
                } else 0f

                val largeNoise = if (params.largeVariation > 0.001f) {
                    (TileableNoise.samplePeriodicFbm(uCoord, vCoord, 3f, seed + 907L, octaves = 2) - 0.5f) *
                        params.largeVariation
                } else 0f

                var rough = params.baseRoughness + (surfaceMicro - 0.5f) * 0.45f + fineNoise + largeNoise
                rough = ((rough - 0.5f) * params.contrast.coerceIn(0.1f, 3.0f) + 0.5f).coerceIn(0.02f, 1.0f)

                // Highlight behavior shapes specular micro-contrast exponent
                val highlightExp = (0.45f + (1.0f - params.highlightBehavior.coerceIn(0f, 1f)) * 1.15f)
                rough = rough.toDouble().pow(highlightExp.toDouble()).toFloat().coerceIn(0.02f, 1.0f)

                if (params.invert) {
                    rough = 1.0f - rough
                }

                val byteVal = (rough * 255f).roundToInt().coerceIn(0, 255)
                out[idx] = PixelBuffer.argb(255, byteVal, byteVal, byteVal)
            }
        }
        return PixelBuffer(w, h, out)
    }
}
