package com.example.ui.screens.photo

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.firebase.CloudSyncViewModel
import com.example.media.CropAspect
import com.example.media.PhotoFilterPreset
import com.example.media.PhotoFramePreset
import com.example.ui.components.ExportProgressDialog
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.StudioTopBar
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.StudioViolet
import java.util.Locale

@Composable
fun PhotoEditorScreen(
    viewModel: PhotoEditorViewModel,
    initialProjectId: Long?,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    onBack: () -> Unit,
    onExportCompleted: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showExportDialog by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.importImage(it) }
    }

    LaunchedEffect(initialProjectId) {
        if (initialProjectId != null && initialProjectId > 0L) {
            viewModel.loadProject(initialProjectId)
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
                title = "Photo Studio",
                subtitle = state.projectName,
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { viewModel.undo() },
                        enabled = state.canUndo,
                        modifier = Modifier.testTag("photo_undo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        onClick = { viewModel.redo() },
                        enabled = state.canRedo,
                        modifier = Modifier.testTag("photo_redo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(
                        onClick = { showSaveDialog = true },
                        enabled = state.originalPreview != null,
                        modifier = Modifier.testTag("photo_save_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save project")
                    }
                    IconButton(
                        onClick = { showExportDialog = true },
                        enabled = state.originalPreview != null,
                        modifier = Modifier.testTag("photo_export_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Export image", tint = StudioViolet)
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
            // Canvas / Preview Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.52f)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                val activeBitmap = if (state.showBefore) state.originalPreview else state.editedPreview
                if (state.isLoading) {
                    CircularProgressIndicator(color = StudioViolet)
                } else if (activeBitmap == null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            tint = StudioViolet,
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Import a photo from your gallery",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Originals stay untouched. Export high-res JPEG or PNG anytime.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        StudioGradientButton(
                            text = "Pick Photo",
                            icon = Icons.Default.AddPhotoAlternate,
                            testTag = "photo_pick_button",
                            modifier = Modifier.width(190.dp)
                        ) {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    }
                } else {
                    val liveStroke = remember { mutableStateListOf<Pair<Float, Float>>() }
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        Image(
                            bitmap = activeBitmap.asImageBitmap(),
                            contentDescription = if (state.showBefore) "Original Photo" else "Edited Photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (state.activeTab == PhotoToolTab.DRAW && !state.showBefore) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(state.activeBrushColor, state.activeBrushWidth) {
                                        detectDragGestures(
                                            onDragStart = { offset ->
                                                liveStroke.clear()
                                                liveStroke.add(
                                                    (offset.x / size.width).coerceIn(0f, 1f) to
                                                        (offset.y / size.height).coerceIn(0f, 1f)
                                                )
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                liveStroke.add(
                                                    (change.position.x / size.width).coerceIn(0f, 1f) to
                                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                                )
                                            },
                                            onDragEnd = {
                                                viewModel.addDrawStroke(liveStroke.toList())
                                                liveStroke.clear()
                                            },
                                            onDragCancel = { liveStroke.clear() }
                                        )
                                    }
                            ) {
                                if (liveStroke.size >= 2) {
                                    val path = Path()
                                    path.moveTo(liveStroke[0].first * size.width, liveStroke[0].second * size.height)
                                    for (i in 1 until liveStroke.size) {
                                        path.lineTo(liveStroke[i].first * size.width, liveStroke[i].second * size.height)
                                    }
                                    drawPath(
                                        path = path,
                                        color = Color(state.activeBrushColor),
                                        style = Stroke(
                                            width = state.activeBrushWidth * minOf(size.width, size.height),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Floating quick action row: Change Photo & Before/After
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("photo_replace_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.AddPhotoAlternate,
                                    contentDescription = "Change Photo",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("New", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (state.showBefore) StudioViolet else Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.toggleBeforeAfter(!state.showBefore) }
                                .testTag("photo_before_after_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Compare,
                                    contentDescription = "Before and After",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (state.showBefore) "Before" else "After",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Tool Tabs
            TabRow(
                selectedTabIndex = PhotoToolTab.entries.indexOf(state.activeTab),
                containerColor = MaterialTheme.colorScheme.background
            ) {
                PhotoToolTab.entries.forEach { tab ->
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            // Tool Controls Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.48f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                when (state.activeTab) {
                    PhotoToolTab.ADJUST -> {
                        val es = state.editState
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { viewModel.resetAllEdits() }) {
                                Text("Reset All")
                            }
                        }
                        StudioSliderRow(
                            label = "Brightness",
                            value = es.brightness,
                            valueRange = -1f..1f,
                            displayValue = "${(es.brightness * 100).toInt()}%",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(brightness = v) } },
                            onReset = { viewModel.updateState { it.copy(brightness = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Contrast",
                            value = es.contrast,
                            valueRange = 0.5f..2.0f,
                            displayValue = String.format(Locale.US, "%.2fx", es.contrast),
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(contrast = v) } },
                            onReset = { viewModel.updateState { it.copy(contrast = 1f) } }
                        )
                        StudioSliderRow(
                            label = "Saturation",
                            value = es.saturation,
                            valueRange = 0f..2f,
                            displayValue = "${(es.saturation * 100).toInt()}%",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(saturation = v) } },
                            onReset = { viewModel.updateState { it.copy(saturation = 1f) } }
                        )
                        StudioSliderRow(
                            label = "Exposure",
                            value = es.exposure,
                            valueRange = -1f..1f,
                            displayValue = String.format(Locale.US, "%+.2f EV", es.exposure),
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(exposure = v) } },
                            onReset = { viewModel.updateState { it.copy(exposure = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Temperature",
                            value = es.temperature,
                            valueRange = -1f..1f,
                            displayValue = "${(es.temperature * 100).toInt()}",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(temperature = v) } },
                            onReset = { viewModel.updateState { it.copy(temperature = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Tint",
                            value = es.tint,
                            valueRange = -1f..1f,
                            displayValue = "${(es.tint * 100).toInt()}",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(tint = v) } },
                            onReset = { viewModel.updateState { it.copy(tint = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Highlights",
                            value = es.highlights,
                            valueRange = -1f..1f,
                            displayValue = "${(es.highlights * 100).toInt()}",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(highlights = v) } },
                            onReset = { viewModel.updateState { it.copy(highlights = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Shadows",
                            value = es.shadows,
                            valueRange = -1f..1f,
                            displayValue = "${(es.shadows * 100).toInt()}",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(shadows = v) } },
                            onReset = { viewModel.updateState { it.copy(shadows = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Sharpness",
                            value = es.sharpness,
                            valueRange = 0f..1f,
                            displayValue = "${(es.sharpness * 100).toInt()}%",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(sharpness = v) } },
                            onReset = { viewModel.updateState { it.copy(sharpness = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Blur",
                            value = es.blurRadius,
                            valueRange = 0f..15f,
                            displayValue = String.format(Locale.US, "%.1f px", es.blurRadius),
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(blurRadius = v) } },
                            onReset = { viewModel.updateState { it.copy(blurRadius = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Vignette",
                            value = es.vignette,
                            valueRange = 0f..1f,
                            displayValue = "${(es.vignette * 100).toInt()}%",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(vignette = v) } },
                            onReset = { viewModel.updateState { it.copy(vignette = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Film Grain",
                            value = es.grain,
                            valueRange = 0f..1f,
                            displayValue = "${(es.grain * 100).toInt()}%",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(grain = v) } },
                            onReset = { viewModel.updateState { it.copy(grain = 0f) } }
                        )
                        StudioSliderRow(
                            label = "Mosaic / Pixelate",
                            value = es.pixelateStrength,
                            valueRange = 0f..1f,
                            displayValue = "${(es.pixelateStrength * 100).toInt()}%",
                            onValueChange = { v -> viewModel.updateState(recordUndo = false) { it.copy(pixelateStrength = v) } },
                            onReset = { viewModel.updateState { it.copy(pixelateStrength = 0f) } }
                        )
                    }

                    PhotoToolTab.FILTERS -> {
                        Text("Studio Look Presets", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PhotoFilterPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = state.editState.filterPreset == preset,
                                    onClick = { viewModel.setFilter(preset) },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Studio Frame Borders", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PhotoFramePreset.entries.forEach { frame ->
                                FilterChip(
                                    selected = state.editState.framePreset == frame,
                                    onClick = { viewModel.setFramePreset(frame) },
                                    label = { Text(frame.label) }
                                )
                            }
                        }
                    }

                    PhotoToolTab.TRANSFORM -> {
                        Text("Crop Ratio", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CropAspect.entries.forEach { aspect ->
                                FilterChip(
                                    selected = state.editState.cropAspect == aspect,
                                    onClick = { viewModel.setCrop(aspect) },
                                    label = { Text(aspect.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Orientation", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(onClick = { viewModel.rotate90() }) {
                                Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Rotate 90°")
                            }
                            OutlinedButton(onClick = { viewModel.flipH() }) {
                                Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Flip H")
                            }
                            OutlinedButton(onClick = { viewModel.flipV() }) {
                                Text("Flip V")
                            }
                        }
                    }

                    PhotoToolTab.TEXT -> {
                        var inputText by remember { mutableStateOf("") }
                        var selectedColor by remember { mutableStateOf(AndroidColor.WHITE) }
                        val colors = listOf(
                            AndroidColor.WHITE,
                            AndroidColor.BLACK,
                            AndroidColor.parseColor("#7C4DFF"),
                            AndroidColor.parseColor("#3B82F6"),
                            AndroidColor.parseColor("#10B981"),
                            AndroidColor.parseColor("#F43F5E"),
                            AndroidColor.parseColor("#F59E0B")
                        )
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            label = { Text("Overlay Caption") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            colors.forEach { c ->
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(c))
                                        .border(
                                            width = if (selectedColor == c) 3.dp else 1.dp,
                                            color = if (selectedColor == c) StudioViolet else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedColor = c }
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    viewModel.addTextOverlay(inputText, selectedColor)
                                    inputText = ""
                                }
                            ) {
                                Text("Add Text Layer")
                            }
                            if (state.editState.textOverlays.isNotEmpty()) {
                                OutlinedButton(onClick = { viewModel.removeLastTextOverlay() }) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Remove Last")
                                }
                            }
                        }
                    }

                    PhotoToolTab.STICKERS -> {
                        val stickers = listOf("✨", "🔥", "🎬", "🎧", "⚡", "💜", "🌟", "📸", "🎵", "👑")
                        Text("Tap to place sticker on photo", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            stickers.forEach { emoji ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { viewModel.addSticker(emoji) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(emoji, style = MaterialTheme.typography.headlineMedium)
                                    }
                                }
                            }
                        }
                        if (state.editState.stickers.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(onClick = { viewModel.removeLastSticker() }) {
                                Text("Remove Last Sticker")
                            }
                        }
                    }

                    PhotoToolTab.DRAW -> {
                        val brushColors = listOf(
                            AndroidColor.parseColor("#7C4DFF"),
                            AndroidColor.parseColor("#3B82F6"),
                            AndroidColor.WHITE,
                            AndroidColor.parseColor("#F43F5E"),
                            AndroidColor.parseColor("#10B981"),
                            AndroidColor.parseColor("#F59E0B")
                        )
                        Text("Draw directly on the photo preview above", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            brushColors.forEach { c ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(c))
                                        .border(
                                            width = if (state.activeBrushColor == c) 3.dp else 1.dp,
                                            color = if (state.activeBrushColor == c) StudioViolet else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable { viewModel.setBrushColor(c) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        StudioSliderRow(
                            label = "Brush Size",
                            value = state.activeBrushWidth,
                            valueRange = 0.005f..0.035f,
                            displayValue = "${(state.activeBrushWidth * 1000).toInt()} pt",
                            onValueChange = { viewModel.setBrushWidth(it) }
                        )
                        if (state.editState.strokes.isNotEmpty()) {
                            OutlinedButton(onClick = { viewModel.clearDrawings() }) {
                                Text("Clear Drawings")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        var nameInput by remember { mutableStateOf(state.projectName) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Photo Project") },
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
        var exportPng by remember { mutableStateOf(false) }
        var highRes by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export Photo") },
            text = {
                Column {
                    Text(
                        "Exports a new copy to Pictures/StudioBoss Pro. Your original image is never overwritten.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !exportPng,
                            onClick = { exportPng = false },
                            label = { Text("JPEG") }
                        )
                        FilterChip(
                            selected = exportPng,
                            onClick = { exportPng = true },
                            label = { Text("PNG (Lossless)") }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = highRes, onCheckedChange = { highRes = it })
                        Text("High-Resolution Export (up to 4K)")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showExportDialog = false
                    viewModel.exportPhoto(
                        asPng = exportPng,
                        highResolution = highRes,
                        cloudSyncViewModel = cloudSyncViewModel
                    )
                }) { Text("Export") }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (state.isExporting) {
        ExportProgressDialog(
            title = "Exporting Photo",
            progressPercent = null,
            statusText = "Rendering full-resolution color pipeline and saving to Gallery..."
        )
    }
}
