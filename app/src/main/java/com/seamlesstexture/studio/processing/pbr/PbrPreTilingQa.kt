package com.seamlesstexture.studio.processing.pbr

import com.seamlesstexture.studio.model.PbrMapType
import com.seamlesstexture.studio.processing.core.PixelBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class AxisSeamMetrics(
    val maxValueDelta: Int,
    val meanValueDelta: Float,
    val maxGradientDelta: Float
) {
    val passed: Boolean
        get() = maxValueDelta <= 12 && meanValueDelta <= 3.5f && maxGradientDelta <= 28.0f
}

data class MapSeamQaResult(
    val label: String,
    val mapType: PbrMapType?,
    val horizontal: AxisSeamMetrics,
    val vertical: AxisSeamMetrics
) {
    val passed: Boolean
        get() = horizontal.passed && vertical.passed
}

data class PbrQaReport(
    val sourceRevision: Long,
    val canonicalWidth: Int,
    val canonicalHeight: Int,
    val sourceQa: MapSeamQaResult,
    val mapQa: List<MapSeamQaResult>
) {
    val allPassed: Boolean
        get() = sourceQa.passed && mapQa.all { it.passed }

    val failedItems: List<String>
        get() {
            val out = mutableListOf<String>()
            if (!sourceQa.horizontal.passed) out += "${sourceQa.label} (Horizontal wrap)"
            if (!sourceQa.vertical.passed) out += "${sourceQa.label} (Vertical wrap)"
            mapQa.forEach { item ->
                if (!item.horizontal.passed) out += "${item.label} (Horizontal wrap)"
                if (!item.vertical.passed) out += "${item.label} (Vertical wrap)"
            }
            return out
        }
}

/**
 * Pure-JVM 3x3 diagnostic atlas builder and periodic boundary value + gradient evaluator.
 * Atlases are strictly display/QA derivatives and are NEVER fed into PBR map generators.
 */
object PbrPreTilingQa {

    fun build3x3Atlas(tile: PixelBuffer, maxLongSide: Int = 768): PixelBuffer {
        val rawW = tile.width * 3
        val rawH = tile.height * 3
        val scale = if (max(rawW, rawH) > maxLongSide) {
            maxLongSide.toFloat() / max(rawW, rawH).toFloat()
        } else {
            1.0f
        }
        val outW = max(3, (rawW * scale).roundToInt())
        val outH = max(3, (rawH * scale).roundToInt())
        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            val v = ((y + 0.5f) / outH.toFloat()) * 3.0f
            for (x in 0 until outW) {
                val u = ((x + 0.5f) / outW.toFloat()) * 3.0f
                out[y * outW + x] = tile.samplePeriodicBilinear(u, v)
            }
        }
        return PixelBuffer(outW, outH, out)
    }

    fun evaluateBuffer(label: String, mapType: PbrMapType?, buffer: PixelBuffer): MapSeamQaResult {
        val w = buffer.width
        val h = buffer.height

        var maxValH = 0
        var sumValH = 0f
        var maxGradH = 0f
        val xInL = min(1, w - 1)
        val xInR = max(0, w - 2)
        for (y in 0 until h) {
            val left = buffer.getWrapped(0, y)
            val right = buffer.getWrapped(w - 1, y)
            val leftIn = buffer.getWrapped(xInL, y)
            val rightIn = buffer.getWrapped(xInR, y)
            val d = maxChannelDiff(left, right)
            maxValH = max(maxValH, d)
            sumValH += d.toFloat()

            // Compare directional slopes entering/exiting the horizontal wrap boundary
            val gradL = maxChannelDiffSigned(leftIn, left)
            val gradR = maxChannelDiffSigned(right, rightIn)
            maxGradH = max(maxGradH, abs(gradL - gradR))
        }
        val meanValH = sumValH / h.toFloat().coerceAtLeast(1f)

        var maxValV = 0
        var sumValV = 0f
        var maxGradV = 0f
        val yInT = min(1, h - 1)
        val yInB = max(0, h - 2)
        for (x in 0 until w) {
            val top = buffer.getWrapped(x, 0)
            val bottom = buffer.getWrapped(x, h - 1)
            val topIn = buffer.getWrapped(x, yInT)
            val bottomIn = buffer.getWrapped(x, yInB)
            val d = maxChannelDiff(top, bottom)
            maxValV = max(maxValV, d)
            sumValV += d.toFloat()

            val gradT = maxChannelDiffSigned(topIn, top)
            val gradB = maxChannelDiffSigned(bottom, bottomIn)
            maxGradV = max(maxGradV, abs(gradT - gradB))
        }
        val meanValV = sumValV / w.toFloat().coerceAtLeast(1f)

        return MapSeamQaResult(
            label = label,
            mapType = mapType,
            horizontal = AxisSeamMetrics(maxValH, meanValH, maxGradH),
            vertical = AxisSeamMetrics(maxValV, meanValV, maxGradV)
        )
    }

    fun evaluatePbrSet(
        sourceRevision: Long,
        canonicalTile: PixelBuffer,
        pbrSet: GeneratedPbrSet
    ): PbrQaReport {
        val sourceQa = evaluateBuffer("Canonical Base", null, canonicalTile)
        val mapQa = PbrMapType.entries.map { type ->
            evaluateBuffer(type.title, type, pbrSet.getMap(type))
        }
        return PbrQaReport(
            sourceRevision = sourceRevision,
            canonicalWidth = canonicalTile.width,
            canonicalHeight = canonicalTile.height,
            sourceQa = sourceQa,
            mapQa = mapQa
        )
    }

    private fun maxChannelDiff(a: Int, b: Int): Int {
        val dr = abs(PixelBuffer.red(a) - PixelBuffer.red(b))
        val dg = abs(PixelBuffer.green(a) - PixelBuffer.green(b))
        val db = abs(PixelBuffer.blue(a) - PixelBuffer.blue(b))
        return max(dr, max(dg, db))
    }

    private fun maxChannelDiffSigned(a: Int, b: Int): Float {
        val dr = abs(PixelBuffer.red(a) - PixelBuffer.red(b)).toFloat()
        val dg = abs(PixelBuffer.green(a) - PixelBuffer.green(b)).toFloat()
        val db = abs(PixelBuffer.blue(a) - PixelBuffer.blue(b)).toFloat()
        return max(dr, max(dg, db))
    }
}
