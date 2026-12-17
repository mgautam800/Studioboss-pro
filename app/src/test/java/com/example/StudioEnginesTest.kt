package com.example

import com.example.media.AudioEngine
import com.example.media.CropAspect
import com.example.media.PhotoEditState
import com.example.media.PhotoFilterPreset
import com.example.media.PhotoFramePreset
import com.example.media.SpeedRampPreset
import com.example.media.VideoAspectRatio
import com.example.media.VideoBlendMode
import com.example.media.VideoClipItem
import com.example.media.VideoCropPreset
import com.example.media.VideoEngine
import com.example.media.VideoKeyframeState
import com.example.media.VideoLutPreset
import com.example.media.VideoMaskPreset
import com.example.media.VideoPipLayer
import com.example.media.VideoProjectState
import com.example.media.VideoResolution
import com.example.media.VideoTransitionType
import com.example.media.VoiceFxPreset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioEnginesTest {

    @Test
    fun photoEditState_defaultsAndCopy_areConsistent() {
        val state = PhotoEditState(
            brightness = 0.25f,
            contrast = 1.35f,
            saturation = 1.2f,
            vignette = 0.45f,
            grain = 0.2f,
            pixelateStrength = 0.3f,
            filterPreset = PhotoFilterPreset.CYBER,
            framePreset = PhotoFramePreset.GOLD_ROYAL,
            rotationDegrees = 90,
            flipHorizontal = true,
            cropAspect = CropAspect.PORTRAIT
        )
        assertEquals(0.25f, state.brightness, 0.001f)
        assertEquals(PhotoFilterPreset.CYBER, state.filterPreset)
        assertEquals(PhotoFramePreset.GOLD_ROYAL, state.framePreset)
        assertEquals(0.45f, state.vignette, 0.001f)
        assertEquals(0.8f, state.cropAspect.ratio ?: 0f, 0.001f)
    }

    @Test
    fun videoClipAndState_proTimelineAndSpeedRamp_areValid() {
        val clip = VideoClipItem(
            id = 42L,
            uriString = "file:///tmp/clip1.mp4",
            displayName = "Intro Clip",
            totalDurationMs = 8000L,
            startMs = 1000L,
            endMs = 6000L,
            speed = 0.5f,
            hueDegrees = 18f,
            vignette = 0.35f,
            cropPreset = VideoCropPreset.SQUARE,
            transition = VideoTransitionType.SPIN_IN,
            lutPreset = VideoLutPreset.TEAL_ORANGE,
            speedRamp = SpeedRampPreset.HERO_RAMP,
            maskPreset = VideoMaskPreset.CINEMA_BARS,
            keyframe = VideoKeyframeState(enabled = true, startScale = 1.0f, endScale = 1.35f)
        )
        val project = VideoProjectState(
            clips = listOf(clip),
            aspectRatio = VideoAspectRatio.VERTICAL_9_16,
            exportFps = 60,
            beatMarkersMs = listOf(500L, 1500L, 2500L),
            pipLayers = listOf(
                VideoPipLayer(
                    id = 9L,
                    uriString = "file:///tmp/pip.png",
                    displayName = "Green Screen Logo",
                    chromaKeyEnabled = true,
                    blendMode = VideoBlendMode.SCREEN
                )
            ),
            resolution = VideoResolution.UHD_4K
        )
        assertEquals(5000L, clip.trimmedDurationMs)
        assertEquals(2160, project.resolution.targetHeight)
        assertEquals(60, project.exportFps)
        assertEquals(3, project.beatMarkersMs.size)
        val speedProvider = VideoEngine.buildSpeedProvider(clip)
        assertNotNull(speedProvider)
    }

    @Test
    fun audioEngine_trimCutMergeAndProDsp_behaveAccurately() {
        val samples = ShortArray(4410) { (it * 5).toShort() }
        val trimmed = AudioEngine.trimPcm(samples, 0.2f, 0.7f)
        assertEquals(2205, trimmed.size)

        val cut = AudioEngine.cutPcm(samples, 0.2f, 0.7f)
        assertEquals(2205, cut.size)

        val merged = AudioEngine.mergePcm(trimmed, cut)
        assertEquals(4410, merged.size)

        val sineWave = ShortArray(4410) { (9000.0 * kotlin.math.sin(it * 0.08)).toInt().toShort() }
        val eqNormalized = AudioEngine.processEffects(
            samples = sineWave,
            volumeGain = 1.0f,
            fadeInMs = 10,
            fadeOutMs = 10,
            speed = 1.0f,
            bassDb = 4.0f,
            midDb = -2.0f,
            trebleDb = 3.0f,
            echoStrength = 0.25f,
            normalize = true,
            voiceFx = VoiceFxPreset.STUDIO_WARM
        )
        assertEquals(sineWave.size, eqNormalized.size)
        assertTrue(eqNormalized.maxOf { kotlin.math.abs(it.toInt()) } > 25000)

        val deepVoice = AudioEngine.processEffects(
            samples = samples,
            volumeGain = 1.0f,
            fadeInMs = 0,
            fadeOutMs = 0,
            speed = 1.0f,
            voiceFx = VoiceFxPreset.DEEP_VOICE
        )
        assertTrue(deepVoice.size > samples.size)
    }

    @Test
    fun audioEngine_synthesizeScore_generatesValidAudioAndPeaks() = runTest {
        val audio = AudioEngine.synthesizeScoreToPcm(
            bpm = 120,
            chordMidis = listOf(listOf(60, 64, 67), listOf(57, 60, 64)),
            melodyMidis = listOf(72, 74, 76, 79),
            includeDrums = true,
            bars = 2
        )
        assertTrue(audio.samples.isNotEmpty())
        assertTrue(audio.durationMs in 3900L..4100L)
        val peaks = AudioEngine.extractWaveformPeaks(audio.samples, 32)
        assertEquals(32, peaks.size)
        assertTrue(peaks.any { it > 0.1f })
    }
}
