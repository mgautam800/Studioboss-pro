package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class VideoResolution(val label: String, val targetHeight: Int) {
    SD_480("480p", 480),
    HD_720("720p", 720),
    FHD_1080("1080p", 1080),
    QHD_2K("2K", 1440),
    UHD_4K("4K", 2160)
}

enum class VideoAspectRatio(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    WIDE_16_9("16:9", 16f / 9f),
    VERTICAL_9_16("9:16", 9f / 16f),
    SQUARE_1_1("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    CINEMA_21_9("21:9", 21f / 9f)
}

enum class VideoEditorMode(
    val label: String,
    val badge: String,
    val defaultAspect: VideoAspectRatio,
    val defaultFps: Int,
    val platformHint: String
) {
    REELS_SHORTS(
        label = "Reels / Shorts",
        badge = "9:16 REELS",
        defaultAspect = VideoAspectRatio.VERTICAL_9_16,
        defaultFps = 60,
        platformHint = "Instagram Reels • FB Reels • YT Shorts"
    ),
    YOUTUBE_LONG(
        label = "YouTube / FB Video",
        badge = "16:9 PRO",
        defaultAspect = VideoAspectRatio.WIDE_16_9,
        defaultFps = 30,
        platformHint = "YouTube & Facebook Long Widescreen"
    )
}

enum class VideoCropPreset(val label: String) {
    ORIGINAL("Original"),
    SQUARE("1:1 Square"),
    VERTICAL("9:16 Vertical"),
    CINEMA("16:9 Wide")
}

enum class VideoTransitionType(val label: String) {
    NONE("Cut"),
    DISSOLVE("Dissolve"),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    SLIDE_UP("Slide Up"),
    SLIDE_LEFT("Slide Left"),
    SPIN_IN("Spin Reveal"),
    FLASH_WHITE("Flash Cut")
}

enum class VideoLutPreset(val label: String) {
    ORIGINAL("Original"),
    CINEMA_TEAL("Cinema Teal"),
    TEAL_ORANGE("Teal & Orange"),
    CYBER_NEON("Cyber Neon"),
    WARM_FILM("Warm Film"),
    NOIR_BW("Noir B&W"),
    VIVID_POP("Vivid Pop"),
    MATTE_FADE("Matte Fade")
}

enum class SpeedRampPreset(val label: String) {
    NORMAL("Uniform"),
    MONTAGE("Montage"),
    HERO_RAMP("Hero Dip"),
    BULLET("Bullet Fast"),
    JUMP_CUT("Pulse Cut")
}

enum class VideoMaskPreset(val label: String) {
    NONE("None"),
    CIRCLE("Circle Mask"),
    CINEMA_BARS("2.35:1 Bars"),
    ROUNDED_FRAME("Cinema Frame"),
    VIGNETTE_SOFT("Soft Matte")
}

enum class VideoBlendMode(val label: String) {
    NORMAL("Normal"),
    SCREEN("Screen"),
    MULTIPLY("Multiply"),
    SOFT_OVERLAY("Soft Overlay")
}

data class VideoKeyframeState(
    val enabled: Boolean = false,
    val startScale: Float = 1.0f,
    val endScale: Float = 1.25f,
    val startOffsetX: Float = 0f,
    val endOffsetX: Float = 0f,
    val startOffsetY: Float = 0f,
    val endOffsetY: Float = 0f,
    val startRotation: Float = 0f,
    val endRotation: Float = 0f
)

data class VideoPipLayer(
    val id: Long = System.currentTimeMillis(),
    val uriString: String,
    val displayName: String,
    val anchorX: Float = 0.45f,
    val anchorY: Float = 0.45f,
    val scale: Float = 0.42f,
    val opacity: Float = 1.0f,
    val chromaKeyEnabled: Boolean = false,
    val chromaTolerance: Float = 0.22f,
    val blendMode: VideoBlendMode = VideoBlendMode.NORMAL
)

data class VideoTextOverlayItem(
    val id: Long = System.currentTimeMillis(),
    val text: String,
    val colorArgb: Int = Color.WHITE,
    val anchorX: Float = 0f,
    val anchorY: Float = -0.68f,
    val scale: Float = 1.25f
)

data class VideoStickerItem(
    val id: Long = System.currentTimeMillis(),
    val symbol: String,
    val anchorX: Float = 0.55f,
    val anchorY: Float = 0.55f,
    val scale: Float = 1.0f
)

data class VideoClipItem(
    val id: Long = System.currentTimeMillis(),
    val uriString: String,
    val displayName: String,
    val totalDurationMs: Long,
    val startMs: Long = 0L,
    val endMs: Long = totalDurationMs,
    val speed: Float = 1.0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val hueDegrees: Float = 0f,
    val vignette: Float = 0f,
    val rotationDegrees: Int = 0,
    val cropPreset: VideoCropPreset = VideoCropPreset.ORIGINAL,
    val volume: Float = 1.0f,
    val transition: VideoTransitionType = VideoTransitionType.NONE,
    val lutPreset: VideoLutPreset = VideoLutPreset.ORIGINAL,
    val speedRamp: SpeedRampPreset = SpeedRampPreset.NORMAL,
    val maskPreset: VideoMaskPreset = VideoMaskPreset.NONE,
    val keyframe: VideoKeyframeState = VideoKeyframeState(),
    val isFreezeFrame: Boolean = false,
    val freezeFramePath: String? = null,
    val isReversedFlag: Boolean = false
) {
    val trimmedDurationMs: Long get() = (endMs - startMs).coerceAtLeast(100L)
}

data class VideoProjectState(
    val clips: List<VideoClipItem> = emptyList(),
    val bgmUriString: String? = null,
    val bgmName: String? = null,
    val bgmVolume: Float = 0.45f,
    val bgmFadeInMs: Int = 600,
    val bgmFadeOutMs: Int = 800,
    val audioDucking: Boolean = true,
    val voiceoverUriString: String? = null,
    val voiceoverName: String? = null,
    val voiceoverVolume: Float = 1.1f,
    val overlayText: String = "",
    val overlayTextColorArgb: Int = Color.WHITE,
    val textLayers: List<VideoTextOverlayItem> = emptyList(),
    val stickerLayers: List<VideoStickerItem> = emptyList(),
    val pipLayers: List<VideoPipLayer> = emptyList(),
    val beatMarkersMs: List<Long> = emptyList(),
    val editorMode: VideoEditorMode = VideoEditorMode.YOUTUBE_LONG,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.WIDE_16_9,
    val exportFps: Int = 30,
    val resolution: VideoResolution = VideoResolution.FHD_1080
) {
    fun toJson(): String {
        val obj = JSONObject()
        val arr = JSONArray()
        clips.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("uri", c.uriString)
                put("name", c.displayName)
                put("totalMs", c.totalDurationMs)
                put("startMs", c.startMs)
                put("endMs", c.endMs)
                put("speed", c.speed.toDouble())
                put("brightness", c.brightness.toDouble())
                put("contrast", c.contrast.toDouble())
                put("saturation", c.saturation.toDouble())
                put("hue", c.hueDegrees.toDouble())
                put("vignette", c.vignette.toDouble())
                put("rotation", c.rotationDegrees)
                put("crop", c.cropPreset.name)
                put("volume", c.volume.toDouble())
                put("transition", c.transition.name)
                put("lut", c.lutPreset.name)
                put("speedRamp", c.speedRamp.name)
                put("mask", c.maskPreset.name)
                put("freeze", c.isFreezeFrame)
                put("freezePath", c.freezeFramePath ?: "")
                put("reversed", c.isReversedFlag)
                put("kfEnabled", c.keyframe.enabled)
                put("kfStartScale", c.keyframe.startScale.toDouble())
                put("kfEndScale", c.keyframe.endScale.toDouble())
                put("kfStartX", c.keyframe.startOffsetX.toDouble())
                put("kfEndX", c.keyframe.endOffsetX.toDouble())
                put("kfStartY", c.keyframe.startOffsetY.toDouble())
                put("kfEndY", c.keyframe.endOffsetY.toDouble())
                put("kfStartRot", c.keyframe.startRotation.toDouble())
                put("kfEndRot", c.keyframe.endRotation.toDouble())
            })
        }
        obj.put("clips", arr)
        obj.put("bgmUri", bgmUriString ?: "")
        obj.put("bgmName", bgmName ?: "")
        obj.put("bgmVolume", bgmVolume.toDouble())
        obj.put("bgmFadeIn", bgmFadeInMs)
        obj.put("bgmFadeOut", bgmFadeOutMs)
        obj.put("ducking", audioDucking)
        obj.put("voUri", voiceoverUriString ?: "")
        obj.put("voName", voiceoverName ?: "")
        obj.put("voVol", voiceoverVolume.toDouble())
        obj.put("overlayText", overlayText)
        obj.put("overlayColor", overlayTextColorArgb)
        obj.put("editorMode", editorMode.name)
        obj.put("aspectRatio", aspectRatio.name)
        obj.put("exportFps", exportFps)
        obj.put("resolution", resolution.name)

        val pipsArr = JSONArray()
        pipLayers.forEach { p ->
            pipsArr.put(JSONObject().apply {
                put("id", p.id)
                put("uri", p.uriString)
                put("name", p.displayName)
                put("ax", p.anchorX.toDouble())
                put("ay", p.anchorY.toDouble())
                put("scale", p.scale.toDouble())
                put("opacity", p.opacity.toDouble())
                put("chroma", p.chromaKeyEnabled)
                put("tol", p.chromaTolerance.toDouble())
                put("blend", p.blendMode.name)
            })
        }
        obj.put("pips", pipsArr)

        val txtArr = JSONArray()
        textLayers.forEach { t ->
            txtArr.put(JSONObject().apply {
                put("id", t.id)
                put("text", t.text)
                put("color", t.colorArgb)
                put("ax", t.anchorX.toDouble())
                put("ay", t.anchorY.toDouble())
                put("scale", t.scale.toDouble())
            })
        }
        obj.put("textLayers", txtArr)

        val stArr = JSONArray()
        stickerLayers.forEach { s ->
            stArr.put(JSONObject().apply {
                put("id", s.id)
                put("symbol", s.symbol)
                put("ax", s.anchorX.toDouble())
                put("ay", s.anchorY.toDouble())
                put("scale", s.scale.toDouble())
            })
        }
        obj.put("stickers", stArr)

        val beatsArr = JSONArray()
        beatMarkersMs.forEach { beatsArr.put(it) }
        obj.put("beats", beatsArr)
        return obj.toString()
    }

    companion object {
        fun fromJson(json: String): VideoProjectState {
            if (json.isBlank() || json == "{}") return VideoProjectState()
            return try {
                val obj = JSONObject(json)
                val arr = obj.optJSONArray("clips") ?: JSONArray()
                val clips = mutableListOf<VideoClipItem>()
                for (i in 0 until arr.length()) {
                    val c = arr.getJSONObject(i)
                    val total = c.optLong("totalMs", 5000L)
                    clips.add(
                        VideoClipItem(
                            id = c.optLong("id", System.currentTimeMillis() + i),
                            uriString = c.optString("uri", ""),
                            displayName = c.optString("name", "Clip ${i + 1}"),
                            totalDurationMs = total,
                            startMs = c.optLong("startMs", 0L),
                            endMs = c.optLong("endMs", total),
                            speed = c.optDouble("speed", 1.0).toFloat(),
                            brightness = c.optDouble("brightness", 0.0).toFloat(),
                            contrast = c.optDouble("contrast", 0.0).toFloat(),
                            saturation = c.optDouble("saturation", 0.0).toFloat(),
                            hueDegrees = c.optDouble("hue", 0.0).toFloat(),
                            vignette = c.optDouble("vignette", 0.0).toFloat(),
                            rotationDegrees = c.optInt("rotation", 0),
                            cropPreset = runCatching {
                                VideoCropPreset.valueOf(c.optString("crop", "ORIGINAL"))
                            }.getOrDefault(VideoCropPreset.ORIGINAL),
                            volume = c.optDouble("volume", 1.0).toFloat(),
                            transition = runCatching {
                                VideoTransitionType.valueOf(c.optString("transition", "NONE"))
                            }.getOrDefault(VideoTransitionType.NONE),
                            lutPreset = runCatching {
                                VideoLutPreset.valueOf(c.optString("lut", "ORIGINAL"))
                            }.getOrDefault(VideoLutPreset.ORIGINAL),
                            speedRamp = runCatching {
                                SpeedRampPreset.valueOf(c.optString("speedRamp", "NORMAL"))
                            }.getOrDefault(SpeedRampPreset.NORMAL),
                            maskPreset = runCatching {
                                VideoMaskPreset.valueOf(c.optString("mask", "NONE"))
                            }.getOrDefault(VideoMaskPreset.NONE),
                            isFreezeFrame = c.optBoolean("freeze", false),
                            freezeFramePath = c.optString("freezePath", "").ifBlank { null },
                            isReversedFlag = c.optBoolean("reversed", false),
                            keyframe = VideoKeyframeState(
                                enabled = c.optBoolean("kfEnabled", false),
                                startScale = c.optDouble("kfStartScale", 1.0).toFloat(),
                                endScale = c.optDouble("kfEndScale", 1.25).toFloat(),
                                startOffsetX = c.optDouble("kfStartX", 0.0).toFloat(),
                                endOffsetX = c.optDouble("kfEndX", 0.0).toFloat(),
                                startOffsetY = c.optDouble("kfStartY", 0.0).toFloat(),
                                endOffsetY = c.optDouble("kfEndY", 0.0).toFloat(),
                                startRotation = c.optDouble("kfStartRot", 0.0).toFloat(),
                                endRotation = c.optDouble("kfEndRot", 0.0).toFloat()
                            )
                        )
                    )
                }

                val pips = mutableListOf<VideoPipLayer>()
                val pipsArr = obj.optJSONArray("pips") ?: JSONArray()
                for (i in 0 until pipsArr.length()) {
                    val p = pipsArr.getJSONObject(i)
                    pips.add(
                        VideoPipLayer(
                            id = p.optLong("id", System.currentTimeMillis() + i),
                            uriString = p.optString("uri", ""),
                            displayName = p.optString("name", "Overlay ${i + 1}"),
                            anchorX = p.optDouble("ax", 0.45).toFloat(),
                            anchorY = p.optDouble("ay", 0.45).toFloat(),
                            scale = p.optDouble("scale", 0.42).toFloat(),
                            opacity = p.optDouble("opacity", 1.0).toFloat(),
                            chromaKeyEnabled = p.optBoolean("chroma", false),
                            chromaTolerance = p.optDouble("tol", 0.22).toFloat(),
                            blendMode = runCatching {
                                VideoBlendMode.valueOf(p.optString("blend", "NORMAL"))
                            }.getOrDefault(VideoBlendMode.NORMAL)
                        )
                    )
                }

                val texts = mutableListOf<VideoTextOverlayItem>()
                val txtArr = obj.optJSONArray("textLayers") ?: JSONArray()
                for (i in 0 until txtArr.length()) {
                    val t = txtArr.getJSONObject(i)
                    texts.add(
                        VideoTextOverlayItem(
                            id = t.optLong("id", System.currentTimeMillis() + i),
                            text = t.optString("text", ""),
                            colorArgb = t.optInt("color", Color.WHITE),
                            anchorX = t.optDouble("ax", 0.0).toFloat(),
                            anchorY = t.optDouble("ay", -0.68).toFloat(),
                            scale = t.optDouble("scale", 1.25).toFloat()
                        )
                    )
                }

                val stickers = mutableListOf<VideoStickerItem>()
                val stArr = obj.optJSONArray("stickers") ?: JSONArray()
                for (i in 0 until stArr.length()) {
                    val s = stArr.getJSONObject(i)
                    stickers.add(
                        VideoStickerItem(
                            id = s.optLong("id", System.currentTimeMillis() + i),
                            symbol = s.optString("symbol", "✨"),
                            anchorX = s.optDouble("ax", 0.55).toFloat(),
                            anchorY = s.optDouble("ay", 0.55).toFloat(),
                            scale = s.optDouble("scale", 1.0).toFloat()
                        )
                    )
                }

                val beats = mutableListOf<Long>()
                val beatsArr = obj.optJSONArray("beats") ?: JSONArray()
                for (i in 0 until beatsArr.length()) {
                    beats.add(beatsArr.optLong(i, 0L))
                }

                VideoProjectState(
                    clips = clips,
                    bgmUriString = obj.optString("bgmUri", "").ifBlank { null },
                    bgmName = obj.optString("bgmName", "").ifBlank { null },
                    bgmVolume = obj.optDouble("bgmVolume", 0.45).toFloat(),
                    bgmFadeInMs = obj.optInt("bgmFadeIn", 600),
                    bgmFadeOutMs = obj.optInt("bgmFadeOut", 800),
                    audioDucking = obj.optBoolean("ducking", true),
                    voiceoverUriString = obj.optString("voUri", "").ifBlank { null },
                    voiceoverName = obj.optString("voName", "").ifBlank { null },
                    voiceoverVolume = obj.optDouble("voVol", 1.1).toFloat(),
                    overlayText = obj.optString("overlayText", ""),
                    overlayTextColorArgb = obj.optInt("overlayColor", Color.WHITE),
                    textLayers = texts,
                    stickerLayers = stickers,
                    pipLayers = pips,
                    beatMarkersMs = beats,
                    aspectRatio = runCatching {
                        VideoAspectRatio.valueOf(obj.optString("aspectRatio", "WIDE_16_9"))
                    }.getOrDefault(VideoAspectRatio.WIDE_16_9),
                    editorMode = runCatching {
                        val raw = obj.optString("editorMode", "")
                        if (raw.isNotBlank()) {
                            VideoEditorMode.valueOf(raw)
                        } else {
                            val ratioName = obj.optString("aspectRatio", "WIDE_16_9")
                            if (ratioName == VideoAspectRatio.VERTICAL_9_16.name) {
                                VideoEditorMode.REELS_SHORTS
                            } else {
                                VideoEditorMode.YOUTUBE_LONG
                            }
                        }
                    }.getOrDefault(VideoEditorMode.YOUTUBE_LONG),
                    exportFps = obj.optInt("exportFps", 30).let { if (it in listOf(24, 25, 30, 50, 60)) it else 30 },
                    resolution = runCatching {
                        VideoResolution.valueOf(obj.optString("resolution", "FHD_1080"))
                    }.getOrDefault(VideoResolution.FHD_1080)
                )
            } catch (_: Exception) {
                VideoProjectState()
            }
        }
    }
}

