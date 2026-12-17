package com.example.ui.screens.video

import android.content.Context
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
import com.example.media.AudioEngine
import com.example.media.SpeedRampPreset
import com.example.media.VideoAspectRatio
import com.example.media.VideoBlendMode
import com.example.media.VideoClipItem
import com.example.media.VideoCropPreset
import com.example.media.VideoEditorMode
import com.example.media.VideoEngine
import com.example.media.VideoExportEvent
import com.example.media.VideoKeyframeState
import com.example.media.VideoLutPreset
import com.example.media.VideoMaskPreset
import com.example.media.VideoPipLayer
import com.example.media.VideoProjectState
import com.example.media.VideoResolution
import com.example.media.VideoStickerItem
import com.example.media.VideoTextOverlayItem
import com.example.media.VideoTransitionType
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class VideoToolTab(val label: String) {
    TIMELINE("Timeline"),
    SPEED("Speed"),
    COLOR_LUT("Color/LUT"),
    EFFECTS_MASK("Mask/Ratio"),
    PIP_KEYFRAME("PIP/Key"),
    AUDIO_VOICE("Audio/Text"),
    EXPORT("Export")
}

data class VideoEditorUiState(
    val projectId: Long = 0L,
    val projectName: String = "Untitled Video",
    val projectState: VideoProjectState = VideoProjectState(),
    val selectedClipIndex: Int = 0,
    val selectedPipIndex: Int = 0,
    val activeTab: VideoToolTab = VideoToolTab.TIMELINE,
    val showSafeZoneOverlay: Boolean = true,
    val isRecordingVoiceover: Boolean = false,
    val isLoading: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgressPercent: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val selectedClip: VideoClipItem?
        get() = projectState.clips.getOrNull(selectedClipIndex)

    val selectedPip: VideoPipLayer?
        get() = projectState.pipLayers.getOrNull(selectedPipIndex)
}

