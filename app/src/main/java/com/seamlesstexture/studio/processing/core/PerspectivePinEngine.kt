package com.seamlesstexture.studio.processing.core

import com.seamlesstexture.studio.model.NormalizedPoint2D
import com.seamlesstexture.studio.model.PerspectivePinSpec
import java.util.concurrent.CancellationException
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-JVM 4-corner planar homography validator, solver, and inverse-mapping rasterizer.
 * Rectifies obliquely photographed planar regions (walls, tiles, panels, decals) into
 * rectangular tiles without performing 3D camera estimation or silent seam blending.
 */
object PerspectivePinEngine {

    data class QuadValidationResult(
        val isValid: Boolean,
        val reason: String? = null,
        val area: Double = 0.0,
        val minEdgeLength: Double = 0.0
    )

    data class Homography3x3(
        val a: Double,
        val b: Double,
        val c: Double,
        val d: Double,
        val e: Double,
        val f: Double,
        val g: Double,
        val h: Double
    ) {
        /**
         * Maps destination tile normalized coordinates (u, v) in [0, 1]^2
         * to source normalized coordinates (srcU, srcV).
         */
        fun mapUnitToSource(u: Double, v: Double): Pair<Double, Double> {
            val denom = g * u + h * v + 1.0
            if (abs(denom) < 1e-8) return Double.NaN to Double.NaN
            val su = (a * u + b * v + c) / denom
            val sv = (d * u + e * v + f) / denom
            return su to sv
        }
    }

