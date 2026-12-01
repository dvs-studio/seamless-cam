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
    /**
     * Value jump limits catch wrap mismatches; gradient limit (36.0f) allows genuine periodic
     * high-frequency 2-octave FBM noise (e.g. Roughness at ~2 texels/cycle Nyquist) while rejecting
     * broken slopes, V-cusps, or raw unblended cuts.
     */
    val passed: Boolean
        get() = maxValueDelta <= 12 && meanValueDelta <= 3.5f && maxGradientDelta <= 36.0f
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

    fun formatDetailedSummary(): String = buildString {
        val items = listOf(sourceQa) + mapQa
        append("PBR 3x3 QA (${canonicalWidth}x${canonicalHeight}, rev=$sourceRevision): ")
        append(items.joinToString("; ") { item ->
            "${item.label}[" +
                "H(maxV=${item.horizontal.maxValueDelta},meanV=${"%.2f".format(java.util.Locale.US, item.horizontal.meanValueDelta)},sGrad=${"%.1f".format(java.util.Locale.US, item.horizontal.maxGradientDelta)},${if (item.horizontal.passed) "OK" else "FAIL"})|" +
                "V(maxV=${item.vertical.maxValueDelta},meanV=${"%.2f".format(java.util.Locale.US, item.vertical.meanValueDelta)},sGrad=${"%.1f".format(java.util.Locale.US, item.vertical.maxGradientDelta)},${if (item.vertical.passed) "OK" else "FAIL"})" +
                "]"
        })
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

            // True signed directional edge derivative comparison (+x entering left vs +x exiting right)
            if (w >= 2) {
                maxGradH = max(maxGradH, maxChannelSignedSlopeDiff(leftIn, left, right, rightIn))
            }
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

            // True signed directional edge derivative comparison (+y entering top vs +y exiting bottom)
            if (h >= 2) {
                maxGradV = max(maxGradV, maxChannelSignedSlopeDiff(topIn, top, bottom, bottomIn))
            }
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

    fun hasTransparency(buffer: PixelBuffer): Boolean = buffer.hasTransparency()

    private fun maxChannelDiff(a: Int, b: Int): Int {
        val da = abs(PixelBuffer.alpha(a) - PixelBuffer.alpha(b))
        val dr = abs(PixelBuffer.red(a) - PixelBuffer.red(b))
        val dg = abs(PixelBuffer.green(a) - PixelBuffer.green(b))
        val db = abs(PixelBuffer.blue(a) - PixelBuffer.blue(b))
        return max(da, max(dr, max(dg, db)))
    }

    /**
     * Compares signed directional slopes on each RGBA channel separately:
     * enteringSlope = innerA - edgeA, exitingSlope = edgeB - innerB.
     */
    private fun maxChannelSignedSlopeDiff(innerA: Int, edgeA: Int, edgeB: Int, innerB: Int): Float {
        val diffA = abs((PixelBuffer.alpha(innerA) - PixelBuffer.alpha(edgeA)) - (PixelBuffer.alpha(edgeB) - PixelBuffer.alpha(innerB))).toFloat()
        val diffR = abs((PixelBuffer.red(innerA) - PixelBuffer.red(edgeA)) - (PixelBuffer.red(edgeB) - PixelBuffer.red(innerB))).toFloat()
        val diffG = abs((PixelBuffer.green(innerA) - PixelBuffer.green(edgeA)) - (PixelBuffer.green(edgeB) - PixelBuffer.green(innerB))).toFloat()
        val diffB = abs((PixelBuffer.blue(innerA) - PixelBuffer.blue(edgeA)) - (PixelBuffer.blue(edgeB) - PixelBuffer.blue(innerB))).toFloat()
        return max(diffA, max(diffR, max(diffG, diffB)))
    }
}