class VideoEditorViewModel(
    private val appContext: Context,
    private val projectRepository: ProjectRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(VideoEditorUiState())
    val uiState: StateFlow<VideoEditorUiState> = _uiState.asStateFlow()

    private var voiceoverJob: Job? = null
    @Volatile
    private var keepRecordingVoiceover = false

    init {
        viewModelScope.launch {
            val defaultResName = settingsRepository.settingsFlow.first().defaultVideoResolution
            val res = VideoResolution.entries.firstOrNull { it.label == defaultResName }
                ?: VideoResolution.FHD_1080
            _uiState.update { it.copy(projectState = it.projectState.copy(resolution = res)) }
        }
    }

    fun initializeModeIfNew(modeName: String?) {
        if (modeName.isNullOrBlank()) return
        val current = _uiState.value
        if (current.projectId > 0L || current.projectState.clips.isNotEmpty()) return
        val targetMode = runCatching { VideoEditorMode.valueOf(modeName) }.getOrNull() ?: return
        setEditorMode(targetMode, showBanner = false)
    }

    fun setEditorMode(mode: VideoEditorMode, showBanner: Boolean = true) {
        _uiState.update { state ->
            val updatedProject = state.projectState.copy(
                editorMode = mode,
                aspectRatio = mode.defaultAspect,
                exportFps = mode.defaultFps,
                audioDucking = mode == VideoEditorMode.YOUTUBE_LONG
            )
            state.copy(
                projectState = updatedProject,
                showSafeZoneOverlay = mode == VideoEditorMode.REELS_SHORTS,
                statusMessage = if (showBanner) {
                    "${mode.label} active (${mode.defaultAspect.label} • ${mode.defaultFps}fps)"
                } else {
                    state.statusMessage
                }
            )
        }
    }

    fun toggleSafeZoneOverlay() {
        _uiState.update { it.copy(showSafeZoneOverlay = !it.showSafeZoneOverlay) }
    }

    fun applyModeQuickStyle(styleId: String) {
        when (styleId) {
            "IG_VIRAL" -> {
                _uiState.update { state ->
                    val nextClips = state.projectState.clips.mapIndexed { idx, clip ->
                        if (idx == state.selectedClipIndex) {
                            clip.copy(
                                lutPreset = VideoLutPreset.VIVID_POP,
                                speedRamp = SpeedRampPreset.HERO_RAMP,
                                transition = VideoTransitionType.ZOOM_IN,
                                contrast = 0.14f,
                                saturation = 18f
                            )
                        } else clip
                    }
                    state.copy(
                        projectState = state.projectState.copy(
                            editorMode = VideoEditorMode.REELS_SHORTS,
                            aspectRatio = VideoAspectRatio.VERTICAL_9_16,
                            exportFps = 60,
                            clips = nextClips
                        ),
                        showSafeZoneOverlay = true,
                        statusMessage = "Applied Instagram Reels Viral Pack (9:16 • 60fps)"
                    )
                }
            }
            "YT_SHORTS" -> {
                _uiState.update { state ->
                    val nextClips = state.projectState.clips.mapIndexed { idx, clip ->
                        if (idx == state.selectedClipIndex) {
                            clip.copy(
                                lutPreset = VideoLutPreset.CYBER_NEON,
                                speedRamp = SpeedRampPreset.BULLET,
                                transition = VideoTransitionType.FLASH_WHITE,
                                contrast = 0.18f
                            )
                        } else clip
                    }
                    state.copy(
                        projectState = state.projectState.copy(
                            editorMode = VideoEditorMode.REELS_SHORTS,
                            aspectRatio = VideoAspectRatio.VERTICAL_9_16,
                            exportFps = 60,
                            clips = nextClips
                        ),
                        showSafeZoneOverlay = true,
                        statusMessage = "Applied YouTube Shorts Punchy Pack (9:16 • 60fps)"
                    )
                }
            }
            "FB_REEL" -> {
                _uiState.update { state ->
                    val nextClips = state.projectState.clips.mapIndexed { idx, clip ->
                        if (idx == state.selectedClipIndex) {
                            clip.copy(
                                lutPreset = VideoLutPreset.WARM_FILM,
                                speedRamp = SpeedRampPreset.MONTAGE,
                                transition = VideoTransitionType.SLIDE_UP,
                                brightness = 0.05f
                            )
                        } else clip
                    }
                    state.copy(
                        projectState = state.projectState.copy(
                            editorMode = VideoEditorMode.REELS_SHORTS,
                            aspectRatio = VideoAspectRatio.VERTICAL_9_16,
                            exportFps = 30,
                            clips = nextClips
                        ),
                        showSafeZoneOverlay = true,
                        statusMessage = "Applied Facebook Reels Story Pack (9:16 • 30fps)"
                    )
                }
            }
            "YT_CINEMA" -> {
                _uiState.update { state ->
                    val nextClips = state.projectState.clips.mapIndexed { idx, clip ->
                        if (idx == state.selectedClipIndex) {
                            clip.copy(
                                lutPreset = VideoLutPreset.CINEMA_TEAL,
                                maskPreset = VideoMaskPreset.CINEMA_BARS,
                                transition = VideoTransitionType.DISSOLVE,
                                speedRamp = SpeedRampPreset.NORMAL,
                                contrast = 0.12f
                            )
                        } else clip
                    }
                    state.copy(
                        projectState = state.projectState.copy(
                            editorMode = VideoEditorMode.YOUTUBE_LONG,
                            aspectRatio = VideoAspectRatio.WIDE_16_9,
                            exportFps = 24,
                            audioDucking = true,
                            clips = nextClips
                        ),
                        showSafeZoneOverlay = false,
                        statusMessage = "Applied YouTube 24fps Cinema Look (16:9 • Ducking ON)"
                    )
                }
            }
            "YT_VLOG" -> {
                _uiState.update { state ->
                    val nextClips = state.projectState.clips.mapIndexed { idx, clip ->
                        if (idx == state.selectedClipIndex) {
                            clip.copy(
                                lutPreset = VideoLutPreset.VIVID_POP,
                                maskPreset = VideoMaskPreset.NONE,
                                transition = VideoTransitionType.ZOOM_IN,
                                speedRamp = SpeedRampPreset.NORMAL,
                                saturation = 14f
                            )
                        } else clip
                    }
                    state.copy(
                        projectState = state.projectState.copy(
                            editorMode = VideoEditorMode.YOUTUBE_LONG,
                            aspectRatio = VideoAspectRatio.WIDE_16_9,
                            exportFps = 60,
                            audioDucking = true,
                            clips = nextClips
                        ),
                        showSafeZoneOverlay = false,
                        statusMessage = "Applied YouTube Smooth Vlog 60fps Pack (16:9)"
                    )
                }
            }
            "FB_WATCH" -> {
                _uiState.update { state ->
                    val nextClips = state.projectState.clips.mapIndexed { idx, clip ->
                        if (idx == state.selectedClipIndex) {
                            clip.copy(
                                lutPreset = VideoLutPreset.TEAL_ORANGE,
                                maskPreset = VideoMaskPreset.NONE,
                                transition = VideoTransitionType.SLIDE_LEFT,
                                speedRamp = SpeedRampPreset.NORMAL,
                                contrast = 0.10f
                            )
                        } else clip
                    }
                    state.copy(
                        projectState = state.projectState.copy(
                            editorMode = VideoEditorMode.YOUTUBE_LONG,
                            aspectRatio = VideoAspectRatio.WIDE_16_9,
                            exportFps = 30,
                            audioDucking = true,
                            clips = nextClips
                        ),
                        showSafeZoneOverlay = false,
                        statusMessage = "Applied Facebook Watch Broadcaster Pack (16:9 • 30fps)"
                    )
                }
            }
        }
    }

    fun loadProject(projectId: Long?) {
        if (projectId == null || projectId <= 0L) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val entity = projectRepository.getProjectById(projectId)
            if (entity == null) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Video project not found.") }
                return@launch
            }
            val parsed = VideoProjectState.fromJson(entity.stateJson)
            _uiState.update {
                it.copy(
                    projectId = entity.id,
                    projectName = entity.name,
                    projectState = parsed,
                    selectedClipIndex = 0,
                    selectedPipIndex = 0,
                    isLoading = false
                )
            }
        }
    }

    fun importVideoClip(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val localFile = projectRepository.copyUriToProjectStorage(uri, "video_clip", "mp4")
                val localUri = Uri.fromFile(localFile)
                val durMs = VideoEngine.probeVideoDurationMs(appContext, localUri)
                val clipCount = _uiState.value.projectState.clips.size
                val newClip = VideoClipItem(
                    id = System.currentTimeMillis(),
                    uriString = localUri.toString(),
                    displayName = "Clip ${clipCount + 1}",
                    totalDurationMs = durMs,
                    startMs = 0L,
                    endMs = durMs
                )
                _uiState.update { state ->
                    val updatedClips = state.projectState.clips + newClip
                    state.copy(
                        projectState = state.projectState.copy(clips = updatedClips),
                        selectedClipIndex = updatedClips.lastIndex,
                        isLoading = false,
                        statusMessage = "Added ${newClip.displayName} to timeline"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Failed to import video")
                }
            }
        }
    }

    fun importPipImage(uri: Uri) {
        viewModelScope.launch {
            try {
                val localFile = projectRepository.copyUriToProjectStorage(uri, "video_pip", "png")
                val localUri = Uri.fromFile(localFile).toString()
                _uiState.update { state ->
                    val count = state.projectState.pipLayers.size + 1
                    val pip = VideoPipLayer(
                        id = System.currentTimeMillis(),
                        uriString = localUri,
                        displayName = "PIP $count"
                    )
                    val updated = state.projectState.pipLayers + pip
                    state.copy(
                        projectState = state.projectState.copy(pipLayers = updated),
                        selectedPipIndex = updated.lastIndex,
                        statusMessage = "Added PIP overlay layer"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to add PIP layer") }
            }
        }
    }

    fun selectPip(index: Int) {
        if (index in _uiState.value.projectState.pipLayers.indices) {
            _uiState.update { it.copy(selectedPipIndex = index) }
        }
    }

    fun updateSelectedPip(transform: (VideoPipLayer) -> VideoPipLayer) {
        _uiState.update { state ->
            val idx = state.selectedPipIndex
            val pips = state.projectState.pipLayers.toMutableList()
            if (idx !in pips.indices) return@update state
            pips[idx] = transform(pips[idx])
            state.copy(projectState = state.projectState.copy(pipLayers = pips))
        }
    }

    fun removeSelectedPip() {
        _uiState.update { state ->
            val pips = state.projectState.pipLayers.toMutableList()
            if (state.selectedPipIndex !in pips.indices) return@update state
            pips.removeAt(state.selectedPipIndex)
            state.copy(
                projectState = state.projectState.copy(pipLayers = pips),
                selectedPipIndex = (state.selectedPipIndex).coerceAtMost((pips.size - 1).coerceAtLeast(0)),
                statusMessage = "Removed PIP overlay"
            )
        }
    }

    fun importBackgroundMusic(uri: Uri) {
        viewModelScope.launch {
            try {
                val localFile = projectRepository.copyUriToProjectStorage(uri, "video_bgm", "m4a")
                _uiState.update { state ->
                    state.copy(
                        projectState = state.projectState.copy(
                            bgmUriString = Uri.fromFile(localFile).toString(),
                            bgmName = "Background Track"
                        ),
                        statusMessage = "Background music added to timeline"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.localizedMessage ?: "Failed to import background audio")
                }
            }
        }
    }

    fun removeBackgroundMusic() {
        _uiState.update { state ->
            state.copy(
                projectState = state.projectState.copy(bgmUriString = null, bgmName = null),
                statusMessage = "Background music removed"
            )
        }
    }

    fun startVoiceoverRecording() {
        if (_uiState.value.isRecordingVoiceover) return
        keepRecordingVoiceover = true
        val outFile = File(projectRepository.projectsDir, "video_vo_${System.currentTimeMillis()}.wav")
        _uiState.update {
            it.copy(
                isRecordingVoiceover = true,
                errorMessage = null,
                statusMessage = "Recording timeline voiceover..."
            )
        }
        voiceoverJob = viewModelScope.launch {
            try {
                AudioEngine.recordVoiceToWav(outFile) { keepRecordingVoiceover }.collect { }
                _uiState.update { state ->
                    state.copy(
                        isRecordingVoiceover = false,
                        projectState = state.projectState.copy(
                            voiceoverUriString = Uri.fromFile(outFile).toString(),
                            voiceoverName = "Voiceover ${System.currentTimeMillis() % 1000}"
                        ),
                        statusMessage = "Voiceover added to VO track"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRecordingVoiceover = false,
                        errorMessage = e.localizedMessage ?: "Voiceover recording failed"
                    )
                }
            }
        }
    }

    fun stopVoiceoverRecording() {
        keepRecordingVoiceover = false
    }

    fun removeVoiceover() {
        _uiState.update { state ->
            state.copy(
                projectState = state.projectState.copy(voiceoverUriString = null, voiceoverName = null),
                statusMessage = "Voiceover track removed"
            )
        }
    }

    fun selectTab(tab: VideoToolTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectClip(index: Int) {
        if (index in _uiState.value.projectState.clips.indices) {
            _uiState.update { it.copy(selectedClipIndex = index) }
        }
    }

    fun updateSelectedClip(transform: (VideoClipItem) -> VideoClipItem) {
        _uiState.update { state ->
            val idx = state.selectedClipIndex
            val clips = state.projectState.clips.toMutableList()
            if (idx !in clips.indices) return@update state
            clips[idx] = transform(clips[idx])
            state.copy(projectState = state.projectState.copy(clips = clips))
        }
    }

    fun splitSelectedClipAt(relativePlayheadMs: Long) {
        val state = _uiState.value
        val idx = state.selectedClipIndex
        val clips = state.projectState.clips.toMutableList()
        val target = clips.getOrNull(idx) ?: return
        if (target.isFreezeFrame) {
            _uiState.update { it.copy(statusMessage = "Freeze frame cannot be split") }
            return
        }
        val splitPoint = (target.startMs + relativePlayheadMs)
            .coerceIn(target.startMs + 400L, target.endMs - 400L)
        if (splitPoint <= target.startMs + 300L || splitPoint >= target.endMs - 300L) {
            _uiState.update { it.copy(statusMessage = "Clip too short to split at current position") }
            return
        }
        val firstHalf = target.copy(
            id = System.currentTimeMillis(),
            displayName = "${target.displayName} A",
            endMs = splitPoint
        )
        val secondHalf = target.copy(
            id = System.currentTimeMillis() + 1,
            displayName = "${target.displayName} B",
            startMs = splitPoint
        )
        clips[idx] = firstHalf
        clips.add(idx + 1, secondHalf)
        _uiState.update {
            it.copy(
                projectState = it.projectState.copy(clips = clips),
                statusMessage = "Split into 2 clips on timeline"
            )
        }
    }

    fun duplicateSelectedClip() {
        val state = _uiState.value
        val idx = state.selectedClipIndex
        val clips = state.projectState.clips.toMutableList()
        val target = clips.getOrNull(idx) ?: return
        val copyClip = target.copy(
            id = System.currentTimeMillis(),
            displayName = "${target.displayName} Copy"
        )
        clips.add(idx + 1, copyClip)
        _uiState.update {
            it.copy(
                projectState = it.projectState.copy(clips = clips),
                selectedClipIndex = idx + 1,
                statusMessage = "Duplicated clip on timeline"
            )
        }
    }

    fun createFreezeFrameAt(relativePlayheadMs: Long) {
        val state = _uiState.value
        val idx = state.selectedClipIndex
        val clips = state.projectState.clips.toMutableList()
        val target = clips.getOrNull(idx) ?: return
        viewModelScope.launch {
            try {
                val freezeFile = File(projectRepository.projectsDir, "freeze_${System.currentTimeMillis()}.png")
                val captureTime = (target.startMs + relativePlayheadMs).coerceIn(target.startMs, target.endMs)
                VideoEngine.extractFreezeFrameToFile(
                    context = appContext,
                    videoUri = Uri.parse(target.uriString),
                    timeMs = captureTime,
                    outputFile = freezeFile
                )
                val freezeClip = VideoClipItem(
                    id = System.currentTimeMillis(),
                    uriString = Uri.fromFile(freezeFile).toString(),
                    displayName = "Freeze ${idx + 1}",
                    totalDurationMs = 2500L,
                    startMs = 0L,
                    endMs = 2500L,
                    isFreezeFrame = true,
                    freezeFramePath = freezeFile.absolutePath,
                    volume = 0f,
                    lutPreset = target.lutPreset,
                    maskPreset = target.maskPreset
                )
                clips.add(idx + 1, freezeClip)
                _uiState.update {
                    it.copy(
                        projectState = it.projectState.copy(clips = clips),
                        selectedClipIndex = idx + 1,
                        statusMessage = "Inserted 2.5s Freeze Frame clip"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.localizedMessage ?: "Failed to create freeze frame")
                }
            }
        }
    }

    fun removeSelectedClip() {
        _uiState.update { state ->
            val clips = state.projectState.clips.toMutableList()
            if (state.selectedClipIndex !in clips.indices) return@update state
            clips.removeAt(state.selectedClipIndex)
            val newIdx = (state.selectedClipIndex).coerceAtMost((clips.size - 1).coerceAtLeast(0))
            state.copy(
                projectState = state.projectState.copy(clips = clips),
                selectedClipIndex = newIdx,
                statusMessage = "Clip removed from timeline"
            )
        }
    }

    fun moveSelectedClip(delta: Int) {
        _uiState.update { state ->
            val clips = state.projectState.clips.toMutableList()
            val from = state.selectedClipIndex
            val to = (from + delta).coerceIn(0, clips.lastIndex)
            if (from !in clips.indices || from == to) return@update state
            val item = clips.removeAt(from)
            clips.add(to, item)
            state.copy(
                projectState = state.projectState.copy(clips = clips),
                selectedClipIndex = to
            )
        }
    }

    fun toggleKeyframeAnimation() {
        updateSelectedClip { clip ->
            val nextEnabled = !clip.keyframe.enabled
            clip.copy(keyframe = clip.keyframe.copy(enabled = nextEnabled))
        }
    }

    fun addBeatMarkerAt(positionMs: Long) {
        val cleanMs = positionMs.coerceAtLeast(0L)
        _uiState.update { state ->
            val existing = state.projectState.beatMarkersMs
            if (existing.any { kotlin.math.abs(it - cleanMs) < 250L }) {
                val filtered = existing.filterNot { kotlin.math.abs(it - cleanMs) < 250L }
                state.copy(
                    projectState = state.projectState.copy(beatMarkersMs = filtered),
                    statusMessage = "Removed beat marker"
                )
            } else {
                val updated = (existing + cleanMs).sorted()
                state.copy(
                    projectState = state.projectState.copy(beatMarkersMs = updated),
                    statusMessage = "Beat marker placed at ${cleanMs / 1000f}s"
                )
            }
        }
    }

    fun clearBeatMarkers() {
        _uiState.update { state ->
            state.copy(projectState = state.projectState.copy(beatMarkersMs = emptyList()))
        }
    }

    fun addTextLayer(text: String, colorArgb: Int) {
        if (text.isBlank()) return
        _uiState.update { state ->
            val layer = VideoTextOverlayItem(
                id = System.currentTimeMillis(),
                text = text.trim(),
                colorArgb = colorArgb,
                anchorY = (-0.65f + state.projectState.textLayers.size * 0.25f).coerceIn(-0.8f, 0.8f)
            )
            state.copy(
                projectState = state.projectState.copy(textLayers = state.projectState.textLayers + layer),
                statusMessage = "Added timed text layer"
            )
        }
    }

    fun removeLastTextLayer() {
        _uiState.update { state ->
            state.copy(
                projectState = state.projectState.copy(
                    textLayers = state.projectState.textLayers.dropLast(1)
                )
            )
        }
    }

    fun addStickerLayer(symbol: String) {
        _uiState.update { state ->
            val st = VideoStickerItem(
                id = System.currentTimeMillis(),
                symbol = symbol,
                anchorX = (-0.5f + state.projectState.stickerLayers.size * 0.28f).coerceIn(-0.8f, 0.8f),
                anchorY = 0.55f
            )
            state.copy(
                projectState = state.projectState.copy(stickerLayers = state.projectState.stickerLayers + st),
                statusMessage = "Added sticker $symbol"
            )
        }
    }

    fun removeLastStickerLayer() {
        _uiState.update { state ->
            state.copy(
                projectState = state.projectState.copy(
                    stickerLayers = state.projectState.stickerLayers.dropLast(1)
                )
            )
        }
    }

    fun updateOverlayText(text: String) {
        _uiState.update { state ->
            state.copy(projectState = state.projectState.copy(overlayText = text))
        }
    }

    fun updateOverlayColor(colorArgb: Int) {
        _uiState.update { state ->
            state.copy(projectState = state.projectState.copy(overlayTextColorArgb = colorArgb))
        }
    }

    fun updateBgmVolume(vol: Float) {
        _uiState.update { state ->
            state.copy(projectState = state.projectState.copy(bgmVolume = vol))
        }
    }

    fun updateVoiceoverVolume(vol: Float) {
        _uiState.update { state ->
            state.copy(projectState = state.projectState.copy(voiceoverVolume = vol))
        }
    }

    fun toggleAudioDucking(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(projectState = state.projectState.copy(audioDucking = enabled))
        }
    }

    fun updateAspectRatio(aspectRatio: VideoAspectRatio) {
        _uiState.update { state ->
            state.copy(projectState = state.projectState.copy(aspectRatio = aspectRatio))
        }
    }

    fun updateExportFps(fps: Int) {
        _uiState.update { state ->
            state.copy(projectState = state.projectState.copy(exportFps = fps.coerceIn(24, 60)))
        }
    }

    fun updateResolution(resolution: VideoResolution) {
        _uiState.update { state ->
            state.copy(projectState = state.projectState.copy(resolution = resolution))
        }
    }

    fun applyCloudPreset(
        lutName: String,
        speedPreset: String,
        transitionName: String,
        aspectRatioLabel: String,
        brightness: Double,
        contrast: Double,
        saturation: Double
    ) {
        val lut = runCatching { VideoLutPreset.valueOf(lutName) }.getOrDefault(VideoLutPreset.ORIGINAL)
        val ramp = runCatching { SpeedRampPreset.valueOf(speedPreset) }.getOrDefault(SpeedRampPreset.NORMAL)
        val trans = runCatching { VideoTransitionType.valueOf(transitionName) }.getOrDefault(VideoTransitionType.NONE)
        val ratio = VideoAspectRatio.entries.firstOrNull { it.label == aspectRatioLabel }
            ?: VideoAspectRatio.WIDE_16_9
        updateSelectedClip {
            it.copy(
                lutPreset = lut,
                speedRamp = ramp,
                transition = trans,
                brightness = brightness.toFloat().coerceIn(-0.5f, 0.5f),
                contrast = contrast.toFloat().coerceIn(-0.5f, 0.5f),
                saturation = saturation.toFloat().coerceIn(-100f, 100f)
            )
        }
        updateAspectRatio(ratio)
        _uiState.update { it.copy(statusMessage = "Applied Cloud LUT & Speed Preset") }
    }

    fun applyAiGrading(brightness: Float, contrast: Float, saturation: Float, caption: String) {
        updateSelectedClip {
            it.copy(
                brightness = brightness,
                contrast = contrast,
                saturation = saturation
            )
        }
        if (caption.isNotBlank()) {
            updateOverlayText(caption)
        }
    }

    fun saveProject(
        customName: String? = null,
        cloudSyncViewModel: CloudSyncViewModel? = null
    ) {
        val state = _uiState.value
        val firstClip = state.projectState.clips.firstOrNull() ?: return
        viewModelScope.launch {
            try {
                val finalName = customName?.takeIf { it.isNotBlank() } ?: state.projectName
                val totalDur = state.projectState.clips.sumOf { it.trimmedDurationMs }
                val newId = projectRepository.saveProject(
                    ProjectEntity(
                        id = state.projectId,
                        name = finalName,
                        type = ProjectType.VIDEO.name,
                        sourceUri = firstClip.uriString,
                        stateJson = state.projectState.toJson(),
                        durationMs = totalDur,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                cloudSyncViewModel?.syncVideoRecipe(
                    docId = "local_$newId",
                    projectName = finalName,
                    aspectRatio = state.projectState.aspectRatio.label,
                    resolution = "${state.projectState.resolution.label} ${state.projectState.exportFps}fps",
                    durationMs = totalDur,
                    clipCount = state.projectState.clips.size.toLong(),
                    configMap = mapOf(
                        "lut" to (state.selectedClip?.lutPreset?.name ?: "ORIGINAL"),
                        "speedRamp" to (state.selectedClip?.speedRamp?.name ?: "NORMAL"),
                        "pipCount" to state.projectState.pipLayers.size.toLong(),
                        "hasVoiceover" to !state.projectState.voiceoverUriString.isNullOrBlank(),
                        "beatMarkers" to state.projectState.beatMarkersMs.size.toLong()
                    )
                )
                _uiState.update {
                    it.copy(
                        projectId = newId,
                        projectName = finalName,
                        statusMessage = if (cloudSyncViewModel != null) {
                            "Saved locally & synced timeline to Cloud"
                        } else {
                            "Video project saved locally"
                        }
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to save video project") }
            }
        }
    }

    fun exportMp4(cloudSyncViewModel: CloudSyncViewModel? = null) {
        val state = _uiState.value
        if (state.projectState.clips.isEmpty()) return
        viewModelScope.launch {
            val fileName = "StudioBoss_Video_${System.currentTimeMillis()}.mp4"
            val outFile = File(projectRepository.exportsDir, fileName)
            _uiState.update {
                it.copy(isExporting = true, exportProgressPercent = 0, errorMessage = null)
            }
            VideoEngine.exportVideoComposition(appContext, state.projectState, outFile).collect { event ->
                when (event) {
                    is VideoExportEvent.Progress -> {
                        _uiState.update { it.copy(exportProgressPercent = event.percent) }
                    }
                    is VideoExportEvent.Completed -> {
                        projectRepository.saveFileToMediaStore(
                            sourceFile = event.outputFile,
                            displayName = fileName,
                            mimeType = "video/mp4",
                            relativeSubDir = "StudioBoss Pro"
                        )
                        val resLabel = "${state.projectState.resolution.label} ${state.projectState.exportFps}fps"
                        projectRepository.recordExport(
                            ExportHistoryEntity(
                                projectName = state.projectName,
                                mediaType = ProjectType.VIDEO.name,
                                format = "MP4",
                                resolution = resLabel,
                                filePath = event.outputFile.absolutePath,
                                fileSizeBytes = event.outputFile.length()
                            )
                        )
                        cloudSyncViewModel?.recordCloudExport(
                            projectName = state.projectName,
                            mediaType = "VIDEO",
                            format = "MP4",
                            resolution = resLabel,
                            fileSizeBytes = event.outputFile.length()
                        )
                        _uiState.update {
                            it.copy(
                                isExporting = false,
                                exportProgressPercent = 100,
                                statusMessage = "Exported MP4 ($resLabel) to Movies/StudioBoss Pro"
                            )
                        }
                    }
                    is VideoExportEvent.Failed -> {
                        _uiState.update {
                            it.copy(isExporting = false, errorMessage = event.message)
                        }
                    }
                }
            }
        }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        keepRecordingVoiceover = false
        voiceoverJob?.cancel()
    }

    companion object {
        fun factory(
            context: Context,
            projectRepository: ProjectRepository,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return VideoEditorViewModel(
                    context.applicationContext,
                    projectRepository,
                    settingsRepository
                ) as T
            }
        }
    }
}
