package com.seamlesstexture.studio.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.seamlesstexture.studio.model.AlbedoFormat
import com.seamlesstexture.studio.model.CanonicalApplicationInfo
import com.seamlesstexture.studio.model.CanonicalFormatVersion
import com.seamlesstexture.studio.model.CanonicalMapDescriptor
import com.seamlesstexture.studio.model.CanonicalMaterialManifest
import com.seamlesstexture.studio.model.CanonicalMaterialMetadata
import com.seamlesstexture.studio.model.CanonicalPreviewInfo
import com.seamlesstexture.studio.model.CanonicalSeamlessMetadata
import com.seamlesstexture.studio.model.CanonicalSourceMetadata
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.ExportConfig
import com.seamlesstexture.studio.model.ExportResolution
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.MaterialSettingsPackage
import com.seamlesstexture.studio.model.NormalConvention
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
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.TreeMap
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class DecodedMaterialArchive(
    val layoutKind: String,
    val materialName: String,
    val settings: MaterialSettingsPackage?,
    val mapBytes: Map<String, ByteArray>,
    val sourceOriginalBytes: ByteArray?,
    val thumbnailBytes: ByteArray?,
    val warnings: List<String> = emptyList()
)

/**
 * Pure JVM-compatible canonical (.ssmat / .zip) + legacy Android ZIP package serializer and reader.
 * Both .ssmat and .zip write identical canonical internal entries and manifest.json in deterministic order.
 */
object CanonicalPackageCodec {

