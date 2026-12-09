package com.seamlesstexture.studio.processing.core

import com.seamlesstexture.studio.model.SeamlessParams
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Genuine multi-level seam blending (Levels 0-5) preserving central detail while eliminating
 * horizontal and vertical wrap discontinuities via periodic overlap, multiscale decomposition,
 * and iterative seam relaxation.
 */
object SeamBlender {

    fun blendSeams(
        source: PixelBuffer,
        params: SeamlessParams,
        onProgress: ((Float) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): PixelBuffer {
        val level = params.seamBlendLevel.coerceIn(0, 5)
        if (level == 0) {
            onProgress?.invoke(1f)
            return source.copy()
        }

        val w = source.width
        val h = source.height
        val count = w * h
        val hasAlpha = source.hasTransparency()
        val a = FloatArray(count)
        val r = FloatArray(count)
        val g = FloatArray(count)
        val b = FloatArray(count)
        for (i in 0 until count) {
            val c = source.pixels[i]
            val alphaVal = PixelBuffer.alpha(c).toFloat()
            a[i] = alphaVal
            if (hasAlpha) {
                val aNorm = alphaVal / 255f
                r[i] = PixelBuffer.red(c) * aNorm
                g[i] = PixelBuffer.green(c) * aNorm
                b[i] = PixelBuffer.blue(c) * aNorm
            } else {
                r[i] = PixelBuffer.red(c).toFloat()
                g[i] = PixelBuffer.green(c).toFloat()
                b[i] = PixelBuffer.blue(c).toFloat()
            }
        }

        val widthFactor = params.blendWidth.coerceIn(0.02f, 0.45f)
        val softness = params.blendSoftness.coerceIn(0.05f, 1.0f)

        when (level) {
            1 -> {
                // Light edge bleed within narrow border zone
                applyToroidalCrossFade(r, g, b, a, w, h, bandFraction = widthFactor * 0.45f, strength = 0.55f, softness = softness)
                onProgress?.invoke(1f)
            }
            2 -> {
                // Stronger overlap and cosine transition feathering
                applyToroidalCrossFade(r, g, b, a, w, h, bandFraction = widthFactor * 0.85f, strength = 0.85f, softness = softness)
                onProgress?.invoke(1f)
            }
            3 -> {
                // Multiscale blending: feather low frequencies wide, preserve high-frequency center
                applyMultiscaleSeamBlend(r, g, b, a, w, h, bandFraction = widthFactor, softness = softness, bands = 2, isCancelled = isCancelled)
                onProgress?.invoke(1f)
            }
            4 -> {
                // Extensive local seam correction + 3-band multiscale blend
                applyMultiscaleSeamBlend(r, g, b, a, w, h, bandFraction = min(0.45f, widthFactor * 1.2f), softness = softness, bands = 3, isCancelled = isCancelled)
                applyIterativeBoundaryRelaxation(r, g, b, a, w, h, bandFraction = widthFactor * 0.8f, iterations = 6, isCancelled = isCancelled)
                onProgress?.invoke(1f)
            }
            5 -> {
                // Maximum iterative seam repair
                applyMultiscaleSeamBlend(r, g, b, a, w, h, bandFraction = min(0.48f, widthFactor * 1.35f), softness = softness, bands = 3, isCancelled = isCancelled)
                applyIterativeBoundaryRelaxation(r, g, b, a, w, h, bandFraction = min(0.45f, widthFactor * 1.1f), iterations = 14, isCancelled = isCancelled)
                onProgress?.invoke(1f)
            }
        }

        val out = IntArray(count)
        for (i in 0 until count) {
            if (!hasAlpha) {
                out[i] = PixelBuffer.argb(
                    255,
                    r[i].roundToInt().coerceIn(0, 255),
                    g[i].roundToInt().coerceIn(0, 255),
                    b[i].roundToInt().coerceIn(0, 255)
                )
            } else {
                val outAlphaF = a[i].coerceIn(0f, 255f)
                val outAlpha = outAlphaF.roundToInt().coerceIn(0, 255)
                if (outAlpha == 0 || outAlphaF <= 1e-4f) {
                    out[i] = PixelBuffer.argb(0, 0, 0, 0)
                } else {
                    val invA = 255f / outAlphaF
                    out[i] = PixelBuffer.argb(
                        outAlpha,
                        (r[i] * invA).roundToInt().coerceIn(0, 255),
                        (g[i] * invA).roundToInt().coerceIn(0, 255),
                        (b[i] * invA).roundToInt().coerceIn(0, 255)
                    )
                }
            }
        }
        return PixelBuffer(w, h, out)
    }

    /**
     * Symmetric mirrored-opposite-edge blend. The outermost pixel is sampled from the
     * opposite side (optionally inset by mirrorSourceOffsetPx); the contribution fades
     * smoothly to zero at mirrorBlendDistancePx. RGB is interpolated in premultiplied
     * alpha space so transparent PNG edges do not create dark fringes.
     */
    fun blendMirroredEdges(
        source: PixelBuffer,
        params: SeamlessParams,
        onProgress: ((Float) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): PixelBuffer {
        val w = source.width
        val h = source.height
        if (w < 2 || h < 2 || params.mirrorOpacity <= 0f) {
            onProgress?.invoke(1f)
            return source.copy()
        }

        val input = source.pixels
        val output = IntArray(input.size)
        val maxBandX = max(1, w / 2)
        val maxBandY = max(1, h / 2)
        val bandX = params.mirrorBlendDistancePx.coerceIn(1, maxBandX)
        val bandY = params.mirrorBlendDistancePx.coerceIn(1, maxBandY)
        val offsetX = params.mirrorSourceOffsetPx.coerceIn(0, max(0, maxBandX - bandX))
        val offsetY = params.mirrorSourceOffsetPx.coerceIn(0, max(0, maxBandY - bandY))
        val opacity = params.mirrorOpacity.coerceIn(0f, 1f)
        val softness = params.blendSoftness.coerceIn(0.05f, 1f)

        fun pixel(x: Int, y: Int) = input[y * w + x]
        fun mirrorX(x: Int): Int =
            if (x < w / 2) (w - 1 - offsetX - x).coerceIn(0, w - 1)
            else (offsetX + (w - 1 - x)).coerceIn(0, w - 1)
        fun mirrorY(y: Int): Int =
            if (y < h / 2) (h - 1 - offsetY - y).coerceIn(0, h - 1)
            else (offsetY + (h - 1 - y)).coerceIn(0, h - 1)

        fun fade(distance: Int, band: Int): Float {
            if (distance >= band) return 0f
            val t = 1f - distance.toFloat() / band.toFloat()
            return cosineWeight(t, softness) * opacity
        }

        for (y in 0 until h) {
            if ((y and 31) == 0) {
                if (isCancelled?.invoke() == true) throw CancellationException("Mirrored seam blending cancelled")
                onProgress?.invoke(y.toFloat() / h.toFloat())
            }
            val dy = min(y, h - 1 - y)
            val wy = fade(dy, bandY)
            val my = mirrorY(y)
            for (x in 0 until w) {
                val dx = min(x, w - 1 - x)
                val wx = fade(dx, bandX)
                val mx = mirrorX(x)

                val current = pixel(x, y)
                val horizontalMirror = pixel(mx, y)
                val verticalMirror = pixel(x, my)
                val diagonalMirror = pixel(mx, my)

                val upper = blendPremultipliedArgb(current, horizontalMirror, wx)
                val lower = blendPremultipliedArgb(verticalMirror, diagonalMirror, wx)
                output[y * w + x] = blendPremultipliedArgb(upper, lower, wy)
            }
        }

        // Average opposite boundary pairs in premultiplied-alpha space to lock periodic wrap.
        for (y in 0 until h) {
            val left = y * w
            val right = left + w - 1
            val average = blendPremultipliedArgb(output[left], output[right], 0.5f)
            output[left] = average
            output[right] = average
        }
        for (x in 0 until w) {
            val top = x
            val bottom = (h - 1) * w + x
            val average = blendPremultipliedArgb(output[top], output[bottom], 0.5f)
            output[top] = average
            output[bottom] = average
        }
        onProgress?.invoke(1f)
        return PixelBuffer(w, h, output)
    }

    private fun blendPremultipliedArgb(a: Int, b: Int, weight: Float): Int {
        val t = weight.coerceIn(0f, 1f)
        if (t <= 0f) return a
        if (t >= 1f) return b
        val alphaA = PixelBuffer.alpha(a) / 255f
        val alphaB = PixelBuffer.alpha(b) / 255f
        val outAlpha = alphaA * (1f - t) + alphaB * t
        if (outAlpha <= 1e-6f) return PixelBuffer.argb(0, 0, 0, 0)
        fun channel(extract: (Int) -> Int): Int {
            val premulA = extract(a) * alphaA
            val premulB = extract(b) * alphaB
            return ((premulA * (1f - t) + premulB * t) / outAlpha)
                .roundToInt().coerceIn(0, 255)
        }
        return PixelBuffer.argb(
            (outAlpha * 255f).roundToInt().coerceIn(0, 255),
            channel { PixelBuffer.red(it) },
            channel { PixelBuffer.green(it) },
            channel { PixelBuffer.blue(it) }
        )
    }

    private fun applyToroidalCrossFade(
        r: FloatArray,
        g: FloatArray,
        b: FloatArray,
        a: FloatArray,
        w: Int,
        h: Int,
        bandFraction: Float,
        strength: Float,
        softness: Float
    ) {
        val bandX = max(2, (w * bandFraction).roundToInt()).coerceAtMost(w / 2)
        val bandY = max(2, (h * bandFraction).roundToInt()).coerceAtMost(h / 2)

        // Horizontal wrap pass (left <-> right edges)
        val rCopy = r.copyOf()
        val gCopy = g.copyOf()
        val bCopy = b.copyOf()
        val aCopy = a.copyOf()

        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val distEdge = min(x, w - 1 - x)
                if (distEdge < bandX) {
                    val t = 1.0f - (distEdge.toFloat() / bandX.toFloat())
                    val edgeMix = if (distEdge == 0 && strength >= 0.75f) 0.5f else cosineWeight(t, softness) * 0.5f * strength
                    val oppX = PixelBuffer.wrapIndex(w - 1 - x, w)
                    val idx = rowOff + x
                    val oppIdx = rowOff + oppX
                    r[idx] = lerp(rCopy[idx], rCopy[oppIdx], edgeMix)
                    g[idx] = lerp(gCopy[idx], gCopy[oppIdx], edgeMix)
                    b[idx] = lerp(bCopy[idx], bCopy[oppIdx], edgeMix)
                    a[idx] = lerp(aCopy[idx], aCopy[oppIdx], edgeMix)
                }
            }
        }

        // Vertical wrap pass (top <-> bottom edges)
        val rVert = r.copyOf()
        val gVert = g.copyOf()
        val bVert = b.copyOf()
        val aVert = a.copyOf()

        for (y in 0 until h) {
            val distEdge = min(y, h - 1 - y)
            if (distEdge < bandY) {
                val t = 1.0f - (distEdge.toFloat() / bandY.toFloat())
                val edgeMix = if (distEdge == 0 && strength >= 0.75f) 0.5f else cosineWeight(t, softness) * 0.5f * strength
                val oppY = PixelBuffer.wrapIndex(h - 1 - y, h)
                val rowOff = y * w
                val oppOff = oppY * w
                for (x in 0 until w) {
                    val idx = rowOff + x
                    val oppIdx = oppOff + x
                    r[idx] = lerp(rVert[idx], rVert[oppIdx], edgeMix)
                    g[idx] = lerp(gVert[idx], gVert[oppIdx], edgeMix)
                    b[idx] = lerp(bVert[idx], bVert[oppIdx], edgeMix)
                    a[idx] = lerp(aVert[idx], aVert[oppIdx], edgeMix)
                }
            }
        }
    }

