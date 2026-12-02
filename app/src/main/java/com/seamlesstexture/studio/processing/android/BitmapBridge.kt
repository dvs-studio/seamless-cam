package com.seamlesstexture.studio.processing.android

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.opengl.GLES20
import android.os.Build
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.seamlesstexture.studio.processing.core.DetectedImageFormat
import com.seamlesstexture.studio.processing.core.ImageFormatInspector
import com.seamlesstexture.studio.processing.core.PixelBuffer
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

sealed class ImageDecodeResult {
    data class Success(
        val bitmap: Bitmap,
        val format: DetectedImageFormat,
        val displayName: String,
        val originalWidth: Int,
        val originalHeight: Int
    ) : ImageDecodeResult()

    data class Failure(
        val displayName: String,
        val format: DetectedImageFormat,
        val message: String
    ) : ImageDecodeResult()
}

object BitmapBridge {

    fun toBitmap(buffer: PixelBuffer): Bitmap {
        val bmp = Bitmap.createBitmap(buffer.width, buffer.height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(buffer.pixels, 0, buffer.width, 0, 0, buffer.width, buffer.height)
        return bmp
    }

    fun fromBitmap(bitmap: Bitmap): PixelBuffer {
        val argbBitmap = if (bitmap.config != Bitmap.Config.ARGB_8888) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }
        val w = argbBitmap.width
        val h = argbBitmap.height
        val pixels = IntArray(w * h)
        argbBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        if (argbBitmap !== bitmap) {
            argbBitmap.recycle()
        }
        return PixelBuffer(w, h, pixels)
    }

    fun tryTakePersistableReadPermission(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        val fromResolver = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return fromResolver?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "imported_image"
    }

