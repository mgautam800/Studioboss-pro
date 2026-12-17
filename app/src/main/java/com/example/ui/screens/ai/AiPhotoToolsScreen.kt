package com.example.ui.screens.ai

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AiConsentDialog
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioTopBar
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet

@Composable
fun AiPhotoToolsScreen(
    viewModel: AiToolsViewModel,
    initialModeTag: String?,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var promptText by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.setInputPhoto(it) } }

    LaunchedEffect(initialModeTag) {
        when (initialModeTag) {
            "BG_REMOVE" -> viewModel.selectPhotoMode(AiPhotoMode.BG_REMOVE)
            "ENHANCE" -> viewModel.selectPhotoMode(AiPhotoMode.ENHANCE)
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
                title = "AI Photo Lab",
                subtitle = "Powered by Firebase AI Logic • Nano Banana 2.1",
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
            // Mode Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiPhotoMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.selectedPhotoMode == mode,
                        onClick = { viewModel.selectPhotoMode(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = state.selectedPhotoMode.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            if (state.selectedPhotoMode.needsInputImage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("ai_photo_pick_btn")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.inputPhotoBitmap == null) "Select Input Photo" else "Change Photo")
                    }
                    if (state.inputPhotoBitmap != null) {
                        Text(
                            "Input loaded",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioEmerald
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            OutlinedTextField(
                value = promptText,
                onValueChange = { promptText = it },
                label = {
                    Text(
                        when (state.selectedPhotoMode) {
                            AiPhotoMode.GENERATE -> "Describe the image to generate"
                            AiPhotoMode.BG_REPLACE -> "Describe the new background scene"
                            else -> "Optional refinement instructions"
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag("ai_photo_prompt"),
                minLines = 2,
                maxLines = 4
            )

            Spacer(Modifier.height(14.dp))

            StudioGradientButton(
                text = "Run ${state.selectedPhotoMode.label}",
                icon = Icons.Default.AutoAwesome,
                enabled = state.photoState !is AiPhotoState.Loading,
                testTag = "ai_photo_run_btn"
            ) {
                viewModel.runAiPhotoTask(promptText)
            }

            Spacer(Modifier.height(18.dp))

            // Output Preview Area
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (val ps = state.photoState) {
                        is AiPhotoState.Idle -> {
                            val input = state.inputPhotoBitmap
                            if (input != null) {
                                Image(
                                    bitmap = input.asImageBitmap(),
                                    contentDescription = "Input photo preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Text(
                                    "Generated or enhanced AI image output will appear here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        is AiPhotoState.Loading -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = StudioViolet)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "Synthesizing via Gemini Nano Banana (30–60s)...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        is AiPhotoState.Success -> {
                            Image(
                                bitmap = ps.bitmap.asImageBitmap(),
                                contentDescription = "AI Result Image",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                            )
                        }
                        is AiPhotoState.Error -> {
                            Text(
                                text = ps.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudioRose
                            )
                        }
                    }
                }
            }

            if (state.photoState is AiPhotoState.Success) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { viewModel.exportAiPhotoResult() },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_photo_save_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save AI Image to Gallery & Projects")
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