    private fun applyMultiscaleSeamBlend(
        r: FloatArray,
        g: FloatArray,
        b: FloatArray,
        a: FloatArray,
        w: Int,
        h: Int,
        bandFraction: Float,
        softness: Float,
        bands: Int,
        isCancelled: (() -> Boolean)?
    ) {
        val lowRadius = max(2, (min(w, h) * 0.04f).roundToInt()).coerceAtMost(32)
        val lowR = periodicBoxBlur(r, w, h, lowRadius)
        val lowG = periodicBoxBlur(g, w, h, lowRadius)
        val lowB = periodicBoxBlur(b, w, h, lowRadius)
        val lowA = periodicBoxBlur(a, w, h, lowRadius)

        val highR = FloatArray(w * h) { i -> r[i] - lowR[i] }
        val highG = FloatArray(w * h) { i -> g[i] - lowG[i] }
        val highB = FloatArray(w * h) { i -> b[i] - lowB[i] }
        val highA = FloatArray(w * h) { i -> a[i] - lowA[i] }

        // Blend low-frequency band across wider border for smooth tonal continuity
        applyToroidalCrossFade(lowR, lowG, lowB, lowA, w, h, bandFraction = bandFraction, strength = 1.0f, softness = softness)

        if (isCancelled?.invoke() == true) {
            throw CancellationException("Multiscale seam blend cancelled")
        }

        // Blend high-frequency detail tightly right on the seam boundary so interior texture stays crisp
        val detailBand = if (bands >= 3) bandFraction * 0.35f else bandFraction * 0.25f
        applyToroidalCrossFade(highR, highG, highB, highA, w, h, bandFraction = detailBand, strength = 1.0f, softness = softness)

        for (i in 0 until w * h) {
            r[i] = lowR[i] + highR[i]
            g[i] = lowG[i] + highG[i]
            b[i] = lowB[i] + highB[i]
            a[i] = lowA[i] + highA[i]
        }
    }

