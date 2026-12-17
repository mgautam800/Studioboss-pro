package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.local.ExportHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.StudioDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

data class StorageStats(
    val projectsBytes: Long,
    val exportsBytes: Long,
    val cacheBytes: Long,
    val availableDeviceBytes: Long
) {
    val totalAppBytes: Long get() = projectsBytes + exportsBytes + cacheBytes
}

class ProjectRepository(
    private val context: Context,
    private val dao: StudioDao
) {
    val allProjects: Flow<List<ProjectEntity>> = dao.getAllProjects()
    val recentProjects: Flow<List<ProjectEntity>> = dao.getRecentProjects(8)
    val allExports: Flow<List<ExportHistoryEntity>> = dao.getAllExports()

    val projectsDir: File
        get() = File(context.filesDir, "projects").apply { if (!exists()) mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { if (!exists()) mkdirs() }

    suspend fun getProjectById(id: Long): ProjectEntity? = dao.getProjectById(id)

    suspend fun saveProject(project: ProjectEntity): Long = withContext(Dispatchers.IO) {
        if (project.id == 0L) {
            dao.insertProject(project)
        } else {
            val updated = project.copy(updatedAt = System.currentTimeMillis())
            dao.updateProject(updated)
            updated.id
        }
    }

    suspend fun renameProject(id: Long, newName: String) {
        if (newName.isNotBlank()) {
            dao.renameProject(id, newName.trim())
        }
    }

    suspend fun duplicateProject(project: ProjectEntity): Long = withContext(Dispatchers.IO) {
        val copyThumb = if (project.thumbnailPath.isNotBlank() && File(project.thumbnailPath).exists()) {
            val dest = File(projectsDir, "thumb_${System.currentTimeMillis()}.jpg")
            File(project.thumbnailPath).copyTo(dest, overwrite = true)
            dest.absolutePath
        } else {
            ""
        }
        val duplicate = project.copy(
            id = 0,
            name = "${project.name} (Copy)",
            thumbnailPath = copyThumb,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        dao.insertProject(duplicate)
    }

    suspend fun deleteProject(project: ProjectEntity) = withContext(Dispatchers.IO) {
        if (project.thumbnailPath.isNotBlank()) {
            runCatching { File(project.thumbnailPath).delete() }
        }
        dao.deleteProjectById(project.id)
    }

    suspend fun recordExport(export: ExportHistoryEntity): Long = dao.insertExport(export)

    suspend fun deleteExport(export: ExportHistoryEntity) = withContext(Dispatchers.IO) {
        runCatching { File(export.filePath).delete() }
        dao.deleteExportById(export.id)
    }

    suspend fun clearExports() = withContext(Dispatchers.IO) {
        exportsDir.listFiles()?.forEach { it.delete() }
        dao.clearExportHistory()
    }

    suspend fun copyUriToProjectStorage(uri: Uri, prefix: String, extension: String): File =
        withContext(Dispatchers.IO) {
            val outFile = File(projectsDir, "${prefix}_${System.currentTimeMillis()}.$extension")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("Unable to open selected file")
            outFile
        }

    suspend fun saveFileToMediaStore(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        relativeSubDir: String
    ): Uri? = withContext(Dispatchers.IO) {
        val collection = when {
            mimeType.startsWith("image/") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
            }
            mimeType.startsWith("video/") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
            }
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
            }
        }

        val rootFolder = when {
            mimeType.startsWith("image/") -> Environment.DIRECTORY_PICTURES
            mimeType.startsWith("video/") -> Environment.DIRECTORY_MOVIES
            else -> Environment.DIRECTORY_MUSIC
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$rootFolder/$relativeSubDir")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        return@withContext try {
            val itemUri = resolver.insert(collection, values) ?: return@withContext null
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(itemUri, done, null, null)
                }
                itemUri
            } catch (_: Exception) {
                runCatching { resolver.delete(itemUri, null, null) }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun createShareIntent(file: File, mimeType: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun getStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        StorageStats(
            projectsBytes = dirSize(projectsDir),
            exportsBytes = dirSize(exportsDir),
            cacheBytes = dirSize(context.cacheDir),
            availableDeviceBytes = context.filesDir.usableSpace
        )
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
