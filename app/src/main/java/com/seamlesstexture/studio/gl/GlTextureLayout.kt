package com.seamlesstexture.studio.gl

import com.seamlesstexture.studio.processing.core.PixelBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-JVM aspect-preserving GLES2 texture layout & periodic gutter packer.
 * Ensures non-square textures are NEVER stretched square while maintaining seamless periodic
 * wrap filtering on devices without GL_OES_texture_npot repeat support.
 */
data class GlTextureUploadSpec(
    val textureWidth: Int,
    val textureHeight: Int,
    val contentWidth: Int,
    val contentHeight: Int,
    val gutterPx: Int,
    val uvScaleX: Float,
    val uvScaleY: Float,
    val uvBiasX: Float,
    val uvBiasY: Float
)

object GlTextureLayout {

    fun nextPowerOfTwo(n: Int): Int {
        var p = 1
        while (p < n) p = p shl 1
        return p
    }

    fun isPowerOfTwo(n: Int): Boolean = n > 0 && (n and (n - 1)) == 0

    fun computeUploadSpec(
        sourceWidth: Int,
        sourceHeight: Int,
        maxTextureDim: Int = 512,
        npotRepeatSupported: Boolean = false,
        desiredGutterPx: Int = 4
    ): GlTextureUploadSpec {
        val safeW = max(1, sourceWidth)
        val safeH = max(1, sourceHeight)
        val maxDim = max(64, maxTextureDim)

        if (npotRepeatSupported || (isPowerOfTwo(safeW) && isPowerOfTwo(safeH))) {
            val scale = if (max(safeW, safeH) > maxDim) maxDim.toFloat() / max(safeW, safeH).toFloat() else 1.0f
            val w = if (isPowerOfTwo(safeW) && isPowerOfTwo(safeH) && !npotRepeatSupported) {
                min(maxDim, nextPowerOfTwo((safeW * scale).roundToInt().coerceAtLeast(1)))
            } else {
                max(1, (safeW * scale).roundToInt())
            }
            val h = if (isPowerOfTwo(safeW) && isPowerOfTwo(safeH) && !npotRepeatSupported) {
                min(maxDim, nextPowerOfTwo((safeH * scale).roundToInt().coerceAtLeast(1)))
            } else {
                max(1, (safeH * scale).roundToInt())
            }
            return GlTextureUploadSpec(
                textureWidth = w,
                textureHeight = h,
                contentWidth = w,
                contentHeight = h,
                gutterPx = 0,
                uvScaleX = 1.0f,
                uvScaleY = 1.0f,
                uvBiasX = 0.0f,
                uvBiasY = 0.0f
            )
        }

        val gutter = desiredGutterPx.coerceIn(2, 16)
        val maxContentDim = max(32, maxDim - gutter * 2)
        val scale = if (max(safeW, safeH) > maxContentDim) {
            maxContentDim.toFloat() / max(safeW, safeH).toFloat()
        } else {
            1.0f
        }
        val contentW = max(16, (safeW * scale).roundToInt()).coerceAtMost(maxContentDim)
        val contentH = max(16, (safeH * scale).roundToInt()).coerceAtMost(maxContentDim)

        val texW = nextPowerOfTwo(contentW + gutter * 2).coerceAtMost(nextPowerOfTwo(maxDim))
        val texH = nextPowerOfTwo(contentH + gutter * 2).coerceAtMost(nextPowerOfTwo(maxDim))

        val finalContentW = min(contentW, texW - gutter * 2)
        val finalContentH = min(contentH, texH - gutter * 2)

        return GlTextureUploadSpec(
            textureWidth = texW,
            textureHeight = texH,
            contentWidth = finalContentW,
            contentHeight = finalContentH,
            gutterPx = gutter,
            uvScaleX = finalContentW.toFloat() / texW.toFloat(),
            uvScaleY = finalContentH.toFloat() / texH.toFloat(),
            uvBiasX = gutter.toFloat() / texW.toFloat(),
            uvBiasY = gutter.toFloat() / texH.toFloat()
        )
    }

    /**
     * Packs source proportionally into the POT backing buffer with periodic toroidal gutters
     * so GL_LINEAR sampling at content borders reads wrapped opposite-edge pixels cleanly.
     */
    fun packPeriodicGutterPot(source: PixelBuffer, spec: GlTextureUploadSpec): PixelBuffer {
        if (spec.gutterPx == 0 && source.width == spec.textureWidth && source.height == spec.textureHeight) {
            return source.copy()
        }
        val content = if (source.width == spec.contentWidth && source.height == spec.contentHeight) {
            source
        } else {
            source.resizeBilinear(spec.contentWidth, spec.contentHeight)
        }
        if (spec.gutterPx == 0 && content.width == spec.textureWidth && content.height == spec.textureHeight) {
            return content
        }
        val out = IntArray(spec.textureWidth * spec.textureHeight)
        val cw = content.width
        val ch = content.height
        val g = spec.gutterPx
        for (y in 0 until spec.textureHeight) {
            val sy = PixelBuffer.wrapIndex(y - g, ch)
            for (x in 0 until spec.textureWidth) {
                val sx = PixelBuffer.wrapIndex(x - g, cw)
                out[y * spec.textureWidth + x] = content.pixels[sy * cw + sx]
            }
        }
        return PixelBuffer(spec.textureWidth, spec.textureHeight, out)
    }
}