    private fun applyIterativeBoundaryRelaxation(
        r: FloatArray,
        g: FloatArray,
        b: FloatArray,
        a: FloatArray,
        w: Int,
        h: Int,
        bandFraction: Float,
        iterations: Int,
        isCancelled: (() -> Boolean)?
    ) {
        val bandX = max(2, (w * bandFraction).roundToInt()).coerceAtMost(w / 2)
        val bandY = max(2, (h * bandFraction).roundToInt()).coerceAtMost(h / 2)

        val rTmp = FloatArray(w * h)
        val gTmp = FloatArray(w * h)
        val bTmp = FloatArray(w * h)
        val aTmp = FloatArray(w * h)

        for (iter in 0 until iterations) {
            if (isCancelled?.invoke() == true) {
                throw CancellationException("Iterative seam relaxation cancelled")
            }
            System.arraycopy(r, 0, rTmp, 0, r.size)
            System.arraycopy(g, 0, gTmp, 0, g.size)
            System.arraycopy(b, 0, bTmp, 0, b.size)
            System.arraycopy(a, 0, aTmp, 0, a.size)

            for (y in 0 until h) {
                val dyEdge = min(y, h - 1 - y)
                val wy = if (dyEdge < bandY) 1.0f - (dyEdge.toFloat() / bandY.toFloat()) else 0.0f
                val yPrev = PixelBuffer.wrapIndex(y - 1, h)
                val yNext = PixelBuffer.wrapIndex(y + 1, h)
                val row = y * w
                val rowPrev = yPrev * w
                val rowNext = yNext * w

                for (x in 0 until w) {
                    val dxEdge = min(x, w - 1 - x)
                    val wx = if (dxEdge < bandX) 1.0f - (dxEdge.toFloat() / bandX.toFloat()) else 0.0f
                    val mask = max(wx, wy)
                    if (mask <= 0.001f) continue

                    val xPrev = PixelBuffer.wrapIndex(x - 1, w)
                    val xNext = PixelBuffer.wrapIndex(x + 1, w)
                    val idx = row + x

                    val avgR = (rTmp[row + xPrev] + rTmp[row + xNext] + rTmp[rowPrev + x] + rTmp[rowNext + x]) * 0.25f
                    val avgG = (gTmp[row + xPrev] + gTmp[row + xNext] + gTmp[rowPrev + x] + gTmp[rowNext + x]) * 0.25f
                    val avgB = (bTmp[row + xPrev] + bTmp[row + xNext] + bTmp[rowPrev + x] + bTmp[rowNext + x]) * 0.25f
                    val avgA = (aTmp[row + xPrev] + aTmp[row + xNext] + aTmp[rowPrev + x] + aTmp[rowNext + x]) * 0.25f

                    val blend = (mask * mask) * 0.65f
                    r[idx] = lerp(rTmp[idx], avgR, blend)
                    g[idx] = lerp(gTmp[idx], avgG, blend)
                    b[idx] = lerp(bTmp[idx], avgB, blend)
                    a[idx] = lerp(aTmp[idx], avgA, blend)
                }
            }

            // Relaxation reads the inward neighbours independently on each side of the wrap.
            // Without this constraint, smoothing can undo the exact edge match established by
            // the multiscale cross-fade. Re-average opposite boundary pairs after every pass.
            enforcePeriodicBoundaryEquality(r, g, b, a, w, h)
        }
    }

