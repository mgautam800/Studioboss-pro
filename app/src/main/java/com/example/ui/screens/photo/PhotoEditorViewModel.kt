package com.example.ui.screens.photo

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ExportHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectType
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.ProjectRepository
import com.example.firebase.CloudSyncViewModel
import com.example.media.CropAspect
import com.example.media.DrawStroke
import com.example.media.PhotoEditState
import com.example.media.PhotoEngine
import com.example.media.PhotoFilterPreset
import com.example.media.PhotoFramePreset
import com.example.media.PhotoStickerOverlay
import com.example.media.PhotoTextOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class PhotoToolTab(val label: String) {
    ADJUST("Adjust"),
    FILTERS("Filters"),
    TRANSFORM("Crop/Rot"),
    TEXT("Text"),
    STICKERS("Stickers"),
    DRAW("Draw")
}

data class PhotoEditorUiState(
    val projectId: Long = 0L,
    val projectName: String = "Untitled Photo",
    val sourceUriString: String? = null,
    val originalPreview: Bitmap? = null,
    val editedPreview: Bitmap? = null,
    val editState: PhotoEditState = PhotoEditState(),
    val activeTab: PhotoToolTab = PhotoToolTab.ADJUST,
    val showBefore: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isLoading: Boolean = false,
    val isExporting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val activeBrushColor: Int = android.graphics.Color.parseColor("#7C4DFF"),
    val activeBrushWidth: Float = 0.012f
)

