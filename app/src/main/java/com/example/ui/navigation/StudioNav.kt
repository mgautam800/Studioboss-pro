package com.example.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.StudioContainer
import com.example.data.local.ProjectType
import com.example.firebase.CloudSyncViewModel
import com.example.media.VideoEditorMode
import com.example.ui.components.AdBannerSlot
import com.example.ui.components.StudioModeSwitchToggleBar
import com.example.ui.components.StudioToolCard
import com.example.ui.components.StudioTopBar
import com.example.ui.components.findActivity
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.ai.AiMusicStudioScreen
import com.example.ui.screens.ai.AiPhotoToolsScreen
import com.example.ui.screens.ai.AiToolsViewModel
import com.example.ui.screens.ai.AiVideoToolsScreen
import com.example.ui.screens.audio.AudioStudioScreen
import com.example.ui.screens.audio.AudioStudioViewModel
import com.example.ui.screens.auth.StudioAuthScreen
import com.example.ui.screens.auth.signOutStudioAccount
import com.example.ui.screens.monetization.MonetizationScreen
import com.example.ui.screens.photo.PhotoEditorScreen
import com.example.ui.screens.photo.PhotoEditorViewModel
import com.example.ui.screens.projects.ExportHistoryScreen
import com.example.ui.screens.projects.ProjectsScreen
import com.example.ui.screens.projects.ProjectsViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.video.VideoEditorScreen
import com.example.ui.screens.video.VideoEditorViewModel
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioViolet
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

object StudioRoutes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val STUDIOS = "studios"
    const val AI_LAB = "ai_lab"
    const val PROJECTS = "projects"
    const val SETTINGS = "settings"
    const val EXPORT_HISTORY = "export_history"
    const val MONETIZATION = "monetization"
    const val PHOTO_EDITOR = "photo_editor"
    const val VIDEO_EDITOR = "video_editor"
    const val AUDIO_STUDIO = "audio_studio"
    const val AI_PHOTO = "ai_photo"
    const val AI_VIDEO = "ai_video"
    const val AI_MUSIC = "ai_music"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomTab(StudioRoutes.HOME, "Home", Icons.Default.Home),
    BottomTab(StudioRoutes.STUDIOS, "Studios", Icons.Default.Tune),
    BottomTab(StudioRoutes.AI_LAB, "AI Lab", Icons.Default.AutoAwesome),
    BottomTab(StudioRoutes.PROJECTS, "Projects", Icons.Default.FolderOpen),
    BottomTab(StudioRoutes.SETTINGS, "Settings", Icons.Default.Settings)
)

@Composable
fun StudioBossApp(
    container: StudioContainer,
    settingsViewModel: SettingsViewModel
) {
    var showSplash by remember { mutableStateOf(true) }
    var showOptionalSignIn by remember { mutableStateOf(false) }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                showOptionalSignIn = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
        return
    }

    val signedInUser = currentUser
    if (showOptionalSignIn && signedInUser == null) {
        StudioAuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
                showOptionalSignIn = false
            },
            onContinueWithoutSignIn = {
                showOptionalSignIn = false
            }
        )
        return
    }

    key(signedInUser?.uid ?: "local_testing_mode") {
        StudioWorkspace(
            container = container,
            settingsViewModel = settingsViewModel,
            signedInUser = signedInUser,
            onRequestSignIn = { showOptionalSignIn = true }
        )
    }
}

