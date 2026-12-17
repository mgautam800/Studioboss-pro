package com.example.ui.screens.ai

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.example.ui.components.AiConsentDialog
import com.example.ui.components.AudioWaveformView
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioTopBar
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun AiMusicStudioScreen(
    viewModel: AiToolsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var prompt by remember { mutableStateOf("") }
    var instrumentalOnly by remember { mutableStateOf(true) }
    var includeDrums by remember { mutableStateOf(true) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCapture()
        } else {
            viewModel.reportStatus("Microphone permission is required to capture vocals.")
        }
    }

    val player = remember { ExoPlayer.Builder(context).build() }
    var isPlaying by remember { mutableStateOf(false) }
    var playheadFraction by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) { onDispose { player.release() } }

    LaunchedEffect(state.musicState) {
        val ready = state.musicState as? AiMusicState.Ready
        if (ready != null && File(ready.wavFilePath).exists()) {
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(ready.wavFilePath))))
            player.prepare()
            isPlaying = false
            playheadFraction = 0f
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val dur = player.duration.coerceAtLeast(1L)
            val pos = player.currentPosition.coerceAtLeast(0L)
            playheadFraction = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            if (player.playbackState == Player.STATE_ENDED) {
                isPlaying = false
                playheadFraction = 0f
                player.seekTo(0)
                player.pause()
            }
            delay(80L)
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatus()
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                title = "AI Music Studio",
                subtitle = "Gemini Composition + Polyphonic DSP Synth",
                onBack = onBack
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = instrumentalOnly,
                    onClick = { instrumentalOnly = true },
                    label = { Text("Instrumental / BGM") }
                )
                FilterChip(
                    selected = !instrumentalOnly,
                    onClick = { instrumentalOnly = false },
                    label = { Text("AI Song + Lyrics") }
                )
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Mood, genre, tempo, or song theme") },
                modifier = Modifier.fillMaxWidth().testTag("ai_music_prompt"),
                minLines = 2,
                maxLines = 4
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = includeDrums, onCheckedChange = { includeDrums = it })
                Text("Include Electronic Drum Kit")
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StudioGradientButton(
                    text = "Compose Track",
                    icon = Icons.Default.MusicNote,
                    enabled = state.musicState !is AiMusicState.Loading,
                    modifier = Modifier.weight(1f),
                    testTag = "ai_music_compose_btn"
                ) {
                    viewModel.generateAiMusic(prompt, instrumentalOnly, includeDrums)
                }

                Button(
                    onClick = {
                        if (state.isRecordingVoice) {
                            viewModel.stopVoiceCapture()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) viewModel.startVoiceCapture()
                            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isRecordingVoice) StudioRose else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(
                        imageVector = if (state.isRecordingVoice) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = "Record vocal idea",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.isRecordingVoice) "Stop" else "Vocals")
                }
            }

            Spacer(Modifier.height(18.dp))

            when (val ms = state.musicState) {
                is AiMusicState.Idle -> {
                    Text(
                        "Gemini composes real chord voicings, BPM, key, melody notes, and lyrics, and our DSP synthesizer renders playable stereo-ready audio you can preview and export.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is AiMusicState.Loading -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = StudioViolet)
                        Spacer(Modifier.height(10.dp))
                        Text("Composing score & synthesizing audio...")
                    }
                }
                is AiMusicState.Error -> {
                    Text(ms.message, color = StudioRose, style = MaterialTheme.typography.bodyMedium)
                }
                is AiMusicState.Ready -> {
                    AudioWaveformView(
                        peaks = ms.waveformPeaks,
                        playheadFraction = playheadFraction
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (isPlaying) player.pause() else player.play()
                                isPlaying = !isPlaying
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPlaying) "Pause" else "Preview (${formatDurationMs(ms.durationMs)})")
                        }
                        OutlinedButton(
                            onClick = { viewModel.exportAiMusic(asM4a = true) },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("M4A")
                        }
                        OutlinedButton(
                            onClick = { viewModel.exportAiMusic(asM4a = false) },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("WAV")
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(ms.score.title, style = MaterialTheme.typography.titleLarge, color = StudioViolet)
                            Text(
                                "${ms.score.genre} • ${ms.score.bpm} BPM • ${ms.score.musicalKey}",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioCyan
                            )
                            if (ms.score.lyrics.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text("Lyrics / Arrangement", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.height(4.dp))
                                Text(ms.score.lyrics, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (ms.score.productionNotes.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text("Production Notes: ${ms.score.productionNotes}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showConsentDialog) {
        AiConsentDialog(
            onConfirm = { viewModel.confirmConsent() },
            onDismiss = { viewModel.dismissConsent() }
        )
    }
}