    fun inspectUriFormat(context: Context, uri: Uri): DetectedImageFormat {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val header = ByteArray(32)
        val readCount = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.read(header) } ?: 0
        }.getOrDefault(0)
        return ImageFormatInspector.detectFromHeaderAndMime(header.copyOf(readCount.coerceAtLeast(0)), mime)
    }

    fun decodeUriDetailed(
        context: Context,
        uri: Uri,
        maxLongSide: Int = 2048
    ): ImageDecodeResult {
        val name = queryDisplayName(context, uri)
        val resolver = context.contentResolver
        val providerMime = runCatching { resolver.getType(uri) }.getOrNull()
        val effectiveMaxSide = if (supports4096Export(context)) maxLongSide else maxLongSide.coerceAtMost(2048)

        // Spool URI stream ONCE to a seekable temp cache file so one-shot ContentProviders,
        // non-seekable pipes, and extensionless/misnamed files decode cleanly across ImageDecoder,
        // BitmapFactory, and ExifInterface.
        val tempFile = File.createTempFile("sts_import_", ".tmp", context.cacheDir)
        try {
            val bytesCopied = try {
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return ImageDecodeResult.Failure(name, DetectedImageFormat.UNKNOWN, "Cannot open input stream for $name.")
            } catch (se: SecurityException) {
                return ImageDecodeResult.Failure(name, DetectedImageFormat.UNKNOWN, "Read access denied for $name.")
            } catch (t: Throwable) {
                return ImageDecodeResult.Failure(name, DetectedImageFormat.UNKNOWN, "Unable to read $name (${t.message ?: "provider error"}).")
            }

            if (bytesCopied <= 0L) {
                return ImageDecodeResult.Failure(name, DetectedImageFormat.UNKNOWN, "\"$name\" is empty (0 bytes).")
            }

            val header = ByteArray(32)
            val headerCount = runCatching {
                tempFile.inputStream().use { it.read(header) }
            }.getOrDefault(0).coerceAtLeast(0)
            var format = ImageFormatInspector.detectFromHeaderAndMime(header.copyOf(headerCount), providerMime)

            var decoderFailureMsg: String? = null

            // Attempt 1 (API 28+): ImageDecoder handles EXIF automatically once and decodes
            // JPEG, PNG, WebP (still/animated), GIF, BMP, HEIF/HEIC, AVIF, DNG, ICO, etc.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    var origW = 0
                    var origH = 0
                    var infoMime: String? = null
                    val source = ImageDecoder.createSource(tempFile)
                    val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        origW = info.size.width
                        origH = info.size.height
                        infoMime = info.mimeType
                        val longSide = max(origW, origH)
                        if (longSide > effectiveMaxSide && longSide > 0) {
                            val scale = effectiveMaxSide.toFloat() / longSide.toFloat()
                            decoder.setTargetSize(
                                max(1, (origW * scale).roundToInt()),
                                max(1, (origH * scale).roundToInt())
                            )
                        }
                    }
                    val argb = ensureArgb8888(bmp)
                    val resolvedFormat = ImageFormatInspector.resolveFormatWithDecoderMime(format, infoMime)
                    return ImageDecodeResult.Success(
                        bitmap = argb,
                        format = resolvedFormat,
                        displayName = name,
                        originalWidth = if (origW > 0) origW else argb.width,
                        originalHeight = if (origH > 0) origH else argb.height
                    )
                } catch (t: Throwable) {
                    decoderFailureMsg = t.message
                }
            }

            // Attempt 2 (API 24-27 baseline + fallback for API 28+ formats handled by BitmapFactory/OEM codecs)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
            format = ImageFormatInspector.resolveFormatWithDecoderMime(format, bounds.outMimeType)

            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                var sampleSize = 1
                val longSide = max(bounds.outWidth, bounds.outHeight)
                while (longSide / (sampleSize * 2) >= effectiveMaxSide) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
                if (decoded != null) {
                    val orientation = runCatching {
                        ExifInterface(tempFile.absolutePath).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

                    val oriented = ensureArgb8888(applyExifOrientation(decoded, orientation))
                    return ImageDecodeResult.Success(
                        bitmap = oriented,
                        format = format,
                        displayName = name,
                        originalWidth = bounds.outWidth,
                        originalHeight = bounds.outHeight
                    )
                }
            }

            val reason = ImageFormatInspector.unsupportedReasonOrNull(format, Build.VERSION.SDK_INT)
                ?: decoderFailureMsg
                ?: "unsupported or corrupted image file"
            return ImageDecodeResult.Failure(
                name,
                format,
                "Could not decode \"$name\" (${format.label}): $reason"
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    fun decodeUriSafely(context: Context, uri: Uri, maxLongSide: Int = 2048): Bitmap? {
        return when (val res = decodeUriDetailed(context, uri, maxLongSide)) {
            is ImageDecodeResult.Success -> res.bitmap
            is ImageDecodeResult.Failure -> null
        }
    }

    fun decodeFileWithExif(file: File, maxLongSide: Int = 4096): Bitmap? {
        if (!file.exists() || file.length() <= 0L) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val longSide = max(info.size.width, info.size.height)
                    if (longSide > maxLongSide && longSide > 0) {
                        val scale = maxLongSide.toFloat() / longSide.toFloat()
                        decoder.setTargetSize(
                            max(1, (info.size.width * scale).roundToInt()),
                            max(1, (info.size.height * scale).roundToInt())
                        )
                    }
                }
            }.getOrNull()
            if (decoded != null) return ensureArgb8888(decoded)
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val longSide = max(bounds.outWidth, bounds.outHeight)
        while (longSide / (sampleSize * 2) >= maxLongSide) {
            sampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        return ensureArgb8888(applyExifOrientation(decoded, orientation))
    }

    fun decodeByteArraySafely(bytes: ByteArray, maxLongSide: Int = 3072): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val longSide = max(bounds.outWidth, bounds.outHeight)
        while (longSide / (sampleSize * 2) >= maxLongSide) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        return ensureArgb8888(decoded)
    }

    private fun ensureArgb8888(bitmap: Bitmap): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        val copy = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        if (copy != null && copy !== bitmap) {
            bitmap.recycle()
            return copy
        }
        val canvasTarget = Bitmap.createBitmap(bitmap.width.coerceAtLeast(1), bitmap.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(canvasTarget).drawBitmap(bitmap, 0f, 0f, null)
        bitmap.recycle()
        return canvasTarget
    }

    fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    fun supports4096Export(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice ?: false
        val memClassMb = am?.memoryClass ?: 128
        return !isLowRam && memClassMb >= 256
    }

    fun queryMaxGlTextureSize(): Int {
        val maxTex = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)
        return if (maxTex[0] > 0) maxTex[0] else 2048
    }
}
