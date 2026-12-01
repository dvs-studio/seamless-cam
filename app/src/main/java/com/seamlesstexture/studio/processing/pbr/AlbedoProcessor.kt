package com.seamlesstexture.studio.processing.pbr

import com.seamlesstexture.studio.model.AlbedoParams
import com.seamlesstexture.studio.processing.core.PixelBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object AlbedoProcessor {

    fun generate(baseTexture: PixelBuffer, params: AlbedoParams): PixelBuffer {
        val w = baseTexture.width
        val h = baseTexture.height
        val out = IntArray(w * h)

        val inBlack = params.inputBlack.coerceIn(0f, 0.98f)
        val inWhite = params.inputWhite.coerceIn(inBlack + 0.02f, 1.0f)
        val invInRange = 1.0f / (inWhite - inBlack)
        val invGamma = 1.0f / params.gamma.coerceIn(0.1f, 5.0f)
        val outBlack = params.outputBlack.coerceIn(0f, 0.98f)
        val outWhite = params.outputWhite.coerceIn(outBlack + 0.02f, 1.0f)
        val outRange = outWhite - outBlack

        val hsl = FloatArray(3)
        for (i in 0 until w * h) {
            val c = baseTexture.pixels[i]
            val srcAlpha = PixelBuffer.alpha(c)
            var r = PixelBuffer.red(c) / 255f
            var g = PixelBuffer.green(c) / 255f
            var b = PixelBuffer.blue(c) / 255f

            // Levels tonal mapping in linear-light space, then encode back to sRGB for HSL grading
            r = applyLinearLevels(r, inBlack, invInRange, invGamma, outBlack, outRange)
            g = applyLinearLevels(g, inBlack, invInRange, invGamma, outBlack, outRange)
            b = applyLinearLevels(b, inBlack, invInRange, invGamma, outBlack, outRange)

            // HSL adjustment preserving source colour character
            rgbToHsl(r, g, b, hsl)
            hsl[0] = ((hsl[0] + params.hueShift / 360f) % 1.0f + 1.0f) % 1.0f
            hsl[1] = (hsl[1] * params.saturation.coerceIn(0f, 2.5f)).coerceIn(0f, 1f)
            hsl[2] = (hsl[2] + params.lightness.coerceIn(-0.6f, 0.6f)).coerceIn(0f, 1f)
            val rgb = hslToRgb(hsl[0], hsl[1], hsl[2])

            out[i] = PixelBuffer.argb(
                srcAlpha,
                (rgb[0] * 255f).roundToInt().coerceIn(0, 255),
                (rgb[1] * 255f).roundToInt().coerceIn(0, 255),
                (rgb[2] * 255f).roundToInt().coerceIn(0, 255)
            )
        }
        return PixelBuffer(w, h, out)
    }

    private fun applyLinearLevels(
        srgbValue: Float,
        inBlack: Float,
        invInRange: Float,
        invGamma: Float,
        outBlack: Float,
        outRange: Float
    ): Float {
        val normSrgb = ((srgbValue - inBlack) * invInRange).coerceIn(0f, 1f)
        val linear = normSrgb.toDouble().pow(2.2)
        val gammaLinear = linear.pow(invGamma.toDouble()).toFloat()
        val encoded = gammaLinear.coerceIn(0f, 1f).toDouble().pow(1.0 / 2.2).toFloat()
        return (outBlack + encoded * outRange).coerceIn(0f, 1f)
    }

    private fun rgbToHsl(r: Float, g: Float, b: Float, out: FloatArray) {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val l = (maxC + minC) * 0.5f
        val d = maxC - minC
        if (d < 1e-6f) {
            out[0] = 0f
            out[1] = 0f
            out[2] = l
            return
        }
        val s = if (l > 0.5f) d / (2f - maxC - minC) else d / (maxC + minC)
        var h = when (maxC) {
            r -> (g - b) / d + (if (g < b) 6f else 0f)
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        }
        h /= 6f
        out[0] = h
        out[1] = s.coerceIn(0f, 1f)
        out[2] = l.coerceIn(0f, 1f)
    }

    private fun hslToRgb(h: Float, s: Float, l: Float): FloatArray {
        if (s < 1e-6f) return floatArrayOf(l, l, l)
        val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
        val p = 2f * l - q
        return floatArrayOf(
            hue2rgb(p, q, h + 1f / 3f),
            hue2rgb(p, q, h),
            hue2rgb(p, q, h - 1f / 3f)
        )
    }

    private fun hue2rgb(p: Float, q: Float, tIn: Float): Float {
        var t = tIn
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
}
