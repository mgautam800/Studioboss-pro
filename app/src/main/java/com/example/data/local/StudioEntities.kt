package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ProjectType(val label: String) {
    PHOTO("Photo"),
    VIDEO("Video"),
    AUDIO("Audio"),
    AI_ART("AI Art"),
    AI_MUSIC("AI Music")
}

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String, // ProjectType.name
    val sourceUri: String,
    val thumbnailPath: String = "",
    val stateJson: String = "{}",
    val durationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "export_history")
data class ExportHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectName: String,
    val mediaType: String, // PHOTO, VIDEO, AUDIO
    val format: String,    // JPEG, PNG, MP4, WAV, M4A
    val resolution: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val exportedAt: Long = System.currentTimeMillis()
)
