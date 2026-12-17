package com.example.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudStudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        require(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing cloud storage." }
        return uid
    }

    private fun safeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(96)
            .ifBlank { "doc_${System.currentTimeMillis()}" }
        return cleaned
    }

    fun observeProfile(userId: String): Flow<StudioUserProfile?> {
        if (userId.isBlank()) {
            throw IllegalArgumentException("User ID must not be blank.")
        }
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(StudioUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                }
                throw error
            }
    }

    fun observeCloudProjects(userId: String): Flow<List<CloudProjectBackup>> {
        if (userId.isBlank()) throw IllegalArgumentException("User ID must not be blank.")
        val path = "users/$userId/cloudProjects"
        return db.collection("users").document(userId).collection("cloudProjects")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudProjectBackup::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observePresets(userId: String): Flow<List<CloudPresetTemplate>> {
        if (userId.isBlank()) throw IllegalArgumentException("User ID must not be blank.")
        val path = "users/$userId/presets"
        return db.collection("users").document(userId).collection("presets")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudPresetTemplate::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeCloudExports(userId: String): Flow<List<CloudExportRecord>> {
        if (userId.isBlank()) throw IllegalArgumentException("User ID must not be blank.")
        val path = "users/$userId/cloudExports"
        return db.collection("users").document(userId).collection("cloudExports")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudExportRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun ensureUserProfile(
        displayName: String,
        proTier: Boolean,
        defaultAspectRatio: String = "16:9"
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val safeName = displayName.trim().ifBlank { "Studio Creator" }.take(80)
            val safeHandle = ("@" + safeName.lowercase().replace(Regex("[^a-z0-9]"), "")
                .ifBlank { "studioboss" }).take(40)
            val ratio = defaultAspectRatio.takeIf { it in setOf("16:9", "9:16", "1:1", "4:5", "21:9") } ?: "16:9"

            val existingSnap = ref.get().await()
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "studioHandle" to safeHandle,
                    "defaultAspectRatio" to ratio,
                    "proTier" to proTier,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                ref.update(
                    mapOf(
                        "displayName" to safeName,
                        "proTier" to proTier,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDefaultAspectRatio(aspectRatio: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ratio = aspectRatio.takeIf { it in setOf("16:9", "9:16", "1:1", "4:5", "21:9") } ?: "16:9"
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "defaultAspectRatio" to ratio,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncProjectToCloud(
        docId: String,
        name: String,
        projectType: String,
        aspectRatio: String,
        resolutionLabel: String,
        durationMs: Long,
        clipCount: Long,
        configMap: Map<String, Any>,
        tags: List<String> = emptyList()
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloudProjects"
        return try {
            val uid = requireUserId()
            val cleanDocId = safeId(docId)
            val ref = db.collection("users").document(uid).collection("cloudProjects").document(cleanDocId)
            docPath = ref.path

            val safeName = name.trim().ifBlank { "Untitled Project" }.take(100)
            val validType = projectType.takeIf { it in setOf("PHOTO", "VIDEO", "AUDIO", "AI_ART", "AI_MUSIC") } ?: "VIDEO"
            val safeRatio = aspectRatio.trim().ifBlank { "16:9" }.take(20)
            val safeRes = resolutionLabel.trim().ifBlank { "1080p" }.take(20)
            val safeDur = durationMs.coerceIn(0L, 86_400_000L)
            val safeClips = clipCount.coerceIn(0L, 100L)
            val safeTags = tags.map { it.trim() }.filter { it.isNotBlank() }.take(10)

            val existingSnap = ref.get().await()
            if (!existingSnap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "name" to safeName,
                    "projectType" to validType,
                    "aspectRatio" to safeRatio,
                    "resolutionLabel" to safeRes,
                    "durationMs" to safeDur,
                    "clipCount" to safeClips,
                    "configMap" to configMap.filterValues { it != null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeTags.isNotEmpty()) {
                    payload["tags"] = safeTags
                }
                ref.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "name" to safeName,
                    "projectType" to validType,
                    "aspectRatio" to safeRatio,
                    "resolutionLabel" to safeRes,
                    "durationMs" to safeDur,
                    "clipCount" to safeClips,
                    "configMap" to configMap.filterValues { it != null },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeTags.isNotEmpty()) {
                    updates["tags"] = safeTags
                }
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCloudPreset(
        title: String,
        category: String,
        lutName: String,
        speedPreset: String,
        transitionName: String,
        aspectRatio: String,
        brightness: Double,
        contrast: Double,
        saturation: Double
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/presets"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("presets").document()
            docPath = ref.path
            val safeCat = category.takeIf {
                it in setOf("LUT", "SPEED_CURVE", "VIDEO_TEMPLATE", "AUDIO_CHAIN", "PHOTO_LOOK")
            } ?: "LUT"
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "Studio Preset" }.take(80),
                "category" to safeCat,
                "lutName" to lutName.take(40),
                "speedPreset" to speedPreset.take(40),
                "transitionName" to transitionName.take(40),
                "aspectRatio" to aspectRatio.trim().ifBlank { "16:9" }.take(20),
                "brightness" to brightness.coerceIn(-1.0, 1.0),
                "contrast" to contrast.coerceIn(-1.0, 2.0),
                "saturation" to saturation.coerceIn(-100.0, 100.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordCloudExport(
        projectName: String,
        mediaType: String,
        format: String,
        resolution: String,
        fileSizeBytes: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloudExports"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("cloudExports").document()
            docPath = ref.path
            val safeMedia = mediaType.takeIf { it in setOf("PHOTO", "VIDEO", "AUDIO") } ?: "VIDEO"
            val safeFmt = format.uppercase().takeIf { it in setOf("JPEG", "PNG", "MP4", "WAV", "M4A") } ?: "MP4"
            val payload = mapOf(
                "userId" to uid,
                "projectName" to projectName.trim().ifBlank { "Studio Export" }.take(100),
                "mediaType" to safeMedia,
                "format" to safeFmt,
                "resolution" to resolution.trim().ifBlank { "1080p" }.take(30),
                "fileSizeBytes" to fileSizeBytes.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloudProjects/$projectId"
        return try {
            val uid = requireUserId()
            val cleanId = safeId(projectId)
            val ref = db.collection("users").document(uid).collection("cloudProjects").document(cleanId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudPreset(presetId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/presets/$presetId"
        return try {
            val uid = requireUserId()
            val cleanId = safeId(presetId)
            val ref = db.collection("users").document(uid).collection("presets").document(cleanId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
