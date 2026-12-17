package com.example.ui.screens.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.SpeedRampPreset
import com.example.media.VideoClipItem
import com.example.media.VideoProjectState
import com.example.media.VideoTransitionType
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioMagenta
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet

@Composable
fun VideoTimelineTracks(
    projectState: VideoProjectState,
    selectedClipIndex: Int,
    positionMs: Long,
    isRecordingVoiceover: Boolean,
    onSelectClip: (Int) -> Unit,
    onImportClip: () -> Unit,
    onSplitClip: () -> Unit,
    onDuplicateClip: () -> Unit,
    onFreezeFrame: () -> Unit,
    onToggleKeyframe: () -> Unit,
    onToggleBeatMarker: () -> Unit,
    onJumpToTab: (VideoToolTab) -> Unit
) {
    val selectedClip = projectState.clips.getOrNull(selectedClipIndex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A0714))
            .padding(vertical = 6.dp)
    ) {
        // KineMaster / VN Quick Action Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TimelineActionChip(
                icon = Icons.Default.ContentCut,
                label = "Split",
                tint = StudioViolet,
                testTag = "video_split_btn",
                onClick = onSplitClip
            )
            TimelineActionChip(
                icon = Icons.Default.ContentCopy,
                label = "Duplicate",
                tint = StudioBlue,
                testTag = "video_duplicate_btn",
                onClick = onDuplicateClip
            )
            TimelineActionChip(
                icon = Icons.Default.PauseCircle,
                label = "Freeze",
                tint = StudioCyan,
                testTag = "video_freeze_btn",
                onClick = onFreezeFrame
            )
            TimelineActionChip(
                icon = Icons.Default.AutoAwesomeMotion,
                label = if (selectedClip?.keyframe?.enabled == true) "Key ♦ ON" else "Key ♦",
                tint = if (selectedClip?.keyframe?.enabled == true) StudioGold else Color(0xFFB5AACF),
                testTag = "video_keyframe_btn",
                onClick = onToggleKeyframe
            )
            TimelineActionChip(
                icon = Icons.Default.GraphicEq,
                label = "Beat (${projectState.beatMarkersMs.size})",
                tint = StudioAmber,
                testTag = "video_beat_btn",
                onClick = onToggleBeatMarker
            )
            TimelineActionChip(
                icon = Icons.Default.Add,
                label = "Merge +",
                tint = StudioEmerald,
                testTag = "video_add_clip_btn",
                onClick = onImportClip
            )
        }

        Spacer(Modifier.height(4.dp))

        // Main Track V1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackTagBadge(label = "V1", color = StudioViolet)
            projectState.clips.forEachIndexed { idx, clip ->
                ClipBlock(
                    clip = clip,
                    selected = idx == selectedClipIndex,
                    onClick = { onSelectClip(idx) }
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Multi-Track Status Lanes (PIP, Text/Stickers, Voiceover, BGM)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniTrackPill(
                tag = "PIP",
                label = if (projectState.pipLayers.isEmpty()) "Add Overlay" else "${projectState.pipLayers.size} Layer(s)",
                icon = Icons.Default.Layers,
                color = StudioMagenta,
                active = projectState.pipLayers.isNotEmpty(),
                onClick = { onJumpToTab(VideoToolTab.PIP_KEYFRAME) }
            )
            val txtCount = projectState.textLayers.size + projectState.stickerLayers.size +
                if (projectState.overlayText.isNotBlank()) 1 else 0
            MiniTrackPill(
                tag = "T",
                label = if (txtCount == 0) "Text/FX" else "$txtCount Text/Sticker",
                icon = Icons.Default.TextFields,
                color = StudioCyan,
                active = txtCount > 0,
                onClick = { onJumpToTab(VideoToolTab.AUDIO_VOICE) }
            )
            MiniTrackPill(
                tag = "VO",
                label = when {
                    isRecordingVoiceover -> "REC LIVE"
                    !projectState.voiceoverName.isNullOrBlank() -> projectState.voiceoverName
                    else -> "Voiceover"
                },
                icon = Icons.Default.Mic,
                color = if (isRecordingVoiceover) StudioRose else StudioAmber,
                active = isRecordingVoiceover || !projectState.voiceoverUriString.isNullOrBlank(),
                onClick = { onJumpToTab(VideoToolTab.AUDIO_VOICE) }
            )
            MiniTrackPill(
                tag = "BGM",
                label = projectState.bgmName ?: "Add Music",
                icon = Icons.Default.MusicNote,
                color = StudioEmerald,
                active = !projectState.bgmUriString.isNullOrBlank(),
                onClick = { onJumpToTab(VideoToolTab.AUDIO_VOICE) }
            )
            if (projectState.beatMarkersMs.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StudioGold.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, StudioGold.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "♦ ${projectState.beatMarkersMs.size} Beats @ ${formatDurationMs(positionMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackTagBadge(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.2f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun ClipBlock(
    clip: VideoClipItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) StudioViolet.copy(alpha = 0.28f) else Color(0xFF171128),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) StudioViolet else Color(0xFF33264F)
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = clip.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (clip.keyframe.enabled) {
                    Spacer(Modifier.width(4.dp))
                    Text("♦", color = StudioGold, style = MaterialTheme.typography.labelSmall)
                }
                if (clip.isFreezeFrame) {
                    Spacer(Modifier.width(4.dp))
                    Text("❄", color = StudioCyan, style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = formatDurationMs(clip.trimmedDurationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB5AACF)
                )
                if (clip.speedRamp != SpeedRampPreset.NORMAL) {
                    Text(clip.speedRamp.label, style = MaterialTheme.typography.labelSmall, color = StudioMagenta)
                } else if (kotlin.math.abs(clip.speed - 1f) > 0.05f) {
                    Text("${clip.speed}x", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                }
                if (clip.transition != VideoTransitionType.NONE) {
                    Text("• ${clip.transition.label}", style = MaterialTheme.typography.labelSmall, color = StudioGold)
                }
            }
        }
    }
}

@Composable
private fun TimelineActionChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
private fun MiniTrackPill(
    tag: String,
    label: String,
    icon: ImageVector,
    color: Color,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) color.copy(alpha = 0.22f) else Color(0xFF141022),
        border = BorderStroke(1.dp, if (active) color.copy(alpha = 0.65f) else Color(0xFF2B2142)),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = "$tag: $label",
                style = MaterialTheme.typography.labelSmall,
                color = if (active) Color.White else Color(0xFF9E94B8),
                maxLines = 1
            )
        }
    }
}