sealed interface VideoExportEvent {
    data class Progress(val percent: Int) : VideoExportEvent
    data class Completed(val outputFile: File) : VideoExportEvent
    data class Failed(val message: String) : VideoExportEvent
}

object VideoEngine {

    suspend fun probeVideoDurationMs(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            durStr?.toLongOrNull()?.coerceAtLeast(500L) ?: 5000L
        } catch (_: Exception) {
            5000L
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractFreezeFrameToFile(
        context: Context,
        videoUri: Uri,
        timeMs: Long,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, videoUri)
            val bmp = retriever.getFrameAtTime(
                timeMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: throw IllegalStateException("Could not capture video frame")
            FileOutputStream(outputFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            bmp.recycle()
            outputFile
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Pure-Kotlin Chroma Key / Green Screen remover with feathering for PIP image overlays.
     */
    fun applyChromaKeyToBitmap(source: Bitmap, tolerance: Float = 0.22f): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val tol = tolerance.coerceIn(0.05f, 0.65f)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = (p ushr 24) and 0xFF
            if (a == 0) continue
            val r = ((p ushr 16) and 0xFF) / 255f
            val g = ((p ushr 8) and 0xFF) / 255f
            val b = (p and 0xFF) / 255f
            // Green screen key dominance distance
            val maxRb = max(r, b)
            val greenDominance = g - maxRb
            if (greenDominance > tol) {
                pixels[i] = 0x00000000
            } else if (greenDominance > tol * 0.65f) {
                val alphaRatio = 1f - ((greenDominance - tol * 0.65f) / (tol * 0.35f)).coerceIn(0f, 1f)
                val newA = (a * alphaRatio).roundToInt().coerceIn(0, 255)
                val despilledG = ((min(g, maxRb) * 255f).roundToInt()).coerceIn(0, 255)
                val ri = (r * 255f).roundToInt().coerceIn(0, 255)
                val bi = (b * 255f).roundToInt().coerceIn(0, 255)
                pixels[i] = (newA shl 24) or (ri shl 16) or (despilledG shl 8) or bi
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun loadPipBitmap(context: Context, layer: VideoPipLayer): Bitmap? {
        return try {
            val uri = Uri.parse(layer.uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 640 || bounds.outHeight / sample > 640) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val keyed = if (layer.chromaKeyEnabled) {
                applyChromaKeyToBitmap(raw, layer.chromaTolerance).also {
                    if (it !== raw) raw.recycle()
                }
            } else {
                raw
            }
            if (layer.blendMode == VideoBlendMode.NORMAL) {
                keyed
            } else {
                val tinted = keyed.copy(Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(tinted)
                val tintPaint = Paint().apply {
                    when (layer.blendMode) {
                        VideoBlendMode.SCREEN -> {
                            color = Color.argb(60, 220, 210, 255)
                            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                        }
                        VideoBlendMode.MULTIPLY -> {
                            color = Color.argb(90, 140, 120, 190)
                            xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                        }
                        VideoBlendMode.SOFT_OVERLAY -> {
                            color = Color.argb(70, 124, 77, 255)
                            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                        }
                        VideoBlendMode.NORMAL -> Unit
                    }
                }
                canvas.drawRect(0f, 0f, tinted.width.toFloat(), tinted.height.toFloat(), tintPaint)
                if (tinted !== keyed) keyed.recycle()
                tinted
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun createLutOrMaskBitmap(
        lutPreset: VideoLutPreset,
        maskPreset: VideoMaskPreset,
        vignetteStrength: Float
    ): Bitmap? {
        if (lutPreset == VideoLutPreset.ORIGINAL &&
            maskPreset == VideoMaskPreset.NONE &&
            vignetteStrength <= 0.02f
        ) return null

        val w = 720
        val h = 720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Subtle LUT color wash where appropriate
        val lutWash = when (lutPreset) {
            VideoLutPreset.CINEMA_TEAL -> Color.argb(38, 12, 165, 195)
            VideoLutPreset.TEAL_ORANGE -> Color.argb(40, 245, 130, 50)
            VideoLutPreset.CYBER_NEON -> Color.argb(46, 155, 65, 255)
            VideoLutPreset.WARM_FILM -> Color.argb(38, 255, 175, 85)
            VideoLutPreset.MATTE_FADE -> Color.argb(34, 210, 200, 230)
            else -> 0
        }
        if (lutWash != 0) {
            canvas.drawColor(lutWash)
        }

        // Radial vignette
        val effVig = max(
            vignetteStrength,
            if (maskPreset == VideoMaskPreset.VIGNETTE_SOFT) 0.72f else 0f
        )
        if (effVig > 0.02f) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = RadialGradient(
                w / 2f,
                h / 2f,
                w * 0.62f,
                intArrayOf(Color.TRANSPARENT, Color.argb((effVig * 215).roundToInt().coerceIn(0, 235), 0, 0, 0)),
                floatArrayOf(0.45f, 1.0f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        }

        // Geometric Video Masks
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        when (maskPreset) {
            VideoMaskPreset.CINEMA_BARS -> {
                val barH = h * 0.13f
                canvas.drawRect(0f, 0f, w.toFloat(), barH, barPaint)
                canvas.drawRect(0f, h - barH, w.toFloat(), h.toFloat(), barPaint)
            }
            VideoMaskPreset.CIRCLE -> {
                val maskLayer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
                val save = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskLayer)
                val punch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
                canvas.drawCircle(w / 2f, h / 2f, min(w, h) * 0.43f, punch)
                canvas.restoreToCount(save)
            }
            VideoMaskPreset.ROUNDED_FRAME -> {
                val save = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), barPaint)
                val punch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
                canvas.drawRoundRect(RectF(36f, 36f, w - 36f, h - 36f), 64f, 64f, punch)
                canvas.restoreToCount(save)
            }
            VideoMaskPreset.NONE, VideoMaskPreset.VIGNETTE_SOFT -> Unit
        }
        return bmp
    }

    @OptIn(UnstableApi::class)
    fun buildSpeedProvider(clip: VideoClipItem): SpeedProvider? {
        val base = clip.speed.coerceIn(0.25f, 4.0f)
        if (clip.speedRamp == SpeedRampPreset.NORMAL && abs(base - 1.0f) <= 0.04f) {
            return null
        }
        val durUs = max(100_000L, clip.trimmedDurationMs * 1000L)
        return object : SpeedProvider {
            override fun getSpeed(timeUs: Long): Float {
                val p = (timeUs.toFloat() / durUs.toFloat()).coerceIn(0f, 1f)
                val rampMultiplier = when (clip.speedRamp) {
                    SpeedRampPreset.NORMAL -> 1.0f
                    SpeedRampPreset.MONTAGE -> when {
                        p < 0.25f -> 0.65f
                        p < 0.70f -> 1.85f
                        else -> 0.75f
                    }
                    SpeedRampPreset.HERO_RAMP -> when {
                        p < 0.30f -> 1.6f
                        p < 0.68f -> 0.45f
                        else -> 1.6f
                    }
                    SpeedRampPreset.BULLET -> when {
                        p < 0.35f -> 2.2f
                        else -> 0.7f
                    }
                    SpeedRampPreset.JUMP_CUT -> if ((p * 4f).toInt() % 2 == 0) 1.5f else 0.75f
                }
                return (base * rampMultiplier).coerceIn(0.25f, 4.0f)
            }

            override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
                if (clip.speedRamp == SpeedRampPreset.NORMAL) {
                    return androidx.media3.common.C.TIME_UNSET
                }
                val stepUs = durUs / 4L
                val next = ((timeUs / stepUs) + 1L) * stepUs
                return if (next < durUs) next else androidx.media3.common.C.TIME_UNSET
            }
        }
    }

    @OptIn(UnstableApi::class)
    fun buildPreviewVideoEffects(
        context: Context,
        clip: VideoClipItem,
        state: VideoProjectState,
        targetHeight: Int? = null
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        if (clip.rotationDegrees != 0) {
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(clip.rotationDegrees.toFloat())
                    .build()
            )
        }

        when (clip.cropPreset) {
            VideoCropPreset.ORIGINAL -> Unit
            VideoCropPreset.SQUARE -> effects.add(Crop(-0.56f, 0.56f, -0.56f, 0.56f))
            VideoCropPreset.VERTICAL -> effects.add(Crop(-0.45f, 0.45f, -1f, 1f))
            VideoCropPreset.CINEMA -> effects.add(Crop(-1f, 1f, -0.65f, 0.65f))
        }

        // LUT Color Grading base parameters
        val lutBrightness = when (clip.lutPreset) {
            VideoLutPreset.MATTE_FADE -> 0.08f
            VideoLutPreset.NOIR_BW -> -0.05f
            else -> 0f
        }
        val lutContrast = when (clip.lutPreset) {
            VideoLutPreset.NOIR_BW -> 0.25f
            VideoLutPreset.VIVID_POP -> 0.16f
            VideoLutPreset.TEAL_ORANGE -> 0.14f
            VideoLutPreset.MATTE_FADE -> -0.14f
            else -> 0f
        }
        val lutSat = when (clip.lutPreset) {
            VideoLutPreset.VIVID_POP -> 45f
            VideoLutPreset.CYBER_NEON -> 35f
            VideoLutPreset.CINEMA_TEAL -> -12f
            VideoLutPreset.MATTE_FADE -> -22f
            else -> 0f
        }

        if (clip.lutPreset == VideoLutPreset.NOIR_BW) {
            effects.add(RgbFilter.createGrayscaleFilter())
        }

        val netBrightness = (clip.brightness + lutBrightness).coerceIn(-0.9f, 0.9f)
        if (abs(netBrightness) > 0.01f) {
            effects.add(Brightness(netBrightness))
        }
        val netContrast = (clip.contrast + lutContrast).coerceIn(-0.9f, 0.9f)
        if (abs(netContrast) > 0.01f) {
            effects.add(Contrast(netContrast))
        }
        val netSaturation = (clip.saturation + lutSat).coerceIn(-100f, 100f)
        if (abs(netSaturation) > 1f || abs(clip.hueDegrees) > 1f) {
            effects.add(
                HslAdjustment.Builder()
                    .adjustSaturation(netSaturation)
                    .adjustHue(clip.hueDegrees.coerceIn(-180f, 180f))
                    .build()
            )
        }

        // Keyframe Animation + Transition combined MatrixTransformation
        val hasKeyframe = clip.keyframe.enabled
        val hasMotionTransition = clip.transition !in listOf(
            VideoTransitionType.NONE,
            VideoTransitionType.DISSOLVE,
            VideoTransitionType.FLASH_WHITE
        )
        if (hasKeyframe || hasMotionTransition) {
            val durUs = max(300_000f, clip.trimmedDurationMs * 1000f)
            effects.add(MatrixTransformation { timeUs ->
                val m = Matrix()
                var scaleX = 1f
                var scaleY = 1f
                var tx = 0f
                var ty = 0f
                var rot = 0f

                if (hasKeyframe) {
                    val p = min(1f, max(0f, timeUs / durUs))
                    val s = clip.keyframe.startScale + (clip.keyframe.endScale - clip.keyframe.startScale) * p
                    scaleX *= s
                    scaleY *= s
                    tx += clip.keyframe.startOffsetX + (clip.keyframe.endOffsetX - clip.keyframe.startOffsetX) * p
                    ty += clip.keyframe.startOffsetY + (clip.keyframe.endOffsetY - clip.keyframe.startOffsetY) * p
                    rot += clip.keyframe.startRotation + (clip.keyframe.endRotation - clip.keyframe.startRotation) * p
                }

                when (clip.transition) {
                    VideoTransitionType.ZOOM_IN -> {
                        val t = min(1f, timeUs / 850_000f)
                        val s = 0.80f + 0.20f * t
                        scaleX *= s
                        scaleY *= s
                    }
                    VideoTransitionType.ZOOM_OUT -> {
                        val t = min(1f, timeUs / 850_000f)
                        val s = 1.25f - 0.25f * t
                        scaleX *= s
                        scaleY *= s
                    }
                    VideoTransitionType.SLIDE_UP -> {
                        val t = min(1f, timeUs / 700_000f)
                        ty -= 0.45f * (1f - t)
                    }
                    VideoTransitionType.SLIDE_LEFT -> {
                        val t = min(1f, timeUs / 700_000f)
                        tx += 0.55f * (1f - t)
                    }
                    VideoTransitionType.SPIN_IN -> {
                        val t = min(1f, timeUs / 800_000f)
                        rot += (1f - t) * 28f
                        val s = 0.85f + 0.15f * t
                        scaleX *= s
                        scaleY *= s
                    }
                    else -> Unit
                }

                if (abs(rot) > 0.1f) m.postRotate(rot)
                if (abs(scaleX - 1f) > 0.002f || abs(scaleY - 1f) > 0.002f) m.postScale(scaleX, scaleY)
                if (abs(tx) > 0.002f || abs(ty) > 0.002f) m.postTranslate(tx, ty)
                m
            })
        }

        // Overlays: LUT Tint / Vignette / Mask + PIP Layers + Stickers + Text Layers
        val overlays = mutableListOf<TextureOverlay>()

        createLutOrMaskBitmap(clip.lutPreset, clip.maskPreset, clip.vignette)?.let { maskBmp ->
            overlays.add(
                BitmapOverlay.createStaticBitmapOverlay(
                    maskBmp,
                    StaticOverlaySettings.Builder()
                        .setOverlayFrameAnchor(0f, 0f)
                        .setScale(2.0f, 2.0f)
                        .build()
                )
            )
        }

        state.pipLayers.forEach { pip ->
            loadPipBitmap(context, pip)?.let { pipBmp ->
                val settings = StaticOverlaySettings.Builder()
                    .setOverlayFrameAnchor(pip.anchorX.coerceIn(-0.9f, 0.9f), pip.anchorY.coerceIn(-0.9f, 0.9f))
                    .setScale(pip.scale.coerceIn(0.15f, 1.2f), pip.scale.coerceIn(0.15f, 1.2f))
                    .setAlphaScale(pip.opacity.coerceIn(0.1f, 1.0f))
                    .build()
                overlays.add(BitmapOverlay.createStaticBitmapOverlay(pipBmp, settings))
            }
        }

        state.stickerLayers.forEach { sticker ->
            val sp = SpannableString(sticker.symbol).apply {
                setSpan(RelativeSizeSpan(2.0f * sticker.scale), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            overlays.add(
                TextOverlay.createStaticTextOverlay(
                    sp,
                    StaticOverlaySettings.Builder()
                        .setOverlayFrameAnchor(sticker.anchorX, sticker.anchorY)
                        .build()
                )
            )
        }

        if (state.overlayText.isNotBlank()) {
            val spannable = SpannableString(state.overlayText).apply {
                setSpan(ForegroundColorSpan(state.overlayTextColorArgb), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(RelativeSizeSpan(1.4f), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            overlays.add(
                TextOverlay.createStaticTextOverlay(
                    spannable,
                    StaticOverlaySettings.Builder().setOverlayFrameAnchor(0f, -0.7f).build()
                )
            )
        }

        state.textLayers.forEach { tl ->
            if (tl.text.isNotBlank()) {
                val sp = SpannableString(tl.text).apply {
                    setSpan(ForegroundColorSpan(tl.colorArgb), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(RelativeSizeSpan(tl.scale.coerceIn(0.7f, 2.5f)), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                overlays.add(
                    TextOverlay.createStaticTextOverlay(
                        sp,
                        StaticOverlaySettings.Builder()
                            .setOverlayFrameAnchor(tl.anchorX.coerceIn(-0.9f, 0.9f), tl.anchorY.coerceIn(-0.9f, 0.9f))
                            .build()
                    )
                )
            }
        }

        if (overlays.isNotEmpty()) {
            effects.add(OverlayEffect(overlays))
        }

        state.aspectRatio.ratio?.let { ratio ->
            effects.add(Presentation.createForAspectRatio(ratio, Presentation.LAYOUT_SCALE_TO_FIT))
        }

        if (targetHeight != null) {
            effects.add(Presentation.createForHeight(targetHeight))
        }

        return effects
    }

    @OptIn(UnstableApi::class)
    private fun buildAudioGainProcessors(volume: Float): List<AudioProcessor> {
        if (abs(volume - 1f) < 0.03f) return emptyList()
        val mixer = ChannelMixingAudioProcessor()
        val gain = volume.coerceIn(0f, 1.5f)
        mixer.putChannelMixingMatrix(ChannelMixingMatrix(1, 1, floatArrayOf(gain)))
        mixer.putChannelMixingMatrix(ChannelMixingMatrix(2, 2, floatArrayOf(gain, 0f, 0f, gain)))
        return listOf(mixer)
    }

    @OptIn(UnstableApi::class)
    fun buildMediaItemForClip(clip: VideoClipItem): MediaItem {
        return if (clip.isFreezeFrame && !clip.freezeFramePath.isNullOrBlank()) {
            MediaItem.Builder()
                .setUri(Uri.fromFile(File(clip.freezeFramePath)))
                .setImageDurationMs(clip.trimmedDurationMs)
                .build()
        } else {
            MediaItem.Builder()
                .setUri(Uri.parse(clip.uriString))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.startMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.endMs.coerceAtLeast(clip.startMs + 100L))
                        .build()
                )
                .build()
        }
    }

    @OptIn(UnstableApi::class)
    fun exportVideoComposition(
        context: Context,
        state: VideoProjectState,
        outputFile: File
    ): Flow<VideoExportEvent> = callbackFlow {
        val mainHandler = Handler(Looper.getMainLooper())
        var transformer: Transformer? = null
        var isActiveExport = true

        mainHandler.post {
            try {
                val editedClips = state.clips.map { clip ->
                    val mediaItem = buildMediaItemForClip(clip)
                    val videoEffects = buildPreviewVideoEffects(
                        context = context,
                        clip = clip,
                        state = state,
                        targetHeight = state.resolution.targetHeight
                    ).toMutableList()
                    val audioProcessors = buildAudioGainProcessors(clip.volume).toMutableList()
                    val speedProvider = buildSpeedProvider(clip)
                    if (speedProvider != null) {
                        videoEffects.add(SpeedChangeEffect(speedProvider))
                        audioProcessors.add(
                            SonicAudioProcessor().apply {
                                setSpeed(clip.speed.coerceIn(0.25f, 3.0f))
                            }
                        )
                    }

                    val builder = EditedMediaItem.Builder(mediaItem)
                        .setFrameRate(state.exportFps.coerceIn(24, 60))
                        .setEffects(Effects(audioProcessors, videoEffects))
                    if (clip.volume <= 0.01f || clip.isFreezeFrame) {
                        builder.setRemoveAudio(true)
                    }
                    builder.build()
                }

                val sequences = mutableListOf<EditedMediaItemSequence>()
                sequences.add(EditedMediaItemSequence.Builder(editedClips).build())

                // Background Music Track (automatically ducked if Voiceover is active and ducking enabled)
                if (!state.bgmUriString.isNullOrBlank()) {
                    val effectiveBgmVol = if (!state.voiceoverUriString.isNullOrBlank() && state.audioDucking) {
                        (state.bgmVolume * 0.42f).coerceIn(0.05f, 1f)
                    } else {
                        state.bgmVolume
                    }
                    val bgmItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(state.bgmUriString)))
                        .setEffects(Effects(buildAudioGainProcessors(effectiveBgmVol), emptyList()))
                        .build()
                    val bgmSequence = EditedMediaItemSequence.Builder(listOf(bgmItem))
                        .setIsLooping(true)
                        .build()
                    sequences.add(bgmSequence)
                }

                // Voiceover Mic Track
                if (!state.voiceoverUriString.isNullOrBlank()) {
                    val voItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(state.voiceoverUriString)))
                        .setEffects(Effects(buildAudioGainProcessors(state.voiceoverVolume), emptyList()))
                        .build()
                    sequences.add(EditedMediaItemSequence.Builder(listOf(voItem)).build())
                }

                val composition = Composition.Builder(sequences).build()

                val createdTransformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            isActiveExport = false
                            trySend(VideoExportEvent.Completed(outputFile))
                            close()
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            isActiveExport = false
                            trySend(
                                VideoExportEvent.Failed(
                                    exportException.localizedMessage ?: "Video export failed"
                                )
                            )
                            close()
                        }
                    })
                    .build()

                transformer = createdTransformer
                createdTransformer.start(composition, outputFile.absolutePath)

                val progressHolder = ProgressHolder()
                val progressRunnable = object : Runnable {
                    override fun run() {
                        if (!isActiveExport) return
                        val stateCode = createdTransformer.getProgress(progressHolder)
                        if (stateCode == Transformer.PROGRESS_STATE_AVAILABLE) {
                            trySend(VideoExportEvent.Progress(progressHolder.progress.coerceIn(0, 99)))
                        }
                        if (isActiveExport) {
                            mainHandler.postDelayed(this, 250L)
                        }
                    }
                }
                mainHandler.post(progressRunnable)
            } catch (e: Exception) {
                isActiveExport = false
                trySend(VideoExportEvent.Failed(e.localizedMessage ?: "Failed to initialize video export"))
                close()
            }
        }

        awaitClose {
            isActiveExport = false
            mainHandler.post {
                runCatching { transformer?.cancel() }
            }
        }
    }

    @OptIn(UnstableApi::class)
    fun exportImagesToMp4(
        context: Context,
        imageFiles: List<File>,
        durationPerImageMs: Long = 3000L,
        outputFile: File
    ): Flow<VideoExportEvent> = callbackFlow {
        val mainHandler = Handler(Looper.getMainLooper())
        var transformer: Transformer? = null
        var isActiveExport = true

        mainHandler.post {
            try {
                val items = imageFiles.mapIndexed { idx, file ->
                    val mediaItem = MediaItem.Builder()
                        .setUri(Uri.fromFile(file))
                        .setImageDurationMs(durationPerImageMs)
                        .build()

                    val kenBurns = MatrixTransformation { timeUs ->
                        val m = Matrix()
                        val progress = min(1f, timeUs / (durationPerImageMs * 1000f))
                        val scale = if (idx % 2 == 0) 1f + 0.12f * progress else 1.12f - 0.12f * progress
                        m.postScale(scale, scale)
                        m
                    }
                    EditedMediaItem.Builder(mediaItem)
                        .setFrameRate(30)
                        .setEffects(Effects(emptyList(), listOf(kenBurns, Presentation.createForHeight(720))))
                        .build()
                }
                val sequence = EditedMediaItemSequence.Builder(items).build()
                val composition = Composition.Builder(listOf(sequence)).build()

                val t = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            isActiveExport = false
                            trySend(VideoExportEvent.Completed(outputFile))
                            close()
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            isActiveExport = false
                            trySend(VideoExportEvent.Failed(exportException.localizedMessage ?: "MP4 render failed"))
                            close()
                        }
                    })
                    .build()

                transformer = t
                t.start(composition, outputFile.absolutePath)

                val holder = ProgressHolder()
                val poll = object : Runnable {
                    override fun run() {
                        if (!isActiveExport) return
                        if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                            trySend(VideoExportEvent.Progress(holder.progress.coerceIn(0, 99)))
                        }
                        if (isActiveExport) mainHandler.postDelayed(this, 250L)
                    }
                }
                mainHandler.post(poll)
            } catch (e: Exception) {
                isActiveExport = false
                trySend(VideoExportEvent.Failed(e.localizedMessage ?: "Failed to start MP4 export"))
                close()
            }
        }

        awaitClose {
            isActiveExport = false
            mainHandler.post { runCatching { transformer?.cancel() } }
        }
    }
}