class PhotoEditorViewModel(
    private val appContext: Context,
    private val projectRepository: ProjectRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PhotoEditorUiState())
    val uiState: StateFlow<PhotoEditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<PhotoEditState>()
    private val redoStack = ArrayDeque<PhotoEditState>()
    private var renderJob: Job? = null

    fun loadProject(projectId: Long?) {
        if (projectId == null || projectId <= 0L) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val entity = projectRepository.getProjectById(projectId)
            if (entity == null || entity.sourceUri.isBlank()) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Project source photo not found.") }
                return@launch
            }
            val uri = Uri.parse(entity.sourceUri)
            val bmp = PhotoEngine.loadBitmapSafely(appContext, uri, maxDimension = 1280)
            if (bmp == null) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Unable to decode saved image.") }
                return@launch
            }
            val parsedState = PhotoEditState.fromJson(entity.stateJson)
            undoStack.clear()
            redoStack.clear()
            _uiState.update {
                it.copy(
                    projectId = entity.id,
                    projectName = entity.name,
                    sourceUriString = entity.sourceUri,
                    originalPreview = bmp,
                    editState = parsedState,
                    isLoading = false
                )
            }
            schedulePreviewRender(immediate = true)
        }
    }

    fun importImage(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val localFile = projectRepository.copyUriToProjectStorage(uri, "photo_src", "jpg")
                val localUri = Uri.fromFile(localFile)
                val bmp = PhotoEngine.loadBitmapSafely(appContext, localUri, maxDimension = 1280)
                if (bmp == null) {
                    _uiState.update { it.copy(isLoading = false, errorMessage = "Could not decode selected image.") }
                    return@launch
                }
                undoStack.clear()
                redoStack.clear()
                val freshState = PhotoEditState()
                _uiState.update {
                    it.copy(
                        projectId = 0L,
                        projectName = "Photo ${System.currentTimeMillis() % 10000}",
                        sourceUriString = localUri.toString(),
                        originalPreview = bmp,
                        editedPreview = bmp,
                        editState = freshState,
                        canUndo = false,
                        canRedo = false,
                        isLoading = false,
                        statusMessage = "Image imported safely (original preserved)"
                    )
                }
                schedulePreviewRender(immediate = true)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Import failed")
                }
            }
        }
    }

    fun selectTab(tab: PhotoToolTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleBeforeAfter(showBefore: Boolean) {
        _uiState.update { it.copy(showBefore = showBefore) }
    }

    fun updateState(recordUndo: Boolean = true, transform: (PhotoEditState) -> PhotoEditState) {
        val current = _uiState.value.editState
        val next = transform(current)
        if (next == current) return
        if (recordUndo) {
            if (undoStack.size >= 30) undoStack.removeFirst()
            undoStack.addLast(current)
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                editState = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender()
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_uiState.value.editState)
        _uiState.update {
            it.copy(
                editState = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender(immediate = true)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_uiState.value.editState)
        _uiState.update {
            it.copy(
                editState = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender(immediate = true)
    }

    fun setFilter(preset: PhotoFilterPreset) = updateState { it.copy(filterPreset = preset) }
    fun setFramePreset(preset: PhotoFramePreset) = updateState { it.copy(framePreset = preset) }
    fun setCrop(aspect: CropAspect) = updateState { it.copy(cropAspect = aspect) }
    fun rotate90() = updateState { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    fun flipH() = updateState { it.copy(flipHorizontal = !it.flipHorizontal) }
    fun flipV() = updateState { it.copy(flipVertical = !it.flipVertical) }

    fun addTextOverlay(text: String, colorArgb: Int, fontSizeSp: Float = 28f) {
        if (text.isBlank()) return
        updateState {
            it.copy(
                textOverlays = it.textOverlays + PhotoTextOverlay(
                    text = text.trim(),
                    colorArgb = colorArgb,
                    fontSizeSp = fontSizeSp,
                    xFraction = 0.5f,
                    yFraction = 0.5f - (it.textOverlays.size * 0.08f).coerceAtMost(0.3f)
                )
            )
        }
    }

    fun removeLastTextOverlay() = updateState {
        if (it.textOverlays.isEmpty()) it else it.copy(textOverlays = it.textOverlays.dropLast(1))
    }

    fun addSticker(symbol: String) = updateState {
        it.copy(
            stickers = it.stickers + PhotoStickerOverlay(
                symbol = symbol,
                xFraction = 0.5f,
                yFraction = 0.42f + (it.stickers.size * 0.06f).coerceAtMost(0.25f)
            )
        )
    }

    fun removeLastSticker() = updateState {
        if (it.stickers.isEmpty()) it else it.copy(stickers = it.stickers.dropLast(1))
    }

    fun setBrushColor(colorArgb: Int) {
        _uiState.update { it.copy(activeBrushColor = colorArgb) }
    }

    fun setBrushWidth(widthFraction: Float) {
        _uiState.update { it.copy(activeBrushWidth = widthFraction) }
    }

    fun addDrawStroke(points: List<Pair<Float, Float>>) {
        if (points.size < 2) return
        val color = _uiState.value.activeBrushColor
        val width = _uiState.value.activeBrushWidth
        updateState {
            it.copy(strokes = it.strokes + DrawStroke(points, color, width))
        }
    }

    fun clearDrawings() = updateState { it.copy(strokes = emptyList()) }

    fun resetAllEdits() = updateState { PhotoEditState() }

    private fun schedulePreviewRender(immediate: Boolean = false) {
        val original = _uiState.value.originalPreview ?: return
        val stateSnapshot = _uiState.value.editState
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (!immediate) delay(45L)
            val rendered = PhotoEngine.renderEditedBitmap(original, stateSnapshot, isPreview = true)
            _uiState.update { it.copy(editedPreview = rendered) }
        }
    }

    fun saveProject(customName: String? = null) {
        val state = _uiState.value
        val sourceUri = state.sourceUriString ?: return
        viewModelScope.launch {
            try {
                val thumbFile = File(
                    projectRepository.projectsDir,
                    "photo_thumb_${System.currentTimeMillis()}.jpg"
                )
                val preview = state.editedPreview ?: state.originalPreview
                if (preview != null) {
                    PhotoEngine.saveBitmapToFile(preview, thumbFile, Bitmap.CompressFormat.JPEG, 82)
                }
                val finalName = customName?.takeIf { it.isNotBlank() } ?: state.projectName
                val newId = projectRepository.saveProject(
                    ProjectEntity(
                        id = state.projectId,
                        name = finalName,
                        type = ProjectType.PHOTO.name,
                        sourceUri = sourceUri,
                        thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else "",
                        stateJson = state.editState.toJson(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                _uiState.update {
                    it.copy(
                        projectId = newId,
                        projectName = finalName,
                        statusMessage = "Project saved locally ($finalName)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to save project") }
            }
        }
    }

    fun exportPhoto(
        asPng: Boolean,
        highResolution: Boolean,
        cloudSyncViewModel: CloudSyncViewModel? = null
    ) {
        val state = _uiState.value
        val sourceUriStr = state.sourceUriString ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, errorMessage = null) }
            try {
                val settings = settingsRepository.settingsFlow.first()
                val maxDim = if (highResolution) 4096 else 1920
                val fullSrc = PhotoEngine.loadBitmapSafely(appContext, Uri.parse(sourceUriStr), maxDim)
                    ?: state.originalPreview
                    ?: throw IllegalStateException("Cannot load source image for export")

                val rendered = PhotoEngine.renderEditedBitmap(fullSrc, state.editState, isPreview = false)
                if (fullSrc !== state.originalPreview) {
                    withContext(Dispatchers.Default) { fullSrc.recycle() }
                }

                val ext = if (asPng) "png" else "jpg"
                val mime = if (asPng) "image/png" else "image/jpeg"
                val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                val fileName = "StudioBoss_${System.currentTimeMillis()}.$ext"
                val outFile = File(projectRepository.exportsDir, fileName)
                PhotoEngine.saveBitmapToFile(rendered, outFile, format, settings.exportQuality)

                projectRepository.saveFileToMediaStore(
                    sourceFile = outFile,
                    displayName = fileName,
                    mimeType = mime,
                    relativeSubDir = "StudioBoss Pro"
                )

                val resLabel = "${rendered.width}x${rendered.height}"
                projectRepository.recordExport(
                    ExportHistoryEntity(
                        projectName = state.projectName,
                        mediaType = ProjectType.PHOTO.name,
                        format = ext.uppercase(),
                        resolution = resLabel,
                        filePath = outFile.absolutePath,
                        fileSizeBytes = outFile.length()
                    )
                )
                cloudSyncViewModel?.recordCloudExport(
                    projectName = state.projectName,
                    mediaType = "PHOTO",
                    format = ext.uppercase(),
                    resolution = resLabel,
                    fileSizeBytes = outFile.length()
                )
                withContext(Dispatchers.Default) { rendered.recycle() }

                _uiState.update {
                    it.copy(
                        isExporting = false,
                        statusMessage = "Exported ${ext.uppercase()} to Pictures/StudioBoss Pro"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isExporting = false, errorMessage = e.localizedMessage ?: "Export failed")
                }
            }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        renderJob?.cancel()
    }

    companion object {
        fun factory(
            context: Context,
            projectRepository: ProjectRepository,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PhotoEditorViewModel(
                    context.applicationContext,
                    projectRepository,
                    settingsRepository
                ) as T
            }
        }
    }
}
