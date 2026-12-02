package com.seamlesstexture.studio.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.seamlesstexture.studio.model.SavedProjectRecord
import com.seamlesstexture.studio.model.WipManifest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Pure-JVM atomic file writer and WIP manifest helper so interrupted writes never corrupt
 * the previous valid source image or manifest.
 */
object AtomicFileStore {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun writeBytesAtomic(targetFile: File, writeBlock: (FileOutputStream) -> Unit) {
        val parent = targetFile.parentFile ?: throw IllegalArgumentException("Target file requires parent dir")
        if (!parent.exists()) parent.mkdirs()
        val tmp = File(parent, "${targetFile.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                writeBlock(out)
                out.flush()
                runCatching { out.fd.sync() }
            }
            if (targetFile.exists() && !targetFile.delete()) {
                // Rename may replace directly on POSIX, try rename anyway
            }
            if (!tmp.renameTo(targetFile)) {
                tmp.copyTo(targetFile, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    fun writeTextAtomic(targetFile: File, text: String) {
        writeBytesAtomic(targetFile) { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
        }
    }

    fun saveWipManifest(wipDir: File, manifest: WipManifest) {
        writeTextAtomic(File(wipDir, "wip_manifest.json"), json.encodeToString(manifest))
    }

    fun loadWipManifest(wipDir: File): WipManifest? {
        val f = File(wipDir, "wip_manifest.json")
        if (!f.exists()) return null
        return runCatching { json.decodeFromString<WipManifest>(f.readText()) }.getOrNull()
    }
}

class ProjectRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val projectsRoot: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    val wipDir: File
        get() = File(context.filesDir, "active_wip").apply { mkdirs() }

    fun saveWipOriginalStream(fileName: String, inputProvider: () -> InputStream?): File? {
        val target = File(wipDir, fileName)
        val stream = inputProvider() ?: return null
        stream.use { input ->
            AtomicFileStore.writeBytesAtomic(target) { out ->
                input.copyTo(out)
            }
        }
        return target
    }

    fun saveWipBitmapPng(fileName: String, bitmap: Bitmap): File {
        val target = File(wipDir, fileName)
        AtomicFileStore.writeBytesAtomic(target) { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return target
    }

    fun saveWipManifest(manifest: WipManifest) {
        AtomicFileStore.saveWipManifest(wipDir, manifest)
    }

    fun loadWipManifest(): WipManifest? = AtomicFileStore.loadWipManifest(wipDir)

    fun loadWipFile(fileName: String): File? {
        val f = File(wipDir, fileName)
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun clearWip() {
        wipDir.deleteRecursively()
        wipDir.mkdirs()
    }

    fun listProjects(): List<SavedProjectRecord> {
        val dirs = projectsRoot.listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val manifest = File(dir, "project.json")
            if (!manifest.exists()) return@mapNotNull null
            runCatching { json.decodeFromString<SavedProjectRecord>(manifest.readText()) }.getOrNull()
        }.sortedByDescending { it.updatedAtEpochMs }
    }

    fun saveProject(
        record: SavedProjectRecord,
        sourceBitmap: Bitmap?,
        thumbnailBitmap: Bitmap?
    ): SavedProjectRecord {
        val dir = File(projectsRoot, record.id).apply { mkdirs() }
        AtomicFileStore.writeTextAtomic(File(dir, "project.json"), json.encodeToString(record))

        if (sourceBitmap != null && !sourceBitmap.isRecycled) {
            AtomicFileStore.writeBytesAtomic(File(dir, "source.png")) { out ->
                sourceBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        if (thumbnailBitmap != null && !thumbnailBitmap.isRecycled) {
            val maxSide = 256
            val scale = maxSide.toFloat() / maxOf(thumbnailBitmap.width, thumbnailBitmap.height).coerceAtLeast(1).toFloat()
            val thumb = if (thumbnailBitmap.width > maxSide || thumbnailBitmap.height > maxSide) {
                Bitmap.createScaledBitmap(
                    thumbnailBitmap,
                    (thumbnailBitmap.width * scale).toInt().coerceAtLeast(1),
                    (thumbnailBitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                thumbnailBitmap
            }
            AtomicFileStore.writeBytesAtomic(File(dir, "thumb.png")) { out ->
                thumb.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
            if (thumb !== thumbnailBitmap) thumb.recycle()
        }
        return record
    }

    fun loadSourceFile(projectId: String): File? {
        val f = File(File(projectsRoot, projectId), "source.png")
        return if (f.exists()) f else null
    }

    fun loadThumbnail(projectId: String): Bitmap? {
        val f = File(File(projectsRoot, projectId), "thumb.png")
        return if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }

    private fun sanitizeLayerFileName(fileName: String): String {
        val cleaned = fileName.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (cleaned.endsWith(".png", ignoreCase = true)) cleaned else "$cleaned.png"
    }

    fun saveWipLayerPng(fileName: String, bitmap: Bitmap): File {
        val layerDir = File(wipDir, "wip_layers").apply { mkdirs() }
        val target = File(layerDir, sanitizeLayerFileName(fileName))
        AtomicFileStore.writeBytesAtomic(target) { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return target
    }

    fun loadWipLayerFile(fileName: String): File? {
        if (fileName.isBlank()) return null
        val f = File(File(wipDir, "wip_layers"), sanitizeLayerFileName(fileName))
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun pruneWipLayersExcept(keepFileNames: Set<String>) {
        val layerDir = File(wipDir, "wip_layers")
        if (!layerDir.exists()) return
        val normalizedKeep = keepFileNames.map { sanitizeLayerFileName(it) }.toSet()
        layerDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name !in normalizedKeep) {
                f.delete()
            }
        }
    }

    fun saveProjectLayerPng(projectId: String, fileName: String, bitmap: Bitmap): File {
        val layerDir = File(File(projectsRoot, projectId), "layers").apply { mkdirs() }
        val target = File(layerDir, sanitizeLayerFileName(fileName))
        AtomicFileStore.writeBytesAtomic(target) { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return target
    }

    fun loadProjectLayerFile(projectId: String, fileName: String): File? {
        if (fileName.isBlank()) return null
        val f = File(File(projectsRoot, projectId), "layers/${sanitizeLayerFileName(fileName)}")
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun pruneProjectLayersExcept(projectId: String, keepFileNames: Set<String>) {
        val layerDir = File(File(projectsRoot, projectId), "layers")
        if (!layerDir.exists()) return
        val normalizedKeep = keepFileNames.map { sanitizeLayerFileName(it) }.toSet()
        layerDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name !in normalizedKeep) {
                f.delete()
            }
        }
    }

    fun deleteProject(projectId: String) {
        File(projectsRoot, projectId).deleteRecursively()
    }
}
