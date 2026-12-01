package com.seamlesstexture.studio.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.seamlesstexture.studio.model.AlbedoFormat
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.ExportConfig
import com.seamlesstexture.studio.model.ExportResolution
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.MaterialSettingsPackage
import com.seamlesstexture.studio.model.PbrMapType
import com.seamlesstexture.studio.model.PbrMaterialSettings
import com.seamlesstexture.studio.model.PerspectivePinSpec
import com.seamlesstexture.studio.model.SeamlessParams
import com.seamlesstexture.studio.processing.android.BitmapBridge
import com.seamlesstexture.studio.processing.core.CropEngine
import com.seamlesstexture.studio.processing.core.PixelBuffer
import com.seamlesstexture.studio.processing.core.SeamlessProcessor
import com.seamlesstexture.studio.processing.pbr.GeneratedPbrSet
import com.seamlesstexture.studio.processing.pbr.PbrPipeline
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure JVM-compatible ZIP/JSON package builder + Android MediaStore / SAF output writer.
 */
object ZipExportWriter {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun encodeMaterialSettingsJson(pkg: MaterialSettingsPackage): String = json.encodeToString(pkg)

    fun writePackageToZipStream(
        outputStream: OutputStream,
        settingsJson: String?,
        encodedEntries: Map<String, ByteArray>
    ) {
        ZipOutputStream(outputStream).use { zos ->
            encodedEntries.forEach { (filename, bytes) ->
                zos.putNextEntry(ZipEntry(filename))
                zos.write(bytes)
                zos.closeEntry()
            }
            if (settingsJson != null) {
                zos.putNextEntry(ZipEntry("material-settings.json"))
                zos.write(settingsJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }
}

class MaterialExporter(private val context: Context) {

    fun resolveTargetDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        cropSpec: CropSpec,
        resolution: ExportResolution
    ): Pair<Int, Int> {
        val baseSize = resolution.sizePx
        return if (baseSize != null) {
            val capped = if (baseSize == 4096 && !BitmapBridge.supports4096Export(context)) 2048 else baseSize
            CropEngine.fitDimensionsForAspect(capped, cropSpec.aspectRatio)
        } else {
            CropEngine.computeTargetDimensions(sourceWidth, sourceHeight, cropSpec, maxLongSide = null)
        }
    }

    fun exportSingleMapToUri(
        uri: Uri,
        mapType: PbrMapType,
        buffer: PixelBuffer,
        format: AlbedoFormat = AlbedoFormat.PNG
    ) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            val bmp = BitmapBridge.toBitmap(buffer)
            val compressFmt = if (mapType == PbrMapType.ALBEDO && format == AlbedoFormat.JPEG) {
                Bitmap.CompressFormat.JPEG
            } else {
                Bitmap.CompressFormat.PNG
            }
            bmp.compress(compressFmt, 96, out)
            bmp.recycle()
        } ?: throw IllegalStateException("Could not open export destination stream.")
    }

