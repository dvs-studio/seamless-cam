package com.seamlesstexture.studio.processing.pbr

import com.seamlesstexture.studio.model.HeightParams
import com.seamlesstexture.studio.processing.core.PixelBuffer
import kotlin.math.roundToInt

object HeightMapGenerator {

    fun generate(baseTexture: PixelBuffer, params: HeightParams): PixelBuffer {
        val w = baseTexture.width
        val h = baseTexture.height
        val lum = FloatArray(w * h) { i -> PixelBuffer.luminance01(baseTexture.pixels[i]) }

        val smoothRadius = (params.smoothing * 3.0f).roundToInt().coerceIn(0, 4)
        val smoothed = if (smoothRadius > 0) PbrScalarFilters.periodicBoxBlur(lum, w, h, smoothRadius) else lum
        val coarse = if (params.fineDetail > 0.001f) PbrScalarFilters.periodicBoxBlur(smoothed, w, h, 3) else smoothed

        val black = params.blackLevel.coerceIn(0f, 0.98f)
        val white = params.whiteLevel.coerceIn(black + 0.02f, 1.0f)
        val invRange = 1.0f / (white - black)
        val out = IntArray(w * h)

        for (i in 0 until w * h) {
            var v = smoothed[i]
            if (params.fineDetail > 0.001f) {
                v += (smoothed[i] - coarse[i]) * params.fineDetail * 2.0f
            }
            v = ((v - black) * invRange).coerceIn(0f, 1f)
            v = ((v - params.midpoint) * params.contrast.coerceIn(0.1f, 3.0f) + params.midpoint + params.brightness)
                .coerceIn(0f, 1f)
            // Height scale modulates amplitude around midpoint
            v = (params.midpoint + (v - params.midpoint) * (0.3f + params.heightScale.coerceIn(0f, 1.5f) * 1.4f))
                .coerceIn(0f, 1f)
            if (params.invertHeight) {
                v = 1.0f - v
            }
            val byteVal = (v * 255f).roundToInt().coerceIn(0, 255)
            out[i] = PixelBuffer.argb(255, byteVal, byteVal, byteVal)
        }
        return PixelBuffer(w, h, out)
    }
}
