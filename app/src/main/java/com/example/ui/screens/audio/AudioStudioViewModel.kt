package com.example.ui.screens.audio

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ExportHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectType
import com.example.data.repository.ProjectRepository
import com.example.firebase.CloudSyncViewModel
import com.example.media.AudioEngine
import com.example.media.VoiceFxPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

data class AudioStudioUiState(
    val projectId: Long = 0L,
    val projectName: String = "Untitled Audio",
    val previewFilePath: String? = null,
    val durationMs: Long = 0L,
    val waveformPeaks: List<Float> = List(72) { 0.08f },
    val liveMeterHistory: List<Float> = emptyList(),
    val isRecording: Boolean = false,
    val trimStartFraction: Float = 0f,
    val trimEndFraction: Float = 1f,
    val volumeGain: Float = 1.0f,
    val fadeInMs: Int = 0,
    val fadeOutMs: Int = 0,
    val speed: Float = 1.0f,
    val bassDb: Float = 0f,
    val midDb: Float = 0f,
    val trebleDb: Float = 0f,
    val echoStrength: Float = 0f,
    val normalizeAudio: Boolean = false,
    val voiceFx: VoiceFxPreset = VoiceFxPreset.NATURAL,
    val isLoading: Boolean = false,
    val isExporting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class AudioStudioViewModel(
    private val appContext: Context,
    private val projectRepository: ProjectRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AudioStudioUiState())
    val uiState: StateFlow<AudioStudioUiState> = _uiState.asStateFlow()

    private var currentSamples: ShortArray = ShortArray(0)
    private var recordingJob: Job? = null
    @Volatile
    private var keepRecording = false

    fun loadProject(projectId: Long?) {
        if (projectId == null || projectId <= 0L) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val entity = projectRepository.getProjectById(projectId)
                    ?: throw IllegalStateException("Audio project not found")
                val decoded = AudioEngine.decodeUriToPcm(appContext, Uri.parse(entity.sourceUri))
                currentSamples = decoded.samples
                val obj = runCatching { JSONObject(entity.stateJson) }.getOrNull()
                val vol = obj?.optDouble("volume", 1.0)?.toFloat() ?: 1.0f
                val fadeIn = obj?.optInt("fadeInMs", 0) ?: 0
                val fadeOut = obj?.optInt("fadeOutMs", 0) ?: 0
                val speed = obj?.optDouble("speed", 1.0)?.toFloat() ?: 1.0f
                val bass = obj?.optDouble("bassDb", 0.0)?.toFloat() ?: 0f
                val mid = obj?.optDouble("midDb", 0.0)?.toFloat() ?: 0f
                val treble = obj?.optDouble("trebleDb", 0.0)?.toFloat() ?: 0f
                val echo = obj?.optDouble("echo", 0.0)?.toFloat() ?: 0f
                val norm = obj?.optBoolean("normalize", false) ?: false
                val vfx = runCatching {
                    VoiceFxPreset.valueOf(obj?.optString("voiceFx", "NATURAL") ?: "NATURAL")
                }.getOrDefault(VoiceFxPreset.NATURAL)

                val previewFile = writePreviewWav(currentSamples)
                _uiState.update {
                    it.copy(
                        projectId = entity.id,
                        projectName = entity.name,
                        previewFilePath = previewFile.absolutePath,
                        durationMs = decoded.durationMs,
                        waveformPeaks = AudioEngine.extractWaveformPeaks(currentSamples),
                        volumeGain = vol,
                        fadeInMs = fadeIn,
                        fadeOutMs = fadeOut,
                        speed = speed,
                        bassDb = bass,
                        midDb = mid,
                        trebleDb = treble,
                        echoStrength = echo,
                        normalizeAudio = norm,
                        voiceFx = vfx,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Failed to load audio project")
                }
            }
        }
    }

    fun startRecording() {
        if (_uiState.value.isRecording) return
        keepRecording = true
        val outFile = File(projectRepository.projectsDir, "rec_${System.currentTimeMillis()}.wav")
        _uiState.update {
            it.copy(
                isRecording = true,
                liveMeterHistory = emptyList(),
                errorMessage = null,
                statusMessage = "Recording microphone audio..."
            )
        }
        recordingJob = viewModelScope.launch {
            try {
                AudioEngine.recordVoiceToWav(outFile) { keepRecording }.collect { level ->
                    _uiState.update { st ->
                        val updated = (st.liveMeterHistory + (level * 4f).coerceIn(0.05f, 1f)).takeLast(64)
                        st.copy(liveMeterHistory = updated)
                    }
                }
                val decoded = AudioEngine.decodeUriToPcm(appContext, Uri.fromFile(outFile))
                currentSamples = decoded.samples
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        previewFilePath = outFile.absolutePath,
                        durationMs = decoded.durationMs,
                        waveformPeaks = AudioEngine.extractWaveformPeaks(currentSamples),
                        trimStartFraction = 0f,
                        trimEndFraction = 1f,
                        projectName = "Voice Rec ${System.currentTimeMillis() % 1000}",
                        statusMessage = "Recording saved (${decoded.durationMs / 1000}s)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isRecording = false, errorMessage = e.localizedMessage ?: "Recording failed")
                }
            }
        }
    }

    fun stopRecording() {
        keepRecording = false
    }

    fun importAudio(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val decoded = AudioEngine.decodeUriToPcm(appContext, uri)
                currentSamples = decoded.samples
                val previewFile = writePreviewWav(currentSamples)
                _uiState.update {
                    it.copy(
                        projectId = 0L,
                        projectName = "Audio ${System.currentTimeMillis() % 10000}",
                        previewFilePath = previewFile.absolutePath,
                        durationMs = decoded.durationMs,
                        waveformPeaks = AudioEngine.extractWaveformPeaks(currentSamples),
                        trimStartFraction = 0f,
                        trimEndFraction = 1f,
                        volumeGain = 1.0f,
                        fadeInMs = 0,
                        fadeOutMs = 0,
                        speed = 1.0f,
                        isLoading = false,
                        statusMessage = "Imported audio (${decoded.durationMs / 1000}s)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Unsupported or unreadable audio")
                }
            }
        }
    }

    fun mergeAudio(uri: Uri) {
        if (currentSamples.isEmpty()) {
            importAudio(uri)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val decoded = AudioEngine.decodeUriToPcm(appContext, uri)
                currentSamples = AudioEngine.mergePcm(currentSamples, decoded.samples)
                val previewFile = writePreviewWav(currentSamples)
                val totalMs = (currentSamples.size * 1000L) / AudioEngine.DEFAULT_SAMPLE_RATE
                _uiState.update {
                    it.copy(
                        previewFilePath = previewFile.absolutePath,
                        durationMs = totalMs,
                        waveformPeaks = AudioEngine.extractWaveformPeaks(currentSamples),
                        trimStartFraction = 0f,
                        trimEndFraction = 1f,
                        isLoading = false,
                        statusMessage = "Merged audio track (+${decoded.durationMs / 1000}s)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Merge failed")
                }
            }
        }
    }

    fun setTrimRange(startFraction: Float, endFraction: Float) {
        val safeStart = startFraction.coerceIn(0f, 0.95f)
        val safeEnd = endFraction.coerceIn((safeStart + 0.03f).coerceAtMost(1f), 1f)
        _uiState.update {
            it.copy(
                trimStartFraction = safeStart,
                trimEndFraction = safeEnd
            )
        }
    }

    fun applyTrim() {
        if (currentSamples.isEmpty()) return
        viewModelScope.launch {
            val st = _uiState.value
            currentSamples = AudioEngine.trimPcm(currentSamples, st.trimStartFraction, st.trimEndFraction)
            val previewFile = writePreviewWav(currentSamples)
            val newDur = (currentSamples.size * 1000L) / AudioEngine.DEFAULT_SAMPLE_RATE
            _uiState.update {
                it.copy(
                    previewFilePath = previewFile.absolutePath,
                    durationMs = newDur,
                    waveformPeaks = AudioEngine.extractWaveformPeaks(currentSamples),
                    trimStartFraction = 0f,
                    trimEndFraction = 1f,
                    statusMessage = "Trimmed audio to ${newDur / 1000}s"
                )
            }
        }
    }

    fun applyCut() {
        if (currentSamples.isEmpty()) return
        viewModelScope.launch {
            val st = _uiState.value
            currentSamples = AudioEngine.cutPcm(currentSamples, st.trimStartFraction, st.trimEndFraction)
            val previewFile = writePreviewWav(currentSamples)
            val newDur = (currentSamples.size * 1000L) / AudioEngine.DEFAULT_SAMPLE_RATE
            _uiState.update {
                it.copy(
                    previewFilePath = previewFile.absolutePath,
                    durationMs = newDur,
                    waveformPeaks = AudioEngine.extractWaveformPeaks(currentSamples),
                    trimStartFraction = 0f,
                    trimEndFraction = 1f,
                    statusMessage = "Cut selected section (${newDur / 1000}s remaining)"
                )
            }
        }
    }

    fun setVolumeGain(gain: Float) = _uiState.update { it.copy(volumeGain = gain) }
    fun setFadeInMs(ms: Int) = _uiState.update { it.copy(fadeInMs = ms) }
    fun setFadeOutMs(ms: Int) = _uiState.update { it.copy(fadeOutMs = ms) }
    fun setSpeed(speed: Float) = _uiState.update { it.copy(speed = speed) }
    fun setBassDb(db: Float) = _uiState.update { it.copy(bassDb = db) }
    fun setMidDb(db: Float) = _uiState.update { it.copy(midDb = db) }
    fun setTrebleDb(db: Float) = _uiState.update { it.copy(trebleDb = db) }
    fun setEchoStrength(echo: Float) = _uiState.update { it.copy(echoStrength = echo) }
    fun setNormalize(enabled: Boolean) = _uiState.update { it.copy(normalizeAudio = enabled) }
    fun setVoiceFx(fx: VoiceFxPreset) = _uiState.update { it.copy(voiceFx = fx) }

    fun renderMasterPreview() {
        if (currentSamples.isEmpty()) return
        val st = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val processed = AudioEngine.processEffects(
                samples = currentSamples,
                volumeGain = st.volumeGain,
                fadeInMs = st.fadeInMs,
                fadeOutMs = st.fadeOutMs,
                speed = st.speed,
                bassDb = st.bassDb,
                midDb = st.midDb,
                trebleDb = st.trebleDb,
                echoStrength = st.echoStrength,
                normalize = st.normalizeAudio,
                voiceFx = st.voiceFx
            )
            val previewFile = writePreviewWav(processed)
            val newDur = (processed.size * 1000L) / AudioEngine.DEFAULT_SAMPLE_RATE
            _uiState.update {
                it.copy(
                    previewFilePath = previewFile.absolutePath,
                    durationMs = newDur,
                    waveformPeaks = AudioEngine.extractWaveformPeaks(processed),
                    isLoading = false,
                    statusMessage = "Updated EQ, Echo & Voice FX preview"
                )
            }
        }
    }

    fun saveProject(customName: String? = null) {
        if (currentSamples.isEmpty()) return
        viewModelScope.launch {
            try {
                val st = _uiState.value
                val finalName = customName?.takeIf { it.isNotBlank() } ?: st.projectName
                val masterFile = File(projectRepository.projectsDir, "audio_proj_${System.currentTimeMillis()}.wav")
                AudioEngine.writeWavFromSamples(masterFile, currentSamples)
                val stateJson = JSONObject().apply {
                    put("volume", st.volumeGain.toDouble())
                    put("fadeInMs", st.fadeInMs)
                    put("fadeOutMs", st.fadeOutMs)
                    put("speed", st.speed.toDouble())
                    put("bassDb", st.bassDb.toDouble())
                    put("midDb", st.midDb.toDouble())
                    put("trebleDb", st.trebleDb.toDouble())
                    put("echo", st.echoStrength.toDouble())
                    put("normalize", st.normalizeAudio)
                    put("voiceFx", st.voiceFx.name)
                }.toString()
                val newId = projectRepository.saveProject(
                    ProjectEntity(
                        id = st.projectId,
                        name = finalName,
                        type = ProjectType.AUDIO.name,
                        sourceUri = Uri.fromFile(masterFile).toString(),
                        stateJson = stateJson,
                        durationMs = st.durationMs,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                _uiState.update {
                    it.copy(
                        projectId = newId,
                        projectName = finalName,
                        previewFilePath = masterFile.absolutePath,
                        statusMessage = "Saved audio project ($finalName)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to save audio project") }
            }
        }
    }

    fun exportAudio(
        asM4a: Boolean,
        cloudSyncViewModel: CloudSyncViewModel? = null
    ) {
        if (currentSamples.isEmpty()) return
        val st = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, errorMessage = null) }
            try {
                val processed = AudioEngine.processEffects(
                    samples = currentSamples,
                    volumeGain = st.volumeGain,
                    fadeInMs = st.fadeInMs,
                    fadeOutMs = st.fadeOutMs,
                    speed = st.speed,
                    bassDb = st.bassDb,
                    midDb = st.midDb,
                    trebleDb = st.trebleDb,
                    echoStrength = st.echoStrength,
                    normalize = st.normalizeAudio,
                    voiceFx = st.voiceFx
                )
                val ext = if (asM4a) "m4a" else "wav"
                val mime = if (asM4a) "audio/mp4" else "audio/wav"
                val fileName = "StudioBoss_Audio_${System.currentTimeMillis()}.$ext"
                val outFile = File(projectRepository.exportsDir, fileName)
                if (asM4a) {
                    AudioEngine.exportM4aFromSamples(outFile, processed)
                } else {
                    AudioEngine.writeWavFromSamples(outFile, processed)
                }
                projectRepository.saveFileToMediaStore(
                    sourceFile = outFile,
                    displayName = fileName,
                    mimeType = mime,
                    relativeSubDir = "StudioBoss Pro"
                )
                projectRepository.recordExport(
                    ExportHistoryEntity(
                        projectName = st.projectName,
                        mediaType = ProjectType.AUDIO.name,
                        format = ext.uppercase(),
                        resolution = "44.1 kHz",
                        filePath = outFile.absolutePath,
                        fileSizeBytes = outFile.length()
                    )
                )
                cloudSyncViewModel?.recordCloudExport(
                    projectName = st.projectName,
                    mediaType = "AUDIO",
                    format = ext.uppercase(),
                    resolution = "44.1 kHz",
                    fileSizeBytes = outFile.length()
                )
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        statusMessage = "Exported ${ext.uppercase()} to Music/StudioBoss Pro"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isExporting = false, errorMessage = e.localizedMessage ?: "Audio export failed")
                }
            }
        }
    }

    private suspend fun writePreviewWav(samples: ShortArray): File {
        appContext.cacheDir.listFiles { file ->
            file.name.startsWith("audio_preview_") && file.name.endsWith(".wav")
        }?.forEach { it.delete() }
        val f = File(appContext.cacheDir, "audio_preview_${System.currentTimeMillis()}.wav")
        return AudioEngine.writeWavFromSamples(f, samples)
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        keepRecording = false
        recordingJob?.cancel()
    }

    companion object {
        fun factory(
            context: Context,
            projectRepository: ProjectRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AudioStudioViewModel(context.applicationContext, projectRepository) as T
            }
        }
    }
}
