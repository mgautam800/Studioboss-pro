package com.example.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.firebase.CloudSyncViewModel
import com.example.firebase.CloudUiState
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioTopBar
import com.example.ui.components.formatFileSize
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    accountName: String = "",
    accountEmail: String = "",
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onOpenMonetization: () -> Unit = {}
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val storage by viewModel.storageStats.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val profileState = cloudSyncViewModel?.profileState?.collectAsStateWithLifecycle()?.value
    val cloudProjectsState = cloudSyncViewModel?.cloudProjectsState?.collectAsStateWithLifecycle()?.value
    val presetsState = cloudSyncViewModel?.presetsState?.collectAsStateWithLifecycle()?.value

    val snackbarHostState = remember { SnackbarHostState() }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var endpointDraft by remember(settings.externalVideoApiEndpoint) {
        mutableStateOf(settings.externalVideoApiEndpoint)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshStorage()
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            viewModel.clearStatusMessage()
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                title = "Settings",
                subtitle = "StudioBoss Pro v${BuildConfig.VERSION_NAME}"
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (cloudSyncViewModel != null) {
                val profile = (profileState as? CloudUiState.Success)?.data
                val projectCount = (cloudProjectsState as? CloudUiState.Success)?.data?.size ?: 0
                val presetCount = (presetsState as? CloudUiState.Success)?.data?.size ?: 0
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.CloudDone, contentDescription = null, tint = StudioCyan)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = profile?.displayName?.ifBlank { accountName } ?: accountName.ifBlank { "Studio Creator" },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = accountEmail.ifBlank { profile?.studioHandle ?: "Cloud Synced" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                modifier = Modifier.testTag("settings_sign_out_btn")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    tint = StudioRose,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Sign Out", color = StudioRose)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Cloud Backups: $projectCount • LUT & Speed Presets: $presetCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioCyan
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Default Cloud Canvas Ratio", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("16:9", "9:16", "1:1", "4:5", "21:9").forEach { ratio ->
                                FilterChip(
                                    selected = (profile?.defaultAspectRatio ?: "16:9") == ratio,
                                    onClick = { cloudSyncViewModel.updateDefaultAspectRatio(ratio) },
                                    label = { Text(ratio) }
                                )
                            }
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, StudioAmber.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudOff, contentDescription = null, tint = StudioAmber)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Local Studio Mode (Login Off for Testing)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "All Photo, Video, Audio, AI, and local projects work directly without login. Connect Google anytime to sync backups.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onSignIn,
                            modifier = Modifier.testTag("settings_sign_in_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Connect Google Account (Optional)")
                        }
                    }
                }
            }

            // Monthly Subscription & Ad Revenue Hub
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(
                    1.dp,
                    if (settings.isProSubscriber) StudioEmerald.copy(alpha = 0.65f) else StudioViolet.copy(alpha = 0.6f)
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Monthly Plan & Ad Monetization", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (settings.isProSubscriber) {
                            "StudioBoss Pro Monthly Active — All ads disabled"
                        } else {
                            "Free AdMob tier (${settings.rewardedAdFreePasses} ad-free export passes)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (settings.isProSubscriber) StudioEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    StudioGradientButton(
                        text = if (settings.isProSubscriber) "Manage Monthly Plan" else "Upgrade Pro / View Plans",
                        icon = Icons.Default.WorkspacePremium,
                        testTag = "settings_monetization_btn",
                        onClick = onOpenMonetization
                    )
                }
            }

            // Appearance
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark Studio Theme", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Obsidian & charcoal workspace",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.isDarkTheme,
                        onCheckedChange = { viewModel.setDarkTheme(it) },
                        modifier = Modifier.testTag("settings_dark_theme_switch")
                    )
                }
            }

            // Export Preferences
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Export Quality & Resolution", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Photo JPEG Quality: ${settings.exportQuality}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioCyan
                    )
                    Slider(
                        value = settings.exportQuality.toFloat(),
                        onValueChange = { viewModel.setExportQuality(it.toInt()) },
                        valueRange = 60f..100f,
                        modifier = Modifier.testTag("settings_quality_slider")
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Default Video Resolution", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("480p", "720p", "1080p", "4K").forEach { res ->
                            FilterChip(
                                selected = settings.defaultVideoResolution == res,
                                onClick = { viewModel.setDefaultResolution(res) },
                                label = { Text(res) },
                                modifier = Modifier.testTag("settings_res_$res")
                            )
                        }
                    }
                }
            }

            // AI Privacy & External Service Configuration
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI Cloud Processing Consent", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Allow sending selected prompts/media to Firebase AI Logic",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.aiCloudConsentGranted,
                            onCheckedChange = { viewModel.setAiCloudConsent(it) },
                            modifier = Modifier.testTag("settings_ai_consent_switch")
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = endpointDraft,
                        onValueChange = { endpointDraft = it },
                        label = { Text("External Paid Video API Endpoint (Optional)") },
                        placeholder = { Text("https://your-veo-proxy.example.com") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_endpoint_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.setExternalVideoEndpoint(endpointDraft) },
                        modifier = Modifier.testTag("settings_save_endpoint_btn")
                    ) {
                        Text("Save Endpoint")
                    }
                }
            }

            // Storage Information
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Storage Information", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    if (storage != null) {
                        val s = storage!!
                        Text("Saved Projects: ${formatFileSize(s.projectsBytes)}", style = MaterialTheme.typography.bodyMedium)
                        Text("Local Exports: ${formatFileSize(s.exportsBytes)}", style = MaterialTheme.typography.bodyMedium)
                        Text("Temporary Cache: ${formatFileSize(s.cacheBytes)}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Free Device Storage: ${formatFileSize(s.availableDeviceBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioCyan
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { viewModel.clearCache() },
                        modifier = Modifier.testTag("settings_clear_cache_btn")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Temporary Cache")
                    }
                }
            }

            // Privacy Policy & About
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { showPrivacyDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("settings_privacy_btn")
                ) {
                    Icon(Icons.Default.Policy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Privacy Policy")
                }
                OutlinedButton(
                    onClick = { showAboutDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("settings_about_btn")
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("About StudioBoss")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("StudioBoss Pro Privacy Policy") },
            text = {
                Text(
                    "All photo, video, and audio projects are stored locally on your device using private app storage and Room SQLite. Microphone access is requested only when you explicitly start a voice recording. Photo and video imports use the zero-permission Android Photo Picker. Media is never uploaded to cloud AI models unless you grant explicit AI consent.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { showPrivacyDialog = false }) { Text("Close") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About StudioBoss Pro") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(id = R.drawable.studioboss_crown_logo_1797013053066),
                        contentDescription = "StudioBoss Pro emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(76.dp).clip(RoundedCornerShape(20.dp))
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("StudioBoss Pro", style = MaterialTheme.typography.titleLarge, color = StudioViolet)
                    Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "All-in-one mobile Photo, Video, Audio, and Firebase AI creative suite engineered with Jetpack Compose, Media3 Transformer, and Gemini.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Done") }
            }
        )
    }
}
