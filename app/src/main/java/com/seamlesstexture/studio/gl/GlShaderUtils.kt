package com.seamlesstexture.studio.gl

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import com.seamlesstexture.studio.processing.android.BitmapBridge
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.min

object GlShaderUtils {

    fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) return 0
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("GLSL compile error: $log")
        }
        return shader
    }

    fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (linked[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw IllegalStateException("GLSL link error: $log")
        }
        return program
    }

    fun floatBufferOf(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    fun shortBufferOf(data: ShortArray): ShortBuffer =
        ByteBuffer.allocateDirect(data.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                put(data)
                position(0)
            }

    fun queryMaxTextureSize(): Int {
        val maxTex = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)
        return if (maxTex[0] > 0) maxTex[0] else 2048
    }

    fun supportsNpotRepeat(): Boolean {
        val ext = GLES20.glGetString(GLES20.GL_EXTENSIONS) ?: return false
        return ext.contains("GL_OES_texture_npot") || ext.contains("GL_ARB_texture_non_power_of_two")
    }

    fun createTexture2D(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        return ids[0]
    }

    fun uploadBitmapPreservingAspect(
        textureId: Int,
        bitmap: Bitmap,
        maxTextureDim: Int = 512,
        desiredGutterPx: Int = 4
    ): GlTextureUploadSpec {
        val hwMax = queryMaxTextureSize().coerceAtLeast(64)
        val effectiveMax = min(maxTextureDim.coerceAtLeast(64), hwMax)
        val npot = supportsNpotRepeat()
        val spec = GlTextureLayout.computeUploadSpec(
            sourceWidth = bitmap.width,
            sourceHeight = bitmap.height,
            maxTextureDim = effectiveMax,
            npotRepeatSupported = npot,
            desiredGutterPx = desiredGutterPx
        )

        val needsRepack = spec.gutterPx > 0 ||
            bitmap.width != spec.textureWidth ||
            bitmap.height != spec.textureHeight

        val uploadBitmap = if (needsRepack) {
            val srcBuf = BitmapBridge.fromBitmap(bitmap)
            val packed = GlTextureLayout.packPeriodicGutterPot(srcBuf, spec)
            BitmapBridge.toBitmap(packed)
        } else {
            bitmap
        }

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, uploadBitmap, 0)

        if (uploadBitmap !== bitmap) {
            uploadBitmap.recycle()
        }
        return spec
    }

    fun uploadBitmapToTexture2D(textureId: Int, bitmap: Bitmap, powerOfTwoSize: Int = 512) {
        uploadBitmapPreservingAspect(textureId, bitmap, maxTextureDim = powerOfTwoSize)
    }
}
