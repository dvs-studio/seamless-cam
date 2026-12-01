package com.seamlesstexture.studio.gl

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.EditTilePreviewSettings
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.model.SeamlessParams
import com.seamlesstexture.studio.model.TilePreviewBackground
import com.seamlesstexture.studio.model.TransformFillPolicy
import com.seamlesstexture.studio.processing.core.ImageTransformEngine
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * OpenGL ES 2.0 renderer powering:
 * - Live CameraX 3x3 tiled GLSL estimate preview
 * - Static/frozen image inspection across 3x3..13x13 repetitions
 * - Authoritative post-crop CPU SeamlessProcessor Edit preview via bypassSeamless=true + optional raw Before texture
 * - Aspect-preserving GLES2 uploads with periodic gutters
 */
class SeamlessPreviewRenderer(
    private val onSurfaceTextureReady: (SurfaceTexture) -> Unit = {},
    private val onViewportSizeChanged: (Int, Int) -> Unit = { _, _ -> }
) : GLSurfaceView.Renderer {

    data class RenderConfig(
        val useLiveCamera: Boolean = true,
        val bypassSeamless: Boolean = false,
        val cropSpec: CropSpec = CropSpec(),
        val seamlessParams: SeamlessParams = SeamlessParams(),
        val pauseInspect: PauseInspectState = PauseInspectState(),
        val surroundingOpacity: Float = 0.62f,
        val showTileBoundaries: Boolean = true,
        val borderWidthPx: Float = 1.5f,
        val borderOpacity: Float = 0.55f,
        val mirrorX: Boolean = false,
        val mirrorY: Boolean = false,
        val transformSpec: ImageTransformSpec = ImageTransformSpec(),
        val beforeAfterSplit: Float = 1.0f,
        val sourceAspectRatio: Float = 1.0f,
        val editTilePreview: EditTilePreviewSettings = EditTilePreviewSettings(),
        val enforceEditAxisBounds: Boolean = false
    )

    private val configRef = AtomicReference(RenderConfig())
    private val pendingStaticBitmap = AtomicReference<Bitmap?>(null)
    private val retainedStaticBitmap = AtomicReference<Bitmap?>(null)
    private val pendingBeforeBitmap = AtomicReference<Bitmap?>(null)
    private val retainedBeforeBitmap = AtomicReference<Bitmap?>(null)
    private val hasBeforeBitmap = AtomicBoolean(false)

    private val frameAvailable = AtomicBoolean(false)
    private val captureFrozenSnapshotRequested = AtomicBoolean(false)

    private var cameraProgram = 0
    private var staticProgram = 0
    private var cameraTexId = 0
    private var staticTexId = 0
    private var staticBeforeTexId = 0
    private var frozenFboId = 0
    private var frozenFboTexId = 0
    private var hasFrozenFboFrame = false

    private var staticUploadSpec = GlTextureUploadSpec(512, 512, 512, 512, 0, 1f, 1f, 0f, 0f)
    private var beforeUploadSpec = GlTextureUploadSpec(512, 512, 512, 512, 0, 1f, 1f, 0f, 0f)

    private var surfaceTexture: SurfaceTexture? = null
    private val stMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private var viewportW = 1
    private var viewportH = 1

    private val quadVertices = GlShaderUtils.floatBufferOf(
        floatArrayOf(
            -1f, -1f, 0f, 0f,
            1f, -1f, 1f, 0f,
            -1f, 1f, 0f, 1f,
            1f, 1f, 1f, 1f
        )
    )

    fun updateConfig(config: RenderConfig) {
        val prev = configRef.getAndSet(config)
        if (!prev.pauseInspect.isCameraPaused && config.pauseInspect.isCameraPaused && config.useLiveCamera) {
            captureFrozenSnapshotRequested.set(true)
        }
        if (prev.pauseInspect.isCameraPaused && !config.pauseInspect.isCameraPaused) {
            hasFrozenFboFrame = false
        }
    }

    fun setStaticBitmap(bitmap: Bitmap?) {
        if (bitmap != null && !bitmap.isRecycled) {
            retainedStaticBitmap.set(bitmap)
            pendingStaticBitmap.set(bitmap)
        }
    }

    fun setStaticBeforeBitmap(bitmap: Bitmap?) {
        if (bitmap != null && !bitmap.isRecycled) {
            retainedBeforeBitmap.set(bitmap)
            pendingBeforeBitmap.set(bitmap)
            hasBeforeBitmap.set(true)
        } else {
            retainedBeforeBitmap.set(null)
            pendingBeforeBitmap.set(null)
            hasBeforeBitmap.set(false)
        }
    }

    fun notifyCameraFrameAvailable() {
        frameAvailable.set(true)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.07f, 0.08f, 0.09f, 1.0f)

        cameraProgram = GlShaderUtils.linkProgram(VERTEX_SHADER, buildFragmentShader(isExternalCamera = true))
        staticProgram = GlShaderUtils.linkProgram(VERTEX_SHADER, buildFragmentShader(isExternalCamera = false))

        val extIds = IntArray(1)
        GLES20.glGenTextures(1, extIds, 0)
        cameraTexId = extIds[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        staticTexId = GlShaderUtils.createTexture2D()
        staticBeforeTexId = GlShaderUtils.createTexture2D()
        createFrozenSnapshotTarget(1024)

        retainedStaticBitmap.get()?.takeIf { !it.isRecycled }?.let { pendingStaticBitmap.set(it) }
        retainedBeforeBitmap.get()?.takeIf { !it.isRecycled }?.let {
            pendingBeforeBitmap.set(it)
            hasBeforeBitmap.set(true)
        }

        val st = SurfaceTexture(cameraTexId)
        st.setOnFrameAvailableListener {
            frameAvailable.set(true)
        }
        surfaceTexture = st
        onSurfaceTextureReady(st)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = max(1, width)
        viewportH = max(1, height)
        GLES20.glViewport(0, 0, viewportW, viewportH)
        onViewportSizeChanged(viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        val cfg = configRef.get()

        pendingStaticBitmap.getAndSet(null)?.let { bmp ->
            if (!bmp.isRecycled) {
                staticUploadSpec = GlShaderUtils.uploadBitmapPreservingAspect(staticTexId, bmp, maxTextureDim = 1024)
            }
        }
        pendingBeforeBitmap.getAndSet(null)?.let { bmp ->
            if (!bmp.isRecycled) {
                beforeUploadSpec = GlShaderUtils.uploadBitmapPreservingAspect(staticBeforeTexId, bmp, maxTextureDim = 1024)
            }
        }

        if (cfg.useLiveCamera && !cfg.pauseInspect.isCameraPaused && frameAvailable.compareAndSet(true, false)) {
            surfaceTexture?.let { st ->
                st.updateTexImage()
                st.getTransformMatrix(stMatrix)
            }
        }

        if (cfg.useLiveCamera && cfg.pauseInspect.isCameraPaused && captureFrozenSnapshotRequested.compareAndSet(true, false)) {
            captureCameraFrameToFrozenTexture(cfg)
        }

        GLES20.glViewport(0, 0, viewportW, viewportH)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val usingFrozenFbo = cfg.useLiveCamera && cfg.pauseInspect.isCameraPaused && hasFrozenFboFrame
        val drawStatic = !cfg.useLiveCamera || usingFrozenFbo
        val program = if (drawStatic) staticProgram else cameraProgram
        val texTarget = if (drawStatic) GLES20.GL_TEXTURE_2D else GLES11Ext.GL_TEXTURE_EXTERNAL_OES
        val texId = when {
            !cfg.useLiveCamera -> staticTexId
            usingFrozenFbo -> frozenFboTexId
            else -> cameraTexId
        }

        GLES20.glUseProgram(program)
        bindQuadAttributes(program)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(texTarget, texId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTexture"), 0)

        if (drawStatic) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, staticBeforeTexId)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uBeforeTexture"), 1)
            val useBefore = if (!cfg.useLiveCamera && hasBeforeBitmap.get()) 1.0f else 0.0f
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uHasBeforeTex"), useBefore)
            GLES20.glUniform4f(
                GLES20.glGetUniformLocation(program, "uBeforeUvXform"),
                beforeUploadSpec.uvScaleX,
                beforeUploadSpec.uvScaleY,
                beforeUploadSpec.uvBiasX,
                beforeUploadSpec.uvBiasY
            )
            if (usingFrozenFbo) {
                GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uStaticUvXform"), 1f, 1f, 0f, 0f)
            } else {
                GLES20.glUniform4f(
                    GLES20.glGetUniformLocation(program, "uStaticUvXform"),
                    staticUploadSpec.uvScaleX,
                    staticUploadSpec.uvScaleY,
                    staticUploadSpec.uvBiasX,
                    staticUploadSpec.uvBiasY
                )
            }
        }

        val texMatrixLoc = GLES20.glGetUniformLocation(program, "uTexMatrix")
        if (drawStatic) {
            val identity = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
            GLES20.glUniformMatrix4fv(texMatrixLoc, 1, false, identity, 0)
        } else {
            GLES20.glUniformMatrix4fv(texMatrixLoc, 1, false, stMatrix, 0)
        }

        val flipStaticY = if (!cfg.useLiveCamera) 1.0f else 0.0f
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFlipStaticY"), flipStaticY)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uMirrorX"), if (cfg.mirrorX) 1.0f else 0.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uMirrorY"), if (cfg.mirrorY) 1.0f else 0.0f)

        val viewAspect = viewportW.toFloat() / viewportH.toFloat()
        val tileAspect = cfg.cropSpec.aspectRatio.aspectRatio
        val centralBaseFraction = 0.70f
        val tileWidthNdc: Float
        val tileHeightNdc: Float
        if (viewAspect / tileAspect > 1.0f) {
            tileHeightNdc = centralBaseFraction
            tileWidthNdc = centralBaseFraction * (tileAspect / viewAspect)
        } else {
            tileWidthNdc = centralBaseFraction
            tileHeightNdc = centralBaseFraction * (viewAspect / tileAspect)
        }

        val allowTransform = cfg.pauseInspect.isInspectionEnabled || cfg.pauseInspect.isCameraPaused
        val zoom = if (allowTransform) cfg.pauseInspect.zoom.coerceIn(0.18f, 4.0f) else 1.0f
        val panX = if (allowTransform) cfg.pauseInspect.panX else 0.0f
        val panY = if (allowTransform) cfg.pauseInspect.panY else 0.0f
        val computedMinRep = PauseInspectState.computeRequiredRepetitionCount(zoom, viewAspect, tileAspect)
        val repCount = if (allowTransform) maxOf(cfg.pauseInspect.repetitionCount, computedMinRep).toFloat() else 3.0f

        val srcAspect = if (usingFrozenFbo) cfg.sourceAspectRatio.coerceAtLeast(0.1f) else cfg.sourceAspectRatio.coerceAtLeast(0.1f)
        val cropRect = computeCropRectArray(srcAspect, cfg.cropSpec)
        GLES20.glUniform4f(
            GLES20.glGetUniformLocation(program, "uCropRect"),
            cropRect[0], cropRect[1], cropRect[2], cropRect[3]
        )

        uploadTransformUniforms(program, srcAspect, cfg.transformSpec)

        GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uTileSize"), tileWidthNdc, tileHeightNdc)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uViewportSize"), viewportW.toFloat(), viewportH.toFloat())
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uZoom"), zoom)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uPan"), panX, panY)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uRepCount"), repCount)
        GLES20.glUniform1f(
            GLES20.glGetUniformLocation(program, "uIsInspection"),
            if (cfg.pauseInspect.isInspectionEnabled || (cfg.pauseInspect.isCameraPaused && zoom < 0.99f)) 1.0f else 0.0f
        )

        val outerAlpha = if (cfg.pauseInspect.isInspectionEnabled || (cfg.pauseInspect.isCameraPaused && repCount > 3.5f)) {
            val t = ((repCount - 3f) / 4f).coerceIn(0f, 1f)
            cfg.surroundingOpacity + (1.0f - cfg.surroundingOpacity) * t
        } else {
            cfg.surroundingOpacity
        }
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uOuterOpacity"), outerAlpha)
        val effectiveBorderWidth = if (cfg.showTileBoundaries) cfg.borderWidthPx.coerceAtLeast(0f) else 0f
        GLES20.glUniform1f(
            GLES20.glGetUniformLocation(program, "uShowBorders"),
            if (effectiveBorderWidth > 0.05f) 1.0f else 0.0f
        )
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBorderWidthPx"), effectiveBorderWidth)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBorderOpacity"), cfg.borderOpacity.coerceIn(0f, 1f))

        val sp = cfg.seamlessParams.clamped()
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uCurlFreq"), sp.curlFrequency)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uCurlAmp"), sp.curlIntensity)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uNoiseAmt"), sp.noiseAmount)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uNoiseScale"), sp.noiseScale)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSeed"), ((sp.seed and 0xFFFFL).toFloat() / 65535f))
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBlendLevel"), sp.seamBlendLevel.toFloat())
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBlendWidth"), sp.blendWidth)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBlendSoftness"), sp.blendSoftness)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uCompareSplit"), cfg.beforeAfterSplit)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBypassSeamless"), if (cfg.bypassSeamless) 1.0f else 0.0f)

        val tilePreview = cfg.editTilePreview.clamped()
        val repeatX = if (!cfg.enforceEditAxisBounds) 1.0f else if (tilePreview.repeatHorizontal) 1.0f else 0.0f
        val repeatY = if (!cfg.enforceEditAxisBounds) 1.0f else if (tilePreview.repeatVertical) 1.0f else 0.0f
        val spanX = if (!cfg.enforceEditAxisBounds) {
            if (cfg.pauseInspect.isInspectionEnabled) repCount * 0.5f else 64.0f
        } else if (!tilePreview.repeatHorizontal) {
            0.5f
        } else {
            maxOf(tilePreview.tileCountX.toFloat(), if (cfg.pauseInspect.isInspectionEnabled || zoom < 0.99f) repCount else 0f) * 0.5f
        }
        val spanY = if (!cfg.enforceEditAxisBounds) {
            if (cfg.pauseInspect.isInspectionEnabled) repCount * 0.5f else 64.0f
        } else if (!tilePreview.repeatVertical) {
            0.5f
        } else {
            maxOf(tilePreview.tileCountY.toFloat(), if (cfg.pauseInspect.isInspectionEnabled || zoom < 0.99f) repCount else 0f) * 0.5f
        }
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uRepeatX"), repeatX)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uRepeatY"), repeatY)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uHalfSpan"), spanX, spanY)
        GLES20.glUniform1f(
            GLES20.glGetUniformLocation(program, "uBgMode"),
            if (cfg.enforceEditAxisBounds) tilePreview.background.shaderIndex else TilePreviewBackground.DARK.shaderIndex
        )
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uCheckerScale"), tilePreview.checkerScale)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uEnforceEditBounds"), if (cfg.enforceEditAxisBounds) 1.0f else 0.0f)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun captureCameraFrameToFrozenTexture(cfg: RenderConfig) {
        if (frozenFboId == 0 || frozenFboTexId == 0) return
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frozenFboId)
        GLES20.glViewport(0, 0, 1024, 1024)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(cameraProgram)
        bindQuadAttributes(cameraProgram)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(cameraProgram, "uTexture"), 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(cameraProgram, "uTexMatrix"), 1, false, stMatrix, 0)

        GLES20.glUniform4f(
            GLES20.glGetUniformLocation(cameraProgram, "uCropRect"),
            0f, 0f, 1f, 1f
        )
        uploadTransformUniforms(cameraProgram, cfg.sourceAspectRatio.coerceAtLeast(0.1f), ImageTransformSpec())
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uFlipStaticY"), 0.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uMirrorX"), 0.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uMirrorY"), 0.0f)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(cameraProgram, "uTileSize"), 1.0f, 1.0f)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(cameraProgram, "uViewportSize"), 1024.0f, 1024.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uZoom"), 1.0f)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(cameraProgram, "uPan"), 0.0f, 0.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uRepCount"), 1.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uIsInspection"), 1.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uOuterOpacity"), 1.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uShowBorders"), 0.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uBorderWidthPx"), 0.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uBorderOpacity"), 0.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uBypassSeamless"), 1.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uCompareSplit"), 1.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uRepeatX"), 1.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uRepeatY"), 1.0f)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(cameraProgram, "uHalfSpan"), 64.0f, 64.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uBgMode"), TilePreviewBackground.DARK.shaderIndex)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uCheckerScale"), 1.0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(cameraProgram, "uEnforceEditBounds"), 0.0f)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        hasFrozenFboFrame = true
    }

    private fun uploadTransformUniforms(
        program: Int,
        srcAspect: Float,
        transformSpec: ImageTransformSpec
    ) {
        val clamped = transformSpec.clamped()
        val safeAspect = srcAspect.coerceIn(0.1f, 10f)
        val approxW = (1000f * safeAspect).toInt().coerceAtLeast(1)
        val approxH = 1000
        val effScale = ImageTransformEngine.computeEffectiveScale(approxW, approxH, clamped)
        val rad = clamped.rotationDegrees * PI / 180.0
        val cosT = cos(rad).toFloat()
        val sinT = sin(rad).toFloat()
        val fillMode = if (clamped.fillPolicy == TransformFillPolicy.FIT_CLAMP) 1.0f else 0.0f

        GLES20.glUniform4f(
            GLES20.glGetUniformLocation(program, "uUserXform"),
            effScale, cosT, sinT, clamped.offsetX
        )
        GLES20.glUniform4f(
            GLES20.glGetUniformLocation(program, "uUserXformExtra"),
            clamped.offsetY, clamped.pivotX, clamped.pivotY, fillMode
        )
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSourceAspect"), safeAspect)
    }

    private fun createFrozenSnapshotTarget(size: Int) {
        val fbos = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        frozenFboId = fbos[0]

        frozenFboTexId = GlShaderUtils.createTexture2D()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, frozenFboTexId)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, size, size, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frozenFboId)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, frozenFboTexId, 0
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun computeCropRectArray(srcAspect: Float, cropSpec: CropSpec): FloatArray {
        val dstAspect = cropSpec.aspectRatio.aspectRatio
        val baseW: Float
        val baseH: Float
        if (srcAspect > dstAspect) {
            baseH = 1.0f
            baseW = (dstAspect / srcAspect).coerceIn(0.05f, 1.0f)
        } else {
            baseW = 1.0f
            baseH = (srcAspect / dstAspect).coerceIn(0.05f, 1.0f)
        }
        val zoom = cropSpec.zoom.coerceIn(1.0f, 8.0f)
        val w = (baseW / zoom).coerceIn(0.02f, 1.0f)
        val h = (baseH / zoom).coerceIn(0.02f, 1.0f)
        val maxOffX = max(0f, (1.0f - w) * 0.5f)
        val maxOffY = max(0f, (1.0f - h) * 0.5f)
        val cx = 0.5f + cropSpec.panX.coerceIn(-1f, 1f) * maxOffX
        val cy = 0.5f + cropSpec.panY.coerceIn(-1f, 1f) * maxOffY
        return floatArrayOf(
            (cx - w * 0.5f).coerceIn(0f, 1f - w),
            (cy - h * 0.5f).coerceIn(0f, 1f - h),
            w,
            h
        )
    }

    private fun bindQuadAttributes(program: Int) {
        val posLoc = GLES20.glGetAttribLocation(program, "aPosition")
        val uvLoc = GLES20.glGetAttribLocation(program, "aUv")
        quadVertices.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quadVertices)
        quadVertices.position(2)
        GLES20.glEnableVertexAttribArray(uvLoc)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 16, quadVertices)
    }

    fun release() {
        surfaceTexture?.release()
        surfaceTexture = null
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec2 aPosition;
            attribute vec2 aUv;
            varying vec2 vScreenUv;
            void main() {
                vScreenUv = aUv;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
        """

        private fun buildFragmentShader(isExternalCamera: Boolean): String {
            val header = if (isExternalCamera) {
                "#extension GL_OES_EGL_image_external : require\n"
            } else {
                ""
            }
            val samplerDecl = if (isExternalCamera) {
                "uniform samplerExternalOES uTexture;"
            } else {
                """
                uniform sampler2D uTexture;
                uniform sampler2D uBeforeTexture;
                uniform float uHasBeforeTex;
                uniform vec4 uStaticUvXform;
                uniform vec4 uBeforeUvXform;
                """.trimIndent()
            }
            val sampleExpression = if (isExternalCamera) {
                "vec4 transformed = uTexMatrix * vec4(srcUv.x, srcUv.y, 0.0, 1.0);"
            } else {
                """
                float texY = (uFlipStaticY > 0.5) ? (1.0 - srcUv.y) : srcUv.y;
                vec2 packedUv = vec2(srcUv.x, texY) * uStaticUvXform.xy + uStaticUvXform.zw;
                vec4 transformed = uTexMatrix * vec4(packedUv.x, packedUv.y, 0.0, 1.0);
                """.trimIndent()
            }
            val rawSampleFn = if (isExternalCamera) {
                "vec4 sampleRawBefore(vec2 tileUv) { return sampleCropped(tileUv); }"
            } else {
                """
                vec4 sampleRawBefore(vec2 tileUv) {
                    if (uHasBeforeTex < 0.5) return sampleCropped(tileUv);
                    vec2 clampedUv = clamp(fract(tileUv), 0.0, 0.9999);
                    if (uMirrorX > 0.5) clampedUv.x = 1.0 - clampedUv.x;
                    if (uMirrorY > 0.5) clampedUv.y = 1.0 - clampedUv.y;
                    vec2 srcUv = uCropRect.xy + clampedUv * uCropRect.zw;
                    float texY = (uFlipStaticY > 0.5) ? (1.0 - srcUv.y) : srcUv.y;
                    vec2 packedUv = vec2(srcUv.x, texY) * uBeforeUvXform.xy + uBeforeUvXform.zw;
                    return texture2D(uBeforeTexture, packedUv);
                }
                """.trimIndent()
            }

            return """
                $header
                #ifdef GL_FRAGMENT_PRECISION_HIGH
                precision highp float;
                #else
                precision mediump float;
                #endif

                varying vec2 vScreenUv;
                $samplerDecl
                uniform mat4 uTexMatrix;
                uniform float uFlipStaticY;
                uniform float uMirrorX;
                uniform float uMirrorY;
                uniform vec4 uCropRect;
                uniform vec4 uUserXform;
                uniform vec4 uUserXformExtra;
                uniform float uSourceAspect;
                uniform vec2 uTileSize;
                uniform vec2 uViewportSize;
                uniform float uZoom;
                uniform vec2 uPan;
                uniform float uRepCount;
                uniform float uIsInspection;
                uniform float uOuterOpacity;
                uniform float uShowBorders;
                uniform float uBorderWidthPx;
                uniform float uBorderOpacity;

                uniform float uCurlFreq;
                uniform float uCurlAmp;
                uniform float uNoiseAmt;
                uniform float uNoiseScale;
                uniform float uSeed;
                uniform float uBlendLevel;
                uniform float uBlendWidth;
                uniform float uBlendSoftness;
                uniform float uCompareSplit;
                uniform float uBypassSeamless;
                uniform float uRepeatX;
                uniform float uRepeatY;
                uniform vec2 uHalfSpan;
                uniform float uBgMode;
                uniform float uCheckerScale;
                uniform float uEnforceEditBounds;

                float hash21(vec2 p, float seed) {
                    vec3 p3 = fract(vec3(p.xyx) * 0.1031 + seed * 0.37);
                    p3 += dot(p3, p3.yzx + 33.33);
                    return fract((p3.x + p3.y) * p3.z);
                }

                float periodicNoise(vec2 uv, float scale, float seed) {
                    float period = max(2.0, floor(scale + 0.5));
                    vec2 p = fract(uv) * period;
                    vec2 i = floor(p);
                    vec2 f = fract(p);
                    vec2 u = f * f * (3.0 - 2.0 * f);
                    vec2 i0 = mod(i, period);
                    vec2 i1 = mod(i + 1.0, period);
                    float a = hash21(i0, seed);
                    float b = hash21(vec2(i1.x, i0.y), seed);
                    float c = hash21(vec2(i0.x, i1.y), seed);
                    float d = hash21(i1, seed);
                    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
                }

                vec2 applyUserTransformInv(vec2 canvasUvGl) {
                    vec2 cpuUv = vec2(canvasUvGl.x, 1.0 - canvasUvGl.y);
                    float effScale = max(0.05, uUserXform.x);
                    float cosT = uUserXform.y;
                    float sinT = uUserXform.z;
                    float offX = uUserXform.w;
                    float offY = uUserXformExtra.x;
                    float pivX = uUserXformExtra.y;
                    float pivY = uUserXformExtra.z;
                    float fillMode = uUserXformExtra.w;

                    float dx = (cpuUv.x - pivX - offX) * max(0.001, uSourceAspect);
                    float dy = (cpuUv.y - pivY - offY);

                    float srcDx = (dx * cosT + dy * sinT) / effScale;
                    float srcDy = (-dx * sinT + dy * cosT) / effScale;

                    vec2 rawCpu = vec2(pivX + (srcDx / max(0.001, uSourceAspect)), pivY + srcDy);
                    vec2 resolvedCpu;
                    if (fillMode > 0.5) {
                        resolvedCpu = clamp(rawCpu, 0.0, 1.0);
                    } else {
                        vec2 m = mod(rawCpu, 2.0);
                        resolvedCpu = mix(m, 2.0 - m, step(1.0, m));
                    }
                    return vec2(resolvedCpu.x, 1.0 - resolvedCpu.y);
                }

                vec4 sampleCropped(vec2 tileUv) {
                    vec2 croppedUv = fract(tileUv);
                    vec2 xformedUv = uCropRect.xy + croppedUv * uCropRect.zw;
                    vec2 srcUv = applyUserTransformInv(xformedUv);
                    if (uMirrorX > 0.5) srcUv.x = 1.0 - srcUv.x;
                    if (uMirrorY > 0.5) srcUv.y = 1.0 - srcUv.y;
                    $sampleExpression
                    return texture2D(uTexture, transformed.xy);
                }

                $rawSampleFn

                vec4 evalSeamless(vec2 uv) {
                    if (uBypassSeamless > 0.5) {
                        return sampleCropped(uv);
                    }
                    float freq = max(1.0, floor(uCurlFreq + 0.5));
                    float twoPi = 6.2831853;
                    float phaseA = uSeed * twoPi;
                    float phaseB = fract(uSeed * 1.73 + 0.21) * twoPi;

                    float curlAmp = uCurlAmp * 0.08;
                    float cu = curlAmp * (sin(twoPi * freq * uv.y + phaseA) * 0.65 + cos(twoPi * (freq + 1.0) * uv.y - phaseB + twoPi * uv.x) * 0.35);
                    float cv = curlAmp * (cos(twoPi * freq * uv.x + phaseB) * 0.65 + sin(twoPi * (freq + 1.0) * uv.x + phaseA - twoPi * uv.y) * 0.35);

                    float nAmp = uNoiseAmt * 0.07;
                    float nu = (periodicNoise(uv, uNoiseScale, uSeed + 0.13) - 0.5) * 2.0 * nAmp;
                    float nv = (periodicNoise(uv, uNoiseScale, uSeed + 0.47) - 0.5) * 2.0 * nAmp;

                    vec2 warped = fract(uv + vec2(cu + nu, cv + nv));
                    vec4 baseCol = sampleCropped(warped);

                    if (uBlendLevel < 0.5) {
                        return baseCol;
                    }

                    float levelNorm = clamp(uBlendLevel / 5.0, 0.0, 1.0);
                    float bw = clamp(uBlendWidth * mix(0.45, 1.35, levelNorm), 0.02, 0.48);

                    float strength = clamp(mix(0.45, 1.0, (uBlendLevel - 1.0) / 2.0), 0.45, 1.0);
                    float edgeTarget = (strength >= 0.75) ? 0.5 : 0.5 * (strength / 0.75);
                    float falloffExp = mix(2.2, 0.85, clamp(uBlendSoftness, 0.05, 1.0));

                    float distX = min(warped.x, 1.0 - warped.x);
                    float distY = min(warped.y, 1.0 - warped.y);
                    float tx = smoothstep(bw, 0.0, distX);
                    float ty = smoothstep(bw, 0.0, distY);
                    float wx = pow(tx, falloffExp) * edgeTarget;
                    float wy = pow(ty, falloffExp) * edgeTarget;

                    vec4 oppX = sampleCropped(vec2(1.0 - warped.x, warped.y));
                    vec4 blendedX = mix(baseCol, oppX, wx);
                    vec4 oppY = mix(
                        sampleCropped(vec2(warped.x, 1.0 - warped.y)),
                        sampleCropped(vec2(1.0 - warped.x, 1.0 - warped.y)),
                        wx
                    );
                    vec4 blendedXY = mix(blendedX, oppY, wy);

                    if (uBlendLevel >= 2.5) {
                        vec2 eps = vec2(bw * 0.18, 0.0);
                        vec4 avgNeighbor = (
                            sampleCropped(warped + eps.xy) +
                            sampleCropped(warped - eps.xy) +
                            sampleCropped(warped + eps.yx) +
                            sampleCropped(warped - eps.yx)
                        ) * 0.25;
                        float edgeMask = max(tx, ty);
                        blendedXY = mix(blendedXY, avgNeighbor, edgeMask * (levelNorm - 0.4) * 0.35);
                    }
                    return blendedXY;
                }

                vec3 evalPreviewBackground(vec2 fragCoordPx) {
                    if (uBgMode < 0.5) {
                        float cellSize = max(6.0, 16.0 * clamp(uCheckerScale, 0.4, 3.0));
                        vec2 cid = floor(fragCoordPx / cellSize);
                        float parity = mod(cid.x + cid.y, 2.0);
                        return (parity < 0.5) ? vec3(0.145, 0.165, 0.195) : vec3(0.245, 0.275, 0.320);
                    } else if (uBgMode < 1.5) {
                        return vec3(0.45, 0.45, 0.45);
                    } else if (uBgMode < 2.5) {
                        return vec3(0.07, 0.08, 0.095);
                    } else {
                        return vec3(0.88, 0.89, 0.91);
                    }
                }

                void main() {
                    vec2 centered = vScreenUv - 0.5;
                    vec2 tileCoord = (centered / (uTileSize * uZoom)) - uPan + 0.5;
                    vec2 distFromCenter = abs(tileCoord - 0.5);
                    vec3 bgRgb = evalPreviewBackground(gl_FragCoord.xy);

                    if (uEnforceEditBounds > 0.5) {
                        bool outX = (uRepeatX < 0.5) ? (tileCoord.x < 0.0 || tileCoord.x >= 1.0) : (distFromCenter.x > uHalfSpan.x);
                        bool outY = (uRepeatY < 0.5) ? (tileCoord.y < 0.0 || tileCoord.y >= 1.0) : (distFromCenter.y > uHalfSpan.y);
                        if (outX || outY) {
                            gl_FragColor = vec4(bgRgb, 1.0);
                            return;
                        }
                    } else if (uIsInspection > 0.5) {
                        float halfSpan = uRepCount * 0.5;
                        if (distFromCenter.x > halfSpan || distFromCenter.y > halfSpan) {
                            gl_FragColor = vec4(0.055, 0.062, 0.075, 1.0);
                            return;
                        }
                    }

                    vec2 cell = floor(tileCoord);
                    vec2 localUv = fract(tileCoord);

                    vec4 processed = evalSeamless(localUv);
                    vec4 raw = sampleRawBefore(localUv);
                    vec4 col = (vScreenUv.x <= uCompareSplit) ? processed : raw;

                    float isCenterTile = (abs(cell.x) < 0.1 && abs(cell.y) < 0.1) ? 1.0 : 0.0;
                    float tileOpacity = mix(uOuterOpacity, 1.0, isCenterTile);
                    float srcAlpha = (uEnforceEditBounds > 0.5) ? clamp(col.a, 0.0, 1.0) : 1.0;
                    float effectiveAlpha = srcAlpha * tileOpacity;
                    vec3 finalRgb = mix(bgRgb, col.rgb, effectiveAlpha);

                    if ((uShowBorders > 0.5 && uBorderWidthPx > 0.05) || (uEnforceEditBounds > 0.5 && isCenterTile > 0.5)) {
                        float bwPx = (uBorderWidthPx > 0.05) ? uBorderWidthPx : 1.5;
                        vec2 tileSizePx = uTileSize * uZoom * uViewportSize;
                        vec2 distPx = min(localUv, 1.0 - localUv) * tileSizePx;
                        float edgeDistPx = min(distPx.x, distPx.y);
                        if (edgeDistPx < bwPx) {
                            float aa = 1.0 - smoothstep(max(0.0, bwPx - 1.0), bwPx, edgeDistPx);
                            vec3 borderColor = (isCenterTile > 0.5) ? vec3(0.22, 0.74, 0.97) : vec3(0.38, 0.43, 0.50);
                            float bBaseOpacity = (uShowBorders > 0.5 && uBorderWidthPx > 0.05) ? uBorderOpacity : 0.65;
                            float bAlpha = bBaseOpacity * aa * ((isCenterTile > 0.5) ? 1.0 : 0.75);
                            finalRgb = mix(finalRgb, borderColor, clamp(bAlpha, 0.0, 1.0));
                        }
                    }

                    gl_FragColor = vec4(finalRgb, 1.0);
                }
            """.trimIndent()
        }
    }
}
