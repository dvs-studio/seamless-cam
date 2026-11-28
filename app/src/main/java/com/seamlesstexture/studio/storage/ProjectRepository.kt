package com.seamlesstexture.studio.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.seamlesstexture.studio.model.SavedProjectRecord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

class ProjectRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val projectsRoot: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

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
        File(dir, "project.json").writeText(json.encodeToString(record))

        if (sourceBitmap != null && !sourceBitmap.isRecycled) {
            FileOutputStream(File(dir, "source.png")).use { out ->
                sourceBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        if (thumbnailBitmap != null && !thumbnailBitmap.isRecycled) {
            val thumb = if (thumbnailBitmap.width > 256 || thumbnailBitmap.height > 256) {
                Bitmap.createScaledBitmap(thumbnailBitmap, 256, 256, true)
            } else {
                thumbnailBitmap
            }
            FileOutputStream(File(dir, "thumb.png")).use { out ->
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

    fun deleteProject(projectId: String) {
        File(projectsRoot, projectId).deleteRecursively()
    }
}
