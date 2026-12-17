package com.example.ui.screens.video

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.firebase.CloudPresetTemplate
import com.example.media.SpeedRampPreset
import com.example.media.VideoAspectRatio
import com.example.media.VideoBlendMode
import com.example.media.VideoClipItem
import com.example.media.VideoCropPreset
import com.example.media.VideoLutPreset
import com.example.media.VideoMaskPreset
import com.example.media.VideoResolution
import com.example.media.VideoTransitionType
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioMagenta
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet
import java.util.Locale

@Composable
fun VideoInspectorPanels(
    state: VideoEditorUiState,
    selectedClip: VideoClipItem,
    cloudPresets: List<CloudPresetTemplate>,
    onPickBgm: () -> Unit,
    onPickPipImage: () -> Unit,
    onRequestVoiceover: () -> Unit,
    onSaveCloudPreset: (title: String) -> Unit,
    onApplyCloudPreset: (CloudPresetTemplate) -> Unit,
    onExportMp4: () -> Unit,
    viewModel: VideoEditorViewModel
) {
    when (state.activeTab) {
        VideoToolTab.TIMELINE -> {
            Text("Trim, Reorder & Transitions (${selectedClip.displayName})", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "In: ${formatDurationMs(selectedClip.startMs)}  •  Out: ${formatDurationMs(selectedClip.endMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = StudioCyan
            )
            val safeEndLimit = (selectedClip.endMs - 300L).coerceAtLeast(0L)
            val safeDurationMax = selectedClip.totalDurationMs.toFloat().coerceAtLeast(1000f)
            Slider(
                value = selectedClip.startMs.toFloat().coerceIn(0f, safeDurationMax),
                onValueChange = { v ->
                    val newStart = v.toLong().coerceIn(0L, safeEndLimit)
                    viewModel.updateSelectedClip { it.copy(startMs = newStart) }
                },
                valueRange = 0f..safeDurationMax
            )
            Slider(
                value = selectedClip.endMs.toFloat().coerceIn(0f, safeDurationMax),
                onValueChange = { v ->
                    val minEnd = (selectedClip.startMs + 300L).coerceAtMost(selectedClip.totalDurationMs)
                    val newEnd = v.toLong().coerceIn(minEnd, selectedClip.totalDurationMs.coerceAtLeast(minEnd))
                    viewModel.updateSelectedClip { it.copy(endMs = newEnd) }
                },
                valueRange = 0f..safeDurationMax
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { viewModel.moveSelectedClip(-1) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move clip left", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(onClick = { viewModel.moveSelectedClip(1) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move clip right", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(onClick = { viewModel.removeSelectedClip() }) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove clip", tint = StudioRose, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Clip Entry Transition", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoTransitionType.entries.forEach { t ->
                    FilterChip(
                        selected = selectedClip.transition == t,
                        onClick = { viewModel.updateSelectedClip { it.copy(transition = t) } },
                        label = { Text(t.label) }
                    )
                }
            }
        }

        VideoToolTab.SPEED -> {
            Text("VN Speed Curve & Ramping", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeedRampPreset.entries.forEach { ramp ->
                    FilterChip(
                        selected = selectedClip.speedRamp == ramp,
                        onClick = { viewModel.updateSelectedClip { it.copy(speedRamp = ramp) } },
                        label = { Text(ramp.label) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            StudioSliderRow(
                label = "Base Playback Speed",
                value = selectedClip.speed,
                valueRange = 0.25f..3.0f,
                displayValue = String.format(Locale.US, "%.2fx", selectedClip.speed),
                onValueChange = { v -> viewModel.updateSelectedClip { it.copy(speed = v) } },
                onReset = { viewModel.updateSelectedClip { it.copy(speed = 1.0f, speedRamp = SpeedRampPreset.NORMAL) } }
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f).forEach { spd ->
                    FilterChip(
                        selected = kotlin.math.abs(selectedClip.speed - spd) < 0.05f,
                        onClick = { viewModel.updateSelectedClip { it.copy(speed = spd) } },
                        label = { Text(if (spd < 1f) "${spd}x Slow" else "${spd}x") }
                    )
                }
            }
        }

        VideoToolTab.COLOR_LUT -> {
            Text("Cinema LUTs & Color Grading", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoLutPreset.entries.forEach { lut ->
                    FilterChip(
                        selected = selectedClip.lutPreset == lut,
                        onClick = { viewModel.updateSelectedClip { it.copy(lutPreset = lut) } },
                        label = { Text(lut.label) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            StudioSliderRow(
                label = "Brightness",
                value = selectedClip.brightness,
                valueRange = -0.5f..0.5f,
                onValueChange = { v -> viewModel.updateSelectedClip { it.copy(brightness = v) } },
                onReset = { viewModel.updateSelectedClip { it.copy(brightness = 0f) } }
            )
            StudioSliderRow(
                label = "Contrast",
                value = selectedClip.contrast,
                valueRange = -0.5f..0.5f,
                onValueChange = { v -> viewModel.updateSelectedClip { it.copy(contrast = v) } },
                onReset = { viewModel.updateSelectedClip { it.copy(contrast = 0f) } }
            )
            StudioSliderRow(
                label = "Saturation",
                value = selectedClip.saturation,
                valueRange = -100f..100f,
                displayValue = "${selectedClip.saturation.toInt()}",
                onValueChange = { v -> viewModel.updateSelectedClip { it.copy(saturation = v) } },
                onReset = { viewModel.updateSelectedClip { it.copy(saturation = 0f) } }
            )
            StudioSliderRow(
                label = "Hue Shift",
                value = selectedClip.hueDegrees,
                valueRange = -180f..180f,
                displayValue = "${selectedClip.hueDegrees.toInt()}°",
                onValueChange = { v -> viewModel.updateSelectedClip { it.copy(hueDegrees = v) } },
                onReset = { viewModel.updateSelectedClip { it.copy(hueDegrees = 0f) } }
            )
            StudioSliderRow(
                label = "Cinema Vignette",
                value = selectedClip.vignette,
                valueRange = 0f..1f,
                displayValue = "${(selectedClip.vignette * 100).toInt()}%",
                onValueChange = { v -> viewModel.updateSelectedClip { it.copy(vignette = v) } },
                onReset = { viewModel.updateSelectedClip { it.copy(vignette = 0f) } }
            )
        }

        VideoToolTab.EFFECTS_MASK -> {
            Text("Project Aspect Ratio", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoAspectRatio.entries.forEach { ratio ->
                    FilterChip(
                        selected = state.projectState.aspectRatio == ratio,
                        onClick = { viewModel.updateAspectRatio(ratio) },
                        label = { Text(ratio.label) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Shape & Letterbox Mask", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoMaskPreset.entries.forEach { mask ->
                    FilterChip(
                        selected = selectedClip.maskPreset == mask,
                        onClick = { viewModel.updateSelectedClip { it.copy(maskPreset = mask) } },
                        label = { Text(mask.label) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Clip Crop & Rotation", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoCropPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedClip.cropPreset == preset,
                        onClick = { viewModel.updateSelectedClip { it.copy(cropPreset = preset) } },
                        label = { Text(preset.label) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    viewModel.updateSelectedClip { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
                }
            ) {
                Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Rotate 90° (${selectedClip.rotationDegrees}°)")
            }
        }

        VideoToolTab.PIP_KEYFRAME -> {
            Text("Picture-in-Picture & Chroma Key", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPickPipImage, modifier = Modifier.testTag("video_add_pip_btn")) {
                    Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add PIP Overlay")
                }
                if (state.selectedPip != null) {
                    OutlinedButton(onClick = { viewModel.removeSelectedPip() }) {
                        Text("Remove PIP", color = StudioRose)
                    }
                }
            }
            if (state.projectState.pipLayers.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.projectState.pipLayers.forEachIndexed { idx, pip ->
                        FilterChip(
                            selected = idx == state.selectedPipIndex,
                            onClick = { viewModel.selectPip(idx) },
                            label = { Text(pip.displayName) }
                        )
                    }
                }
            }
            state.selectedPip?.let { pip ->
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Chroma Key (Green Screen Removal)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = pip.chromaKeyEnabled,
                        onCheckedChange = { enabled -> viewModel.updateSelectedPip { it.copy(chromaKeyEnabled = enabled) } }
                    )
                }
                if (pip.chromaKeyEnabled) {
                    StudioSliderRow(
                        label = "Key Tolerance",
                        value = pip.chromaTolerance,
                        valueRange = 0.08f..0.55f,
                        displayValue = "${(pip.chromaTolerance * 100).toInt()}%",
                        onValueChange = { v -> viewModel.updateSelectedPip { it.copy(chromaTolerance = v) } }
                    )
                }
                StudioSliderRow(
                    label = "PIP Scale",
                    value = pip.scale,
                    valueRange = 0.2f..1.0f,
                    displayValue = "${(pip.scale * 100).toInt()}%",
                    onValueChange = { v -> viewModel.updateSelectedPip { it.copy(scale = v) } }
                )
                StudioSliderRow(
                    label = "PIP Opacity",
                    value = pip.opacity,
                    valueRange = 0.1f..1.0f,
                    displayValue = "${(pip.opacity * 100).toInt()}%",
                    onValueChange = { v -> viewModel.updateSelectedPip { it.copy(opacity = v) } }
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoBlendMode.entries.forEach { bm ->
                        FilterChip(
                            selected = pip.blendMode == bm,
                            onClick = { viewModel.updateSelectedPip { it.copy(blendMode = bm) } },
                            label = { Text(bm.label) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Keyframe Motion Animation ♦", style = MaterialTheme.typography.titleMedium, color = StudioGold)
                Switch(
                    checked = selectedClip.keyframe.enabled,
                    onCheckedChange = { viewModel.toggleKeyframeAnimation() }
                )
            }
            if (selectedClip.keyframe.enabled) {
                val kf = selectedClip.keyframe
                StudioSliderRow(
                    label = "Start Scale",
                    value = kf.startScale,
                    valueRange = 0.6f..1.8f,
                    displayValue = String.format(Locale.US, "%.2fx", kf.startScale),
                    onValueChange = { v -> viewModel.updateSelectedClip { it.copy(keyframe = it.keyframe.copy(startScale = v)) } }
                )
                StudioSliderRow(
                    label = "End Scale",
                    value = kf.endScale,
                    valueRange = 0.6f..2.2f,
                    displayValue = String.format(Locale.US, "%.2fx", kf.endScale),
                    onValueChange = { v -> viewModel.updateSelectedClip { it.copy(keyframe = it.keyframe.copy(endScale = v)) } }
                )
                StudioSliderRow(
                    label = "Pan X End",
                    value = kf.endOffsetX,
                    valueRange = -0.5f..0.5f,
                    onValueChange = { v -> viewModel.updateSelectedClip { it.copy(keyframe = it.keyframe.copy(endOffsetX = v)) } }
                )
                StudioSliderRow(
                    label = "Spin End (°)",
                    value = kf.endRotation,
                    valueRange = -45f..45f,
                    displayValue = "${kf.endRotation.toInt()}°",
                    onValueChange = { v -> viewModel.updateSelectedClip { it.copy(keyframe = it.keyframe.copy(endRotation = v)) } }
                )
            }
        }

        VideoToolTab.AUDIO_VOICE -> {
            StudioSliderRow(
                label = "Clip Audio Volume",
                value = selectedClip.volume,
                valueRange = 0f..1.5f,
                displayValue = "${(selectedClip.volume * 100).toInt()}%",
                onValueChange = { v -> viewModel.updateSelectedClip { it.copy(volume = v) } },
                onReset = { viewModel.updateSelectedClip { it.copy(volume = 1.0f) } }
            )

            Spacer(Modifier.height(10.dp))
            Text("Voiceover & Background Music", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRequestVoiceover,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isRecordingVoiceover) StudioRose else StudioViolet
                    ),
                    modifier = Modifier.testTag("video_vo_record_btn")
                ) {
                    Icon(
                        imageVector = if (state.isRecordingVoiceover) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (state.isRecordingVoiceover) "Stop VO" else "Record Voiceover")
                }
                OutlinedButton(onClick = onPickBgm) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(state.projectState.bgmName ?: "Add BGM")
                }
                if (!state.projectState.bgmUriString.isNullOrBlank()) {
                    OutlinedButton(onClick = { viewModel.removeBackgroundMusic() }) {
                        Text("Clear BGM")
                    }
                }
                if (!state.projectState.voiceoverUriString.isNullOrBlank()) {
                    OutlinedButton(onClick = { viewModel.removeVoiceover() }) {
                        Text("Clear VO")
                    }
                }
            }
            if (!state.projectState.bgmUriString.isNullOrBlank()) {
                StudioSliderRow(
                    label = "Music Mix Volume",
                    value = state.projectState.bgmVolume,
                    valueRange = 0f..1f,
                    displayValue = "${(state.projectState.bgmVolume * 100).toInt()}%",
                    onValueChange = { viewModel.updateBgmVolume(it) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto Audio Ducking during Voiceover", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = state.projectState.audioDucking,
                        onCheckedChange = { viewModel.toggleAudioDucking(it) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            var layerText by remember { mutableStateOf("") }
            OutlinedTextField(
                value = state.projectState.overlayText,
                onValueChange = { viewModel.updateOverlayText(it) },
                label = { Text("Main Video Title / Subtitle") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = layerText,
                    onValueChange = { layerText = it },
                    label = { Text("Extra Caption / Sticker Text") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(onClick = {
                    viewModel.addTextLayer(layerText, state.projectState.overlayTextColorArgb)
                    layerText = ""
                }) { Text("Add") }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    AndroidColor.WHITE,
                    AndroidColor.YELLOW,
                    AndroidColor.parseColor("#7C4DFF"),
                    AndroidColor.parseColor("#3B82F6"),
                    AndroidColor.parseColor("#10B981")
                ).forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(
                                width = if (state.projectState.overlayTextColorArgb == c) 3.dp else 1.dp,
                                color = if (state.projectState.overlayTextColorArgb == c) StudioViolet else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { viewModel.updateOverlayColor(c) }
                    )
                }
                Spacer(Modifier.width(6.dp))
                listOf("🔥", "✨", "🎬", "👑").forEach { st ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.addStickerLayer(st) },
                        label = { Text(st) }
                    )
                }
            }
        }

        VideoToolTab.EXPORT -> {
            Text("Target MP4 Resolution & Frame Rate", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoResolution.entries.forEach { res ->
                    FilterChip(
                        selected = state.projectState.resolution == res,
                        onClick = { viewModel.updateResolution(res) },
                        label = { Text(res.label) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(24, 30, 60).forEach { fps ->
                    FilterChip(
                        selected = state.projectState.exportFps == fps,
                        onClick = { viewModel.updateExportFps(fps) },
                        label = { Text("$fps FPS") }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            var presetTitle by remember { mutableStateOf("My Cinema Look") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = presetTitle,
                    onValueChange = { presetTitle = it },
                    label = { Text("Save Look/Ramp to Cloud Preset") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedButton(onClick = { onSaveCloudPreset(presetTitle) }) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
            }
            if (cloudPresets.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cloudPresets.forEach { preset ->
                        FilterChip(
                            selected = false,
                            onClick = { onApplyCloudPreset(preset) },
                            label = { Text("Apply: ${preset.title}") }
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            StudioGradientButton(
                text = "Render MP4 (${state.projectState.resolution.label} • ${state.projectState.exportFps}fps)",
                icon = Icons.Default.Download,
                testTag = "video_render_mp4_button",
                onClick = onExportMp4
            )
        }
    }
}
