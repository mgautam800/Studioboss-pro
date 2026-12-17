package com.example.ui.screens.audio

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.firebase.CloudSyncViewModel
import com.example.media.VoiceFxPreset
import com.example.ui.components.AudioWaveformView
import com.example.ui.components.ExportProgressDialog
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.StudioTopBar
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@Composable
fun AudioStudioScreen(
    viewModel: AudioStudioViewModel,
    initialProjectId: Long?,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    onBack: () -> Unit,
    onExportCompleted: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingMergeMode by remember { mutableStateOf(false) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            if (pendingMergeMode) viewModel.mergeAudio(it) else viewModel.importAudio(it)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startRecording()
        } else {
            viewModel.reportError("Microphone permission is required to record voice.")
        }
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var playheadFraction by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(initialProjectId) {
        if (initialProjectId != null && initialProjectId > 0L) {
            viewModel.loadProject(initialProjectId)
        }
    }

    LaunchedEffect(state.previewFilePath) {
        val path = state.previewFilePath
        if (!path.isNullOrBlank() && File(path).exists()) {
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
            exoPlayer.prepare()
            playheadFraction = 0f
            isPlaying = false
        }
    }

    LaunchedEffect(state.volumeGain, state.speed) {
        exoPlayer.volume = state.volumeGain.coerceIn(0f, 1f)
        exoPlayer.setPlaybackSpeed(state.speed.coerceIn(0.5f, 2.0f))
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val dur = exoPlayer.duration.coerceAtLeast(1L)
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            playheadFraction = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                isPlaying = false
                playheadFraction = 0f
                exoPlayer.seekTo(0)
                exoPlayer.pause()
            }
            delay(80L)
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

    BackHandler(onBack = onBack)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                title = "Audio Studio",
                subtitle = "${state.projectName} • ${formatDurationMs(state.durationMs)}",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { showSaveDialog = true },
                        enabled = state.previewFilePath != null && !state.isRecording,
                        modifier = Modifier.testTag("audio_save_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save audio project")
                    }
                    IconButton(
                        onClick = { showExportDialog = true },
                        enabled = state.previewFilePath != null && !state.isRecording,
                        modifier = Modifier.testTag("audio_export_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Export audio", tint = StudioCyan)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Waveform Monitor
            AudioWaveformView(
                peaks = if (state.isRecording && state.liveMeterHistory.isNotEmpty()) {
                    state.liveMeterHistory
                } else {
                    state.waveformPeaks
                },
                playheadFraction = playheadFraction,
                trimStartFraction = state.trimStartFraction,
                trimEndFraction = state.trimEndFraction,
                isLiveRecording = state.isRecording
            )

            Spacer(Modifier.height(14.dp))

            // Primary Transport & Import Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        if (state.isRecording) {
                            viewModel.stopRecording()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                exoPlayer.pause()
                                isPlaying = false
                                viewModel.startRecording()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isRecording) StudioRose else StudioViolet
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("audio_record_btn")
                ) {
                    Icon(
                        imageVector = if (state.isRecording) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.isRecording) "Stop Rec" else "Record Voice")
                }

                OutlinedButton(
                    onClick = {
                        pendingMergeMode = false
                        audioPicker.launch(arrayOf("audio/*"))
                    },
                    enabled = !state.isRecording,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("audio_import_btn")
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Audio")
                }
            }

            Spacer(Modifier.height(14.dp))

            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            } else if (state.previewFilePath != null && !state.isRecording) {
                // Playback + Merge Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            if (isPlaying) {
                                exoPlayer.pause()
                            } else {
                                exoPlayer.play()
                            }
                            isPlaying = !isPlaying
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("audio_play_pause_btn")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPlaying) "Pause" else "Play")
                    }

                    OutlinedButton(
                        onClick = {
                            pendingMergeMode = true
                            audioPicker.launch(arrayOf("audio/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("audio_merge_btn")
                    ) {
                        Icon(Icons.Default.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Merge Track")
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Trim / Cut Selection Controls
                Text("Range Selection (Trim or Cut)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "In: ${formatDurationMs((state.trimStartFraction * state.durationMs).toLong())}  •  Out: ${formatDurationMs((state.trimEndFraction * state.durationMs).toLong())}",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioCyan
                )
                Slider(
                    value = state.trimStartFraction,
                    onValueChange = { viewModel.setTrimRange(it, state.trimEndFraction) },
                    valueRange = 0f..0.95f
                )
                Slider(
                    value = state.trimEndFraction,
                    onValueChange = { viewModel.setTrimRange(state.trimStartFraction, it) },
                    valueRange = 0.05f..1f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.applyTrim() },
                        modifier = Modifier.weight(1f).testTag("audio_trim_btn")
                    ) {
                        Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Trim to Range")
                    }
                    OutlinedButton(
                        onClick = { viewModel.applyCut() },
                        modifier = Modifier.weight(1f).testTag("audio_cut_btn")
                    ) {
                        Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cut Middle")
                    }
                }

                Spacer(Modifier.height(18.dp))

                // DSP Mastering Controls: Volume, Fade In, Fade Out, Speed
                Text("Mix, Fades & Tempo", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                StudioSliderRow(
                    label = "Volume Gain",
                    value = state.volumeGain,
                    valueRange = 0.1f..2.0f,
                    displayValue = "${(state.volumeGain * 100).toInt()}%",
                    onValueChange = { viewModel.setVolumeGain(it) },
                    onReset = { viewModel.setVolumeGain(1.0f) }
                )
                StudioSliderRow(
                    label = "Fade In",
                    value = state.fadeInMs.toFloat(),
                    valueRange = 0f..3000f,
                    displayValue = "${state.fadeInMs} ms",
                    onValueChange = { viewModel.setFadeInMs(it.toInt()) },
                    onReset = { viewModel.setFadeInMs(0) }
                )
                StudioSliderRow(
                    label = "Fade Out",
                    value = state.fadeOutMs.toFloat(),
                    valueRange = 0f..3000f,
                    displayValue = "${state.fadeOutMs} ms",
                    onValueChange = { viewModel.setFadeOutMs(it.toInt()) },
                    onReset = { viewModel.setFadeOutMs(0) }
                )
                StudioSliderRow(
                    label = "Playback Speed",
                    value = state.speed,
                    valueRange = 0.5f..2.0f,
                    displayValue = String.format(Locale.US, "%.2fx", state.speed),
                    onValueChange = { viewModel.setSpeed(it) },
                    onReset = { viewModel.setSpeed(1.0f) }
                )

                Spacer(Modifier.height(14.dp))
                Text("Pro 3-Band EQ, Echo & Voice FX", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VoiceFxPreset.entries.forEach { fx ->
                        FilterChip(
                            selected = state.voiceFx == fx,
                            onClick = { viewModel.setVoiceFx(fx) },
                            label = { Text(fx.label) }
                        )
                    }
                }
                StudioSliderRow(
                    label = "Bass EQ (240 Hz)",
                    value = state.bassDb,
                    valueRange = -12f..12f,
                    displayValue = "${state.bassDb.toInt()} dB",
                    onValueChange = { viewModel.setBassDb(it) },
                    onReset = { viewModel.setBassDb(0f) }
                )
                StudioSliderRow(
                    label = "Mid EQ",
                    value = state.midDb,
                    valueRange = -12f..12f,
                    displayValue = "${state.midDb.toInt()} dB",
                    onValueChange = { viewModel.setMidDb(it) },
                    onReset = { viewModel.setMidDb(0f) }
                )
                StudioSliderRow(
                    label = "Treble EQ (3.2 kHz)",
                    value = state.trebleDb,
                    valueRange = -12f..12f,
                    displayValue = "${state.trebleDb.toInt()} dB",
                    onValueChange = { viewModel.setTrebleDb(it) },
                    onReset = { viewModel.setTrebleDb(0f) }
                )
                StudioSliderRow(
                    label = "Echo / Room Reverb",
                    value = state.echoStrength,
                    valueRange = 0f..0.65f,
                    displayValue = "${(state.echoStrength * 100).toInt()}%",
                    onValueChange = { viewModel.setEchoStrength(it) },
                    onReset = { viewModel.setEchoStrength(0f) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Studio Loudness Normalize (-0.5 dBFS)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = state.normalizeAudio,
                        onCheckedChange = { viewModel.setNormalize(it) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        exoPlayer.pause()
                        isPlaying = false
                        viewModel.renderMasterPreview()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Preview EQ, Echo & Voice FX in Player")
                }
            }
        }
    }

    if (showSaveDialog) {
        var nameInput by remember { mutableStateOf(state.projectName) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Audio Project") },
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
                    viewModel.saveProject(nameInput)
                    showSaveDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showExportDialog) {
        var exportM4a by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export Audio") },
            text = {
                Column {
                    Text(
                        "Exports processed audio with volume, fades, and speed applied to Music/StudioBoss Pro.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = exportM4a,
                            onClick = { exportM4a = true },
                            label = { Text("M4A (AAC)") }
                        )
                        FilterChip(
                            selected = !exportM4a,
                            onClick = { exportM4a = false },
                            label = { Text("WAV (PCM)") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showExportDialog = false
                    viewModel.exportAudio(asM4a = exportM4a, cloudSyncViewModel = cloudSyncViewModel)
                }) { Text("Export") }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (state.isExporting) {
        ExportProgressDialog(
            title = "Exporting Audio",
            progressPercent = null,
            statusText = "Rendering DSP fades, gain, and encoding audio..."
        )
    }
}
