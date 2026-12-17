package com.example.ui.screens.video

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import com.example.firebase.CloudSyncViewModel
import com.example.firebase.CloudUiState
import com.example.media.VideoEditorMode
import com.example.media.VideoEngine
import com.example.ui.components.ExportProgressDialog
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioModeSwitchToggleBar
import com.example.ui.components.StudioTopBar
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioViolet
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun VideoEditorScreen(
    viewModel: VideoEditorViewModel,
    initialProjectId: Long?,
    initialMode: String? = null,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    onBack: () -> Unit,
    onExportCompleted: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val presetsState = cloudSyncViewModel?.presetsState?.collectAsStateWithLifecycle()?.value
    val cloudPresets = (presetsState as? CloudUiState.Success)?.data.orEmpty()
    val cloudSyncStatus = cloudSyncViewModel?.syncStatus?.collectAsStateWithLifecycle()?.value
    val snackbarHostState = remember { SnackbarHostState() }
    var showSaveDialog by remember { mutableStateOf(false) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.importVideoClip(it) } }

    val pipImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.importPipImage(it) } }

    val bgmPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importBackgroundMusic(it) } }

    val voiceoverMicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceoverRecording()
        } else {
            viewModel.reportError("Microphone permission is required to record voiceover.")
        }
    }

    LaunchedEffect(initialProjectId, initialMode) {
        if (initialProjectId != null && initialProjectId > 0L) {
            viewModel.loadProject(initialProjectId)
        } else {
            viewModel.initializeModeIfNew(initialMode)
        }
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            val isExport = state.errorMessage == null && msg.startsWith("Exported ")
            viewModel.clearStatus()
            if (isExport) {
                onExportCompleted()
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(cloudSyncStatus) {
        if (!cloudSyncStatus.isNullOrBlank()) {
            snackbarHostState.showSnackbar(cloudSyncStatus)
            cloudSyncViewModel?.clearStatus()
        }
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }
    val bgmPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
            bgmPlayer.release()
        }
    }

    val selectedClip = state.selectedClip
    LaunchedEffect(
        selectedClip?.id,
        selectedClip?.uriString,
        selectedClip?.startMs,
        selectedClip?.endMs,
        selectedClip?.lutPreset,
        selectedClip?.brightness,
        selectedClip?.contrast,
        selectedClip?.saturation,
        selectedClip?.hueDegrees,
        selectedClip?.vignette,
        selectedClip?.maskPreset,
        selectedClip?.cropPreset,
        selectedClip?.rotationDegrees,
        selectedClip?.keyframe,
        selectedClip?.speedRamp,
        state.projectState.aspectRatio,
        state.projectState.pipLayers,
        state.projectState.overlayText,
        state.projectState.overlayTextColorArgb,
        state.projectState.textLayers,
        state.projectState.stickerLayers
    ) {
        if (selectedClip != null) {
            val resumePositionMs = exoPlayer.currentPosition.coerceIn(0L, selectedClip.trimmedDurationMs.coerceAtLeast(0L))
            val mediaItem = VideoEngine.buildMediaItemForClip(selectedClip)
            val effects = VideoEngine.buildPreviewVideoEffects(
                context = context,
                clip = selectedClip,
                state = state.projectState
            )
            exoPlayer.setVideoEffects(effects)
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            if (resumePositionMs > 0L) {
                exoPlayer.seekTo(resumePositionMs)
            }
        } else {
            exoPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(selectedClip?.speed, selectedClip?.volume) {
        if (selectedClip != null) {
            exoPlayer.setPlaybackSpeed(selectedClip.speed.coerceIn(0.25f, 3.0f))
            exoPlayer.volume = selectedClip.volume.coerceIn(0f, 1.5f)
        }
    }

    LaunchedEffect(state.projectState.bgmUriString, state.projectState.bgmVolume) {
        val bgmUri = state.projectState.bgmUriString
        if (!bgmUri.isNullOrBlank()) {
            bgmPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(bgmUri)))
            bgmPlayer.volume = state.projectState.bgmVolume.coerceIn(0f, 1f)
            bgmPlayer.prepare()
        } else {
            bgmPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            delay(120L)
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                title = "Pro Video Studio",
                subtitle = "${state.projectName} • ${state.projectState.aspectRatio.label} • ${state.projectState.resolution.label}",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { showSaveDialog = true },
                        enabled = state.projectState.clips.isNotEmpty(),
                        modifier = Modifier.testTag("video_save_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save video project")
                    }
                    IconButton(
                        onClick = {
                            exoPlayer.pause()
                            bgmPlayer.pause()
                            isPlaying = false
                            viewModel.exportMp4(cloudSyncViewModel)
                        },
                        enabled = state.projectState.clips.isNotEmpty() && !state.isExporting,
                        modifier = Modifier.testTag("video_export_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Export MP4", tint = StudioBlue)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 2-Mode Studio Switcher: Reel Mode (9:16) <-> Pro Mode (16:9) with Quick-Flip Switch Icon
            val currentMode = state.projectState.editorMode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioModeSwitchToggleBar(
                    selectedMode = currentMode,
                    onSelectMode = { mode -> viewModel.setEditorMode(mode) },
                    reelTestTag = "video_mode_reels",
                    flipTestTag = "video_mode_flip",
                    proTestTag = "video_mode_youtube",
                    modifier = Modifier.weight(1f)
                )
                if (currentMode == VideoEditorMode.REELS_SHORTS) {
                    IconButton(
                        onClick = { viewModel.toggleSafeZoneOverlay() },
                        modifier = Modifier.testTag("video_safe_zone_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridOn,
                            contentDescription = "Toggle Reels Safe Zone Guide",
                            tint = if (state.showSafeZoneOverlay) StudioGold else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Platform Quick Style Bar matching active mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickPacks = if (currentMode == VideoEditorMode.REELS_SHORTS) {
                    listOf(
                        "IG_VIRAL" to "IG Reels Viral",
                        "YT_SHORTS" to "YT Shorts Punch",
                        "FB_REEL" to "FB Reels Story"
                    )
                } else {
                    listOf(
                        "YT_CINEMA" to "YT Cinema 24fps",
                        "YT_VLOG" to "YT Vlog 60fps",
                        "FB_WATCH" to "FB Watch Pro"
                    )
                }
                quickPacks.forEach { (id, title) ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.applyModeQuickStyle(id) },
                        label = { Text(title, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("mode_preset_$id")
                    )
                }
            }

            // Video Player Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.40f)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(color = StudioBlue)
                } else if (selectedClip == null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoCall,
                            contentDescription = null,
                            tint = StudioBlue,
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (currentMode == VideoEditorMode.REELS_SHORTS) {
                                "Reels & Shorts 9:16 Studio"
                            } else {
                                "YouTube & FB 16:9 Long Studio"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (currentMode == VideoEditorMode.REELS_SHORTS) {
                                "IG Reels, FB Reels & YT Shorts • 9:16 Safe Zone, Speed Ramp & 60fps MP4"
                            } else {
                                "Widescreen 16:9 • Auto Audio Ducking, Multi-track Timeline, LUTs & up to 4K MP4"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9EA6C3)
                        )
                        Spacer(Modifier.height(12.dp))
                        StudioGradientButton(
                            text = "Import Video",
                            icon = Icons.Default.Add,
                            testTag = "video_import_button",
                            modifier = Modifier.width(190.dp)
                        ) {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        }
                    }
                } else {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (currentMode == VideoEditorMode.REELS_SHORTS && state.showSafeZoneOverlay) {
                        ReelsSafeZoneOverlay(modifier = Modifier.fillMaxSize())
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.58f))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                if (isPlaying) {
                                    exoPlayer.pause()
                                    bgmPlayer.pause()
                                } else {
                                    exoPlayer.play()
                                    if (!state.projectState.bgmUriString.isNullOrBlank()) bgmPlayer.play()
                                }
                                isPlaying = !isPlaying
                            },
                            modifier = Modifier.testTag("video_play_pause_btn")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White
                            )
                        }

                        Text(
                            text = "${formatDurationMs(positionMs)} / ${formatDurationMs(selectedClip.trimmedDurationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )

                        Text(
                            text = "${String.format(Locale.US, "%.2fx", selectedClip.speed)} • ${state.projectState.exportFps}fps",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioCyan
                        )
                    }
                }
            }

            // KineMaster & VN Multi-Track Timeline
            if (state.projectState.clips.isNotEmpty()) {
                VideoTimelineTracks(
                    projectState = state.projectState,
                    selectedClipIndex = state.selectedClipIndex,
                    positionMs = positionMs,
                    isRecordingVoiceover = state.isRecordingVoiceover,
                    onSelectClip = { viewModel.selectClip(it) },
                    onImportClip = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onSplitClip = { viewModel.splitSelectedClipAt(positionMs) },
                    onDuplicateClip = { viewModel.duplicateSelectedClip() },
                    onFreezeFrame = { viewModel.createFreezeFrameAt(positionMs) },
                    onToggleKeyframe = { viewModel.toggleKeyframeAnimation() },
                    onToggleBeatMarker = { viewModel.addBeatMarkerAt(positionMs) },
                    onJumpToTab = { viewModel.selectTab(it) }
                )
            }

            ScrollableTabRow(
                selectedTabIndex = VideoToolTab.entries.indexOf(state.activeTab),
                containerColor = MaterialTheme.colorScheme.background,
                edgePadding = 8.dp
            ) {
                VideoToolTab.entries.forEach { tab ->
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.45f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                if (selectedClip == null) {
                    Text(
                        "Import a video clip above to unlock multi-track timeline, Chroma Key PIP, Keyframes, Speed Curve, LUTs, and 60fps MP4 export.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    VideoInspectorPanels(
                        state = state,
                        selectedClip = selectedClip,
                        cloudPresets = cloudPresets,
                        onPickBgm = { bgmPicker.launch(arrayOf("audio/*")) },
                        onPickPipImage = {
                            pipImagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRequestVoiceover = {
                            if (state.isRecordingVoiceover) {
                                viewModel.stopVoiceoverRecording()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    exoPlayer.pause()
                                    bgmPlayer.pause()
                                    isPlaying = false
                                    viewModel.startVoiceoverRecording()
                                } else {
                                    voiceoverMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onSaveCloudPreset = { title ->
                            cloudSyncViewModel?.savePreset(
                                title = title,
                                category = "VIDEO_TEMPLATE",
                                lutName = selectedClip.lutPreset.name,
                                speedPreset = selectedClip.speedRamp.name,
                                transitionName = selectedClip.transition.name,
                                aspectRatio = state.projectState.aspectRatio.label,
                                brightness = selectedClip.brightness.toDouble(),
                                contrast = selectedClip.contrast.toDouble(),
                                saturation = selectedClip.saturation.toDouble()
                            )
                        },
                        onApplyCloudPreset = { preset ->
                            viewModel.applyCloudPreset(
                                lutName = preset.lutName,
                                speedPreset = preset.speedPreset,
                                transitionName = preset.transitionName,
                                aspectRatioLabel = preset.aspectRatio,
                                brightness = preset.brightness,
                                contrast = preset.contrast,
                                saturation = preset.saturation
                            )
                        },
                        onExportMp4 = {
                            exoPlayer.pause()
                            bgmPlayer.pause()
                            isPlaying = false
                            viewModel.exportMp4(cloudSyncViewModel)
                        },
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        var nameInput by remember { mutableStateOf(state.projectName) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Video Project") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Project Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveProject(nameInput, cloudSyncViewModel)
                    showSaveDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (state.isExporting) {
        ExportProgressDialog(
            title = "Exporting MP4 Video",
            progressPercent = state.exportProgressPercent,
            statusText = "Transcoding ${state.projectState.clips.size} clip(s) at ${state.projectState.resolution.label} (${state.projectState.exportFps}fps) via Media3 Transformer..."
        )
    }
}

@Composable
private fun ReelsSafeZoneOverlay(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val guideWidth = (size.height * 9f / 16f).coerceAtMost(size.width)
            val left = (size.width - guideWidth) / 2f
            // Outer 9:16 safe frame
            drawRect(
                color = StudioCyan.copy(alpha = 0.48f),
                topLeft = Offset(left + 4f, 4f),
                size = Size((guideWidth - 8f).coerceAtLeast(1f), (size.height - 8f).coerceAtLeast(1f)),
                style = Stroke(width = 2f)
            )
            // Bottom caption/CTA reserved zone (bottom 22%)
            val bottomTop = size.height * 0.78f
            drawRect(
                color = StudioGold.copy(alpha = 0.14f),
                topLeft = Offset(left + 4f, bottomTop),
                size = Size((guideWidth - 8f).coerceAtLeast(1f), size.height - bottomTop - 4f)
            )
            // Right engagement buttons column (right 15%)
            val rightStripW = guideWidth * 0.15f
            drawRect(
                color = StudioViolet.copy(alpha = 0.14f),
                topLeft = Offset(left + guideWidth - rightStripW - 4f, size.height * 0.42f),
                size = Size(rightStripW, size.height * 0.36f)
            )
        }
        Text(
            text = "9:16 REELS SAFE ZONE",
            style = MaterialTheme.typography.labelSmall,
            color = StudioGold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        )
    }
}