    fun validateQuad(spec: PerspectivePinSpec): QuadValidationResult {
        val pts = spec.corners()
        for (p in pts) {
            if (!p.x.isFinite() || !p.y.isFinite()) {
                return QuadValidationResult(false, "Pin coordinates must be finite numbers.")
            }
            if (p.x < -0.05f || p.x > 1.05f || p.y < -0.05f || p.y > 1.05f) {
                return QuadValidationResult(false, "Perspective pins must stay inside the image bounds.")
            }
        }

        // Reject degenerate or too-close corners
        var minEdge = Double.POSITIVE_INFINITY
        for (i in 0 until 4) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            val len = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble())
            minEdge = min(minEdge, len)
            if (len < 0.025) {
                return QuadValidationResult(false, "Pins are too close together to solve a stable rectangle.")
            }
        }

        // Reject crossed/self-intersecting opposite edge pairs: (TL-TR vs BR-BL) and (TR-BR vs BL-TL)
        if (segmentsIntersect(pts[0], pts[1], pts[2], pts[3]) ||
            segmentsIntersect(pts[1], pts[2], pts[3], pts[0])
        ) {
            return QuadValidationResult(false, "Perspective pins cannot cross each other.")
        }

        // Strict convexity: all four corner cross products must share the same non-zero orientation sign
        val crosses = DoubleArray(4)
        for (i in 0 until 4) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            val p2 = pts[(i + 2) % 4]
            val ux = (p1.x - p0.x).toDouble()
            val uy = (p1.y - p0.y).toDouble()
            val vx = (p2.x - p1.x).toDouble()
            val vy = (p2.y - p1.y).toDouble()
            crosses[i] = ux * vy - uy * vx
        }
        val firstSign = if (crosses[0] > 0.0) 1 else -1
        for (c in crosses) {
            if (abs(c) < 1e-4) {
                return QuadValidationResult(false, "Three or more pins are nearly collinear.")
            }
            val sign = if (c > 0.0) 1 else -1
            if (sign != firstSign) {
                return QuadValidationResult(false, "Perspective quadrilateral must stay convex (no inward bow-tie corners).")
            }
        }

        // Shoelace area in normalized [0,1]^2 coordinates
        var area2 = 0.0
        for (i in 0 until 4) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            area2 += (p0.x.toDouble() * p1.y.toDouble()) - (p1.x.toDouble() * p0.y.toDouble())
        }
        val area = abs(area2) * 0.5
        if (area < 0.005) {
            return QuadValidationResult(false, "Selected quadrilateral area is too small.", area = area, minEdgeLength = minEdge)
        }

        val h = solveHomographyOrNull(spec)
            ?: return QuadValidationResult(false, "Homography matrix is ill-conditioned for these corners.", area = area, minEdgeLength = minEdge)

        // Ensure denominator (1 + g*u + h*v) remains strictly positive at all 4 destination corners
        val denoms = doubleArrayOf(1.0, 1.0 + h.g, 1.0 + h.h, 1.0 + h.g + h.h)
        if (denoms.any { it <= 0.05 }) {
            return QuadValidationResult(false, "Extreme projective horizon squeeze; adjust pins slightly.", area = area, minEdgeLength = minEdge)
        }

        return QuadValidationResult(isValid = true, area = area, minEdgeLength = minEdge)
    }

    /**
     * Solves the 3x3 planar homography mapping destination tile UV in [0,1]^2 -> source quad [TL, TR, BR, BL].
     */
    fun solveHomographyOrNull(spec: PerspectivePinSpec): Homography3x3? {
        val x0 = spec.topLeft.x.toDouble()
        val y0 = spec.topLeft.y.toDouble()
        val x1 = spec.topRight.x.toDouble()
        val y1 = spec.topRight.y.toDouble()
        val x2 = spec.bottomRight.x.toDouble()
        val y2 = spec.bottomRight.y.toDouble()
        val x3 = spec.bottomLeft.x.toDouble()
        val y3 = spec.bottomLeft.y.toDouble()

        val dx1 = x1 - x2
        val dy1 = y1 - y2
        val dx2 = x3 - x2
        val dy2 = y3 - y2
        val det = dx1 * dy2 - dx2 * dy1
        if (abs(det) < 1e-9) return null

        val sx = x0 - x1 + x2 - x3
        val sy = y0 - y1 + y2 - y3

        val g = (sx * dy2 - dx2 * sy) / det
        val h = (dx1 * sy - sx * dy1) / det
        val a = x1 - x0 + g * x1
        val b = x3 - x0 + h * x3
        val c = x0
        val d = y1 - y0 + g * y1
        val e = y3 - y0 + h * y3
        val f = y0

        return Homography3x3(a, b, c, d, e, f, g, h)
    }

    /**
     * Suggests clean pixel output dimensions matching average quad edge span in the source image.
     */
    fun estimateOutputDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        spec: PerspectivePinSpec,
        maxLongSide: Int = 2048
    ): Pair<Int, Int> {
        val topW = hypot(((spec.topRight.x - spec.topLeft.x) * sourceWidth).toDouble(), ((spec.topRight.y - spec.topLeft.y) * sourceHeight).toDouble())
        val botW = hypot(((spec.bottomRight.x - spec.bottomLeft.x) * sourceWidth).toDouble(), ((spec.bottomRight.y - spec.bottomLeft.y) * sourceHeight).toDouble())
        val leftH = hypot(((spec.bottomLeft.x - spec.topLeft.x) * sourceWidth).toDouble(), ((spec.bottomLeft.y - spec.topLeft.y) * sourceHeight).toDouble())
        val rightH = hypot(((spec.bottomRight.x - spec.topRight.x) * sourceWidth).toDouble(), ((spec.bottomRight.y - spec.topRight.y) * sourceHeight).toDouble())

        var rawW = max(64.0, (topW + botW) * 0.5)
        var rawH = max(64.0, (leftH + rightH) * 0.5)
        val longSide = max(rawW, rawH)
        if (longSide > maxLongSide) {
            val scale = maxLongSide / longSide
            rawW *= scale
            rawH *= scale
        }
        return rawW.roundToInt().coerceIn(64, maxLongSide) to rawH.roundToInt().coerceIn(64, maxLongSide)
    }

    /**
     * Inverse-maps every pixel of the output rectangle back through the projective homography
     * into [source], resampling with premultiplied-alpha Catmull-Rom bicubic (or bilinear fallback).
     */
    fun rectify(
        source: PixelBuffer,
        spec: PerspectivePinSpec,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        highQualityBicubic: Boolean = true,
        isCancelled: (() -> Boolean)? = null
    ): PixelBuffer {
        val clampedSpec = spec.clamped()
        if (clampedSpec.isIdentity() && (targetWidth == null || targetWidth == source.width) && (targetHeight == null || targetHeight == source.height)) {
            return source.copy()
        }
        val validation = validateQuad(clampedSpec)
        require(validation.isValid) { validation.reason ?: "Invalid perspective quadrilateral." }
        val h = solveHomographyOrNull(clampedSpec)
            ?: throw IllegalArgumentException("Could not solve projective homography.")

        val outW = (targetWidth ?: clampedSpec.outputWidth).coerceIn(16, 4096)
        val outH = (targetHeight ?: clampedSpec.outputHeight).coerceIn(16, 4096)
        val out = IntArray(outW * outH)
        val useTransparentOutside = clampedSpec.fillTransparentOutside && source.hasTransparency()

        for (y in 0 until outH) {
            if (isCancelled?.invoke() == true) {
                throw CancellationException("Perspective rectification cancelled")
            }
            val v = (y + 0.5) / outH.toDouble()
            val rowOff = y * outW
            for (x in 0 until outW) {
                val u = (x + 0.5) / outW.toDouble()
                val (su, sv) = h.mapUnitToSource(u, v)
                if (!su.isFinite() || !sv.isFinite()) {
                    out[rowOff + x] = 0
                    continue
                }
                val isOutside = su < 0.0 || su > 1.0 || sv < 0.0 || sv > 1.0
                if (isOutside && useTransparentOutside) {
                    out[rowOff + x] = 0
                } else {
                    val fx = su.toFloat().coerceIn(0f, 1f)
                    val fy = sv.toFloat().coerceIn(0f, 1f)
                    out[rowOff + x] = if (highQualityBicubic) {
                        source.sampleClampedBicubicPremul(fx, fy)
                    } else {
                        source.sampleClampedBilinearPremul(fx, fy)
                    }
                }
            }
        }
        return PixelBuffer(outW, outH, out)
    }

    private fun segmentsIntersect(
        a1: NormalizedPoint2D,
        a2: NormalizedPoint2D,
        b1: NormalizedPoint2D,
        b2: NormalizedPoint2D
    ): Boolean {
        val d1 = orient(b1, b2, a1)
        val d2 = orient(b1, b2, a2)
        val d3 = orient(a1, a2, b1)
        val d4 = orient(a1, a2, b2)
        return ((d1 > 1e-7 && d2 < -1e-7) || (d1 < -1e-7 && d2 > 1e-7)) &&
            ((d3 > 1e-7 && d4 < -1e-7) || (d3 < -1e-7 && d4 > 1e-7))
    }

    private fun orient(a: NormalizedPoint2D, b: NormalizedPoint2D, c: NormalizedPoint2D): Double {
        return (b.x - a.x).toDouble() * (c.y - a.y).toDouble() -
            (b.y - a.y).toDouble() * (c.x - a.x).toDouble()
    }
}
