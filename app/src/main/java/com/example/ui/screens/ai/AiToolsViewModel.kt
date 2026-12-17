package com.example.ui.screens.ai

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ExportHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectType
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.AiMusicScore
import com.example.data.repository.AiStudioRepository
import com.example.data.repository.AiVideoDirectorPlan
import com.example.data.repository.ProjectRepository
import com.example.media.AudioEngine
import com.example.media.PhotoEngine
import com.example.media.VideoEngine
import com.example.media.VideoExportEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "AiToolsViewModel"

enum class AiPhotoMode(val label: String, val needsInputImage: Boolean, val description: String) {
    GENERATE("AI Generate", false, "Create new artwork from text using Gemini Nano Banana 2.1"),
    ENHANCE("Image Enhancer", true, "Sharpen details, balance dynamic range & studio clarity"),
    BG_REMOVE("BG Remover", true, "Isolate primary subject on a clean studio backdrop"),
    BG_REPLACE("BG Replace", true, "Replace the background with a custom AI environment"),
    PORTRAIT("Portrait FX", true, "Add pro studio rim lighting & shallow depth-of-field bokeh"),
    RESTORE("Photo Restore", true, "Repair scratches, noise & restore natural faded tones")
}

sealed interface AiPhotoState {
    data object Idle : AiPhotoState
    data object Loading : AiPhotoState
    data class Success(val bitmap: Bitmap, val summary: String) : AiPhotoState
    data class Error(val message: String) : AiPhotoState
}

sealed interface AiVideoState {
    data object Idle : AiVideoState
    data class Loading(val stepLabel: String) : AiVideoState
    data class PlanReady(
        val plan: AiVideoDirectorPlan,
        val renderedMp4Path: String? = null
    ) : AiVideoState
    data class Error(val message: String) : AiVideoState
}

sealed interface AiMusicState {
    data object Idle : AiMusicState
    data object Loading : AiMusicState
    data class Ready(
        val score: AiMusicScore,
        val wavFilePath: String,
        val waveformPeaks: List<Float>,
        val durationMs: Long
    ) : AiMusicState
    data class Error(val message: String) : AiMusicState
}

data class AiToolsUiState(
    val consentGranted: Boolean = false,
    val showConsentDialog: Boolean = false,
    val pendingConsentAction: (() -> Unit)? = null,
    val selectedPhotoMode: AiPhotoMode = AiPhotoMode.GENERATE,
    val inputPhotoBitmap: Bitmap? = null,
    val photoState: AiPhotoState = AiPhotoState.Idle,
    val videoState: AiVideoState = AiVideoState.Idle,
    val externalVideoEndpoint: String = "",
    val musicState: AiMusicState = AiMusicState.Idle,
    val isRecordingVoice: Boolean = false,
    val recordedVoicePath: String? = null,
    val statusMessage: String? = null
)

