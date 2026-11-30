package com.seamlesstexture.studio.processing.core

import com.seamlesstexture.studio.model.SeamlessParams
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Generates strictly periodic curl/snaking boundary deformation and tileable noise displacement.
 * Displacements are computed on torus angles 2*PI*u and 2*PI*v so wrap boundaries remain aligned.
 */
object PeriodicDeformation {

    data class DeformationOffset(val du: Float, val dv: Float)

    fun computePeriodicOffset(
        u: Float,
        v: Float,
        params: SeamlessParams
    ): DeformationOffset {
        val wu = PixelBuffer.wrapUnit(u)
        val wv = PixelBuffer.wrapUnit(v)

        val freq = max(1, params.curlFrequency.roundToInt())
        val twoPi = (2.0 * PI).toFloat()

        val phaseA = ((params.seed and 0xFFFFL).toFloat() / 65535f) * twoPi
        val phaseB = (((params.seed ushr 16) and 0xFFFFL).toFloat() / 65535f) * twoPi

        val curlAmp = params.curlIntensity * 0.08f
        val curlU = curlAmp * (
            sin(twoPi * freq * wv + phaseA) * 0.65f +
                cos(twoPi * (freq + 1) * wv - phaseB + twoPi * wu) * 0.35f
            )
        val curlV = curlAmp * (
            cos(twoPi * freq * wu + phaseB) * 0.65f +
                sin(twoPi * (freq + 1) * wu + phaseA - twoPi * wv) * 0.35f
            )

        val noiseAmp = params.noiseAmount * 0.07f
        val nU = if (noiseAmp > 0f) {
            (TileableNoise.samplePeriodicFbm(wu, wv, params.noiseScale, params.seed + 101L) - 0.5f) * 2f * noiseAmp
        } else {
            0f
        }
        val nV = if (noiseAmp > 0f) {
            (TileableNoise.samplePeriodicFbm(wu, wv, params.noiseScale, params.seed + 307L) - 0.5f) * 2f * noiseAmp
        } else {
            0f
        }

        return DeformationOffset(curlU + nU, curlV + nV)
    }

    fun applyPeriodicDeformation(
        source: PixelBuffer,
        params: SeamlessParams,
        wrapEdges: Boolean = true,
        onProgress: ((Float) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): PixelBuffer {
        if (params.curlIntensity <= 0.0001f && params.noiseAmount <= 0.0001f) {
            onProgress?.invoke(1f)
            return source.copy()
        }

        val w = source.width
        val h = source.height
        val out = IntArray(w * h)
        for (y in 0 until h) {
            if (isCancelled?.invoke() == true) {
                throw CancellationException("Periodic deformation cancelled")
            }
            val v = (y + 0.5f) / h.toFloat()
            for (x in 0 until w) {
                val u = (x + 0.5f) / w.toFloat()
                val offset = computePeriodicOffset(u, v, params)
                out[y * w + x] = if (wrapEdges) {
                    source.samplePeriodicBilinear(u + offset.du, v + offset.dv)
                } else {
                    source.sampleClampedBilinear(u + offset.du, v + offset.dv)
                }
            }
            if (y % 16 == 0) {
                onProgress?.invoke((y + 1).toFloat() / h.toFloat())
            }
        }
        onProgress?.invoke(1f)
        return PixelBuffer(w, h, out)
    }
}
