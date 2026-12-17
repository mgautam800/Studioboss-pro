package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectType
import com.example.media.VideoEditorMode
import com.example.monetization.AdMobManager
import com.example.ui.components.AdBannerSlot
import com.example.ui.components.ProModeIcon
import com.example.ui.components.ReelModeIcon
import com.example.ui.components.StudioModeSwitchToggleBar
import com.example.ui.components.StudioToolCard
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioMagenta
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet
import com.example.ui.theme.StudioVioletBright
import java.io.File

@Composable
fun HomeDashboardScreen(
    recentProjects: List<ProjectEntity>,
    exportCount: Int,
    isProSubscriber: Boolean,
    adMobManager: AdMobManager,
    onOpenPhotoEditor: (Long?) -> Unit,
    onOpenVideoEditor: (Long?) -> Unit,
    onOpenVideoWithMode: (VideoEditorMode) -> Unit = { _ -> onOpenVideoEditor(null) },
    onOpenAudioStudio: (Long?) -> Unit,
    onOpenAiPhotoTools: (String?) -> Unit,
    onOpenAiVideoTools: () -> Unit,
    onOpenAiMusicStudio: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenExportHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMonetization: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = 1.4.dp,
                            brush = Brush.linearGradient(
                                listOf(StudioVioletBright, StudioMagenta, StudioGold)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.studioboss_crown_logo_1797013053066),
                        contentDescription = "StudioBoss Pro emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "StudioBoss Pro",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isProSubscriber) "ROYAL PRO • AD-FREE" else "CREATIVE STUDIO SUITE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isProSubscriber) StudioEmerald else StudioGold
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (isProSubscriber) StudioEmerald else StudioViolet).copy(alpha = 0.2f),
                    border = BorderStroke(
                        1.dp,
                        (if (isProSubscriber) StudioEmerald else StudioGold).copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenMonetization)
                        .testTag("dashboard_pro_plan_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isProSubscriber) Icons.Default.Verified else Icons.Default.WorkspacePremium,
                            contentDescription = "Pro Monthly Plan",
                            tint = if (isProSubscriber) StudioEmerald else StudioGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isProSubscriber) "Pro" else "Go Pro",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenExportHistory)
                        .testTag("dashboard_exports_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Export History",
                            tint = StudioVioletBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "$exportCount",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Hero Studio Card matching Royal Crown & Neon Violet Aesthetic
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(24.dp))
                .border(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            StudioVioletBright.copy(alpha = 0.7f),
                            StudioMagenta.copy(alpha = 0.5f),
                            StudioGold.copy(alpha = 0.45f)
                        )
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
                .clickable { onOpenVideoEditor(null) }
                .testTag("hero_studio_card")
        ) {
            Image(
                painter = painterResource(id = R.drawable.studioboss_royal_hero_1797013052931),
                contentDescription = "StudioBoss Pro creative workspace",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEC07040F),
                                Color(0x9E07040F),
                                Color.Transparent
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = StudioGold.copy(alpha = 0.16f),
                        border = BorderStroke(0.8.dp, StudioGold.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Text(
                            text = "ROYAL STUDIO ENGINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioGold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Launch Video Studio",
                            tint = Color.White,
                            modifier = Modifier
                                .padding(6.dp)
                                .size(16.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Create like a Boss",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "4K Media3 Video • Audio Mastering • RAW Photo • AI",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFDCD6EE)
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Video Creation Modes (Reel Mode <-> Pro Mode Interactive Switcher + Direct Mode Cards)
        var activeVideoMode by remember { mutableStateOf(VideoEditorMode.REELS_SHORTS) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Video Editing Modes",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = if (activeVideoMode == VideoEditorMode.REELS_SHORTS) "9:16 REELS" else "16:9 PRO",
                style = MaterialTheme.typography.labelSmall,
                color = StudioGold,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(10.dp))
        StudioModeSwitchToggleBar(
            selectedMode = activeVideoMode,
            onSelectMode = { activeVideoMode = it },
            reelTestTag = "dashboard_switch_reel",
            flipTestTag = "dashboard_mode_flip",
            proTestTag = "dashboard_switch_pro"
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (activeVideoMode == VideoEditorMode.REELS_SHORTS) {
                StudioViolet.copy(alpha = 0.16f)
            } else {
                StudioBlue.copy(alpha = 0.16f)
            },
            border = BorderStroke(
                width = 1.2.dp,
                color = if (activeVideoMode == VideoEditorMode.REELS_SHORTS) StudioViolet else StudioBlue
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onOpenVideoWithMode(activeVideoMode) }
                .testTag("dashboard_launch_active_mode_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (activeVideoMode == VideoEditorMode.REELS_SHORTS) {
                            ReelModeIcon(isSelected = true, iconSize = 26.dp)
                        } else {
                            ProModeIcon(isSelected = true, iconSize = 26.dp)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (activeVideoMode == VideoEditorMode.REELS_SHORTS) {
                                "Open Reel Mode"
                            } else {
                                "Open Pro Mode"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (activeVideoMode == VideoEditorMode.REELS_SHORTS) {
                                "9:16 • Safe Zone Guide • IG / FB / YT Shorts"
                            } else {
                                "16:9 • Auto Ducking • YouTube & FB up to 4K"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Launch selected mode",
                    tint = StudioGold
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DashboardVideoModeCard(
                title = "Reel Mode",
                subtitle = "9:16 IG, FB Reels & YT Shorts (60fps)",
                badge = "9:16",
                accentColor = StudioViolet,
                isHighlighted = activeVideoMode == VideoEditorMode.REELS_SHORTS,
                modifier = Modifier.weight(1f),
                testTag = "mode_reels_shorts_card",
                icon = { ReelModeIcon(isSelected = activeVideoMode == VideoEditorMode.REELS_SHORTS, iconSize = 28.dp) },
                onClick = {
                    activeVideoMode = VideoEditorMode.REELS_SHORTS
                    onOpenVideoWithMode(VideoEditorMode.REELS_SHORTS)
                }
            )
            DashboardVideoModeCard(
                title = "Pro Mode",
                subtitle = "16:9 YouTube, FB Long & Cinema (4K)",
                badge = "16:9",
                accentColor = StudioBlue,
                isHighlighted = activeVideoMode == VideoEditorMode.YOUTUBE_LONG,
                modifier = Modifier.weight(1f),
                testTag = "mode_youtube_long_card",
                icon = { ProModeIcon(isSelected = activeVideoMode == VideoEditorMode.YOUTUBE_LONG, iconSize = 28.dp) },
                onClick = {
                    activeVideoMode = VideoEditorMode.YOUTUBE_LONG
                    onOpenVideoWithMode(VideoEditorMode.YOUTUBE_LONG)
                }
            )
        }

        Spacer(Modifier.height(22.dp))

        // Section 1: Core Editing Studios
        Text(
            text = "Core Studios",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioToolCard(
                title = "Photo Editor",
                subtitle = "Color, crop, draw, filters & RAW export",
                icon = Icons.Default.PhotoFilter,
                accentColor = StudioViolet,
                modifier = Modifier.weight(1f),
                testTag = "tile_photo_editor",
                onClick = { onOpenPhotoEditor(null) }
            )
            StudioToolCard(
                title = "Video Editor",
                subtitle = "Timeline, trim, split, effects & MP4",
                icon = Icons.Default.MovieCreation,
                accentColor = StudioBlue,
                modifier = Modifier.weight(1f),
                testTag = "tile_video_editor",
                onClick = { onOpenVideoEditor(null) }
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioToolCard(
                title = "Audio Studio",
                subtitle = "Record, waveform, cut, fade & M4A/WAV",
                icon = Icons.Default.GraphicEq,
                accentColor = StudioCyan,
                modifier = Modifier.weight(1f),
                testTag = "tile_audio_studio",
                onClick = { onOpenAudioStudio(null) }
            )
            StudioToolCard(
                title = "Background Remover",
                subtitle = "AI subject isolation & cutouts",
                icon = Icons.Default.LayersClear,
                accentColor = StudioEmerald,
                badge = "AI",
                modifier = Modifier.weight(1f),
                testTag = "tile_bg_remover",
                onClick = { onOpenAiPhotoTools("BG_REMOVE") }
            )
        }

        Spacer(Modifier.height(22.dp))

        // Section 2: AI Creative Suite
        Text(
            text = "AI Creative Lab",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioToolCard(
                title = "AI Photo Tools",
                subtitle = "Generate, restore & portrait FX",
                icon = Icons.Default.AutoAwesome,
                accentColor = StudioViolet,
                badge = "GEMINI",
                modifier = Modifier.weight(1f),
                testTag = "tile_ai_photo",
                onClick = { onOpenAiPhotoTools(null) }
            )
            StudioToolCard(
                title = "Image Enhancer",
                subtitle = "AI upscale clarity & tone boost",
                icon = Icons.Default.AutoFixHigh,
                accentColor = StudioAmber,
                badge = "AI",
                modifier = Modifier.weight(1f),
                testTag = "tile_image_enhancer",
                onClick = { onOpenAiPhotoTools("ENHANCE") }
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioToolCard(
                title = "AI Video Tools",
                subtitle = "Captions, storyboard & MP4 reels",
                icon = Icons.Default.SlowMotionVideo,
                accentColor = StudioBlue,
                badge = "AI",
                modifier = Modifier.weight(1f),
                testTag = "tile_ai_video",
                onClick = onOpenAiVideoTools
            )
            StudioToolCard(
                title = "AI Music Studio",
                subtitle = "Compose scores, beats & vocals",
                icon = Icons.Default.MusicNote,
                accentColor = StudioRose,
                badge = "SYNTH",
                modifier = Modifier.weight(1f),
                testTag = "tile_ai_music",
                onClick = onOpenAiMusicStudio
            )
        }

        Spacer(Modifier.height(22.dp))

        // Section 3: Recent Projects Carousel
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recent Projects",
                style = MaterialTheme.typography.titleLarge
            )
            TextButton(
                onClick = onOpenProjects,
                modifier = Modifier.testTag("see_all_projects")
            ) {
                Text("See All")
            }
        }

        if (recentProjects.isEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        tint = StudioViolet,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("No saved projects yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Open Photo, Video, or Audio Studio to start creating and saving locally.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(recentProjects, key = { it.id }) { project ->
                    RecentProjectCard(
                        project = project,
                        onClick = {
                            when (project.type) {
                                ProjectType.PHOTO.name, ProjectType.AI_ART.name -> onOpenPhotoEditor(project.id)
                                ProjectType.VIDEO.name -> onOpenVideoEditor(project.id)
                                ProjectType.AUDIO.name, ProjectType.AI_MUSIC.name -> onOpenAudioStudio(project.id)
                                else -> onOpenProjects()
                            }
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Section 4: Workspace Utilities (My Projects, Export History, Settings)
        Text(
            text = "Studio Workspace",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            WorkspaceQuickButton(
                label = "My Projects",
                icon = Icons.Default.FolderOpen,
                modifier = Modifier.weight(1f),
                testTag = "tile_my_projects",
                onClick = onOpenProjects
            )
            WorkspaceQuickButton(
                label = "Export History",
                icon = Icons.Default.History,
                modifier = Modifier.weight(1f),
                testTag = "tile_export_history",
                onClick = onOpenExportHistory
            )
            WorkspaceQuickButton(
                label = "Pro Plans",
                icon = Icons.Default.WorkspacePremium,
                modifier = Modifier.weight(1f),
                testTag = "tile_pro_plans",
                onClick = onOpenMonetization
            )
            WorkspaceQuickButton(
                label = "Settings",
                icon = Icons.Default.Settings,
                modifier = Modifier.weight(1f),
                testTag = "tile_settings",
                onClick = onOpenSettings
            )
        }

        if (!isProSubscriber) {
            Spacer(Modifier.height(16.dp))
            AdBannerSlot(
                adMobManager = adMobManager,
                isProSubscriber = isProSubscriber,
                onUpgradeClick = onOpenMonetization
            )
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun RecentProjectCard(
    project: ProjectEntity,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("recent_project_${project.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                if (project.thumbnailPath.isNotBlank() && File(project.thumbnailPath).exists()) {
                    AsyncImage(
                        model = File(project.thumbnailPath),
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val icon = when (project.type) {
                        ProjectType.VIDEO.name -> Icons.Default.MovieCreation
                        ProjectType.AUDIO.name, ProjectType.AI_MUSIC.name -> Icons.Default.GraphicEq
                        else -> Icons.Default.PhotoFilter
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = StudioViolet,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = project.type,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioCyan
                )
            }
        }
    }
}

@Composable
private fun WorkspaceQuickButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DashboardVideoModeCard(
    title: String,
    subtitle: String,
    badge: String,
    accentColor: Color,
    isHighlighted: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighlighted) {
                accentColor.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isHighlighted) 1.4.dp else 1.dp,
            color = if (isHighlighted) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    icon()
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioGold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
