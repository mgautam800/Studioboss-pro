package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ExportHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectType
import com.example.data.local.StudioDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.StudioSettings
import com.example.data.repository.AiStudioRepository
import com.example.data.repository.ProjectRepository
import com.example.media.AudioEngine
import com.example.media.CropAspect
import com.example.media.DrawStroke
import com.example.media.PhotoEditState
import com.example.media.PhotoEngine
import com.example.media.PhotoFilterPreset
import com.example.media.PhotoFramePreset
import com.example.media.SpeedRampPreset
import com.example.media.VideoAspectRatio
import com.example.media.VideoBlendMode
import com.example.media.VideoClipItem
import com.example.media.VideoEditorMode
import com.example.media.VideoEngine
import com.example.media.VideoKeyframeState
import com.example.media.VideoLutPreset
import com.example.media.VideoMaskPreset
import com.example.media.VideoPipLayer
import com.example.media.VideoProjectState
import com.example.media.VideoResolution
import com.example.media.VideoTransitionType
import com.example.media.VoiceFxPreset
import com.example.monetization.AdMobManager
import com.example.monetization.BillingManager
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.ai.AiPhotoMode
import com.example.ui.screens.ai.AiPhotoState
import com.example.ui.screens.ai.AiToolsViewModel
import com.example.ui.screens.ai.AiVideoState
import com.example.ui.screens.audio.AudioStudioViewModel
import com.example.ui.screens.monetization.MonetizationScreen
import com.example.ui.screens.photo.PhotoEditorViewModel
import com.example.ui.screens.projects.ExportHistoryScreen
import com.example.ui.screens.projects.ProjectsScreen
import com.example.ui.screens.projects.ProjectsViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.video.VideoEditorViewModel
import com.example.ui.screens.video.VideoToolTab
import com.example.ui.theme.StudioBossProTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AllFeaturesAndSettingsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: StudioDatabase
    private lateinit var projectRepo: ProjectRepository
    private lateinit var settingsRepo: SettingsRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, StudioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        projectRepo = ProjectRepository(context, db.studioDao())
        settingsRepo = SettingsRepository(context)
        runBlocking {
            settingsRepo.setDarkTheme(true)
            settingsRepo.setExportQuality(92)
            settingsRepo.setDefaultVideoResolution("1080p")
            settingsRepo.setAiCloudConsent(false)
            settingsRepo.setExternalVideoEndpoint("")
            settingsRepo.updateSubscriptionEntitlement(false, "", "")
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        db.close()
    }

    /**
     * Pumps Robolectric's paused main looper while waiting for background Dispatchers.IO work
     * launched inside ViewModel viewModelScope to resume onto Dispatchers.Main.
     */
    private fun awaitMainUntil(timeoutMs: Long = 8_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            if (System.currentTimeMillis() >= deadline) break
            Thread.sleep(20)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun settingsRepositoryAndViewModel_allSettingsPersistAndValidate() {
        val settingsVm = SettingsViewModel(settingsRepo, projectRepo)
        awaitMainUntil { settingsVm.storageStats.value != null }

        // Initial defaults
        val initial = runBlocking { settingsRepo.settingsFlow.first() }
        assertTrue(initial.isDarkTheme)
        assertEquals(92, initial.exportQuality)
        assertEquals("1080p", initial.defaultVideoResolution)

        // Toggle dark theme off & back on
        settingsVm.setDarkTheme(false)
        awaitMainUntil { !runBlocking { settingsRepo.settingsFlow.first().isDarkTheme } }
        assertFalse(runBlocking { settingsRepo.settingsFlow.first().isDarkTheme })
        settingsVm.setDarkTheme(true)
        awaitMainUntil { runBlocking { settingsRepo.settingsFlow.first().isDarkTheme } }
        assertTrue(runBlocking { settingsRepo.settingsFlow.first().isDarkTheme })

        // Export quality clamping
        runBlocking { settingsRepo.setExportQuality(40) }
        assertEquals(50, runBlocking { settingsRepo.settingsFlow.first().exportQuality })
        settingsVm.setExportQuality(88)
        awaitMainUntil { runBlocking { settingsRepo.settingsFlow.first().exportQuality } == 88 }
        assertEquals(88, runBlocking { settingsRepo.settingsFlow.first().exportQuality })

        // Default video resolution + status feedback
        settingsVm.setDefaultResolution("4K")
        awaitMainUntil { settingsVm.statusMessage.value != null }
        assertEquals("4K", runBlocking { settingsRepo.settingsFlow.first().defaultVideoResolution })
        assertEquals("Default export resolution set to 4K", settingsVm.statusMessage.value)

        // AI consent toggle
        settingsVm.setAiCloudConsent(true)
        awaitMainUntil { settingsVm.statusMessage.value == "Cloud AI processing enabled" }
        assertTrue(runBlocking { settingsRepo.settingsFlow.first().aiCloudConsentGranted })

        // Endpoint URL validation rejects malformed URLs
        assertFalse(settingsVm.setExternalVideoEndpoint("not-a-valid-url"))
        assertEquals("Endpoint URL must start with https:// or http://", settingsVm.statusMessage.value)

        // Endpoint URL accepts valid https URL
        assertTrue(settingsVm.setExternalVideoEndpoint("https://studio.example.com/veo"))
        awaitMainUntil { settingsVm.statusMessage.value == "Saved external video endpoint" }
        assertEquals(
            "https://studio.example.com/veo",
            runBlocking { settingsRepo.settingsFlow.first().externalVideoApiEndpoint }
        )

        // Subscription & rewarded passes
        runBlocking {
            val beforePasses = settingsRepo.settingsFlow.first().rewardedAdFreePasses
            settingsRepo.addRewardedPasses(2)
            assertEquals(beforePasses + 2, settingsRepo.settingsFlow.first().rewardedAdFreePasses)
            assertTrue(settingsRepo.consumeRewardedPass())
            assertEquals(beforePasses + 1, settingsRepo.settingsFlow.first().rewardedAdFreePasses)
            settingsRepo.updateSubscriptionEntitlement(true, "studioboss_pro_monthly", "tok_123")
            val sub = settingsRepo.settingsFlow.first()
            assertTrue(sub.isProSubscriber)
            assertEquals("studioboss_pro_monthly", sub.activeSubscriptionProductId)
        }

        // Cache cleanup
        val tempFile = File(context.cacheDir, "stale_test_cache.tmp").apply { writeText("12345") }
        assertTrue(tempFile.exists())
        settingsVm.clearCache()
        awaitMainUntil { settingsVm.statusMessage.value == "Temporary cache cleared" }
        assertFalse(tempFile.exists())
    }

    @Test
    fun projectRepositoryAndProjectsViewModel_crudAndExportsWork() = runBlocking {
        val id = projectRepo.saveProject(
            ProjectEntity(
                name = "Sunset Grade",
                type = ProjectType.PHOTO.name,
                sourceUri = "file:///tmp/photo.jpg",
                stateJson = PhotoEditState(brightness = 0.2f).toJson()
            )
        )
        assertTrue(id > 0L)
        assertEquals("Sunset Grade", projectRepo.getProjectById(id)?.name)

        projectRepo.renameProject(id, "Golden Hour Grade")
        assertEquals("Golden Hour Grade", projectRepo.getProjectById(id)?.name)

        val saved = projectRepo.getProjectById(id)!!
        val copyId = projectRepo.duplicateProject(saved)
        assertTrue(copyId > id)
        assertEquals(2, projectRepo.allProjects.first().size)

        val exportFile = File(projectRepo.exportsDir, "test_export.png").apply { writeBytes(ByteArray(256) { 1 }) }
        val exportId = projectRepo.recordExport(
            ExportHistoryEntity(
                projectName = "Golden Hour Grade",
                mediaType = ProjectType.PHOTO.name,
                format = "PNG",
                resolution = "1080x1080",
                filePath = exportFile.absolutePath,
                fileSizeBytes = exportFile.length()
            )
        )
        assertTrue(exportId > 0L)
        val exports = projectRepo.allExports.first()
        assertEquals(1, exports.size)

        val projectsVm = ProjectsViewModel(projectRepo)
        val shareIntent = projectsVm.buildShareIntent(exports.first())
        assertNotNull(shareIntent)
        assertEquals("image/png", shareIntent?.type)

        projectRepo.deleteExport(exports.first())
        assertTrue(projectRepo.allExports.first().isEmpty())
        projectRepo.deleteProject(saved)
        assertEquals(1, projectRepo.allProjects.first().size)
    }

    @Test
    fun photoEngineAndViewModel_renderUndoRedoSaveAndExportWork() {
        val srcBmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(90, 140, 200))
        }
        val srcFile = File(context.cacheDir, "photo_unit_src.png")
        FileOutputStream(srcFile).use { srcBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val fullState = PhotoEditState(
            brightness = 0.1f,
            contrast = 1.2f,
            saturation = 1.3f,
            exposure = 0.15f,
            temperature = 0.2f,
            tint = -0.1f,
            highlights = 0.1f,
            shadows = 0.1f,
            sharpness = 0.4f,
            blurRadius = 2.0f,
            vignette = 0.4f,
            grain = 0.2f,
            pixelateStrength = 0.25f,
            filterPreset = PhotoFilterPreset.VIVID,
            framePreset = PhotoFramePreset.GOLD_ROYAL,
            rotationDegrees = 90,
            flipHorizontal = true,
            flipVertical = false,
            cropAspect = CropAspect.SQUARE,
            strokes = listOf(DrawStroke(listOf(0.1f to 0.1f, 0.9f to 0.9f), Color.MAGENTA, 0.02f))
        )
        val roundTrip = PhotoEditState.fromJson(fullState.toJson())
        assertEquals(PhotoFilterPreset.VIVID, roundTrip.filterPreset)
        assertEquals(PhotoFramePreset.GOLD_ROYAL, roundTrip.framePreset)
        assertEquals(90, roundTrip.rotationDegrees)
        assertEquals(CropAspect.SQUARE, roundTrip.cropAspect)
        assertEquals(1, roundTrip.strokes.size)

        val rendered = runBlocking { PhotoEngine.renderEditedBitmap(srcBmp, fullState, isPreview = false) }
        assertEquals(rendered.width, rendered.height) // SQUARE crop after 90-deg rotation
        assertTrue(rendered.width > 0)

        val photoVm = PhotoEditorViewModel(context, projectRepo, settingsRepo)
        photoVm.importImage(Uri.fromFile(srcFile))
        awaitMainUntil { photoVm.uiState.value.originalPreview != null && !photoVm.uiState.value.isLoading }
        assertNotNull(photoVm.uiState.value.originalPreview)

        photoVm.setFilter(PhotoFilterPreset.CYBER)
        photoVm.addTextOverlay("StudioBoss", Color.WHITE)
        photoVm.addSticker("👑")
        assertTrue(photoVm.uiState.value.canUndo)
        assertEquals(1, photoVm.uiState.value.editState.textOverlays.size)
        assertEquals(1, photoVm.uiState.value.editState.stickers.size)

        photoVm.undo()
        assertTrue(photoVm.uiState.value.canRedo)
        assertTrue(photoVm.uiState.value.editState.stickers.isEmpty())

        photoVm.redo()
        assertEquals(1, photoVm.uiState.value.editState.stickers.size)

        photoVm.saveProject("Cyber Crown Photo")
        awaitMainUntil { photoVm.uiState.value.projectId > 0L }
        assertTrue(photoVm.uiState.value.projectId > 0L)

        photoVm.exportPhoto(asPng = true, highResolution = false)
        awaitMainUntil {
            !photoVm.uiState.value.isExporting &&
                (photoVm.uiState.value.statusMessage?.contains("PNG") == true || photoVm.uiState.value.errorMessage != null)
        }
        assertFalse(photoVm.uiState.value.isExporting)
        assertTrue(
            runBlocking { projectRepo.allExports.first() }
                .any { it.projectName == "Cyber Crown Photo" && it.format == "PNG" }
        )
    }

    @Test
    fun videoEngineAndViewModel_timelineOpsChromaKeyAndJsonWork() {
        // Verify real Chroma Key removal strips pure green background while preserving red foreground
        val chromaInput = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until 4) {
                for (x in 0 until 4) {
                    setPixel(x, y, if (x < 2) Color.rgb(10, 240, 10) else Color.rgb(220, 30, 30))
                }
            }
        }
        val keyed = VideoEngine.applyChromaKeyToBitmap(chromaInput, 0.25f)
        assertEquals(0, Color.alpha(keyed.getPixel(0, 0)))
        assertEquals(255, Color.alpha(keyed.getPixel(3, 3)))

        // Verify full VideoProjectState JSON round-trip & ViewModel timeline operations
        val clip = VideoClipItem(
            id = 101L,
            uriString = "file:///tmp/sample.mp4",
            displayName = "Clip 1",
            totalDurationMs = 10_000L,
            startMs = 0L,
            endMs = 10_000L,
            lutPreset = VideoLutPreset.CINEMA_TEAL,
            speedRamp = SpeedRampPreset.HERO_RAMP,
            maskPreset = VideoMaskPreset.CINEMA_BARS,
            transition = VideoTransitionType.DISSOLVE,
            keyframe = VideoKeyframeState(enabled = true, startScale = 1.0f, endScale = 1.4f)
        )
        val projectState = VideoProjectState(
            clips = listOf(clip),
            aspectRatio = VideoAspectRatio.VERTICAL_9_16,
            exportFps = 60,
            resolution = VideoResolution.UHD_4K,
            beatMarkersMs = listOf(1200L, 2400L),
            pipLayers = listOf(
                VideoPipLayer(
                    id = 55L,
                    uriString = "file:///tmp/pip.png",
                    displayName = "PIP 1",
                    chromaKeyEnabled = true,
                    blendMode = VideoBlendMode.SCREEN
                )
            )
        )
        val decoded = VideoProjectState.fromJson(projectState.toJson())
        assertEquals(1, decoded.clips.size)
        assertEquals(VideoAspectRatio.VERTICAL_9_16, decoded.aspectRatio)
        assertEquals(60, decoded.exportFps)
        assertEquals(VideoResolution.UHD_4K, decoded.resolution)
        assertEquals(2, decoded.beatMarkersMs.size)
        assertEquals(1, decoded.pipLayers.size)
        assertTrue(decoded.pipLayers[0].chromaKeyEnabled)

        val videoId = runBlocking {
            projectRepo.saveProject(
                ProjectEntity(
                    name = "KineMaster Test Reel",
                    type = ProjectType.VIDEO.name,
                    sourceUri = clip.uriString,
                    stateJson = projectState.toJson(),
                    durationMs = 10_000L
                )
            )
        }

        val videoVm = VideoEditorViewModel(context, projectRepo, settingsRepo)
        videoVm.loadProject(videoId)
        awaitMainUntil { videoVm.uiState.value.projectState.clips.isNotEmpty() }
        assertEquals(1, videoVm.uiState.value.projectState.clips.size)

        // Split clip at 4s -> 2 clips
        videoVm.splitSelectedClipAt(4000L)
        assertEquals(2, videoVm.uiState.value.projectState.clips.size)
        assertEquals(4000L, videoVm.uiState.value.projectState.clips[0].endMs)
        assertEquals(4000L, videoVm.uiState.value.projectState.clips[1].startMs)

        // Duplicate, beat marker, text & sticker layers, tab switching, error reporting
        videoVm.duplicateSelectedClip()
        assertEquals(3, videoVm.uiState.value.projectState.clips.size)
        videoVm.selectTab(VideoToolTab.EXPORT)
        assertEquals(VideoToolTab.EXPORT, videoVm.uiState.value.activeTab)
        videoVm.addBeatMarkerAt(5000L)
        assertEquals(3, videoVm.uiState.value.projectState.beatMarkersMs.size)
        videoVm.addTextLayer("Boss Cuts", Color.WHITE)
        videoVm.addStickerLayer("🔥")
        assertEquals(1, videoVm.uiState.value.projectState.textLayers.size)
        assertEquals(1, videoVm.uiState.value.projectState.stickerLayers.size)
        videoVm.reportError("Microphone permission is required to record voiceover.")
        assertEquals("Microphone permission is required to record voiceover.", videoVm.uiState.value.errorMessage)
    }

    @Test
    fun audioStudioViewModel_importTrimCutFxPreviewSaveAndExportWork() {
        val sampleAudio = runBlocking {
            AudioEngine.synthesizeScoreToPcm(
                bpm = 120,
                chordMidis = listOf(listOf(60, 64, 67)),
                melodyMidis = listOf(72, 74, 76),
                includeDrums = false,
                bars = 1
            )
        }
        val wavFile = File(context.cacheDir, "audio_unit_input.wav")
        runBlocking { AudioEngine.writeWavFromSamples(wavFile, sampleAudio.samples) }

        val audioVm = AudioStudioViewModel(context, projectRepo)
        audioVm.importAudio(Uri.fromFile(wavFile))
        awaitMainUntil { audioVm.uiState.value.previewFilePath != null && !audioVm.uiState.value.isLoading }
        assertNotNull(audioVm.uiState.value.previewFilePath)
        assertTrue(audioVm.uiState.value.durationMs > 0L)

        // Verify extreme trim inputs don't crash coerceIn
        audioVm.setTrimRange(0.99f, 0.2f)
        assertEquals(0.95f, audioVm.uiState.value.trimStartFraction, 0.001f)
        assertEquals(0.98f, audioVm.uiState.value.trimEndFraction, 0.001f)

        // Real trim + cut
        audioVm.setTrimRange(0.1f, 0.8f)
        audioVm.applyTrim()
        awaitMainUntil { audioVm.uiState.value.statusMessage?.startsWith("Trimmed audio") == true }
        val trimmedDur = audioVm.uiState.value.durationMs
        assertTrue(trimmedDur < sampleAudio.durationMs)

        audioVm.setTrimRange(0.2f, 0.5f)
        audioVm.applyCut()
        awaitMainUntil { audioVm.uiState.value.statusMessage?.startsWith("Cut selected section") == true }
        assertTrue(audioVm.uiState.value.durationMs < trimmedDur)

        // Apply EQ / Echo / VoiceFX + Render preview
        audioVm.setBassDb(3f)
        audioVm.setEchoStrength(0.2f)
        audioVm.setVoiceFx(VoiceFxPreset.STUDIO_WARM)
        audioVm.setNormalize(true)
        audioVm.renderMasterPreview()
        awaitMainUntil { audioVm.uiState.value.statusMessage == "Updated EQ, Echo & Voice FX preview" }
        val previewCount = context.cacheDir.listFiles { f -> f.name.startsWith("audio_preview_") }?.size ?: 0
        assertEquals(1, previewCount) // old stale preview WAVs cleaned!

        audioVm.saveProject("Studio Master Track")
        awaitMainUntil { audioVm.uiState.value.projectId > 0L }
        assertTrue(audioVm.uiState.value.projectId > 0L)

        audioVm.exportAudio(asM4a = false)
        awaitMainUntil {
            !audioVm.uiState.value.isExporting &&
                (audioVm.uiState.value.statusMessage?.contains("WAV") == true || audioVm.uiState.value.errorMessage != null)
        }
        assertEquals(null, audioVm.uiState.value.errorMessage)
        assertTrue(
            runBlocking { projectRepo.allExports.first() }
                .any { it.projectName == "Studio Master Track" && it.format == "WAV" }
        )

        audioVm.reportError("Microphone permission is required to record voice.")
        assertEquals("Microphone permission is required to record voice.", audioVm.uiState.value.errorMessage)
    }

    @Test
    fun aiToolsViewModel_consentGatingAndValidationWork() {
        val aiVm = AiToolsViewModel(context, AiStudioRepository(), projectRepo, settingsRepo)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        // Validation when prompt missing or photo missing
        aiVm.selectPhotoMode(AiPhotoMode.GENERATE)
        aiVm.runAiPhotoTask("   ")
        assertTrue(aiVm.uiState.value.photoState is AiPhotoState.Error)

        aiVm.selectPhotoMode(AiPhotoMode.BG_REMOVE)
        aiVm.runAiPhotoTask("")
        assertTrue(aiVm.uiState.value.photoState is AiPhotoState.Error)

        aiVm.generateVideoStoryboardAndMp4("", false)
        assertTrue(aiVm.uiState.value.videoState is AiVideoState.Error)

        // Consent dialog appears before AI cloud call when consent is not yet granted
        aiVm.selectPhotoMode(AiPhotoMode.GENERATE)
        aiVm.runAiPhotoTask("Neon cyberpunk crown")
        assertTrue(aiVm.uiState.value.showConsentDialog)
        aiVm.dismissConsent()
        assertFalse(aiVm.uiState.value.showConsentDialog)

        // Grant consent via confirmConsent (without executing failing network action)
        aiVm.confirmConsent()
        awaitMainUntil { aiVm.uiState.value.consentGranted }
        assertTrue(runBlocking { settingsRepo.settingsFlow.first().aiCloudConsentGranted })
    }

    @Test
    fun homeDashboard_rendersAndRoutesWorkInLightTheme() {
        val adMobManager = AdMobManager(context, settingsRepo)
        var openedRoute = ""

        composeRule.setContent {
            StudioBossProTheme(darkTheme = false) { // Verify Light Theme legibility too!
                HomeDashboardScreen(
                    recentProjects = emptyList(),
                    exportCount = 3,
                    isProSubscriber = false,
                    adMobManager = adMobManager,
                    onOpenPhotoEditor = { openedRoute = "photo" },
                    onOpenVideoEditor = { openedRoute = "video" },
                    onOpenAudioStudio = { openedRoute = "audio" },
                    onOpenAiPhotoTools = { openedRoute = "ai_photo_$it" },
                    onOpenAiVideoTools = { openedRoute = "ai_video" },
                    onOpenAiMusicStudio = { openedRoute = "ai_music" },
                    onOpenProjects = { openedRoute = "projects" },
                    onOpenExportHistory = { openedRoute = "exports" },
                    onOpenSettings = { openedRoute = "settings" },
                    onOpenMonetization = { openedRoute = "monetization" }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("StudioBoss Pro").assertIsDisplayed()
        composeRule.onNodeWithTag("tile_photo_editor").performScrollTo().performClick()
        assertEquals("photo", openedRoute)
        composeRule.onNodeWithTag("tile_video_editor").performScrollTo().performClick()
        assertEquals("video", openedRoute)
        composeRule.onNodeWithTag("tile_settings").performScrollTo().performClick()
        assertEquals("settings", openedRoute)
    }

    @Test
    fun homeDashboard_twoVideoModeCardsRouteCorrectly() {
        val adMobManager = AdMobManager(context, settingsRepo)
        val clickedModes = mutableListOf<VideoEditorMode>()

        composeRule.setContent {
            StudioBossProTheme(darkTheme = true) {
                HomeDashboardScreen(
                    recentProjects = emptyList(),
                    exportCount = 0,
                    isProSubscriber = true,
                    adMobManager = adMobManager,
                    onOpenPhotoEditor = {},
                    onOpenVideoEditor = {},
                    onOpenVideoWithMode = { mode -> clickedModes.add(mode) },
                    onOpenAudioStudio = {},
                    onOpenAiPhotoTools = {},
                    onOpenAiVideoTools = {},
                    onOpenAiMusicStudio = {},
                    onOpenProjects = {},
                    onOpenExportHistory = {},
                    onOpenSettings = {},
                    onOpenMonetization = {}
                )
            }
        }
        composeRule.waitForIdle()
        // Initially Reel Mode; flip via center switch icon -> Open Pro Mode, then flip back -> Open Reel Mode
        composeRule.onNodeWithText("Open Reel Mode").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_mode_flip").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Open Pro Mode").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_launch_active_mode_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_mode_flip").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Open Reel Mode").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_launch_active_mode_btn").performScrollTo().performClick()

        composeRule.onNodeWithTag("mode_reels_shorts_card").performScrollTo().performClick()
        composeRule.onNodeWithTag("mode_youtube_long_card").performScrollTo().performClick()
        assertEquals(
            listOf(
                VideoEditorMode.YOUTUBE_LONG,
                VideoEditorMode.REELS_SHORTS,
                VideoEditorMode.REELS_SHORTS,
                VideoEditorMode.YOUTUBE_LONG
            ),
            clickedModes
        )
    }

    @Test
    fun videoEditorScreen_modeFlipSwitchIconSwitchesReelAndProModes() {
        val videoVm = VideoEditorViewModel(context, projectRepo, settingsRepo)

        composeRule.setContent {
            StudioBossProTheme(darkTheme = true) {
                com.example.ui.screens.video.VideoEditorScreen(
                    viewModel = videoVm,
                    initialProjectId = null,
                    initialMode = VideoEditorMode.REELS_SHORTS.name,
                    cloudSyncViewModel = null,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(VideoEditorMode.REELS_SHORTS, videoVm.uiState.value.projectState.editorMode)

        // Tap the center switch icon to flip Reel Mode -> Pro Mode
        composeRule.onNodeWithTag("video_mode_flip").performClick()
        composeRule.waitForIdle()
        assertEquals(VideoEditorMode.YOUTUBE_LONG, videoVm.uiState.value.projectState.editorMode)
        assertEquals(VideoAspectRatio.WIDE_16_9, videoVm.uiState.value.projectState.aspectRatio)

        // Tap again to flip Pro Mode -> Reel Mode
        composeRule.onNodeWithTag("video_mode_flip").performClick()
        composeRule.waitForIdle()
        assertEquals(VideoEditorMode.REELS_SHORTS, videoVm.uiState.value.projectState.editorMode)
        assertEquals(VideoAspectRatio.VERTICAL_9_16, videoVm.uiState.value.projectState.aspectRatio)
    }

    @Test
    fun videoEditorModes_reelsShortsAndYouTubeLongPresetsAndRoundTripWork() {
        // 1. JSON round-trip for explicit YOUTUBE_LONG & legacy 9:16 inference
        val ytState = VideoProjectState(
            editorMode = VideoEditorMode.YOUTUBE_LONG,
            aspectRatio = VideoAspectRatio.WIDE_16_9,
            exportFps = 24,
            audioDucking = true
        )
        val ytDecoded = VideoProjectState.fromJson(ytState.toJson())
        assertEquals(VideoEditorMode.YOUTUBE_LONG, ytDecoded.editorMode)
        assertEquals(VideoAspectRatio.WIDE_16_9, ytDecoded.aspectRatio)
        assertEquals(24, ytDecoded.exportFps)
        assertTrue(ytDecoded.audioDucking)

        val legacyVerticalJson = """{"aspectRatio":"VERTICAL_9_16","exportFps":60,"clips":[]}"""
        val legacyDecoded = VideoProjectState.fromJson(legacyVerticalJson)
        assertEquals(VideoEditorMode.REELS_SHORTS, legacyDecoded.editorMode)

        // 2. ViewModel mode initialization, switching, safe-zone toggle & 1-tap platform packs
        val clip = VideoClipItem(
            id = 1L,
            uriString = "file:///tmp/demo.mp4",
            displayName = "Demo Clip",
            totalDurationMs = 8_000L,
            startMs = 0L,
            endMs = 8_000L
        )
        val projectId = runBlocking {
            projectRepo.saveProject(
                ProjectEntity(
                    name = "Mode Test",
                    type = ProjectType.VIDEO.name,
                    sourceUri = clip.uriString,
                    stateJson = VideoProjectState(clips = listOf(clip)).toJson(),
                    durationMs = 8_000L
                )
            )
        }

        val vm = VideoEditorViewModel(context, projectRepo, settingsRepo)
        vm.initializeModeIfNew(VideoEditorMode.REELS_SHORTS.name)
        assertEquals(VideoEditorMode.REELS_SHORTS, vm.uiState.value.projectState.editorMode)
        assertEquals(VideoAspectRatio.VERTICAL_9_16, vm.uiState.value.projectState.aspectRatio)
        assertEquals(60, vm.uiState.value.projectState.exportFps)
        assertTrue(vm.uiState.value.showSafeZoneOverlay)
        assertFalse(vm.uiState.value.projectState.audioDucking)

        vm.toggleSafeZoneOverlay()
        assertFalse(vm.uiState.value.showSafeZoneOverlay)

        // Load project with a clip and test platform packs
        vm.loadProject(projectId)
        awaitMainUntil { vm.uiState.value.projectState.clips.isNotEmpty() }

        vm.applyModeQuickStyle("IG_VIRAL")
        assertEquals(VideoEditorMode.REELS_SHORTS, vm.uiState.value.projectState.editorMode)
        assertEquals(VideoLutPreset.VIVID_POP, vm.uiState.value.selectedClip?.lutPreset)
        assertEquals(SpeedRampPreset.HERO_RAMP, vm.uiState.value.selectedClip?.speedRamp)
        assertEquals(VideoTransitionType.ZOOM_IN, vm.uiState.value.selectedClip?.transition)
        assertTrue(vm.uiState.value.showSafeZoneOverlay)

        vm.applyModeQuickStyle("YT_SHORTS")
        assertEquals(VideoLutPreset.CYBER_NEON, vm.uiState.value.selectedClip?.lutPreset)
        assertEquals(SpeedRampPreset.BULLET, vm.uiState.value.selectedClip?.speedRamp)

        vm.applyModeQuickStyle("FB_REEL")
        assertEquals(VideoLutPreset.WARM_FILM, vm.uiState.value.selectedClip?.lutPreset)
        assertEquals(30, vm.uiState.value.projectState.exportFps)

        // Switch to YouTube / FB Long Video Mode & apply long-form packs
        vm.setEditorMode(VideoEditorMode.YOUTUBE_LONG)
        assertEquals(VideoEditorMode.YOUTUBE_LONG, vm.uiState.value.projectState.editorMode)
        assertEquals(VideoAspectRatio.WIDE_16_9, vm.uiState.value.projectState.aspectRatio)
        assertEquals(30, vm.uiState.value.projectState.exportFps)
        assertTrue(vm.uiState.value.projectState.audioDucking)
        assertFalse(vm.uiState.value.showSafeZoneOverlay)

        vm.applyModeQuickStyle("YT_CINEMA")
        assertEquals(24, vm.uiState.value.projectState.exportFps)
        assertEquals(VideoLutPreset.CINEMA_TEAL, vm.uiState.value.selectedClip?.lutPreset)
        assertEquals(VideoMaskPreset.CINEMA_BARS, vm.uiState.value.selectedClip?.maskPreset)
        assertEquals(VideoTransitionType.DISSOLVE, vm.uiState.value.selectedClip?.transition)

        vm.applyModeQuickStyle("YT_VLOG")
        assertEquals(60, vm.uiState.value.projectState.exportFps)
        assertEquals(VideoLutPreset.VIVID_POP, vm.uiState.value.selectedClip?.lutPreset)
        assertEquals(VideoMaskPreset.NONE, vm.uiState.value.selectedClip?.maskPreset)

        vm.applyModeQuickStyle("FB_WATCH")
        assertEquals(30, vm.uiState.value.projectState.exportFps)
        assertEquals(VideoLutPreset.TEAL_ORANGE, vm.uiState.value.selectedClip?.lutPreset)
    }

    @Test
    fun settingsScreen_allControlsAndTestingModeLoginBypassWork() {
        val settingsVm = SettingsViewModel(settingsRepo, projectRepo)
        var signInRequested = false
        var openedMonetization = false

        composeRule.setContent {
            StudioBossProTheme(darkTheme = true) {
                SettingsScreen(
                    viewModel = settingsVm,
                    cloudSyncViewModel = null, // Testing mode: no login!
                    accountName = "Guest Tester (Local Mode)",
                    onSignIn = { signInRequested = true },
                    onOpenMonetization = { openedMonetization = true }
                )
            }
        }
        composeRule.waitForIdle()

        // Optional login button works
        composeRule.onNodeWithTag("settings_sign_in_btn").performScrollTo().performClick()
        assertTrue(signInRequested)

        // Upgrade Pro button works
        composeRule.onNodeWithTag("settings_monetization_btn").performScrollTo().performClick()
        assertTrue(openedMonetization)

        // Dark theme switch toggles
        composeRule.onNodeWithTag("settings_dark_theme_switch").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Default resolution chips (4K) work
        composeRule.onNodeWithTag("settings_res_4K").performScrollTo().performClick()
        composeRule.waitForIdle()

        // AI consent switch toggles
        composeRule.onNodeWithTag("settings_ai_consent_switch").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Endpoint input & save works
        composeRule.onNodeWithTag("settings_endpoint_input")
            .performScrollTo()
            .performTextReplacement("https://example.com/veo")
        composeRule.onNodeWithTag("settings_save_endpoint_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Clear cache works
        composeRule.onNodeWithTag("settings_clear_cache_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Privacy Policy & About dialogs open and close cleanly
        composeRule.onNodeWithTag("settings_privacy_btn").performScrollTo().performClick()
        composeRule.onNodeWithText("StudioBoss Pro Privacy Policy").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()

        composeRule.onNodeWithTag("settings_about_btn").performScrollTo().performClick()
        composeRule.onNodeWithText("About StudioBoss Pro").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
    }

    @Test
    fun projectsScreen_rendersCleanlyInLocalMode() {
        val projectsVm = ProjectsViewModel(projectRepo)

        composeRule.setContent {
            StudioBossProTheme(darkTheme = true) {
                ProjectsScreen(
                    viewModel = projectsVm,
                    cloudSyncViewModel = null,
                    onOpenProject = {},
                    onOpenExportHistory = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("My Projects").assertIsDisplayed()
        composeRule.onNodeWithText("No projects in this category").assertIsDisplayed()
    }

    @Test
    fun exportHistoryScreen_rendersCleanly() {
        val projectsVm = ProjectsViewModel(projectRepo)

        composeRule.setContent {
            StudioBossProTheme(darkTheme = true) {
                ExportHistoryScreen(
                    viewModel = projectsVm,
                    cloudSyncViewModel = null,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Export History").assertIsDisplayed()
        composeRule.onNodeWithText("No exports recorded yet").assertIsDisplayed()
    }

    @Test
    fun monetizationScreen_rendersPlansAndRewardedButton() {
        val adMobManager = AdMobManager(context, settingsRepo)
        val billingManager = BillingManager(context, settingsRepo) {}

        composeRule.setContent {
            StudioBossProTheme(darkTheme = true) {
                MonetizationScreen(
                    billingManager = billingManager,
                    adMobManager = adMobManager,
                    settings = StudioSettings(),
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Monthly Subscription Plans").assertIsDisplayed()
        composeRule.onNodeWithTag("watch_rewarded_ad_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("billing_restore_btn").performScrollTo().assertIsDisplayed()
    }
}