    private const val FIXED_ENTRY_TIME_MS = 1796169600000L // 2026-12-02T00:00:00Z
    private const val MAX_ENTRIES = 128
    private const val MAX_ENTRY_BYTES = 128 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 512 * 1024 * 1024L

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(Locale.US, it.toInt() and 0xFF) }
    }

    fun encodeMaterialSettingsJson(pkg: MaterialSettingsPackage): String = json.encodeToString(pkg)

    fun buildCanonicalPackageEntries(
        materialName: String,
        sourceWidth: Int,
        sourceHeight: Int,
        sourceRevision: Long,
        pbrRevision: Long,
        mapWidth: Int,
        mapHeight: Int,
        cropSpec: CropSpec,
        seamlessParams: SeamlessParams,
        pbrSettings: PbrMaterialSettings,
        transformSpec: ImageTransformSpec,
        perspectivePinSpec: PerspectivePinSpec,
        albedoExt: String,
        baseColorBytes: ByteArray,
        normalBytes: ByteArray,
        heightBytes: ByteArray,
        roughnessBytes: ByteArray,
        metallicBytes: ByteArray,
        thumbnailPngBytes: ByteArray? = null,
        thumbnailWidth: Int? = null,
        thumbnailHeight: Int? = null,
        tiledPreviewBytes: ByteArray? = null,
        originalSourceBytes: ByteArray? = null,
        includeLegacySettingsJson: Boolean = false,
        exportedAtEpochMs: Long = FIXED_ENTRY_TIME_MS
    ): Map<String, ByteArray> {
        val ordered = TreeMap<String, ByteArray>()
        val basePath = "textures/basecolor.$albedoExt"
        val normalPath = "textures/normal.png"
        val heightPath = "textures/height.png"
        val roughPath = "textures/roughness.png"
        val metalPath = "textures/metallic.png"

        ordered[basePath] = baseColorBytes
        ordered[normalPath] = normalBytes
        ordered[heightPath] = heightBytes
        ordered[roughPath] = roughnessBytes
        ordered[metalPath] = metallicBytes

        val thumbPath = if (thumbnailPngBytes != null && thumbnailPngBytes.isNotEmpty()) {
            "preview/thumbnail.png".also { ordered[it] = thumbnailPngBytes }
        } else null

        val tiledPath = if (tiledPreviewBytes != null && tiledPreviewBytes.isNotEmpty()) {
            "preview/tiled-preview.png".also { ordered[it] = tiledPreviewBytes }
        } else null

        val origPath = if (originalSourceBytes != null && originalSourceBytes.isNotEmpty()) {
            "source/original.png".also { ordered[it] = originalSourceBytes }
        } else null

        val normalConvStr = if (pbrSettings.normal.convention == NormalConvention.DIRECTX) "directx" else "opengl"
        val maps = linkedMapOf(
            "baseColor" to CanonicalMapDescriptor(
                path = basePath,
                width = mapWidth,
                height = mapHeight,
                colorSpace = "sRGB",
                sourceRevision = sourceRevision,
                sha256 = sha256Hex(baseColorBytes)
            ),
            "normal" to CanonicalMapDescriptor(
                path = normalPath,
                width = mapWidth,
                height = mapHeight,
                colorSpace = "Non-Color",
                normalConvention = normalConvStr,
                sourceRevision = sourceRevision,
                sha256 = sha256Hex(normalBytes)
            ),
            "height" to CanonicalMapDescriptor(
                path = heightPath,
                width = mapWidth,
                height = mapHeight,
                colorSpace = "Non-Color",
                heightScale = 0.065f,
                heightMidpoint = pbrSettings.height.midpoint,
                sourceRevision = sourceRevision,
                sha256 = sha256Hex(heightBytes)
            ),
            "roughness" to CanonicalMapDescriptor(
                path = roughPath,
                width = mapWidth,
                height = mapHeight,
                colorSpace = "Non-Color",
                sourceRevision = sourceRevision,
                sha256 = sha256Hex(roughnessBytes)
            ),
            "metallic" to CanonicalMapDescriptor(
                path = metalPath,
                width = mapWidth,
                height = mapHeight,
                colorSpace = "Non-Color",
                sourceRevision = sourceRevision,
                sha256 = sha256Hex(metallicBytes)
            )
        )

        val manifest = CanonicalMaterialManifest(
            format = "seamless-studio-material",
            formatVersion = CanonicalFormatVersion(1, 0),
            application = CanonicalApplicationInfo(),
            material = CanonicalMaterialMetadata(name = materialName),
            source = CanonicalSourceMetadata(
                width = sourceWidth,
                height = sourceHeight,
                originalPath = origPath,
                sourceRevision = sourceRevision,
                cropSpec = cropSpec,
                transformSpec = transformSpec,
                perspectivePinSpec = perspectivePinSpec
            ),
            seamless = CanonicalSeamlessMetadata(params = seamlessParams),
            maps = maps,
            preview = CanonicalPreviewInfo(
                thumbnailPath = thumbPath,
                thumbnailWidth = thumbnailWidth,
                thumbnailHeight = thumbnailHeight,
                thumbnailSha256 = thumbnailPngBytes?.let { sha256Hex(it) },
                transparentBackground = true,
                geometry = "sphere",
                projection = "perspective",
                pbrRevision = pbrRevision,
                tiledPreviewPath = tiledPath
            ),
            pbrSettings = pbrSettings
        )
        ordered["manifest.json"] = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)

        if (includeLegacySettingsJson) {
            val legacyPkg = MaterialSettingsPackage(
                materialName = materialName,
                outputWidth = mapWidth,
                outputHeight = mapHeight,
                cropSpec = cropSpec,
                seamlessParams = seamlessParams,
                pbrSettings = pbrSettings,
                exportedAtEpochMs = exportedAtEpochMs,
                transformSpec = transformSpec,
                perspectivePinSpec = perspectivePinSpec
            )
            ordered["material-settings.json"] = encodeMaterialSettingsJson(legacyPkg).toByteArray(Charsets.UTF_8)
        }
        return ordered
    }

    fun writeDeterministicZip(outputStream: OutputStream, entries: Map<String, ByteArray>) {
        ZipOutputStream(outputStream).use { zos ->
            TreeMap(entries).forEach { (filename, bytes) ->
                val entry = ZipEntry(filename).apply {
                    time = FIXED_ENTRY_TIME_MS
                }
                zos.putNextEntry(entry)
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    fun validateRelativePath(raw: String): String {
        require(raw.isNotBlank() && !raw.contains('\u0000')) { "Invalid empty archive path" }
        require(!raw.contains('\\')) { "Backslashes not allowed in archive path: $raw" }
        require(!raw.startsWith("/")) { "Absolute archive path rejected: $raw" }
        require(!Regex("^[A-Za-z]:").containsMatchIn(raw)) { "Drive path rejected: $raw" }
        val clean = raw.trimEnd('/')
        val parts = clean.split('/')
        require(parts.none { it.isEmpty() || it == "." || it == ".." }) { "Path traversal rejected: $raw" }
        return clean
    }

    fun readPackage(inputStream: InputStream, fallbackName: String = "ImportedMaterial"): DecodedMaterialArchive {
        val rawEntries = linkedMapOf<String, ByteArray>()
        val lowerPaths = hashSetOf<String>()
        var totalBytes = 0L

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (rawEntries.size >= MAX_ENTRIES) {
                    throw IllegalArgumentException("Archive entry count exceeds limit ($MAX_ENTRIES).")
                }
                if (!entry.isDirectory) {
                    val norm = validateRelativePath(entry.name)
                    val lower = norm.lowercase()
                    if (!lowerPaths.add(lower)) {
                        throw IllegalArgumentException("Duplicate archive entry rejected: $norm")
                    }
                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(16384)
                    var entryLen = 0
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        entryLen += read
                        totalBytes += read
                        if (entryLen > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                            throw IllegalArgumentException("Archive payload exceeds memory safety limits.")
                        }
                        baos.write(buf, 0, read)
                    }
                    rawEntries[norm] = baos.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val manifestBytes = rawEntries["manifest.json"]
        if (manifestBytes != null) {
            val manifest = json.decodeFromString<CanonicalMaterialManifest>(manifestBytes.toString(Charsets.UTF_8))
            require(manifest.format == "seamless-studio-material") {
                "Unsupported manifest format: ${manifest.format}"
            }
            require(manifest.formatVersion.major == 1) {
                "Unsupported major formatVersion: ${manifest.formatVersion.major}"
            }
            val maps = linkedMapOf<String, ByteArray>()
            manifest.maps.forEach { (channel, desc) ->
                val cleanPath = validateRelativePath(desc.path)
                val payload = rawEntries[cleanPath]
                    ?: throw IllegalArgumentException("Manifest references missing file $cleanPath for $channel")
                if (desc.sha256.isNotBlank()) {
                    val actual = sha256Hex(payload)
                    require(actual.equals(desc.sha256, ignoreCase = true)) {
                        "SHA-256 mismatch for $cleanPath"
                    }
                }
                maps[channel] = payload
            }
            val thumbBytes = manifest.preview.thumbnailPath?.let { p ->
                val clean = validateRelativePath(p)
                rawEntries[clean]?.takeIf { bytes ->
                    val expected = manifest.preview.thumbnailSha256
                    expected.isNullOrBlank() || sha256Hex(bytes).equals(expected, ignoreCase = true)
                }
            }
            val srcOrig = manifest.source.originalPath?.let { p -> rawEntries[validateRelativePath(p)] }
            val settingsPkg = MaterialSettingsPackage(
                materialName = manifest.material.name.ifBlank { fallbackName },
                outputWidth = maps.values.firstOrNull()?.let { manifest.maps.values.first().width } ?: manifest.source.width,
                outputHeight = maps.values.firstOrNull()?.let { manifest.maps.values.first().height } ?: manifest.source.height,
                cropSpec = manifest.source.cropSpec,
                seamlessParams = manifest.seamless.params,
                pbrSettings = manifest.pbrSettings,
                exportedAtEpochMs = System.currentTimeMillis(),
                transformSpec = manifest.source.transformSpec,
                perspectivePinSpec = manifest.source.perspectivePinSpec
            )
            return DecodedMaterialArchive(
                layoutKind = "canonical",
                materialName = manifest.material.name.ifBlank { fallbackName },
                settings = settingsPkg,
                mapBytes = maps,
                sourceOriginalBytes = srcOrig,
                thumbnailBytes = thumbBytes
            )
        }

        // Legacy Android ZIP fallback (case-insensitive)
        val byLower = rawEntries.entries.associate { it.key.lowercase() to it.value }
        val legacyMap = linkedMapOf<String, ByteArray>()
        fun pick(vararg candidates: String): ByteArray? = candidates.firstNotNullOfOrNull { byLower[it] }
        pick("albedo.png", "albedo.jpg", "albedo.jpeg", "basecolor.png", "basecolor.jpg")?.let { legacyMap["baseColor"] = it }
        pick("normal.png")?.let { legacyMap["normal"] = it }
        pick("displacement.png", "height.png")?.let { legacyMap["height"] = it }
        pick("roughness.png")?.let { legacyMap["roughness"] = it }
        pick("metallic.png")?.let { legacyMap["metallic"] = it }

        require(legacyMap.isNotEmpty()) {
            "Archive is neither a canonical manifest package nor a recognized legacy Android PBR ZIP."
        }
        val legacySettings = byLower["material-settings.json"]?.let {
            runCatching { json.decodeFromString<MaterialSettingsPackage>(it.toString(Charsets.UTF_8)) }.getOrNull()
        }
        return DecodedMaterialArchive(
            layoutKind = "legacy_android",
            materialName = legacySettings?.materialName ?: fallbackName,
            settings = legacySettings,
            mapBytes = legacyMap,
            sourceOriginalBytes = byLower["source_original.png"],
            thumbnailBytes = null,
            warnings = listOf("Imported legacy root-layout package.")
        )
    }
}

/**
 * Legacy helper alias retained for unit-test compatibility.
 */
object ZipExportWriter {
    fun encodeMaterialSettingsJson(pkg: MaterialSettingsPackage): String =
        CanonicalPackageCodec.encodeMaterialSettingsJson(pkg)

    fun writePackageToZipStream(
        outputStream: OutputStream,
        settingsJson: String?,
        encodedEntries: Map<String, ByteArray>
    ) {
        val combined = TreeMap<String, ByteArray>(encodedEntries)
        if (settingsJson != null) {
            combined["material-settings.json"] = settingsJson.toByteArray(Charsets.UTF_8)
        }
        CanonicalPackageCodec.writeDeterministicZip(outputStream, combined)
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

    fun exportPackageToStream(
        outputStream: OutputStream,
        config: ExportConfig,
        fullSource: PixelBuffer,
        cropSpec: CropSpec,
        seamlessParams: SeamlessParams,
        pbrSettings: PbrMaterialSettings,
        sourceRevision: Long = 0L,
        pbrRevision: Long = 0L,
        transformSpec: ImageTransformSpec = ImageTransformSpec(),
        perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec(),
        sphereThumbnailPng: ByteArray? = null,
        sphereThumbnailWidth: Int? = null,
        sphereThumbnailHeight: Int? = null,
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
            onProgress = { p -> onProgress(p * 0.72f) }
        )

        val albedoExt = config.albedoFormat.extension
        val albedoCompress = if (config.albedoFormat == AlbedoFormat.JPEG) {
            Bitmap.CompressFormat.JPEG
        } else {
            Bitmap.CompressFormat.PNG
        }
        val baseBytes = encodePixelBuffer(pbrSet.albedo, albedoCompress)
        val normalBytes = encodePixelBuffer(pbrSet.normal, Bitmap.CompressFormat.PNG)
        val heightBytes = encodePixelBuffer(pbrSet.displacement, Bitmap.CompressFormat.PNG)
        val roughBytes = encodePixelBuffer(pbrSet.roughness, Bitmap.CompressFormat.PNG)
        val metalBytes = encodePixelBuffer(pbrSet.metallic, Bitmap.CompressFormat.PNG)

        onProgress(0.88f)

        val origBytes = if (config.includeOriginalSource) encodePixelBuffer(fullSource, Bitmap.CompressFormat.PNG) else null
        val tiledBytes = if (config.includePreviewImage) encodePixelBuffer(render3x3PreviewBuffer(seamlessBase, 512), Bitmap.CompressFormat.PNG) else null

        val entries = CanonicalPackageCodec.buildCanonicalPackageEntries(
            materialName = sanitizeFilename(config.materialName),
            sourceWidth = fullSource.width,
            sourceHeight = fullSource.height,
            sourceRevision = sourceRevision,
            pbrRevision = pbrRevision,
            mapWidth = pbrSet.albedo.width,
            mapHeight = pbrSet.albedo.height,
            cropSpec = cropSpec,
            seamlessParams = seamlessParams,
            pbrSettings = pbrSettings,
            transformSpec = transformSpec,
            perspectivePinSpec = perspectivePinSpec,
            albedoExt = albedoExt,
            baseColorBytes = baseBytes,
            normalBytes = normalBytes,
            heightBytes = heightBytes,
            roughnessBytes = roughBytes,
            metallicBytes = metalBytes,
            thumbnailPngBytes = sphereThumbnailPng,
            thumbnailWidth = sphereThumbnailWidth,
            thumbnailHeight = sphereThumbnailHeight,
            tiledPreviewBytes = tiledBytes,
            originalSourceBytes = origBytes,
            includeLegacySettingsJson = config.includeMaterialSettings
        )
        CanonicalPackageCodec.writeDeterministicZip(outputStream, entries)
        onProgress(1.0f)
    }

    fun exportPackageToMediaStoreDownloads(
        config: ExportConfig,
        fullSource: PixelBuffer,
        cropSpec: CropSpec,
        seamlessParams: SeamlessParams,
        pbrSettings: PbrMaterialSettings,
        sourceRevision: Long = 0L,
        pbrRevision: Long = 0L,
        transformSpec: ImageTransformSpec = ImageTransformSpec(),
        perspectivePinSpec: PerspectivePinSpec = PerspectivePinSpec(),
        sphereThumbnailPng: ByteArray? = null,
        sphereThumbnailWidth: Int? = null,
        sphereThumbnailHeight: Int? = null,
        onProgress: (Float) -> Unit
    ): String {
        val safeName = sanitizeFilename(config.materialName)
        val ext = config.packageFormat.extension
        val archiveName = "${safeName}_PBR_Package.$ext"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, archiveName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SeamlessTextureStudio")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Failed to create Downloads entry.")
            resolver.openOutputStream(itemUri)?.use { out ->
                exportPackageToStream(
                    outputStream = out,
                    config = config,
                    fullSource = fullSource,
                    cropSpec = cropSpec,
                    seamlessParams = seamlessParams,
                    pbrSettings = pbrSettings,
                    sourceRevision = sourceRevision,
                    pbrRevision = pbrRevision,
                    transformSpec = transformSpec,
                    perspectivePinSpec = perspectivePinSpec,
                    sphereThumbnailPng = sphereThumbnailPng,
                    sphereThumbnailWidth = sphereThumbnailWidth,
                    sphereThumbnailHeight = sphereThumbnailHeight,
                    onProgress = onProgress
                )
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            return "Downloads/SeamlessTextureStudio/$archiveName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "SeamlessTextureStudio"
            ).apply { mkdirs() }
            val dest = File(dir, archiveName)
            FileOutputStream(dest).use { out ->
                exportPackageToStream(
                    outputStream = out,
                    config = config,
                    fullSource = fullSource,
                    cropSpec = cropSpec,
                    seamlessParams = seamlessParams,
                    pbrSettings = pbrSettings,
                    sourceRevision = sourceRevision,
                    pbrRevision = pbrRevision,
                    transformSpec = transformSpec,
                    perspectivePinSpec = perspectivePinSpec,
                    sphereThumbnailPng = sphereThumbnailPng,
                    sphereThumbnailWidth = sphereThumbnailWidth,
                    sphereThumbnailHeight = sphereThumbnailHeight,
                    onProgress = onProgress
                )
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
