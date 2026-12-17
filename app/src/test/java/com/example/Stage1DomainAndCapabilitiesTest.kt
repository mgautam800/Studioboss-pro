package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.DeviceMediaCapabilities
import com.example.core.ExportBitratePreset
import com.example.domain.timeline.EasingCurve
import com.example.domain.timeline.KeyframeEvaluator
import com.example.domain.timeline.TimelineSnapper
import com.example.domain.timeline.UndoRedoHistory
import com.example.media.VideoResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage1DomainAndCapabilitiesTest {

    @Test
    fun easingCurvesAndKeyframeEvaluator_interpolateAccurately() {
        assertEquals(0f, EasingCurve.LINEAR.evaluate(0f), 0.0001f)
        assertEquals(0.5f, EasingCurve.LINEAR.evaluate(0.5f), 0.0001f)
        assertEquals(1f, EasingCurve.LINEAR.evaluate(1f), 0.0001f)

        // Ease-in accelerates slowly at t=0.5 (< 0.5)
        assertTrue(EasingCurve.EASE_IN.evaluate(0.5f) < 0.5f)
        // Ease-out decelerates near end (at t=0.5 > 0.5)
        assertTrue(EasingCurve.EASE_OUT.evaluate(0.5f) > 0.5f)
        // Ease in-out is symmetric around 0.5
        assertEquals(0.5f, EasingCurve.EASE_IN_OUT.evaluate(0.5f), 0.001f)

        val midSample = KeyframeEvaluator.sample(
            startScale = 1.0f,
            endScale = 2.0f,
            startOffsetX = -0.5f,
            endOffsetX = 0.5f,
            startOffsetY = 0f,
            endOffsetY = 0.4f,
            startRotation = 0f,
            endRotation = 90f,
            startOpacity = 0.2f,
            endOpacity = 1.0f,
            curve = EasingCurve.LINEAR,
            progress = 0.5f
        )
        assertEquals(1.5f, midSample.scale, 0.001f)
        assertEquals(0.0f, midSample.offsetX, 0.001f)
        assertEquals(0.2f, midSample.offsetY, 0.001f)
        assertEquals(45.0f, midSample.rotationDeg, 0.001f)
        assertEquals(0.6f, midSample.opacity, 0.001f)
    }

    @Test
    fun timelineSnapper_snapsToOriginClipEdgesAndBeatMarkers() {
        val boundaries = listOf(3000L, 6500L, 10000L)
        val beats = listOf(1200L, 2400L, 4800L)

        // Snap to 0ms within threshold
        assertEquals(0L, TimelineSnapper.snapPositionMs(110L, boundaries, beats, thresholdMs = 150L))
        // Snap to beat marker at 2400ms
        assertEquals(2400L, TimelineSnapper.snapPositionMs(2510L, boundaries, beats, thresholdMs = 150L))
        // Snap to clip edge at 6500ms
        assertEquals(6500L, TimelineSnapper.snapPositionMs(6410L, boundaries, beats, thresholdMs = 150L))
        // Stay unsnapped when far from anchors
        assertEquals(8100L, TimelineSnapper.snapPositionMs(8100L, boundaries, beats, thresholdMs = 150L))
    }

    @Test
    fun undoRedoHistory_handlesBoundedStackAndRedoInvalidation() {
        val history = UndoRedoHistory<String>(maxEntries = 3)
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)

        history.record("v0")
        history.record("v1")
        history.record("v2")
        history.record("v3") // exceeds maxEntries=3, drops v0

        assertEquals(3, history.undoDepth)
        assertEquals("v3", history.undo("v4"))
        assertEquals("v2", history.undo("v3"))
        assertEquals("v1", history.undo("v2"))
        assertNull(history.undo("v1")) // v0 dropped

        assertEquals("v2", history.redo("v1"))
        // Recording a new edit clears redo stack
        history.record("v2_edited")
        assertFalse(history.canRedo)
    }

    @Test
    fun deviceCapabilitiesAndBitrateScaling_produceValidConfigValues() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = DeviceMediaCapabilities.probeDeviceCapabilities(context)
        assertTrue(report.supportedFpsRates.isNotEmpty())
        assertTrue(report.recommendedMaxPreviewDim >= 960)
        assertTrue(report.recommendedThumbnailCacheCount >= 32)

        assertEquals(1440, VideoResolution.QHD_2K.targetHeight)
        val bps1080 = ExportBitratePreset.STANDARD.bitrateBps(1080, 30)
        val bps4k60 = ExportBitratePreset.STUDIO_MASTER.bitrateBps(2160, 60)
        assertTrue(bps4k60 > bps1080)
    }
}