    private fun enforcePeriodicBoundaryEquality(
        r: FloatArray,
        g: FloatArray,
        b: FloatArray,
        a: FloatArray,
        w: Int,
        h: Int
    ) {
        // Match left/right edge pixels while preserving their average RGBA.
        for (y in 0 until h) {
            val left = y * w
            val right = left + w - 1
            val avgR = (r[left] + r[right]) * 0.5f
            val avgG = (g[left] + g[right]) * 0.5f
            val avgB = (b[left] + b[right]) * 0.5f
            val avgA = (a[left] + a[right]) * 0.5f
            r[left] = avgR
            r[right] = avgR
            g[left] = avgG
            g[right] = avgG
            b[left] = avgB
            b[right] = avgB
            a[left] = avgA
            a[right] = avgA
        }

        // Match top/bottom edge pixels. This pass also keeps the four corners consistent.
        for (x in 0 until w) {
            val top = x
            val bottom = (h - 1) * w + x
            val avgR = (r[top] + r[bottom]) * 0.5f
            val avgG = (g[top] + g[bottom]) * 0.5f
            val avgB = (b[top] + b[bottom]) * 0.5f
            val avgA = (a[top] + a[bottom]) * 0.5f
            r[top] = avgR
            r[bottom] = avgR
            g[top] = avgG
            g[bottom] = avgG
            b[top] = avgB
            b[bottom] = avgB
            a[top] = avgA
            a[bottom] = avgA
        }
    }

