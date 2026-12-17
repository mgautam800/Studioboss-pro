package com.example.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class StudioUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Studio Creator",
    val studioHandle: String = "@studioboss",
    val defaultAspectRatio: String = "16:9",
    val proTier: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudProjectBackup(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "Untitled Project",
    val projectType: String = "VIDEO",
    val aspectRatio: String = "16:9",
    val resolutionLabel: String = "1080p",
    val durationMs: Long = 0L,
    val clipCount: Long = 0L,
    val configMap: Map<String, Any?> = emptyMap(),
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPresetTemplate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Custom Preset",
    val category: String = "LUT",
    val lutName: String = "ORIGINAL",
    val speedPreset: String = "NORMAL",
    val transitionName: String = "NONE",
    val aspectRatio: String = "16:9",
    val brightness: Double = 0.0,
    val contrast: Double = 0.0,
    val saturation: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudExportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectName: String = "Export",
    val mediaType: String = "VIDEO",
    val format: String = "MP4",
    val resolution: String = "1080p",
    val fileSizeBytes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