class AiToolsViewModel(
    private val appContext: Context,
    private val aiRepository: AiStudioRepository,
    private val projectRepository: ProjectRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiToolsUiState())
    val uiState: StateFlow<AiToolsUiState> = _uiState.asStateFlow()

    private var currentMusicSamples: ShortArray = ShortArray(0)
    private var voiceRecordJob: Job? = null
    @Volatile
    private var keepRecordingVoice = false

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                _uiState.update {
                    it.copy(
                        consentGranted = settings.aiCloudConsentGranted,
                        externalVideoEndpoint = settings.externalVideoApiEndpoint
                    )
                }
            }
        }
    }

    fun selectPhotoMode(mode: AiPhotoMode) {
        _uiState.update { it.copy(selectedPhotoMode = mode) }
    }

    fun setInputPhoto(uri: Uri) {
        viewModelScope.launch {
            val bmp = PhotoEngine.loadBitmapSafely(appContext, uri, maxDimension = 1024)
            _uiState.update {
                it.copy(
                    inputPhotoBitmap = bmp,
                    photoState = if (bmp == null) AiPhotoState.Error("Unable to decode image.") else AiPhotoState.Idle
                )
            }
        }
    }

    private fun runWithPrivacyConsent(action: () -> Unit) {
        if (_uiState.value.consentGranted) {
            action()
        } else {
            _uiState.update {
                it.copy(showConsentDialog = true, pendingConsentAction = action)
            }
        }
    }

    fun confirmConsent() {
        val pending = _uiState.value.pendingConsentAction
        viewModelScope.launch {
            settingsRepository.setAiCloudConsent(true)
            _uiState.update {
                it.copy(consentGranted = true, showConsentDialog = false, pendingConsentAction = null)
            }
            pending?.invoke()
        }
    }

    fun dismissConsent() {
        _uiState.update { it.copy(showConsentDialog = false, pendingConsentAction = null) }
    }

    fun runAiPhotoTask(customPrompt: String) {
        val mode = _uiState.value.selectedPhotoMode
        val input = _uiState.value.inputPhotoBitmap
        if (mode.needsInputImage && input == null) {
            _uiState.update { it.copy(photoState = AiPhotoState.Error("Please select an input photo first.")) }
            return
        }
        if (mode == AiPhotoMode.GENERATE && customPrompt.isBlank()) {
            _uiState.update { it.copy(photoState = AiPhotoState.Error("Please describe the image you want to generate.")) }
            return
        }

        runWithPrivacyConsent {
            viewModelScope.launch {
                _uiState.update { it.copy(photoState = AiPhotoState.Loading) }
                try {
                    val resultBitmap = when (mode) {
                        AiPhotoMode.GENERATE -> {
                            aiRepository.generateImageFromPrompt(customPrompt.trim())
                        }
                        AiPhotoMode.ENHANCE -> {
                            aiRepository.editImageWithPrompt(
                                input!!,
                                "Enhance image clarity, natural lighting, sharpness, and dynamic range while keeping the subject completely faithful. ${customPrompt.trim()}"
                            )
                        }
                        AiPhotoMode.BG_REMOVE -> {
                            aiRepository.editImageWithPrompt(
                                input!!,
                                "Isolate the main foreground subject cleanly and place it on a pure solid #FFFFFF studio white background with crisp edges."
                            )
                        }
                        AiPhotoMode.BG_REPLACE -> {
                            val bgDesc = customPrompt.ifBlank { "a sleek modern neon creative studio backdrop" }
                            aiRepository.editImageWithPrompt(
                                input!!,
                                "Keep the foreground subject intact and replace the entire background seamlessly with: $bgDesc"
                            )
                        }
                        AiPhotoMode.PORTRAIT -> {
                            aiRepository.editImageWithPrompt(
                                input!!,
                                "Apply professional portrait studio lighting, subtle rim light, natural skin texture, and creamy shallow depth-of-field bokeh. ${customPrompt.trim()}"
                            )
                        }
                        AiPhotoMode.RESTORE -> {
                            aiRepository.editImageWithPrompt(
                                input!!,
                                "Restore this photo by removing scratches, compression artifacts, noise, and color fading while preserving authentic facial and scene details."
                            )
                        }
                    }
                    _uiState.update {
                        it.copy(photoState = AiPhotoState.Success(resultBitmap, "${mode.label} complete"))
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.e(TAG, "AI Photo timed out", e)
                    _uiState.update {
                        it.copy(photoState = AiPhotoState.Error("AI processing timed out after 60s. Please retry."))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "AI Photo failed", e)
                    _uiState.update {
                        it.copy(photoState = AiPhotoState.Error(e.localizedMessage ?: "AI Photo operation failed."))
                    }
                }
            }
        }
    }

    fun exportAiPhotoResult() {
        val success = _uiState.value.photoState as? AiPhotoState.Success ?: return
        viewModelScope.launch {
            try {
                val fileName = "StudioBoss_AI_${System.currentTimeMillis()}.png"
                val outFile = File(projectRepository.exportsDir, fileName)
                PhotoEngine.saveBitmapToFile(success.bitmap, outFile, Bitmap.CompressFormat.PNG, 100)
                projectRepository.saveFileToMediaStore(
                    sourceFile = outFile,
                    displayName = fileName,
                    mimeType = "image/png",
                    relativeSubDir = "StudioBoss Pro"
                )
                projectRepository.recordExport(
                    ExportHistoryEntity(
                        projectName = "AI Photo (${_uiState.value.selectedPhotoMode.label})",
                        mediaType = ProjectType.AI_ART.name,
                        format = "PNG",
                        resolution = "${success.bitmap.width}x${success.bitmap.height}",
                        filePath = outFile.absolutePath,
                        fileSizeBytes = outFile.length()
                    )
                )
                projectRepository.saveProject(
                    ProjectEntity(
                        name = "AI ${_uiState.value.selectedPhotoMode.label}",
                        type = ProjectType.AI_ART.name,
                        sourceUri = Uri.fromFile(outFile).toString(),
                        thumbnailPath = outFile.absolutePath
                    )
                )
                _uiState.update { it.copy(statusMessage = "Saved AI image to Pictures/StudioBoss Pro") }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = e.localizedMessage ?: "Failed to save AI image") }
            }
        }
    }

    fun generateVideoStoryboardAndMp4(prompt: String, renderMp4Reel: Boolean) {
        if (prompt.isBlank()) {
            _uiState.update { it.copy(videoState = AiVideoState.Error("Enter a video concept or script prompt.")) }
            return
        }
        runWithPrivacyConsent {
            viewModelScope.launch {
                try {
                    _uiState.update { it.copy(videoState = AiVideoState.Loading("Generating AI script, captions & scene plan...")) }
                    val plan = aiRepository.generateVideoDirectorPlan(prompt.trim())
                    if (!renderMp4Reel) {
                        _uiState.update { it.copy(videoState = AiVideoState.PlanReady(plan, null)) }
                        return@launch
                    }

                    val sceneFiles = mutableListOf<File>()
                    try {
                        val scenesToRender = plan.scenes.take(3).ifEmpty { listOf(prompt.trim()) }
                        scenesToRender.forEachIndexed { idx, scenePrompt ->
                            _uiState.update {
                                it.copy(videoState = AiVideoState.Loading("Generating scene ${idx + 1}/${scenesToRender.size} via Nano Banana..."))
                            }
                            val bmp = aiRepository.generateImageFromPrompt(scenePrompt)
                            val f = File(appContext.cacheDir, "ai_scene_${idx}_${System.currentTimeMillis()}.jpg")
                            PhotoEngine.saveBitmapToFile(bmp, f, Bitmap.CompressFormat.JPEG, 92)
                            sceneFiles.add(f)
                        }

                        val outName = "StudioBoss_AIReel_${System.currentTimeMillis()}.mp4"
                        val outFile = File(projectRepository.exportsDir, outName)
                        _uiState.update { it.copy(videoState = AiVideoState.Loading("Encoding MP4 reel via Media3 Transformer...")) }

                        VideoEngine.exportImagesToMp4(appContext, sceneFiles, 3000L, outFile).collect { evt ->
                            when (evt) {
                                is VideoExportEvent.Progress -> {
                                    _uiState.update {
                                        it.copy(videoState = AiVideoState.Loading("Encoding MP4 reel... ${evt.percent}%"))
                                    }
                                }
                                is VideoExportEvent.Completed -> {
                                    projectRepository.saveFileToMediaStore(
                                        sourceFile = evt.outputFile,
                                        displayName = outName,
                                        mimeType = "video/mp4",
                                        relativeSubDir = "StudioBoss Pro"
                                    )
                                    projectRepository.recordExport(
                                        ExportHistoryEntity(
                                            projectName = plan.title,
                                            mediaType = ProjectType.VIDEO.name,
                                            format = "MP4",
                                            resolution = "720p",
                                            filePath = evt.outputFile.absolutePath,
                                            fileSizeBytes = evt.outputFile.length()
                                        )
                                    )
                                    _uiState.update {
                                        it.copy(
                                            videoState = AiVideoState.PlanReady(plan, evt.outputFile.absolutePath),
                                            statusMessage = "AI Short Video MP4 saved to Movies/StudioBoss Pro"
                                        )
                                    }
                                }
                                is VideoExportEvent.Failed -> {
                                    _uiState.update { it.copy(videoState = AiVideoState.Error(evt.message)) }
                                }
                            }
                        }
                    } finally {
                        sceneFiles.forEach { runCatching { it.delete() } }
                    }
                } catch (e: TimeoutCancellationException) {
                    _uiState.update { it.copy(videoState = AiVideoState.Error("AI Video request timed out.")) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "AI Video failed", e)
                    _uiState.update { it.copy(videoState = AiVideoState.Error(e.localizedMessage ?: "AI Video error")) }
                }
            }
        }
    }

    fun analyzeVideoForCaptionsAndEnhance(videoUri: Uri, prompt: String) {
        runWithPrivacyConsent {
            viewModelScope.launch {
                _uiState.update { it.copy(videoState = AiVideoState.Loading("Extracting video keyframe & analyzing...")) }
                try {
                    val keyframe = withContext(Dispatchers.IO) {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(appContext, videoUri)
                            retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        } finally {
                            runCatching { retriever.release() }
                        }
                    }
                    val plan = aiRepository.generateVideoDirectorPlan(
                        prompt = prompt.ifBlank { "Generate engaging automatic captions and optimal color enhancement values for this video." },
                        referenceFrame = keyframe
                    )
                    _uiState.update { it.copy(videoState = AiVideoState.PlanReady(plan, null)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(videoState = AiVideoState.Error(e.localizedMessage ?: "Video analysis failed"))
                    }
                }
            }
        }
    }

    fun generateAiMusic(prompt: String, instrumentalOnly: Boolean, includeDrums: Boolean) {
        if (prompt.isBlank()) {
            _uiState.update { it.copy(musicState = AiMusicState.Error("Describe the mood, genre, or song idea.")) }
            return
        }
        runWithPrivacyConsent {
            viewModelScope.launch {
                _uiState.update { it.copy(musicState = AiMusicState.Loading) }
                try {
                    val score = aiRepository.generateAiMusicScore(prompt.trim(), instrumentalOnly)
                    val audio = AudioEngine.synthesizeScoreToPcm(
                        bpm = score.bpm,
                        chordMidis = score.chordProgressions,
                        melodyMidis = score.melodyNotes,
                        includeDrums = includeDrums,
                        bars = 4
                    )
                    currentMusicSamples = audio.samples
                    appContext.cacheDir.listFiles { file ->
                        file.name.startsWith("ai_music_") && file.name.endsWith(".wav")
                    }?.forEach { it.delete() }
                    val wavFile = File(appContext.cacheDir, "ai_music_${System.currentTimeMillis()}.wav")
                    AudioEngine.writeWavFromSamples(wavFile, currentMusicSamples)
                    _uiState.update {
                        it.copy(
                            musicState = AiMusicState.Ready(
                                score = score,
                                wavFilePath = wavFile.absolutePath,
                                waveformPeaks = AudioEngine.extractWaveformPeaks(currentMusicSamples),
                                durationMs = audio.durationMs
                            )
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    _uiState.update { it.copy(musicState = AiMusicState.Error("AI composition timed out.")) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "AI Music failed", e)
                    _uiState.update { it.copy(musicState = AiMusicState.Error(e.localizedMessage ?: "AI Music failed")) }
                }
            }
        }
    }

    fun startVoiceCapture() {
        if (_uiState.value.isRecordingVoice) return
        keepRecordingVoice = true
        val voiceFile = File(projectRepository.projectsDir, "ai_vocal_${System.currentTimeMillis()}.wav")
        _uiState.update { it.copy(isRecordingVoice = true, statusMessage = "Recording vocals...") }
        voiceRecordJob = viewModelScope.launch {
            try {
                AudioEngine.recordVoiceToWav(voiceFile) { keepRecordingVoice }.collect { }
                _uiState.update {
                    it.copy(
                        isRecordingVoice = false,
                        recordedVoicePath = voiceFile.absolutePath,
                        statusMessage = "Vocal take captured"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isRecordingVoice = false, statusMessage = e.localizedMessage ?: "Voice capture error")
                }
            }
        }
    }

    fun stopVoiceCapture() {
        keepRecordingVoice = false
    }

    fun exportAiMusic(asM4a: Boolean) {
        val ready = _uiState.value.musicState as? AiMusicState.Ready ?: return
        if (currentMusicSamples.isEmpty()) return
        viewModelScope.launch {
            try {
                val ext = if (asM4a) "m4a" else "wav"
                val mime = if (asM4a) "audio/mp4" else "audio/wav"
                val fileName = "StudioBoss_AIMusic_${System.currentTimeMillis()}.$ext"
                val outFile = File(projectRepository.exportsDir, fileName)
                if (asM4a) {
                    AudioEngine.exportM4aFromSamples(outFile, currentMusicSamples)
                } else {
                    AudioEngine.writeWavFromSamples(outFile, currentMusicSamples)
                }
                projectRepository.saveFileToMediaStore(
                    sourceFile = outFile,
                    displayName = fileName,
                    mimeType = mime,
                    relativeSubDir = "StudioBoss Pro"
                )
                projectRepository.recordExport(
                    ExportHistoryEntity(
                        projectName = ready.score.title,
                        mediaType = ProjectType.AI_MUSIC.name,
                        format = ext.uppercase(),
                        resolution = "${ready.score.bpm} BPM",
                        filePath = outFile.absolutePath,
                        fileSizeBytes = outFile.length()
                    )
                )
                projectRepository.saveProject(
                    ProjectEntity(
                        name = ready.score.title,
                        type = ProjectType.AI_MUSIC.name,
                        sourceUri = Uri.fromFile(outFile).toString(),
                        durationMs = ready.durationMs
                    )
                )
                _uiState.update { it.copy(statusMessage = "Exported ${ready.score.title} ($ext) to Music/StudioBoss Pro") }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = e.localizedMessage ?: "Music export failed") }
            }
        }
    }

    fun reportStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        keepRecordingVoice = false
        voiceRecordJob?.cancel()
    }

    companion object {
        fun factory(
            context: Context,
            aiRepository: AiStudioRepository,
            projectRepository: ProjectRepository,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AiToolsViewModel(
                    context.applicationContext,
                    aiRepository,
                    projectRepository,
                    settingsRepository
                ) as T
            }
        }
    }
}
