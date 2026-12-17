package com.example.ui.screens.ai

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.ui.components.AiConsentDialog
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioTopBar
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet
import java.io.File

@Composable
fun AiVideoToolsScreen(
    viewModel: AiToolsViewModel,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var prompt by remember { mutableStateOf("") }
    var renderReelMp4 by remember { mutableStateOf(true) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.analyzeVideoForCaptionsAndEnhance(it, prompt) }
    }

    val player = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }

    LaunchedEffect(state.videoState) {
        val ready = state.videoState as? AiVideoState.PlanReady
        val mp4Path = ready?.renderedMp4Path
        if (!mp4Path.isNullOrBlank() && File(mp4Path).exists()) {
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(mp4Path))))
            player.prepare()
            player.playWhenReady = true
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
                title = "AI Video Studio",
                subtitle = "Gemini Director • Auto Captions • MP4 Reel Builder",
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
            // Honest capability disclosure for paid neural video APIs vs built-in AI Reel Builder
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioAmber.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, StudioAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Direct Neural Video & Built-in AI Reel Engine",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioAmber
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (state.externalVideoEndpoint.isBlank()) {
                            "Direct neural Text-to-Video / Image-to-Video requires a paid external video API endpoint (configurable in Settings). Built-in Gemini Storyboard + Nano Banana + Media3 Reel Builder renders real playable MP4s right here."
                        } else {
                            "Custom external video endpoint configured: ${state.externalVideoEndpoint}"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Video concept, reel topic, or enhancement goal") },
                modifier = Modifier.fillMaxWidth().testTag("ai_video_prompt"),
                minLines = 2,
                maxLines = 4
            )

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = renderReelMp4, onCheckedChange = { renderReelMp4 = it })
                Text("Render AI Storyboard Scenes into playable MP4 Reel")
            }

            Spacer(Modifier.height(8.dp))
            StudioGradientButton(
                text = if (renderReelMp4) "Create AI Short Video (MP4)" else "Generate Script & Captions",
                icon = Icons.Default.SlowMotionVideo,
                enabled = state.videoState !is AiVideoState.Loading,
                testTag = "ai_video_create_btn"
            ) {
                viewModel.generateVideoStoryboardAndMp4(prompt, renderReelMp4)
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    enabled = state.videoState !is AiVideoState.Loading,
                    modifier = Modifier.weight(1f).testTag("ai_video_analyze_btn")
                ) {
                    Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Auto Captions & Grade")
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paid API Config")
                }
            }

            Spacer(Modifier.height(18.dp))

            when (val vs = state.videoState) {
                is AiVideoState.Idle -> {
                    Text(
                        "Enter a topic to build an AI short video MP4, or pick an existing clip to generate automatic captions and color grading recommendations.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is AiVideoState.Loading -> {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = StudioBlue)
                            Spacer(Modifier.height(12.dp))
                            Text(vs.stepLabel, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is AiVideoState.Error -> {
                    Text(vs.message, color = StudioRose, style = MaterialTheme.typography.bodyMedium)
                }
                is AiVideoState.PlanReady -> {
                    if (!vs.renderedMp4Path.isNullOrBlank()) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply { this.player = player }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(vs.plan.title, style = MaterialTheme.typography.titleLarge, color = StudioViolet)
                            if (vs.plan.hookLine.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("Hook: ${vs.plan.hookLine}", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("Automatic Captions", style = MaterialTheme.typography.labelLarge, color = StudioCyan)
                            vs.plan.captions.forEachIndexed { idx, line ->
                                Text("${idx + 1}. $line", style = MaterialTheme.typography.bodyMedium)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Recommended Grade: Brightness ${vs.plan.suggestedBrightness}, Contrast ${vs.plan.suggestedContrast}, Saturation ${vs.plan.suggestedSaturation}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            if (vs.plan.editingNotes.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(vs.plan.editingNotes, style = MaterialTheme.typography.bodyMedium)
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