    private fun periodicBoxBlur(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val temp = FloatArray(w * h)
        val out = FloatArray(w * h)
        val diameter = radius * 2 + 1
        val inv = 1f / diameter.toFloat()

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (k in -radius..radius) {
                sum += src[row + PixelBuffer.wrapIndex(k, w)]
            }
            for (x in 0 until w) {
                temp[row + x] = sum * inv
                val sub = src[row + PixelBuffer.wrapIndex(x - radius, w)]
                val add = src[row + PixelBuffer.wrapIndex(x + radius + 1, w)]
                sum += add - sub
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var sum = 0f
            for (k in -radius..radius) {
                sum += temp[PixelBuffer.wrapIndex(k, h) * w + x]
            }
            for (y in 0 until h) {
                out[y * w + x] = sum * inv
                val sub = temp[PixelBuffer.wrapIndex(y - radius, h) * w + x]
                val add = temp[PixelBuffer.wrapIndex(y + radius + 1, h) * w + x]
                sum += add - sub
            }
        }
        return out
    }

    private fun cosineWeight(t: Float, softness: Float): Float {
        val clamped = t.coerceIn(0f, 1f)
        val exponent = lerp(2.2f, 0.7f, softness)
        val shaped = Math.pow(clamped.toDouble(), exponent.toDouble()).toFloat()
        return (1.0f - cos(shaped * PI.toFloat())) * 0.5f
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
