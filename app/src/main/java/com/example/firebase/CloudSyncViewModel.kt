package com.example.firebase

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ProjectEntity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

private const val TAG = "CloudSyncVM"
private const val STOP_TIMEOUT_MS = 5000L

class CloudSyncViewModel(
    private val repository: CloudStudioRepository,
    private val currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.toCloudUiState(errorFallback: String): StateFlow<CloudUiState<T>> =
        map<T, CloudUiState<T>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, errorFallback, root)
                emit(CloudUiState.Error(root.localizedMessage ?: errorFallback))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = CloudUiState.Loading
            )

    val profileState: StateFlow<CloudUiState<StudioUserProfile?>> =
        repository.observeProfile(currentUserId).toCloudUiState("Failed to load cloud profile")

    val cloudProjectsState: StateFlow<CloudUiState<List<CloudProjectBackup>>> =
        repository.observeCloudProjects(currentUserId).toCloudUiState("Failed to sync cloud projects")

    val presetsState: StateFlow<CloudUiState<List<CloudPresetTemplate>>> =
        repository.observePresets(currentUserId).toCloudUiState("Failed to load cloud presets")

    val cloudExportsState: StateFlow<CloudUiState<List<CloudExportRecord>>> =
        repository.observeCloudExports(currentUserId).toCloudUiState("Failed to load cloud export ledger")

    private val _syncStatus = MutableStateFlow<String?>(null)
    val syncStatus: StateFlow<String?> = _syncStatus.asStateFlow()

    fun bootstrapProfile(displayName: String, proTier: Boolean) {
        viewModelScope.launch {
            repository.ensureUserProfile(displayName, proTier)
        }
    }

    fun updateDefaultAspectRatio(ratio: String) {
        viewModelScope.launch {
            repository.updateDefaultAspectRatio(ratio)
                .onSuccess { _syncStatus.value = "Default aspect ratio synced ($ratio)" }
                .onFailure { _syncStatus.value = it.localizedMessage ?: "Failed to update aspect ratio" }
        }
    }

    fun syncLocalProject(project: ProjectEntity, aspectRatio: String = "16:9", resolution: String = "1080p") {
        viewModelScope.launch {
            val configMap = mapOf(
                "localId" to project.id,
                "sourceUri" to project.sourceUri.take(200),
                "hasThumbnail" to project.thumbnailPath.isNotBlank(),
                "summaryLength" to project.stateJson.length.toLong()
            )
            repository.syncProjectToCloud(
                docId = "local_${project.id}",
                name = project.name,
                projectType = project.type,
                aspectRatio = aspectRatio,
                resolutionLabel = resolution,
                durationMs = project.durationMs,
                clipCount = 1L,
                configMap = configMap,
                tags = listOf(project.type.lowercase(), "studioboss")
            ).onSuccess {
                _syncStatus.value = "Synced \"${project.name}\" to Cloud"
            }.onFailure {
                _syncStatus.value = it.localizedMessage ?: "Cloud sync failed"
            }
        }
    }

    fun savePreset(
        title: String,
        category: String,
        lutName: String,
        speedPreset: String,
        transitionName: String,
        aspectRatio: String,
        brightness: Double,
        contrast: Double,
        saturation: Double
    ) {
        viewModelScope.launch {
            repository.saveCloudPreset(
                title = title,
                category = category,
                lutName = lutName,
                speedPreset = speedPreset,
                transitionName = transitionName,
                aspectRatio = aspectRatio,
                brightness = brightness,
                contrast = contrast,
                saturation = saturation
            ).onSuccess {
                _syncStatus.value = "Saved preset \"$title\" to Cloud"
            }.onFailure {
                _syncStatus.value = it.localizedMessage ?: "Failed to save preset"
            }
        }
    }

    fun syncVideoRecipe(
        docId: String,
        projectName: String,
        aspectRatio: String,
        resolution: String,
        durationMs: Long,
        clipCount: Long,
        configMap: Map<String, Any>,
        tags: List<String> = listOf("video", "kinemaster_vn", "studioboss")
    ) {
        viewModelScope.launch {
            repository.syncProjectToCloud(
                docId = docId,
                name = projectName,
                projectType = "VIDEO",
                aspectRatio = aspectRatio,
                resolutionLabel = resolution,
                durationMs = durationMs,
                clipCount = clipCount,
                configMap = configMap,
                tags = tags
            ).onSuccess {
                _syncStatus.value = "Backed up \"$projectName\" timeline to Cloud"
            }.onFailure {
                _syncStatus.value = it.localizedMessage ?: "Cloud backup failed"
            }
        }
    }

    fun recordCloudExport(
        projectName: String,
        mediaType: String,
        format: String,
        resolution: String,
        fileSizeBytes: Long
    ) {
        viewModelScope.launch {
            repository.recordCloudExport(
                projectName = projectName,
                mediaType = mediaType,
                format = format,
                resolution = resolution,
                fileSizeBytes = fileSizeBytes
            )
        }
    }

    fun deleteCloudProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteCloudProject(projectId)
                .onSuccess { _syncStatus.value = "Removed cloud backup" }
                .onFailure { _syncStatus.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    fun deleteCloudPreset(presetId: String) {
        viewModelScope.launch {
            repository.deleteCloudPreset(presetId)
                .onSuccess { _syncStatus.value = "Removed cloud preset" }
                .onFailure { _syncStatus.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    fun clearStatus() {
        _syncStatus.value = null
    }

    companion object {
        fun factory(
            repository: CloudStudioRepository,
            currentUserId: String
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CloudSyncViewModel(repository, currentUserId) as T
            }
        }
    }
}