    fun exportSingleMapToMediaStore(
        materialName: String,
        mapType: PbrMapType,
        buffer: PixelBuffer
    ): String {
        val safeName = sanitizeFilename(materialName)
        val fileName = "${safeName}_${mapType.fileBaseName}.png"
        val bmp = BitmapBridge.toBitmap(buffer)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SeamlessTextureStudio")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Failed to create MediaStore image entry.")
                resolver.openOutputStream(itemUri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                return "Pictures/SeamlessTextureStudio/$fileName"
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "SeamlessTextureStudio"
                ).apply { mkdirs() }
                val destFile = File(picturesDir, fileName)
                FileOutputStream(destFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                return destFile.absolutePath
            }
        } finally {
            bmp.recycle()
        }
    }

    fun buildFullResolutionPbrSet(
        fullSource: PixelBuffer,
        cropSpec: CropSpec,
        seamlessParams: SeamlessParams,
        pbrSettings: PbrMaterialSettings,
        resolution: ExportResolution,
        transformSpec: ImageTransformSpec = ImageTransformSpec(),
        perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec(),
        onProgress: (Float) -> Unit
    ): Pair<PixelBuffer, GeneratedPbrSet> {
        val (outW, outH) = resolveTargetDimensions(fullSource.width, fullSource.height, cropSpec, resolution)
        val seamlessBase = SeamlessProcessor.process(
            source = fullSource,
            cropSpec = cropSpec,
            params = seamlessParams,
            targetWidth = outW,
            targetHeight = outH,
            onProgress = { p -> onProgress(p * 0.5f) },
            transformSpec = transformSpec,
            perspectivePinSpec = perspectivePinSpec
        )
        val pbrSet = PbrPipeline.generateAll(
            seamlessBase = seamlessBase,
            settings = pbrSettings,
            seed = seamlessParams.seed,
            onProgress = { p -> onProgress(0.5f + p * 0.5f) }
        )
        return seamlessBase to pbrSet
    }

    fun exportZipPackageToStream(
        outputStream: OutputStream,
        config: ExportConfig,
        fullSource: PixelBuffer,
        cropSpec: CropSpec,
        seamlessParams: SeamlessParams,
        pbrSettings: PbrMaterialSettings,
        transformSpec: ImageTransformSpec = ImageTransformSpec(),
        perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec(),
        onProgress: (Float) -> Unit
    ) {
        val (seamlessBase, pbrSet) = buildFullResolutionPbrSet(
            fullSource = fullSource,
            cropSpec = cropSpec,
            seamlessParams = seamlessParams,
            pbrSettings = pbrSettings,
            resolution = config.resolution,
            transformSpec = transformSpec,
            perspectivePinSpec = perspectivePinSpec,
            onProgress = { p -> onProgress(p * 0.75f) }
        )

        val entries = linkedMapOf<String, ByteArray>()
        val albedoExt = config.albedoFormat.extension
        val albedoCompress = if (config.albedoFormat == AlbedoFormat.JPEG) {
            Bitmap.CompressFormat.JPEG
        } else {
            Bitmap.CompressFormat.PNG
        }
        entries["Albedo.$albedoExt"] = encodePixelBuffer(pbrSet.albedo, albedoCompress)
        entries["Normal.png"] = encodePixelBuffer(pbrSet.normal, Bitmap.CompressFormat.PNG)
        entries["Displacement.png"] = encodePixelBuffer(pbrSet.displacement, Bitmap.CompressFormat.PNG)
        entries["Roughness.png"] = encodePixelBuffer(pbrSet.roughness, Bitmap.CompressFormat.PNG)
        entries["Metallic.png"] = encodePixelBuffer(pbrSet.metallic, Bitmap.CompressFormat.PNG)

        onProgress(0.88f)

        if (config.includeOriginalSource) {
            entries["source_original.png"] = encodePixelBuffer(fullSource, Bitmap.CompressFormat.PNG)
        }
        if (config.includePreviewImage) {
            val tiledPreview = render3x3PreviewBuffer(seamlessBase, 512)
            entries["preview_tiled_3x3.png"] = encodePixelBuffer(tiledPreview, Bitmap.CompressFormat.PNG)
        }

        val settingsJson = if (config.includeMaterialSettings) {
            ZipExportWriter.encodeMaterialSettingsJson(
                MaterialSettingsPackage(
                    materialName = sanitizeFilename(config.materialName),
                    outputWidth = pbrSet.albedo.width,
                    outputHeight = pbrSet.albedo.height,
                    cropSpec = cropSpec,
                    seamlessParams = seamlessParams,
                    pbrSettings = pbrSettings,
                    exportedAtEpochMs = System.currentTimeMillis(),
                    transformSpec = transformSpec,
                    perspectivePinSpec = perspectivePinSpec
                )
            )
        } else {
            null
        }

        ZipExportWriter.writePackageToZipStream(outputStream, settingsJson, entries)
        onProgress(1.0f)
    }

    fun exportZipPackageToMediaStoreDownloads(
        config: ExportConfig,
        fullSource: PixelBuffer,
        cropSpec: CropSpec,
        seamlessParams: SeamlessParams,
        pbrSettings: PbrMaterialSettings,
        transformSpec: ImageTransformSpec = ImageTransformSpec(),
        perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec(),
        onProgress: (Float) -> Unit
    ): String {
        val safeName = sanitizeFilename(config.materialName)
        val zipName = "${safeName}_PBR_Package.zip"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, zipName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SeamlessTextureStudio")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Failed to create Downloads entry.")
            resolver.openOutputStream(itemUri)?.use { out ->
                exportZipPackageToStream(out, config, fullSource, cropSpec, seamlessParams, pbrSettings, transformSpec, perspectivePinSpec, onProgress)
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            return "Downloads/SeamlessTextureStudio/$zipName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "SeamlessTextureStudio"
            ).apply { mkdirs() }
            val dest = File(dir, zipName)
            FileOutputStream(dest).use { out ->
                exportZipPackageToStream(out, config, fullSource, cropSpec, seamlessParams, pbrSettings, transformSpec, perspectivePinSpec, onProgress)
            }
            return dest.absolutePath
        }
    }

    private fun encodePixelBuffer(buffer: PixelBuffer, format: Bitmap.CompressFormat): ByteArray {
        val bmp = BitmapBridge.toBitmap(buffer)
        val baos = ByteArrayOutputStream()
        bmp.compress(format, 96, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun render3x3PreviewBuffer(tile: PixelBuffer, size: Int): PixelBuffer {
        val out = IntArray(size * size)
        for (y in 0 until size) {
            val v = ((y + 0.5f) / size.toFloat()) * 3.0f
            for (x in 0 until size) {
                val u = ((x + 0.5f) / size.toFloat()) * 3.0f
                out[y * size + x] = tile.samplePeriodicBilinear(u, v)
            }
        }
        return PixelBuffer(size, size, out)
    }

    companion object {
        fun sanitizeFilename(name: String): String {
            val cleaned = name.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
            return if (cleaned.isEmpty()) "SurfaceMaterial" else cleaned
        }
    }
}
