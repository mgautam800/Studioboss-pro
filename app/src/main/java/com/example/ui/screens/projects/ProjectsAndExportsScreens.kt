package com.example.ui.screens.projects

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.ExportHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectType
import com.example.firebase.CloudSyncViewModel
import com.example.firebase.CloudUiState
import com.example.ui.components.StudioTopBar
import com.example.ui.components.formatFileSize
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectsScreen(
    viewModel: ProjectsViewModel,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    onOpenProject: (ProjectEntity) -> Unit,
    onOpenExportHistory: () -> Unit
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val cloudProjectsState = cloudSyncViewModel?.cloudProjectsState?.collectAsStateWithLifecycle()?.value
    val cloudPresetsState = cloudSyncViewModel?.presetsState?.collectAsStateWithLifecycle()?.value
    val syncStatus = cloudSyncViewModel?.syncStatus?.collectAsStateWithLifecycle()?.value
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedModeTab by remember { mutableIntStateOf(0) } // 0 = Local, 1 = Cloud
    var filterType by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ProjectEntity?>(null) }

    LaunchedEffect(syncStatus) {
        if (!syncStatus.isNullOrBlank()) {
            snackbarHostState.showSnackbar(syncStatus)
            cloudSyncViewModel?.clearStatus()
        }
    }

    val filtered = remember(projects, filterType) {
        if (filterType == null) projects else projects.filter { it.type == filterType }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                title = "My Projects",
                subtitle = if (cloudSyncViewModel != null) {
                    "${projects.size} local • ${(cloudProjectsState as? CloudUiState.Success)?.data?.size ?: 0} cloud"
                } else {
                    "${projects.size} local • Local mode"
                },
                actions = {
                    TextButton(
                        onClick = onOpenExportHistory,
                        modifier = Modifier.testTag("projects_to_exports_btn")
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Exports")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (cloudSyncViewModel != null) {
                TabRow(selectedTabIndex = selectedModeTab) {
                    Tab(
                        selected = selectedModeTab == 0,
                        onClick = { selectedModeTab = 0 },
                        text = { Text("Device Projects (${projects.size})") }
                    )
                    Tab(
                        selected = selectedModeTab == 1,
                        onClick = { selectedModeTab = 1 },
                        text = { Text("Cloud Backups & Presets") }
                    )
                }
            }

            if (selectedModeTab == 1 && cloudSyncViewModel != null) {
                val cloudProjects = (cloudProjectsState as? CloudUiState.Success)?.data.orEmpty()
                val cloudPresets = (cloudPresetsState as? CloudUiState.Success)?.data.orEmpty()
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Text("Cloud Project Backups (${cloudProjects.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    if (cloudProjects.isEmpty()) {
                        item {
                            Text(
                                "Tap the Cloud Backup icon on any device project to store its timeline & recipe securely in Firestore.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(cloudProjects, key = { "cp_${it.id}" }) { cp ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = StudioEmerald)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cp.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${cp.projectType} • ${cp.aspectRatio} • ${cp.resolutionLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioCyan
                                        )
                                    }
                                    IconButton(onClick = { cloudSyncViewModel.deleteCloudProject(cp.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete cloud backup", tint = StudioRose)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(8.dp))
                        Text("Synced LUT & Speed Presets (${cloudPresets.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    items(cloudPresets, key = { "pr_${it.id}" }) { preset ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, StudioViolet.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${preset.category} • ${preset.lutName} • ${preset.speedPreset}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioViolet
                                    )
                                }
                                IconButton(onClick = { cloudSyncViewModel.deleteCloudPreset(preset.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete cloud preset", tint = StudioRose)
                                }
                            }
                        }
                    }
                }
            } else {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = filterType == null,
                onClick = { filterType = null },
                label = { Text("All") }
            )
            ProjectType.entries.forEach { t ->
                FilterChip(
                    selected = filterType == t.name,
                    onClick = { filterType = t.name },
                    label = { Text(t.label) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        tint = StudioViolet,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("No projects in this category", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Save edits in Photo, Video, or Audio Studio to recover and continue anytime.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { project ->
                        ProjectRowCard(
                            project = project,
                            onOpen = { onOpenProject(project) },
                            onCloudSync = cloudSyncViewModel?.let { vm -> { vm.syncLocalProject(project) } },
                            onRename = { renameTarget = project },
                            onDuplicate = { viewModel.duplicateProject(project) },
                            onDelete = { deleteTarget = project }
                        )
                    }
                }
            }
            }
        }
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Project Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameProject(target.id, newName)
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Project?") },
            text = { Text("Remove \"${target.name}\" from local project storage? Exported files in your gallery are preserved.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteProject(target)
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProjectRowCard(
    project: ProjectEntity,
    onOpen: () -> Unit,
    onCloudSync: (() -> Unit)? = null,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val dateStr = remember(project.updatedAt) {
        SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(project.updatedAt))
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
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
                    Icon(icon, contentDescription = null, tint = StudioViolet)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.type} • $dateStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioCyan
                )
            }
            if (onCloudSync != null) {
                IconButton(onClick = onCloudSync) {
                    Icon(Icons.Default.CloudUpload, contentDescription = "Backup to Cloud", tint = StudioCyan, modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Default.Edit, contentDescription = "Rename", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDuplicate) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StudioRose, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun ExportHistoryScreen(
    viewModel: ProjectsViewModel,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val exports by viewModel.exports.collectAsStateWithLifecycle()
    val cloudExportsState = cloudSyncViewModel?.cloudExportsState?.collectAsStateWithLifecycle()?.value
    val cloudExports = (cloudExportsState as? CloudUiState.Success)?.data.orEmpty()

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            StudioTopBar(
                title = "Export History",
                subtitle = "${exports.size} exported file(s)",
                onBack = onBack,
                actions = {
                    if (exports.isNotEmpty()) {
                        TextButton(onClick = { viewModel.clearExportHistory() }) {
                            Text("Clear All", color = StudioRose)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (exports.isEmpty() && cloudExports.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.History, contentDescription = null, tint = StudioBlue, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No exports recorded yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Exported photos, MP4 videos, and audio tracks will appear here with format and size details.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                items(exports, key = { it.id }) { item ->
                    ExportRowCard(
                        export = item,
                        onShare = {
                            viewModel.buildShareIntent(item)?.let { intent ->
                                context.startActivity(Intent.createChooser(intent, "Share Export"))
                            }
                        },
                        onDelete = { viewModel.deleteExport(item) }
                    )
                }
                if (cloudExports.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Cloud Export Ledger (${cloudExports.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = StudioCyan
                        )
                    }
                    items(cloudExports, key = { "ce_${it.id}" }) { ce ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CloudDone, contentDescription = null, tint = StudioEmerald)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ce.projectName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${ce.mediaType} • ${ce.format} • ${ce.resolution} • ${formatFileSize(ce.fileSizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportRowCard(
    export: ExportHistoryEntity,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val dateStr = remember(export.exportedAt) {
        SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(export.exportedAt))
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioViolet.copy(alpha = 0.18f)
            ) {
                Text(
                    text = export.format,
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioViolet,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = export.projectName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${export.resolution} • ${formatFileSize(export.fileSizeBytes)} • $dateStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Default.Share, contentDescription = "Share export")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete export", tint = StudioRose)
            }
        }
    }
}