@Composable
private fun StudioWorkspace(
    container: StudioContainer,
    settingsViewModel: SettingsViewModel,
    signedInUser: FirebaseUser?,
    onRequestSignIn: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val activity = remember(context) { context.findActivity() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val projectsViewModel: ProjectsViewModel = viewModel(
        factory = ProjectsViewModel.factory(container.projectRepository)
    )
    val cloudSyncViewModel: CloudSyncViewModel? = signedInUser?.let { user ->
        viewModel(
            key = user.uid,
            factory = CloudSyncViewModel.factory(container.cloudRepository, user.uid)
        )
    }
    val recentProjects by projectsViewModel.recentProjects.collectAsStateWithLifecycle()
    val exports by projectsViewModel.exports.collectAsStateWithLifecycle()
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val billingState by container.billingManager.uiState.collectAsStateWithLifecycle()
    val isProSubscriber = settings.isProSubscriber || billingState.isProActive

    LaunchedEffect(signedInUser?.uid, isProSubscriber) {
        if (signedInUser != null && cloudSyncViewModel != null) {
            cloudSyncViewModel.bootstrapProfile(
                displayName = signedInUser.displayName ?: "Studio Creator",
                proTier = isProSubscriber
            )
        }
    }

    val triggerPostExportAd: () -> Unit = {
        container.adMobManager.onExportCompleted(
            activity = activity,
            isProSubscriber = isProSubscriber,
            rewardedPasses = settings.rewardedAdFreePasses
        )
    }

    val showBottomBar = currentRoute in bottomTabs.map { it.route }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    modifier = Modifier.testTag("bottom_nav_bar")
                ) {
                    bottomTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(StudioRoutes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = StudioViolet,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = StudioViolet.copy(alpha = 0.2f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("nav_${tab.route}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = StudioRoutes.HOME,
                enterTransition = { fadeIn(animationSpec = tween(220)) },
                exitTransition = { fadeOut(animationSpec = tween(180)) },
                popEnterTransition = { fadeIn(animationSpec = tween(220)) },
                popExitTransition = { fadeOut(animationSpec = tween(180)) }
            ) {

                composable(StudioRoutes.HOME) {
                    HomeDashboardScreen(
                        recentProjects = recentProjects,
                        exportCount = exports.size,
                        isProSubscriber = isProSubscriber,
                        adMobManager = container.adMobManager,
                        onOpenPhotoEditor = { id ->
                            navController.navigate("${StudioRoutes.PHOTO_EDITOR}?projectId=${id ?: -1L}")
                        },
                        onOpenVideoEditor = { id ->
                            navController.navigate("${StudioRoutes.VIDEO_EDITOR}?projectId=${id ?: -1L}&mode=")
                        },
                        onOpenVideoWithMode = { mode ->
                            navController.navigate("${StudioRoutes.VIDEO_EDITOR}?projectId=-1&mode=${mode.name}")
                        },
                        onOpenAudioStudio = { id ->
                            navController.navigate("${StudioRoutes.AUDIO_STUDIO}?projectId=${id ?: -1L}")
                        },
                        onOpenAiPhotoTools = { mode ->
                            navController.navigate("${StudioRoutes.AI_PHOTO}?mode=${mode ?: ""}")
                        },
                        onOpenAiVideoTools = {
                            navController.navigate(StudioRoutes.AI_VIDEO)
                        },
                        onOpenAiMusicStudio = {
                            navController.navigate(StudioRoutes.AI_MUSIC)
                        },
                        onOpenProjects = {
                            navController.navigate(StudioRoutes.PROJECTS) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenExportHistory = {
                            navController.navigate(StudioRoutes.EXPORT_HISTORY)
                        },
                        onOpenSettings = {
                            navController.navigate(StudioRoutes.SETTINGS) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenMonetization = {
                            navController.navigate(StudioRoutes.MONETIZATION)
                        }
                    )
                }

                composable(StudioRoutes.STUDIOS) {
                    StudiosHubScreen(
                        onOpenPhoto = { navController.navigate("${StudioRoutes.PHOTO_EDITOR}?projectId=-1") },
                        onOpenReels = { navController.navigate("${StudioRoutes.VIDEO_EDITOR}?projectId=-1&mode=${VideoEditorMode.REELS_SHORTS.name}") },
                        onOpenYouTube = { navController.navigate("${StudioRoutes.VIDEO_EDITOR}?projectId=-1&mode=${VideoEditorMode.YOUTUBE_LONG.name}") },
                        onOpenAudio = { navController.navigate("${StudioRoutes.AUDIO_STUDIO}?projectId=-1") },
                        adMobBanner = {
                            if (!isProSubscriber) {
                                AdBannerSlot(
                                    adMobManager = container.adMobManager,
                                    isProSubscriber = isProSubscriber,
                                    onUpgradeClick = { navController.navigate(StudioRoutes.MONETIZATION) }
                                )
                            }
                        }
                    )
                }

                composable(StudioRoutes.AI_LAB) {
                    AiLabHubScreen(
                        onOpenAiPhoto = { mode -> navController.navigate("${StudioRoutes.AI_PHOTO}?mode=$mode") },
                        onOpenAiVideo = { navController.navigate(StudioRoutes.AI_VIDEO) },
                        onOpenAiMusic = { navController.navigate(StudioRoutes.AI_MUSIC) }
                    )
                }

                composable(StudioRoutes.PROJECTS) {
                    ProjectsScreen(
                        viewModel = projectsViewModel,
                        cloudSyncViewModel = cloudSyncViewModel,
                        onOpenProject = { project ->
                            when (project.type) {
                                ProjectType.PHOTO.name, ProjectType.AI_ART.name -> {
                                    navController.navigate("${StudioRoutes.PHOTO_EDITOR}?projectId=${project.id}")
                                }
                                ProjectType.VIDEO.name -> {
                                    navController.navigate("${StudioRoutes.VIDEO_EDITOR}?projectId=${project.id}&mode=")
                                }
                                ProjectType.AUDIO.name, ProjectType.AI_MUSIC.name -> {
                                    navController.navigate("${StudioRoutes.AUDIO_STUDIO}?projectId=${project.id}")
                                }
                            }
                        },
                        onOpenExportHistory = {
                            navController.navigate(StudioRoutes.EXPORT_HISTORY)
                        }
                    )
                }

                composable(StudioRoutes.SETTINGS) {
                    SettingsScreen(
                        viewModel = settingsViewModel,
                        cloudSyncViewModel = cloudSyncViewModel,
                        accountName = signedInUser?.displayName ?: "Guest Tester (Local Mode)",
                        accountEmail = signedInUser?.email ?: "",
                        onSignIn = onRequestSignIn,
                        onSignOut = {
                            signOutStudioAccount(
                                credentialManager = credentialManager,
                                scope = scope
                            )
                        },
                        onOpenMonetization = { navController.navigate(StudioRoutes.MONETIZATION) }
                    )
                }

                composable(StudioRoutes.MONETIZATION) {
                    MonetizationScreen(
                        billingManager = container.billingManager,
                        adMobManager = container.adMobManager,
                        settings = settings,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(StudioRoutes.EXPORT_HISTORY) {
                    ExportHistoryScreen(
                        viewModel = projectsViewModel,
                        cloudSyncViewModel = cloudSyncViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "${StudioRoutes.PHOTO_EDITOR}?projectId={projectId}",
                    arguments = listOf(navArgument("projectId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    })
                ) { entry ->
                    val projectId = entry.arguments?.getLong("projectId")?.takeIf { it > 0L }
                    val vm: PhotoEditorViewModel = viewModel(
                        factory = PhotoEditorViewModel.factory(
                            context,
                            container.projectRepository,
                            container.settingsRepository
                        )
                    )
                    PhotoEditorScreen(
                        viewModel = vm,
                        initialProjectId = projectId,
                        cloudSyncViewModel = cloudSyncViewModel,
                        onBack = { navController.popBackStack() },
                        onExportCompleted = triggerPostExportAd
                    )
                }

                composable(
                    route = "${StudioRoutes.VIDEO_EDITOR}?projectId={projectId}&mode={mode}",
                    arguments = listOf(
                        navArgument("projectId") {
                            type = NavType.LongType
                            defaultValue = -1L
                        },
                        navArgument("mode") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { entry ->
                    val projectId = entry.arguments?.getLong("projectId")?.takeIf { it > 0L }
                    val modeArg = entry.arguments?.getString("mode")?.takeIf { it.isNotBlank() }
                    val vm: VideoEditorViewModel = viewModel(
                        factory = VideoEditorViewModel.factory(
                            context,
                            container.projectRepository,
                            container.settingsRepository
                        )
                    )
                    VideoEditorScreen(
                        viewModel = vm,
                        initialProjectId = projectId,
                        initialMode = modeArg,
                        cloudSyncViewModel = cloudSyncViewModel,
                        onBack = { navController.popBackStack() },
                        onExportCompleted = triggerPostExportAd
                    )
                }

                composable(
                    route = "${StudioRoutes.AUDIO_STUDIO}?projectId={projectId}",
                    arguments = listOf(navArgument("projectId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    })
                ) { entry ->
                    val projectId = entry.arguments?.getLong("projectId")?.takeIf { it > 0L }
                    val vm: AudioStudioViewModel = viewModel(
                        factory = AudioStudioViewModel.factory(
                            context,
                            container.projectRepository
                        )
                    )
                    AudioStudioScreen(
                        viewModel = vm,
                        initialProjectId = projectId,
                        cloudSyncViewModel = cloudSyncViewModel,
                        onBack = { navController.popBackStack() },
                        onExportCompleted = triggerPostExportAd
                    )
                }

                composable(
                    route = "${StudioRoutes.AI_PHOTO}?mode={mode}",
                    arguments = listOf(navArgument("mode") {
                        type = NavType.StringType
                        defaultValue = ""
                    })
                ) { entry ->
                    val mode = entry.arguments?.getString("mode")
                    val vm: AiToolsViewModel = viewModel(
                        factory = AiToolsViewModel.factory(
                            context,
                            container.aiRepository,
                            container.projectRepository,
                            container.settingsRepository
                        )
                    )
                    AiPhotoToolsScreen(
                        viewModel = vm,
                        initialModeTag = mode,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(StudioRoutes.AI_VIDEO) {
                    val vm: AiToolsViewModel = viewModel(
                        factory = AiToolsViewModel.factory(
                            context,
                            container.aiRepository,
                            container.projectRepository,
                            container.settingsRepository
                        )
                    )
                    AiVideoToolsScreen(
                        viewModel = vm,
                        onOpenSettings = { navController.navigate(StudioRoutes.SETTINGS) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(StudioRoutes.AI_MUSIC) {
                    val vm: AiToolsViewModel = viewModel(
                        factory = AiToolsViewModel.factory(
                            context,
                            container.aiRepository,
                            container.projectRepository,
                            container.settingsRepository
                        )
                    )
                    AiMusicStudioScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}

@Composable
private fun StudiosHubScreen(
    onOpenPhoto: () -> Unit,
    onOpenReels: () -> Unit,
    onOpenYouTube: () -> Unit,
    onOpenAudio: () -> Unit,
    adMobBanner: @Composable () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        StudioTopBar(title = "Creative Studios", subtitle = "Reel Mode • Pro Mode • Photo • Audio")
        var hubSelectedMode by remember { mutableStateOf(VideoEditorMode.REELS_SHORTS) }
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioModeSwitchToggleBar(
                selectedMode = hubSelectedMode,
                onSelectMode = { mode ->
                    hubSelectedMode = mode
                    if (mode == VideoEditorMode.REELS_SHORTS) onOpenReels() else onOpenYouTube()
                },
                reelTestTag = "hub_switch_reel",
                flipTestTag = "hub_mode_flip",
                proTestTag = "hub_switch_pro"
            )
            StudioToolCard(
                title = "Reel Mode (Reels & Shorts)",
                subtitle = "9:16 Vertical canvas, safe-zone guides, speed ramps, beat sync & 60fps IG/FB/YT Shorts MP4.",
                icon = Icons.Default.SlowMotionVideo,
                accentColor = StudioViolet,
                badge = "9:16 REELS",
                testTag = "hub_video_reels",
                onClick = onOpenReels
            )
            StudioToolCard(
                title = "Pro Mode (YouTube & FB Long)",
                subtitle = "16:9 Widescreen cinema, LUT color grading, voiceover ducking, multi-clip timeline & up to 4K MP4.",
                icon = Icons.Default.MovieCreation,
                accentColor = StudioBlue,
                badge = "16:9 PRO",
                testTag = "hub_video_youtube",
                onClick = onOpenYouTube
            )
            StudioToolCard(
                title = "Photo Editor",
                subtitle = "Color grading, crop, rotate, sharpen, blur, text, stickers, drawing, and JPEG/PNG export.",
                icon = Icons.Default.PhotoFilter,
                accentColor = StudioViolet,
                testTag = "hub_photo",
                onClick = onOpenPhoto
            )
            StudioToolCard(
                title = "Audio Studio",
                subtitle = "Live mic recording, waveform timeline, trim, cut, merge, volume, fade-in/out, speed & WAV/M4A.",
                icon = Icons.Default.GraphicEq,
                accentColor = StudioCyan,
                testTag = "hub_audio",
                onClick = onOpenAudio
            )
            adMobBanner()
        }
    }
}

@Composable
private fun AiLabHubScreen(
    onOpenAiPhoto: (String) -> Unit,
    onOpenAiVideo: () -> Unit,
    onOpenAiMusic: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        StudioTopBar(title = "AI Creative Lab", subtitle = "Firebase AI Logic • Gemini")
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioToolCard(
                    title = "AI Photo Tools",
                    subtitle = "Generate, portrait FX & restore",
                    icon = Icons.Default.AutoAwesome,
                    accentColor = StudioViolet,
                    modifier = Modifier.weight(1f),
                    testTag = "ai_hub_photo",
                    onClick = { onOpenAiPhoto("") }
                )
                StudioToolCard(
                    title = "BG Remover",
                    subtitle = "Subject isolation & cutouts",
                    icon = Icons.Default.LayersClear,
                    accentColor = StudioEmerald,
                    modifier = Modifier.weight(1f),
                    testTag = "ai_hub_bg",
                    onClick = { onOpenAiPhoto("BG_REMOVE") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioToolCard(
                    title = "Image Enhancer",
                    subtitle = "AI clarity & lighting boost",
                    icon = Icons.Default.AutoFixHigh,
                    accentColor = StudioAmber,
                    modifier = Modifier.weight(1f),
                    testTag = "ai_hub_enhance",
                    onClick = { onOpenAiPhoto("ENHANCE") }
                )
                StudioToolCard(
                    title = "AI Video Tools",
                    subtitle = "Auto captions & MP4 reel builder",
                    icon = Icons.Default.SlowMotionVideo,
                    accentColor = StudioBlue,
                    modifier = Modifier.weight(1f),
                    testTag = "ai_hub_video",
                    onClick = onOpenAiVideo
                )
            }
            StudioToolCard(
                title = "AI Music Studio",
                subtitle = "Compose original chord scores, melodies, lyrics & playable synth tracks with vocal capture.",
                icon = Icons.Default.MusicNote,
                accentColor = StudioRose,
                testTag = "ai_hub_music",
                onClick = onOpenAiMusic
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}
