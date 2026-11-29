package com.seamlesstexture.studio.processing.android

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
        val format = try {
            inspectUriFormat(context, uri)
        } catch (se: SecurityException) {
            return ImageDecodeResult.Failure(name, DetectedImageFormat.UNKNOWN, "Read access denied for $name.")
        } catch (t: Throwable) {
            return ImageDecodeResult.Failure(name, DetectedImageFormat.UNKNOWN, "Unable to read $name (${t.message ?: "provider error"}).")
        }

        val unsupported = ImageFormatInspector.unsupportedReasonOrNull(format, Build.VERSION.SDK_INT)
        if (unsupported != null) {
            return ImageDecodeResult.Failure(name, format, unsupported)
        }

        val effectiveMaxSide = if (supports4096Export(context)) maxLongSide else maxLongSide.coerceAtMost(2048)

        // API 28+: ImageDecoder handles EXIF automatically once and decodes HEIF/AVIF where platform codecs exist
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                var origW = 0
                var origH = 0
                val source = ImageDecoder.createSource(resolver, uri)
                val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    origW = info.size.width
                    origH = info.size.height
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
                return ImageDecodeResult.Success(
                    bitmap = argb,
                    format = format,
                    displayName = name,
                    originalWidth = if (origW > 0) origW else argb.width,
                    originalHeight = if (origH > 0) origH else argb.height
                )
            } catch (t: Throwable) {
                return ImageDecodeResult.Failure(
                    name,
                    format,
                    "Failed to decode ${format.label} image \"$name\": ${t.message ?: "unsupported or corrupted stream"}."
                )
            }
        }

        // API 24-27: BitmapFactory + single-pass EXIF normalization
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return ImageDecodeResult.Failure(name, format, "Cannot open input stream for $name.")

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return ImageDecodeResult.Failure(name, format, "Corrupted or unsupported ${format.label} image.")
            }

            var sampleSize = 1
            val longSide = max(bounds.outWidth, bounds.outHeight)
            while (longSide / (sampleSize * 2) >= effectiveMaxSide) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return ImageDecodeResult.Failure(name, format, "Decoder returned empty bitmap for $name.")

            val orientation = runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            val oriented = ensureArgb8888(applyExifOrientation(decoded, orientation))
            ImageDecodeResult.Success(
                bitmap = oriented,
                format = format,
                displayName = name,
                originalWidth = bounds.outWidth,
                originalHeight = bounds.outHeight
            )
        } catch (se: SecurityException) {
            ImageDecodeResult.Failure(name, format, "Permission denied while reading $name.")
        } catch (t: Throwable) {
            ImageDecodeResult.Failure(name, format, "Failed to decode $name: ${t.message ?: "corrupted stream"}")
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

    private fun ensureArgb8888(bitmap: Bitmap): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        if (copy != null && copy !== bitmap) {
            bitmap.recycle()
            return copy
        }
        return bitmap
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
