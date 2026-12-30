package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ProjectRepository(
    private val context: Context,
    private val dao: ProjectDao,
) {
    val allProjects: Flow<List<ProjectEntity>> = dao.observeAllProjects()

    val mediaDir: File get() = File(context.filesDir, "media").apply { mkdirs() }
    val thumbDir: File get() = File(context.filesDir, "thumbnails").apply { mkdirs() }
    val audioDir: File get() = File(context.filesDir, "audio").apply { mkdirs() }
    val exportDir: File get() = File(context.filesDir, "exports").apply { mkdirs() }

    suspend fun getProject(id: String): ProjectEntity? = dao.getProjectById(id)

    suspend fun saveProject(project: ProjectEntity) = dao.upsertProject(
        project.copy(updatedAt = System.currentTimeMillis())
    )

    suspend fun renameProject(id: String, newTitle: String) =
        dao.renameProject(id, newTitle.trim().ifEmpty { "Untitled" }, System.currentTimeMillis())

    suspend fun duplicateProject(project: ProjectEntity): ProjectEntity {
        val copy = project.copy(
            id = UUID.randomUUID().toString(),
            title = "${project.title} (Copy)",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
        )
        dao.upsertProject(copy)
        return copy
    }

    suspend fun deleteProject(project: ProjectEntity) {
        dao.deleteProjectById(project.id)
        if (project.thumbnailPath.isNotBlank()) {
            runCatching { File(project.thumbnailPath).delete() }
        }
    }

    /**
     * Copies imported media from a content URI into app-internal storage so originals
     * remain completely untouched (non-destructive) and URIs persist across restarts.
     */
    suspend fun copyUriToInternal(
        uri: Uri,
        subdir: File = mediaDir,
        fallbackExt: String = "bin",
    ): Pair<File, String> = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "media_${System.currentTimeMillis()}.$fallbackExt"
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val uniqueName = "${UUID.randomUUID().toString().take(8)}_$safeName"
        val target = File(subdir, uniqueName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: error("Unable to read selected file.")
        target to displayName.substringBeforeLast('.')
    }

    suspend fun saveThumbnail(projectId: String, bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val outFile = File(thumbDir, "thumb_$projectId.jpg")
        val maxSide = 480
        val scale = (maxSide.toFloat() / maxOf(bitmap.width, bitmap.height)).coerceAtMost(1f)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
        }
        if (scaled !== bitmap) scaled.recycle()
        outFile.absolutePath
    }

    suspend fun calculateStorageBytes(): Long = withContext(Dispatchers.IO) {
        fun dirSize(d: File): Long = d.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        dirSize(mediaDir) + dirSize(thumbDir) + dirSize(audioDir) + dirSize(exportDir) + dirSize(context.cacheDir)
    }

    suspend fun clearTempExportsAndCache(): Long = withContext(Dispatchers.IO) {
        var cleared = 0L
        listOf(context.cacheDir, exportDir).forEach { dir ->
            dir.walkTopDown().filter { it.isFile }.forEach { f ->
                val len = f.length()
                if (f.delete()) cleared += len
            }
        }
        cleared
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
}
