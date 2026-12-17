package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import kotlin.math.min

enum class VideoCodecOption(val label: String, val mimeType: String) {
    H264("H.264 (AVC)", MediaFormat.MIMETYPE_VIDEO_AVC),
    H265("H.265 (HEVC)", MediaFormat.MIMETYPE_VIDEO_HEVC)
}

enum class ExportBitratePreset(val label: String, val mbpsFor1080p: Int) {
    COMPACT("Compact (8 Mbps)", 8),
    STANDARD("Standard (14 Mbps)", 14),
    HIGH("High (24 Mbps)", 24),
    STUDIO_MASTER("Studio Master (40 Mbps)", 40);

    fun bitrateBps(targetHeight: Int, fps: Int): Int {
        val resScale = when {
            targetHeight >= 2160 -> 2.4f
            targetHeight >= 1440 -> 1.6f
            targetHeight >= 1080 -> 1.0f
            targetHeight >= 720 -> 0.55f
            else -> 0.35f
        }
        val fpsScale = if (fps >= 50) 1.35f else 1.0f
        return (mbpsFor1080p * 1_000_000f * resScale * fpsScale).toInt().coerceIn(2_000_000, 80_000_000)
    }
}

data class DeviceEncoderReport(
    val supportsH264: Boolean,
    val supportsH265: Boolean,
    val maxWidth: Int,
    val maxHeight: Int,
    val supports2K: Boolean,
    val supports4K: Boolean,
    val supportedFpsRates: List<Int>,
    val totalRamMb: Long,
    val availableStorageBytes: Long
) {
    val recommendedMaxPreviewDim: Int
        get() = if (totalRamMb >= 6000L) 1280 else 960

    val recommendedThumbnailCacheCount: Int
        get() = if (totalRamMb >= 6000L) 64 else 32
}

object DeviceMediaCapabilities {
    val ALL_EXPORT_FPS = listOf(24, 25, 30, 50, 60)

    fun probeDeviceCapabilities(context: Context): DeviceEncoderReport {
        val codecs = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.toList()
        }.getOrDefault(emptyList())

        val h264Caps = findBestEncoderVideoCaps(codecs, MediaFormat.MIMETYPE_VIDEO_AVC)
        val h265Caps = findBestEncoderVideoCaps(codecs, MediaFormat.MIMETYPE_VIDEO_HEVC)

        val bestCaps = h264Caps ?: h265Caps
        val maxW = bestCaps?.supportedWidths?.upper ?: 1920
        val maxH = bestCaps?.supportedHeights?.upper ?: 1080

        val supports2K = isSizeAndRateSupported(bestCaps, 2560, 1440, 30.0) ||
            isSizeAndRateSupported(h265Caps, 2560, 1440, 30.0)
        val supports4K = isSizeAndRateSupported(bestCaps, 3840, 2160, 30.0) ||
            isSizeAndRateSupported(h265Caps, 3840, 2160, 30.0)

        val supportedFps = ALL_EXPORT_FPS.filter { fps ->
            bestCaps == null ||
                isSizeAndRateSupported(bestCaps, 1920, 1080, fps.toDouble()) ||
                isSizeAndRateSupported(bestCaps, 1280, 720, fps.toDouble())
        }.ifEmpty { listOf(24, 30) }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamMb = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.totalMem / (1024L * 1024L)
        } else {
            8192L
        }
        val availBytes = runCatching { context.filesDir.usableSpace }.getOrDefault(0L)

        return DeviceEncoderReport(
            supportsH264 = h264Caps != null,
            supportsH265 = h265Caps != null,
            maxWidth = maxW,
            maxHeight = maxH,
            supports2K = supports2K,
            supports4K = supports4K,
            supportedFpsRates = supportedFps,
            totalRamMb = totalRamMb,
            availableStorageBytes = availBytes
        )
    }

    fun isSizeAndRateSupported(
        caps: MediaCodecInfo.VideoCapabilities?,
        width: Int,
        height: Int,
        fps: Double
    ): Boolean {
        if (caps == null) return false
        return runCatching {
            caps.areSizeAndRateSupported(width, height, fps) ||
                caps.areSizeAndRateSupported(height, width, fps)
        }.getOrDefault(false)
    }

    private fun findBestEncoderVideoCaps(
        codecs: List<MediaCodecInfo>,
        mimeType: String
    ): MediaCodecInfo.VideoCapabilities? {
        var best: MediaCodecInfo.VideoCapabilities? = null
        var bestArea = 0
        for (info in codecs) {
            if (!info.isEncoder) continue
            if (!info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }) continue
            val vc = runCatching { info.getCapabilitiesForType(mimeType).videoCapabilities }.getOrNull()
                ?: continue
            val area = min(vc.supportedWidths.upper, 4096) * min(vc.supportedHeights.upper, 4096)
            if (area > bestArea) {
                bestArea = area
                best = vc
            }
        }
        return best
    }
}
