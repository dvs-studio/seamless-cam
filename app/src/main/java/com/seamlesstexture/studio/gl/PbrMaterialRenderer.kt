package com.seamlesstexture.studio.gl

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.seamlesstexture.studio.model.PbrMapType
import com.seamlesstexture.studio.model.PbrProjectionMode
import com.seamlesstexture.studio.model.PreviewGeometry
import com.seamlesstexture.studio.model.ReliefPreviewQuality
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-JVM helper for converting bottom-up OpenGL RGBA byte readback into top-down ARGB pixels
 * for transparent PNG thumbnail encoding.
 */
object SphereThumbnailReadback {
    fun rgbaBottomUpToArgbTopDown(rgbaBytes: ByteArray, width: Int, height: Int): IntArray {
        require(width > 0 && height > 0) { "Invalid thumbnail dimensions" }
        require(rgbaBytes.size >= width * height * 4) { "RGBA buffer smaller than width*height*4" }
        val out = IntArray(width * height)
        for (y in 0 until height) {
            val srcRow = (height - 1 - y) * width * 4
            val dstRow = y * width
            for (x in 0 until width) {
                val p = srcRow + x * 4
                val r = rgbaBytes[p].toInt() and 0xFF
                val g = rgbaBytes[p + 1].toInt() and 0xFF
                val b = rgbaBytes[p + 2].toInt() and 0xFF
                val a = rgbaBytes[p + 3].toInt() and 0xFF
                out[dstRow + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }
}

data class SphereThumbnailResult(
    val pngBytes: ByteArray?,
    val width: Int,
    val height: Int,
    val errorReason: String? = null
)

/**
 * OpenGL ES 2.0 PBR Material Renderer:
 * - Steep Parallax Occlusion Mapping (POM) from Height/Displacement map
 * - Tangent-space Normal Mapping
 * - Cook-Torrance GGX Specular BRDF + Schlick Fresnel + Metallic/Roughness energy conservation
 * - Procedural dual-hemisphere studio IBL + key & rim studio directional lights
 * - Aspect-preserving GLES2 UV transform + automatic texture re-upload on GL context recreation
 * - Off-screen transparent RGBA FBO 360-degree sphere thumbnail capture
 */
class PbrMaterialRenderer(
    private val onPreviewTextureUploaded: (PbrMapType, Int, Int) -> Unit = { _, _, _ -> }
) : GLSurfaceView.Renderer {

    private data class PendingThumbnailRequest(
        val targetSize: Int,
        val onComplete: (SphereThumbnailResult) -> Unit
    )

    data class ViewerState(
        val geometry: PreviewGeometry = PreviewGeometry.SPHERE,
        val rotationMatrix: FloatArray = initialRotationMatrix(),
        val distance: Float = 3.2f,
        val reliefEnabled: Boolean = true,
        val heightScale: Float = 0.065f,
        val heightMidpoint: Float = 0.5f,
        val reliefQuality: ReliefPreviewQuality = ReliefPreviewQuality.MEDIUM,
        val uvTiling: Float = 1.0f,
        val projection: PbrProjectionMode = PbrProjectionMode.PERSPECTIVE,
        val fovDegrees: Float = 50f
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ViewerState) return false
            return geometry == other.geometry &&
                rotationMatrix.contentEquals(other.rotationMatrix) &&
                distance == other.distance &&
                reliefEnabled == other.reliefEnabled &&
                heightScale == other.heightScale &&
                heightMidpoint == other.heightMidpoint &&
                reliefQuality == other.reliefQuality &&
                uvTiling == other.uvTiling &&
                projection == other.projection &&
                fovDegrees == other.fovDegrees
        }

        override fun hashCode(): Int {
            var result = geometry.hashCode()
            result = 31 * result + rotationMatrix.contentHashCode()
            result = 31 * result + distance.hashCode()
            result = 31 * result + reliefEnabled.hashCode()
            result = 31 * result + heightScale.hashCode()
            result = 31 * result + heightMidpoint.hashCode()
            result = 31 * result + reliefQuality.hashCode()
            result = 31 * result + uvTiling.hashCode()
            result = 31 * result + projection.hashCode()
            result = 31 * result + fovDegrees.hashCode()
            return result
        }
    }

    private val viewerState = AtomicReference(ViewerState())
    private val pendingMaps = ConcurrentHashMap<PbrMapType, Bitmap>()
    private val retainedMaps = ConcurrentHashMap<PbrMapType, Bitmap>()
    private val mapTexIds = ConcurrentHashMap<PbrMapType, Int>()
    private val mapUploadSpecs = ConcurrentHashMap<PbrMapType, GlTextureUploadSpec>()
    private val meshBuffers = mutableMapOf<PreviewGeometry, Triple<FloatBuffer, ShortBuffer, Int>>()
    private val pendingThumbCapture = AtomicReference<PendingThumbnailRequest?>(null)

    private var program = 0
    private var viewportW = 1
    private var viewportH = 1

    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    fun updateViewerState(transform: (ViewerState) -> ViewerState) {
        while (true) {
            val cur = viewerState.get()
            val next = transform(cur)
            if (viewerState.compareAndSet(cur, next)) break
        }
    }

    fun requestSphereThumbnailCapture(
        targetSize: Int = 512,
        onComplete: (SphereThumbnailResult) -> Unit
    ) {
        val prev = pendingThumbCapture.getAndSet(
            PendingThumbnailRequest(
                targetSize = targetSize.coerceIn(128, 1024),
                onComplete = onComplete
            )
        )
        prev?.onComplete?.invoke(SphereThumbnailResult(null, 0, 0, "Superseded by newer capture request"))
    }

    fun rotateAndZoom(dxPx: Float, dyPx: Float, zoomFactor: Float) {
        updateViewerState { cur ->
            val yawDelta = dxPx * 0.35f
            val pitchDelta = dyPx * 0.35f
            val nextMat = if (yawDelta != 0f || pitchDelta != 0f) {
                val delta = FloatArray(16)
                Matrix.setIdentityM(delta, 0)
                Matrix.rotateM(delta, 0, yawDelta, 0f, 1f, 0f)
                Matrix.rotateM(delta, 0, pitchDelta, 1f, 0f, 0f)
                val combined = FloatArray(16)
                Matrix.multiplyMM(combined, 0, delta, 0, cur.rotationMatrix, 0)
                orthonormalizeRotation(combined)
                combined
            } else {
                cur.rotationMatrix
            }
            cur.copy(
                rotationMatrix = nextMat,
                distance = (cur.distance / zoomFactor.coerceIn(0.6f, 1.6f)).coerceIn(1.1f, 12.0f)
            )
        }
    }

    fun resetOrbit() {
        updateViewerState { cur ->
            cur.copy(
                rotationMatrix = initialRotationMatrix(),
                distance = 3.2f
            )
        }
    }

    fun submitMapBitmap(type: PbrMapType, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            retainedMaps[type] = bitmap
            pendingMaps[type] = bitmap
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.08f, 0.09f, 0.11f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        program = GlShaderUtils.linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)

        PbrMapType.entries.forEach { type ->
            val texId = GlShaderUtils.createTexture2D()
            mapTexIds[type] = texId
            val retained = retainedMaps[type]?.takeIf { !it.isRecycled }
            if (retained != null) {
                val spec = GlShaderUtils.uploadBitmapPreservingAspect(texId, retained, maxTextureDim = 512)
                mapUploadSpecs[type] = spec
                onPreviewTextureUploaded(type, spec.contentWidth, spec.contentHeight)
            } else {
                val defaultBmp = createDefaultBitmapFor(type)
                val spec = GlShaderUtils.uploadBitmapPreservingAspect(texId, defaultBmp, maxTextureDim = 64)
                mapUploadSpecs[type] = spec
                onPreviewTextureUploaded(type, spec.contentWidth, spec.contentHeight)
                defaultBmp.recycle()
            }
        }

        PreviewGeometry.entries.forEach { geo ->
            val data = PbrMeshBuilder.build(geo)
            meshBuffers[geo] = Triple(
                GlShaderUtils.floatBufferOf(data.vertices),
                GlShaderUtils.shortBufferOf(data.indices),
                data.indices.size
            )
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = max(1, width)
        viewportH = max(1, height)
        GLES20.glViewport(0, 0, viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        // Upload any newly generated maps safely on GL thread without stretching non-square buffers
        PbrMapType.entries.forEach { type ->
            pendingMaps.remove(type)?.let { bmp ->
                val texId = mapTexIds[type] ?: return@let
                if (!bmp.isRecycled) {
                    val spec = GlShaderUtils.uploadBitmapPreservingAspect(texId, bmp, maxTextureDim = 512)
                    mapUploadSpecs[type] = spec
                    onPreviewTextureUploaded(type, spec.contentWidth, spec.contentHeight)
                }
            }
        }

        val state = viewerState.get()

        // Render visible live preview pass
        GLES20.glClearColor(0.08f, 0.09f, 0.11f, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        renderGeometryPass(
            state = state,
            geometry = state.geometry,
            aspect = viewportW.toFloat() / viewportH.toFloat(),
            eyeDistance = state.distance.coerceIn(1.1f, 12.0f),
            projection = state.projection
        )

        // Execute requested off-screen transparent sphere thumbnail capture without disturbing visible surface
        pendingThumbCapture.getAndSet(null)?.let { req ->
            val result = captureOffscreenSphereThumbnail(req.targetSize, state)
            runCatching { req.onComplete(result) }
        }
    }

    private fun renderGeometryPass(
        state: ViewerState,
        geometry: PreviewGeometry,
        aspect: Float,
        eyeDistance: Float,
        projection: PbrProjectionMode
    ) {
        val mesh = meshBuffers[geometry] ?: return

        System.arraycopy(state.rotationMatrix, 0, modelMatrix, 0, 16)
        Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, eyeDistance, 0f, 0f, 0f, 0f, 1f, 0f)

        when (projection) {
            PbrProjectionMode.PERSPECTIVE -> Matrix.perspectiveM(
                projMatrix, 0, state.fovDegrees.coerceIn(25f, 85f), aspect, 0.1f, 40f
            )
            PbrProjectionMode.ORTHOGRAPHIC -> {
                val halfHeight = (eyeDistance * 0.42f).coerceIn(0.55f, 5.0f)
                val halfWidth = halfHeight * aspect
                Matrix.orthoM(projMatrix, 0, -halfWidth, halfWidth, -halfHeight, halfHeight, 0.1f, 40f)
            }
        }

        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, mvMatrix, 0)

        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uModel"), 1, false, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMvp"), 1, false, mvpMatrix, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uCameraPos"), 0f, 0f, eyeDistance)
        val reliefActive = state.reliefEnabled && state.heightScale > 0.0005f
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uReliefEnabled"), if (reliefActive) 1.0f else 0.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uHeightScale"), if (reliefActive) state.heightScale else 0.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uHeightMidpoint"), state.heightMidpoint.coerceIn(0.1f, 0.9f))
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uReliefQuality"), state.reliefQuality.shaderIndex)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uUvTiling"), state.uvTiling.coerceIn(1f, 6f))

        bindMapUnit(PbrMapType.ALBEDO, 0, "uAlbedoMap", "uAlbedoUvXform")
        bindMapUnit(PbrMapType.NORMAL, 1, "uNormalMap", "uNormalUvXform")
        bindMapUnit(PbrMapType.DISPLACEMENT, 2, "uHeightMap", "uHeightUvXform")
        bindMapUnit(PbrMapType.ROUGHNESS, 3, "uRoughnessMap", "uRoughnessUvXform")
        bindMapUnit(PbrMapType.METALLIC, 4, "uMetallicMap", "uMetallicUvXform")

        if (geometry == PreviewGeometry.PLANE) {
            GLES20.glDisable(GLES20.GL_CULL_FACE)
        } else {
            GLES20.glEnable(GLES20.GL_CULL_FACE)
        }

        val vBuf = mesh.first
        val iBuf = mesh.second
        val count = mesh.third

        val posLoc = GLES20.glGetAttribLocation(program, "aPosition")
        val normLoc = GLES20.glGetAttribLocation(program, "aNormal")
        val uvLoc = GLES20.glGetAttribLocation(program, "aUv")
        val tanLoc = GLES20.glGetAttribLocation(program, "aTangent")
        val bitanLoc = GLES20.glGetAttribLocation(program, "aBitangent")

        val stride = PbrMeshBuilder.STRIDE_BYTES
        vBuf.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, stride, vBuf)

        vBuf.position(3)
        GLES20.glEnableVertexAttribArray(normLoc)
        GLES20.glVertexAttribPointer(normLoc, 3, GLES20.GL_FLOAT, false, stride, vBuf)

        vBuf.position(6)
        GLES20.glEnableVertexAttribArray(uvLoc)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, stride, vBuf)

        vBuf.position(8)
        GLES20.glEnableVertexAttribArray(tanLoc)
        GLES20.glVertexAttribPointer(tanLoc, 3, GLES20.GL_FLOAT, false, stride, vBuf)

        vBuf.position(11)
        GLES20.glEnableVertexAttribArray(bitanLoc)
        GLES20.glVertexAttribPointer(bitanLoc, 3, GLES20.GL_FLOAT, false, stride, vBuf)

        iBuf.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, iBuf)
    }

    private fun captureOffscreenSphereThumbnail(requestedSize: Int, state: ViewerState): SphereThumbnailResult {
        val prevFbo = IntArray(1)
        val prevViewport = IntArray(4)
        val prevClearColor = FloatArray(4)
        val prevActiveTex = IntArray(1)
        val prevDepthEnabled = GLES20.glIsEnabled(GLES20.GL_DEPTH_TEST)
        val prevCullEnabled = GLES20.glIsEnabled(GLES20.GL_CULL_FACE)
        val prevBlendEnabled = GLES20.glIsEnabled(GLES20.GL_BLEND)

        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, prevFbo, 0)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, prevViewport, 0)
        GLES20.glGetFloatv(GLES20.GL_COLOR_CLEAR_VALUE, prevClearColor, 0)
        GLES20.glGetIntegerv(GLES20.GL_ACTIVE_TEXTURE, prevActiveTex, 0)

        val maxTex = IntArray(1)
        val maxRb = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)
        GLES20.glGetIntegerv(GLES20.GL_MAX_RENDERBUFFER_SIZE, maxRb, 0)
        val capSize = min(
            requestedSize.coerceIn(128, 1024),
            min(maxTex[0].coerceAtLeast(128), maxRb[0].coerceAtLeast(128))
        )

        val fboIds = IntArray(1)
        val texIds = IntArray(1)
        val rbIds = IntArray(1)
        var tempBitmap: Bitmap? = null

        return try {
            GLES20.glGenFramebuffers(1, fboIds, 0)
            GLES20.glGenTextures(1, texIds, 0)
            GLES20.glGenRenderbuffers(1, rbIds, 0)

            val fboId = fboIds[0]
            val colorTex = texIds[0]
            val depthRb = rbIds[0]
            if (fboId == 0 || colorTex == 0 || depthRb == 0) {
                return SphereThumbnailResult(null, 0, 0, "GLES2 failed to allocate off-screen FBO resources")
            }

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTex)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, capSize, capSize, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, depthRb)
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, capSize, capSize)

            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, colorTex, 0
            )
            GLES20.glFramebufferRenderbuffer(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, depthRb
            )

            val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
            if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                return SphereThumbnailResult(null, 0, 0, "Off-screen RGBA framebuffer incomplete (status=$status)")
            }

            GLES20.glViewport(0, 0, capSize, capSize)
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glEnable(GLES20.GL_CULL_FACE)
            GLES20.glCullFace(GLES20.GL_BACK)

            // Frame 360° sphere deterministically centered with clear transparent perimeter
            renderGeometryPass(
                state = state.copy(fovDegrees = 42f),
                geometry = PreviewGeometry.SPHERE,
                aspect = 1.0f,
                eyeDistance = 2.85f,
                projection = PbrProjectionMode.PERSPECTIVE
            )
            GLES20.glFinish()

            val pixelBuffer = ByteBuffer.allocateDirect(capSize * capSize * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, capSize, capSize, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuffer)
            val rgbaBytes = ByteArray(capSize * capSize * 4)
            pixelBuffer.rewind()
            pixelBuffer.get(rgbaBytes)

            val argb = SphereThumbnailReadback.rgbaBottomUpToArgbTopDown(rgbaBytes, capSize, capSize)
            tempBitmap = Bitmap.createBitmap(argb, capSize, capSize, Bitmap.Config.ARGB_8888)
            val baos = ByteArrayOutputStream()
            tempBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            SphereThumbnailResult(baos.toByteArray(), capSize, capSize, null)
        } catch (t: Throwable) {
            SphereThumbnailResult(null, 0, 0, t.message ?: "Off-screen sphere capture failed")
        } finally {
            runCatching { tempBitmap?.recycle() }
            if (fboIds[0] != 0) GLES20.glDeleteFramebuffers(1, fboIds, 0)
            if (texIds[0] != 0) GLES20.glDeleteTextures(1, texIds, 0)
            if (rbIds[0] != 0) GLES20.glDeleteRenderbuffers(1, rbIds, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, prevFbo[0])
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, 0)
            GLES20.glViewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3])
            GLES20.glClearColor(prevClearColor[0], prevClearColor[1], prevClearColor[2], prevClearColor[3])
            if (prevDepthEnabled) GLES20.glEnable(GLES20.GL_DEPTH_TEST) else GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            if (prevCullEnabled) GLES20.glEnable(GLES20.GL_CULL_FACE) else GLES20.glDisable(GLES20.GL_CULL_FACE)
            if (prevBlendEnabled) GLES20.glEnable(GLES20.GL_BLEND) else GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glActiveTexture(prevActiveTex[0])
        }
    }

    private fun bindMapUnit(type: PbrMapType, unit: Int, uniformName: String, xformUniformName: String) {
        val texId = mapTexIds[type] ?: return
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, uniformName), unit)

        val spec = mapUploadSpecs[type]
        if (spec != null) {
            GLES20.glUniform4f(
                GLES20.glGetUniformLocation(program, xformUniformName),
                spec.uvScaleX,
                spec.uvScaleY,
                spec.uvBiasX,
                spec.uvBiasY
            )
        } else {
            GLES20.glUniform4f(GLES20.glGetUniformLocation(program, xformUniformName), 1f, 1f, 0f, 0f)
        }
    }

    private fun createDefaultBitmapFor(type: PbrMapType): Bitmap {
        val color = when (type) {
            PbrMapType.ALBEDO -> 0xFF707880.toInt()
            PbrMapType.NORMAL -> 0xFF8080FF.toInt()
            PbrMapType.DISPLACEMENT -> 0xFF808080.toInt()
            PbrMapType.ROUGHNESS -> 0xFF888888.toInt()
            PbrMapType.METALLIC -> 0xFF000000.toInt()
        }
        return Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    }

    companion object {
        private fun initialRotationMatrix(): FloatArray {
            val mat = FloatArray(16)
            Matrix.setIdentityM(mat, 0)
            Matrix.rotateM(mat, 0, 18f, 1f, 0f, 0f)
            Matrix.rotateM(mat, 0, 28f, 0f, 1f, 0f)
            return mat
        }

        private fun orthonormalizeRotation(m: FloatArray) {
            val x0 = m[0]; val x1 = m[1]; val x2 = m[2]
            val xLen = kotlin.math.sqrt(x0 * x0 + x1 * x1 + x2 * x2).coerceAtLeast(1e-5f)
            val ux0 = x0 / xLen; val ux1 = x1 / xLen; val ux2 = x2 / xLen

            val dotXY = ux0 * m[4] + ux1 * m[5] + ux2 * m[6]
            val y0 = m[4] - dotXY * ux0
            val y1 = m[5] - dotXY * ux1
            val y2 = m[6] - dotXY * ux2
            val yLen = kotlin.math.sqrt(y0 * y0 + y1 * y1 + y2 * y2).coerceAtLeast(1e-5f)
            val uy0 = y0 / yLen; val uy1 = y1 / yLen; val uy2 = y2 / yLen

            val uz0 = ux1 * uy2 - ux2 * uy1
            val uz1 = ux2 * uy0 - ux0 * uy2
            val uz2 = ux0 * uy1 - ux1 * uy0

            m[0] = ux0; m[1] = ux1; m[2] = ux2; m[3] = 0f
            m[4] = uy0; m[5] = uy1; m[6] = uy2; m[7] = 0f
            m[8] = uz0; m[9] = uz1; m[10] = uz2; m[11] = 0f
            m[12] = 0f; m[13] = 0f; m[14] = 0f; m[15] = 1f
        }

        private const val VERTEX_SHADER = """
            uniform mat4 uModel;
            uniform mat4 uMvp;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aUv;
            attribute vec3 aTangent;
            attribute vec3 aBitangent;

            varying vec3 vWorldPos;
            varying vec2 vUv;
            varying vec3 vT;
            varying vec3 vB;
            varying vec3 vN;

            void main() {
                vec4 worldPos = uModel * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vUv = aUv;
                vT = normalize((uModel * vec4(aTangent, 0.0)).xyz);
                vB = normalize((uModel * vec4(aBitangent, 0.0)).xyz);
                vN = normalize((uModel * vec4(aNormal, 0.0)).xyz);
                gl_Position = uMvp * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            uniform sampler2D uAlbedoMap;
            uniform sampler2D uNormalMap;
            uniform sampler2D uHeightMap;
            uniform sampler2D uRoughnessMap;
            uniform sampler2D uMetallicMap;

            uniform vec4 uAlbedoUvXform;
            uniform vec4 uNormalUvXform;
            uniform vec4 uHeightUvXform;
            uniform vec4 uRoughnessUvXform;
            uniform vec4 uMetallicUvXform;

            uniform vec3 uCameraPos;
            uniform float uReliefEnabled;
            uniform float uHeightScale;
            uniform float uHeightMidpoint;
            uniform float uReliefQuality;
            uniform float uUvTiling;

            varying vec3 vWorldPos;
            varying vec2 vUv;
            varying vec3 vT;
            varying vec3 vB;
            varying vec3 vN;

            const float PI = 3.14159265;

            vec4 samplePeriodicMap(sampler2D tex, vec2 tiledUv, vec4 xform) {
                vec2 wrapped = fract(tiledUv) * xform.xy + xform.zw;
                return texture2D(tex, wrapped);
            }

            vec2 parallaxOcclusionMap(vec2 uv, vec3 viewDirTangent) {
                if (uReliefEnabled < 0.5 || uHeightScale <= 0.0005) {
                    return fract(uv);
                }
                float ndotv = clamp(viewDirTangent.z, 0.0, 1.0);
                float minLayers = (uReliefQuality > 1.5) ? 16.0 : ((uReliefQuality > 0.5) ? 10.0 : 6.0);
                float maxLayers = (uReliefQuality > 1.5) ? 32.0 : ((uReliefQuality > 0.5) ? 20.0 : 12.0);
                float numLayers = floor(mix(maxLayers, minLayers, ndotv) + 0.5);
                float layerDepth = 1.0 / max(1.0, numLayers);

                float horizonAtten = smoothstep(0.06, 0.42, ndotv);
                vec2 viewDirProj = viewDirTangent.xy / max(0.28, ndotv + 0.32);
                vec2 p = clamp(viewDirProj * uHeightScale * horizonAtten, vec2(-0.22), vec2(0.22));
                vec2 deltaUv = p / numLayers;

                float midShift = clamp(uHeightMidpoint, 0.1, 0.9);
                vec2 currentUv = uv + p * (1.0 - midShift);
                float currentLayerDepth = 0.0;
                float currentDepth = 1.0 - samplePeriodicMap(uHeightMap, currentUv, uHeightUvXform).r;

                for (int i = 0; i < 32; i++) {
                    if (float(i) >= numLayers || currentLayerDepth >= currentDepth) break;
                    currentUv -= deltaUv;
                    currentDepth = 1.0 - samplePeriodicMap(uHeightMap, currentUv, uHeightUvXform).r;
                    currentLayerDepth += layerDepth;
                }
                vec2 prevUv = currentUv + deltaUv;
                float afterDepth = currentDepth - currentLayerDepth;
                float beforeDepth = (1.0 - samplePeriodicMap(uHeightMap, prevUv, uHeightUvXform).r) - (currentLayerDepth - layerDepth);
                float denom = afterDepth - beforeDepth;
                float weight = (abs(denom) > 0.0001) ? clamp(afterDepth / denom, 0.0, 1.0) : 0.0;
                return fract(mix(currentUv, prevUv, weight));
            }

            float distributionGGX(vec3 N, vec3 H, float roughness) {
                float a = roughness * roughness;
                float a2 = a * a;
                float NdotH = max(dot(N, H), 0.0);
                float NdotH2 = NdotH * NdotH;
                float denom = (NdotH2 * (a2 - 1.0) + 1.0);
                return a2 / max(0.0001, PI * denom * denom);
            }

            float geometrySchlickGGX(float NdotV, float roughness) {
                float r = roughness + 1.0;
                float k = (r * r) / 8.0;
                return NdotV / max(0.0001, NdotV * (1.0 - k) + k);
            }

            float geometrySmith(vec3 N, vec3 V, vec3 L, float roughness) {
                return geometrySchlickGGX(max(dot(N, V), 0.0), roughness) *
                       geometrySchlickGGX(max(dot(N, L), 0.0), roughness);
            }

            vec3 fresnelSchlick(float cosTheta, vec3 F0) {
                return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
            }

            vec3 studioEnvironment(vec3 dir, float roughness) {
                float y = dir.y * 0.5 + 0.5;
                vec3 ground = vec3(0.08, 0.09, 0.11);
                vec3 horizon = vec3(0.32, 0.36, 0.42);
                vec3 sky = vec3(0.75, 0.82, 0.92);
                vec3 env = mix(ground, horizon, smoothstep(0.0, 0.5, y));
                env = mix(env, sky, smoothstep(0.5, 1.0, y));
                float softbox1 = pow(max(dot(dir, normalize(vec3(0.6, 0.7, 0.4))), 0.0), mix(36.0, 2.0, roughness));
                float softbox2 = pow(max(dot(dir, normalize(vec3(-0.7, 0.3, 0.5))), 0.0), mix(24.0, 2.0, roughness));
                return env + vec3(1.1, 1.06, 1.0) * softbox1 * 0.95 + vec3(0.55, 0.78, 0.95) * softbox2 * 0.6;
            }

            vec3 evalDirectionalLight(vec3 L, vec3 radiance, vec3 N, vec3 V, vec3 albedo, float roughness, float metallic, vec3 F0) {
                vec3 H = normalize(V + L);
                float NDF = distributionGGX(N, H, roughness);
                float G = geometrySmith(N, V, L, roughness);
                vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);
                vec3 numerator = NDF * G * F;
                float denominator = 4.0 * max(dot(N, V), 0.0) * max(dot(N, L), 0.0) + 0.0001;
                vec3 specular = numerator / denominator;
                vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
                float NdotL = max(dot(N, L), 0.0);
                return (kD * albedo / PI + specular) * radiance * NdotL;
            }

            void main() {
                vec3 T = normalize(vT);
                vec3 B = normalize(vB);
                vec3 Ng = normalize(vN);
                vec3 V = normalize(uCameraPos - vWorldPos);
                vec3 viewTangent = normalize(vec3(dot(V, T), dot(V, B), dot(V, Ng)));

                vec2 uv = parallaxOcclusionMap(vUv * uUvTiling, viewTangent);

                vec3 albedoSrgb = samplePeriodicMap(uAlbedoMap, uv, uAlbedoUvXform).rgb;
                vec3 albedo = pow(albedoSrgb, vec3(2.2));
                vec3 tangentNormal = samplePeriodicMap(uNormalMap, uv, uNormalUvXform).xyz * 2.0 - 1.0;
                vec3 N = normalize(T * tangentNormal.x + B * tangentNormal.y + Ng * tangentNormal.z);

                float roughness = clamp(samplePeriodicMap(uRoughnessMap, uv, uRoughnessUvXform).r, 0.04, 1.0);
                float metallic = clamp(samplePeriodicMap(uMetallicMap, uv, uMetallicUvXform).r, 0.0, 1.0);
                float ao = mix(0.65, 1.0, samplePeriodicMap(uHeightMap, uv, uHeightUvXform).r);

                vec3 F0 = mix(vec3(0.04), albedo, metallic);

                vec3 Lo = vec3(0.0);
                Lo += evalDirectionalLight(normalize(vec3(1.8, 2.2, 2.0)), vec3(2.6, 2.52, 2.4), N, V, albedo, roughness, metallic, F0);
                Lo += evalDirectionalLight(normalize(vec3(-2.0, 0.8, 1.4)), vec3(0.85, 1.05, 1.3), N, V, albedo, roughness, metallic, F0);
                Lo += evalDirectionalLight(normalize(vec3(0.2, -1.6, 1.5)), vec3(0.45, 0.42, 0.38), N, V, albedo, roughness, metallic, F0);

                vec3 R = reflect(-V, N);
                vec3 F = fresnelSchlick(max(dot(N, V), 0.0), F0);
                vec3 kD = (1.0 - F) * (1.0 - metallic);
                vec3 diffuseIbl = studioEnvironment(N, 0.95) * albedo * kD;
                vec3 specIbl = studioEnvironment(R, roughness) * F * mix(1.0, 0.25, roughness);
                vec3 ambient = (diffuseIbl + specIbl) * 0.55 * ao;

                vec3 color = ambient + Lo;
                color = color / (color + vec3(1.0));
                color = pow(color, vec3(1.0 / 2.2));
                gl_FragColor = vec4(color, 1.0);
            }
        """
    }
}
