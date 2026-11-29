package com.seamlesstexture.studio.camera

import android.content.Context
import android.graphics.SurfaceTexture
import android.util.Size
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.seamlesstexture.studio.model.CaptureQuality
import com.seamlesstexture.studio.model.FlashPreference
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Manages CameraX Preview (streaming into an OpenGL ES 2.0 SurfaceTexture) and full-resolution ImageCapture.
 */
class CameraXManager(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var previewSurface: Surface? = null
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    var hasFlashUnit: Boolean = false
        private set

    fun bindToLifecycle(
        lifecycleOwner: LifecycleOwner,
        surfaceTexture: SurfaceTexture,
        quality: CaptureQuality,
        flashPreference: FlashPreference,
        onPreviewSizeKnown: (Int, Int) -> Unit,
        onError: (String) -> Unit
    ) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider
                provider.unbindAll()

                val previewResolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 960),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(previewResolution)
                    .build()

                preview.setSurfaceProvider(ContextCompat.getMainExecutor(context)) { request ->
                    val res = request.resolution
                    surfaceTexture.setDefaultBufferSize(res.width, res.height)
                    previewSurface?.release()
                    val surface = Surface(surfaceTexture)
                    previewSurface = surface
                    onPreviewSizeKnown(res.width, res.height)
                    request.provideSurface(surface, cameraExecutor) {
                        // Surface released when CameraX stops using it
                    }
                }

                val captureMode = when (quality) {
                    CaptureQuality.HIGH_QUALITY -> ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    CaptureQuality.BALANCED -> ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                }

                val captureSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .build()

                val capture = ImageCapture.Builder()
                    .setCaptureMode(captureMode)
                    .setResolutionSelector(captureSelector)
                    .setFlashMode(mapFlashMode(flashPreference))
                    .build()
                imageCapture = capture

                val cam = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    capture
                )
                camera = cam
                hasFlashUnit = cam.cameraInfo.hasFlashUnit()
            }.onFailure { err ->
                onError(err.message ?: "Unable to initialize rear camera.")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun updateFlashMode(flashPreference: FlashPreference) {
        imageCapture?.flashMode = mapFlashMode(flashPreference)
    }

    fun getCurrentZoomRatio(): Float {
        return camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1.0f
    }

    fun adjustZoomByFactor(zoomFactor: Float): Float {
        val cam = camera ?: return 1.0f
        val state = cam.cameraInfo.zoomState.value ?: return 1.0f
        val targetRatio = (state.zoomRatio * zoomFactor).coerceIn(state.minZoomRatio, state.maxZoomRatio)
        cam.cameraControl.setZoomRatio(targetRatio)
        return targetRatio
    }

    fun setLinearZoom(linearZoom: Float) {
        camera?.cameraControl?.setLinearZoom(linearZoom.coerceIn(0f, 1f))
    }

    fun resetZoom() {
        camera?.cameraControl?.setLinearZoom(0f)
    }

    fun captureFullResolution(
        outputFile: File,
        onSuccess: (File) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val capture = imageCapture
        if (capture == null) {
            onFailure("Camera capture is not ready yet.")
            return
        }
        outputFile.parentFile?.mkdirs()
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        capture.takePicture(
            outputOptions,
            cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onSuccess(outputFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    onFailure(exception.message ?: "Full-resolution capture failed.")
                }
            }
        )
    }

    fun release() {
        cameraProvider?.unbindAll()
        previewSurface?.release()
        previewSurface = null
        cameraExecutor.shutdown()
    }

    private fun mapFlashMode(pref: FlashPreference): Int = when (pref) {
        FlashPreference.OFF -> ImageCapture.FLASH_MODE_OFF
        FlashPreference.ON -> ImageCapture.FLASH_MODE_ON
        FlashPreference.AUTO -> ImageCapture.FLASH_MODE_AUTO
    }
}
