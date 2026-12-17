package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PhotoFilterPreset(val label: String) {
    ORIGINAL("Original"),
    VIVID("Studio Vivid"),
    NOIR("Noir B&W"),
    CYBER("Cyber Neon"),
    CINEMA("Cinema Teal"),
    WARM_FILM("Warm Film"),
    MATTE("Matte Fade"),
    CRISP("High Contrast")
}

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    PORTRAIT("4:5", 0.8f),
    LANDSCAPE("16:9", 16f / 9f),
    STORY("9:16", 9f / 16f)
}

enum class PhotoFramePreset(val label: String) {
    NONE("No Frame"),
    CINEMA_BORDER("Cinema Black"),
    POLAROID_DARK("Obsidian Card"),
    GOLD_ROYAL("Royal Gold")
}

data class PhotoTextOverlay(
    val id: Long = System.currentTimeMillis(),
    val text: String,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val colorArgb: Int = Color.WHITE,
    val fontSizeSp: Float = 28f
)

data class PhotoStickerOverlay(
    val id: Long = System.currentTimeMillis(),
    val symbol: String,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.4f,
    val scale: Float = 1.0f
)

data class DrawStroke(
    val points: List<Pair<Float, Float>>, // Normalized 0f..1f coordinates
    val colorArgb: Int,
    val strokeWidthFraction: Float = 0.012f
)

data class PhotoEditState(
    val brightness: Float = 0f,      // -1f..1f
    val contrast: Float = 1f,        // 0.5f..2.0f
    val saturation: Float = 1f,      // 0f..2f
    val exposure: Float = 0f,        // -1f..1f
    val temperature: Float = 0f,     // -1f..1f
    val tint: Float = 0f,            // -1f..1f
    val highlights: Float = 0f,      // -1f..1f
    val shadows: Float = 0f,         // -1f..1f
    val sharpness: Float = 0f,       // 0f..1f
    val blurRadius: Float = 0f,      // 0f..15f
    val vignette: Float = 0f,        // 0f..1f
    val grain: Float = 0f,           // 0f..1f
    val pixelateStrength: Float = 0f,// 0f..1f
    val filterPreset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
    val framePreset: PhotoFramePreset = PhotoFramePreset.NONE,
    val rotationDegrees: Int = 0,    // 0, 90, 180, 270
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropAspect: CropAspect = CropAspect.FREE,
    val textOverlays: List<PhotoTextOverlay> = emptyList(),
    val stickers: List<PhotoStickerOverlay> = emptyList(),
    val strokes: List<DrawStroke> = emptyList()
) {
    fun toJson(): String {
        val obj = JSONObject()
        obj.put("brightness", brightness.toDouble())
        obj.put("contrast", contrast.toDouble())
        obj.put("saturation", saturation.toDouble())
        obj.put("exposure", exposure.toDouble())
        obj.put("temperature", temperature.toDouble())
        obj.put("tint", tint.toDouble())
        obj.put("highlights", highlights.toDouble())
        obj.put("shadows", shadows.toDouble())
        obj.put("sharpness", sharpness.toDouble())
        obj.put("blurRadius", blurRadius.toDouble())
        obj.put("vignette", vignette.toDouble())
        obj.put("grain", grain.toDouble())
        obj.put("pixelate", pixelateStrength.toDouble())
        obj.put("filterPreset", filterPreset.name)
        obj.put("framePreset", framePreset.name)
        obj.put("rotationDegrees", rotationDegrees)
        obj.put("flipHorizontal", flipHorizontal)
        obj.put("flipVertical", flipVertical)
        obj.put("cropAspect", cropAspect.name)

        val textsArr = JSONArray()
        textOverlays.forEach { t ->
            textsArr.put(JSONObject().apply {
                put("id", t.id)
                put("text", t.text)
                put("x", t.xFraction.toDouble())
                put("y", t.yFraction.toDouble())
                put("color", t.colorArgb)
                put("size", t.fontSizeSp.toDouble())
            })
        }
        obj.put("textOverlays", textsArr)

        val stickersArr = JSONArray()
        stickers.forEach { s ->
            stickersArr.put(JSONObject().apply {
                put("id", s.id)
                put("symbol", s.symbol)
                put("x", s.xFraction.toDouble())
                put("y", s.yFraction.toDouble())
                put("scale", s.scale.toDouble())
            })
        }
        obj.put("stickers", stickersArr)

        val strokesArr = JSONArray()
        strokes.forEach { stroke ->
            val ptsArr = JSONArray()
            stroke.points.forEach { (px, py) ->
                ptsArr.put(JSONObject().apply {
                    put("x", px.toDouble())
                    put("y", py.toDouble())
                })
            }
            strokesArr.put(JSONObject().apply {
                put("color", stroke.colorArgb)
                put("width", stroke.strokeWidthFraction.toDouble())
                put("points", ptsArr)
            })
        }
        obj.put("strokes", strokesArr)
        return obj.toString()
    }

    companion object {
        fun fromJson(json: String): PhotoEditState {
            if (json.isBlank() || json == "{}") return PhotoEditState()
            return try {
                val obj = JSONObject(json)
                val texts = mutableListOf<PhotoTextOverlay>()
                val textsArr = obj.optJSONArray("textOverlays") ?: JSONArray()
                for (i in 0 until textsArr.length()) {
                    val t = textsArr.getJSONObject(i)
                    texts.add(
                        PhotoTextOverlay(
                            id = t.optLong("id", System.currentTimeMillis() + i),
                            text = t.optString("text", ""),
                            xFraction = t.optDouble("x", 0.5).toFloat(),
                            yFraction = t.optDouble("y", 0.5).toFloat(),
                            colorArgb = t.optInt("color", Color.WHITE),
                            fontSizeSp = t.optDouble("size", 28.0).toFloat()
                        )
                    )
                }

                val stickers = mutableListOf<PhotoStickerOverlay>()
                val stickersArr = obj.optJSONArray("stickers") ?: JSONArray()
                for (i in 0 until stickersArr.length()) {
                    val s = stickersArr.getJSONObject(i)
                    stickers.add(
                        PhotoStickerOverlay(
                            id = s.optLong("id", System.currentTimeMillis() + i),
                            symbol = s.optString("symbol", "✨"),
                            xFraction = s.optDouble("x", 0.5).toFloat(),
                            yFraction = s.optDouble("y", 0.4).toFloat(),
                            scale = s.optDouble("scale", 1.0).toFloat()
                        )
                    )
                }

                val strokes = mutableListOf<DrawStroke>()
                val strokesArr = obj.optJSONArray("strokes") ?: JSONArray()
                for (i in 0 until strokesArr.length()) {
                    val st = strokesArr.getJSONObject(i)
                    val ptsArr = st.optJSONArray("points") ?: JSONArray()
                    val pts = mutableListOf<Pair<Float, Float>>()
                    for (j in 0 until ptsArr.length()) {
                        val p = ptsArr.getJSONObject(j)
                        pts.add(p.optDouble("x", 0.0).toFloat() to p.optDouble("y", 0.0).toFloat())
                    }
                    strokes.add(
                        DrawStroke(
                            points = pts,
                            colorArgb = st.optInt("color", Color.WHITE),
                            strokeWidthFraction = st.optDouble("width", 0.012).toFloat()
                        )
                    )
                }

                PhotoEditState(
                    brightness = obj.optDouble("brightness", 0.0).toFloat(),
                    contrast = obj.optDouble("contrast", 1.0).toFloat(),
                    saturation = obj.optDouble("saturation", 1.0).toFloat(),
                    exposure = obj.optDouble("exposure", 0.0).toFloat(),
                    temperature = obj.optDouble("temperature", 0.0).toFloat(),
                    tint = obj.optDouble("tint", 0.0).toFloat(),
                    highlights = obj.optDouble("highlights", 0.0).toFloat(),
                    shadows = obj.optDouble("shadows", 0.0).toFloat(),
                    sharpness = obj.optDouble("sharpness", 0.0).toFloat(),
                    blurRadius = obj.optDouble("blurRadius", 0.0).toFloat(),
                    vignette = obj.optDouble("vignette", 0.0).toFloat(),
                    grain = obj.optDouble("grain", 0.0).toFloat(),
                    pixelateStrength = obj.optDouble("pixelate", 0.0).toFloat(),
                    filterPreset = runCatching {
                        PhotoFilterPreset.valueOf(obj.optString("filterPreset", "ORIGINAL"))
                    }.getOrDefault(PhotoFilterPreset.ORIGINAL),
                    framePreset = runCatching {
                        PhotoFramePreset.valueOf(obj.optString("framePreset", "NONE"))
                    }.getOrDefault(PhotoFramePreset.NONE),
                    rotationDegrees = obj.optInt("rotationDegrees", 0),
                    flipHorizontal = obj.optBoolean("flipHorizontal", false),
                    flipVertical = obj.optBoolean("flipVertical", false),
                    cropAspect = runCatching {
                        CropAspect.valueOf(obj.optString("cropAspect", "FREE"))
                    }.getOrDefault(CropAspect.FREE),
                    textOverlays = texts,
                    stickers = stickers,
                    strokes = strokes
                )
            } catch (_: Exception) {
                PhotoEditState()
            }
        }
    }
}

object PhotoEngine {

    suspend fun loadBitmapSafely(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1440
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null

            val exifRotation = context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f

            if (exifRotation != 0f) {
                val matrix = Matrix().apply { postRotate(exifRotation) }
                val rotated = Bitmap.createBitmap(
                    rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true
                )
                if (rotated !== rawBitmap) rawBitmap.recycle()
                rotated
            } else {
                rawBitmap
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun renderEditedBitmap(
        source: Bitmap,
        state: PhotoEditState,
        isPreview: Boolean = true
    ): Bitmap = withContext(Dispatchers.Default) {
        // 1. Apply rotation and flips
        val transformMatrix = Matrix().apply {
            if (state.rotationDegrees != 0) {
                postRotate(state.rotationDegrees.toFloat())
            }
            val sx = if (state.flipHorizontal) -1f else 1f
            val sy = if (state.flipVertical) -1f else 1f
            if (sx != 1f || sy != 1f) {
                postScale(sx, sy)
            }
        }
        val oriented = if (!transformMatrix.isIdentity) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, transformMatrix, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        // 2. Apply crop aspect ratio (center crop to target aspect)
        val cropped = applyAspectCrop(oriented, state.cropAspect)
        if (cropped !== oriented) oriented.recycle()

        // 3. Apply ColorMatrix pipeline (Filter + Exposure + Brightness + Contrast + Temp + Tint + Sat)
        val colored = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(colored)
        val colorPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildColorMatrix(state))
        }
        canvas.drawBitmap(cropped, 0f, 0f, colorPaint)
        cropped.recycle()

        // 4. Highlights & Shadows tonal adjustment
        if (state.highlights != 0f || state.shadows != 0f) {
            applyHighlightsAndShadowsInPlace(colored, state.highlights, state.shadows)
        }

        // 5. Blur (fast separable stack blur)
        val blurred = if (state.blurRadius >= 0.5f) {
            val radius = (if (isPreview) state.blurRadius * 0.7f else state.blurRadius).roundToInt().coerceIn(1, 20)
            fastBoxBlur(colored, radius).also { if (it !== colored) colored.recycle() }
        } else {
            colored
        }

        // 6. Sharpness (3x3 unsharp kernel)
        val sharpened = if (state.sharpness > 0.02f) {
            applySharpen(blurred, state.sharpness).also { if (it !== blurred) blurred.recycle() }
        } else {
            blurred
        }

        // 6b. Pixelate / Mosaic censor pass
        val mosaic = if (state.pixelateStrength > 0.04f) {
            applyPixelate(sharpened, state.pixelateStrength).also { if (it !== sharpened) sharpened.recycle() }
        } else {
            sharpened
        }

        // 6c. Film Grain pass
        if (state.grain > 0.03f) {
            applyFilmGrainInPlace(mosaic, state.grain)
        }

        // 7. Render Vignette, Frame, Drawing Strokes, Stickers, and Text Overlays
        val finalCanvas = Canvas(mosaic)
        val w = mosaic.width.toFloat()
        val h = mosaic.height.toFloat()
        val minDim = min(w, h)

        if (state.vignette > 0.02f) {
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w / 2f,
                    h / 2f,
                    max(w, h) * 0.65f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb((state.vignette * 215).roundToInt().coerceIn(0, 235), 0, 0, 0)
                    ),
                    floatArrayOf(0.45f, 1.0f),
                    Shader.TileMode.CLAMP
                )
            }
            finalCanvas.drawRect(0f, 0f, w, h, vigPaint)
        }

        drawStudioFrame(finalCanvas, w, h, state.framePreset)

        // Strokes
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        state.strokes.forEach { stroke ->
            if (stroke.points.size >= 2) {
                strokePaint.color = stroke.colorArgb
                strokePaint.strokeWidth = max(2f, stroke.strokeWidthFraction * minDim)
                val path = Path()
                path.moveTo(stroke.points[0].first * w, stroke.points[0].second * h)
                for (i in 1 until stroke.points.size) {
                    path.lineTo(stroke.points[i].first * w, stroke.points[i].second * h)
                }
                finalCanvas.drawPath(path, strokePaint)
            }
        }

        // Stickers
        val stickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        state.stickers.forEach { sticker ->
            stickerPaint.textSize = minDim * 0.12f * sticker.scale
            finalCanvas.drawText(
                sticker.symbol,
                sticker.xFraction * w,
                sticker.yFraction * h,
                stickerPaint
            )
        }

        // Text Overlays
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            setShadowLayer(8f, 0f, 3f, Color.argb(180, 0, 0, 0))
        }
        state.textOverlays.forEach { item ->
            textPaint.color = item.colorArgb
            textPaint.textSize = (item.fontSizeSp / 360f) * minDim * 1.4f
            finalCanvas.drawText(
                item.text,
                item.xFraction * w,
                item.yFraction * h,
                textPaint
            )
        }

        mosaic
    }

    private fun applyPixelate(src: Bitmap, strength: Float): Bitmap {
        val block = (4 + (strength.coerceIn(0f, 1f) * 32f)).roundToInt().coerceAtLeast(2)
        val smallW = (src.width / block).coerceAtLeast(8)
        val smallH = (src.height / block).coerceAtLeast(8)
        val down = Bitmap.createScaledBitmap(src, smallW, smallH, false)
        val up = Bitmap.createScaledBitmap(down, src.width, src.height, false)
        down.recycle()
        return up
    }

    private fun applyFilmGrainInPlace(bitmap: Bitmap, amount: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val amp = (amount.coerceIn(0f, 1f) * 38f)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = (p ushr 24) and 0xFF
            // Deterministic fast LCG hash per pixel index
            val hVal = ((i * 1103515245 + 12345) ushr 16) and 0xFF
            val noise = ((hVal / 127.5f) - 1f) * amp
            val r = (((p ushr 16) and 0xFF) + noise).roundToInt().coerceIn(0, 255)
            val g = (((p ushr 8) and 0xFF) + noise).roundToInt().coerceIn(0, 255)
            val b = ((p and 0xFF) + noise).roundToInt().coerceIn(0, 255)
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun drawStudioFrame(canvas: Canvas, w: Float, h: Float, preset: PhotoFramePreset) {
        if (preset == PhotoFramePreset.NONE) return
        val minDim = min(w, h)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (preset) {
            PhotoFramePreset.CINEMA_BORDER -> {
                p.color = Color.BLACK
                val bar = h * 0.11f
                canvas.drawRect(0f, 0f, w, bar, p)
                canvas.drawRect(0f, h - bar, w, h, p)
            }
            PhotoFramePreset.POLAROID_DARK -> {
                p.style = Paint.Style.STROKE
                p.color = Color.parseColor("#181226")
                val stroke = minDim * 0.06f
                p.strokeWidth = stroke
                canvas.drawRect(stroke / 2f, stroke / 2f, w - stroke / 2f, h - stroke / 2f, p)
            }
            PhotoFramePreset.GOLD_ROYAL -> {
                p.style = Paint.Style.STROKE
                p.color = Color.parseColor("#F5C451")
                val stroke = minDim * 0.032f
                p.strokeWidth = stroke
                canvas.drawRect(stroke / 2f, stroke / 2f, w - stroke / 2f, h - stroke / 2f, p)
            }
            PhotoFramePreset.NONE -> Unit
        }
    }

    private fun applyAspectCrop(bitmap: Bitmap, aspect: CropAspect): Bitmap {
        val targetRatio = aspect.ratio ?: return bitmap
        val srcW = bitmap.width.toFloat()
        val srcH = bitmap.height.toFloat()
        val srcRatio = srcW / srcH
        if (kotlin.math.abs(srcRatio - targetRatio) < 0.01f) return bitmap

        val cropW: Int
        val cropH: Int
        if (srcRatio > targetRatio) {
            cropH = bitmap.height
            cropW = (cropH * targetRatio).roundToInt().coerceIn(1, bitmap.width)
        } else {
            cropW = bitmap.width
            cropH = (cropW / targetRatio).roundToInt().coerceIn(1, bitmap.height)
        }
        val left = ((bitmap.width - cropW) / 2).coerceAtLeast(0)
        val top = ((bitmap.height - cropH) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
    }

    private fun buildColorMatrix(state: PhotoEditState): ColorMatrix {
        val master = ColorMatrix()

        // Filter preset first
        val presetMatrix = when (state.filterPreset) {
            PhotoFilterPreset.ORIGINAL -> ColorMatrix()
            PhotoFilterPreset.VIVID -> ColorMatrix().apply { setSaturation(1.38f) }
            PhotoFilterPreset.NOIR -> ColorMatrix().apply {
                setSaturation(0f)
                val c = ColorMatrix(
                    floatArrayOf(
                        1.25f, 0f, 0f, 0f, -20f,
                        0f, 1.25f, 0f, 0f, -20f,
                        0f, 0f, 1.25f, 0f, -20f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                postConcat(c)
            }
            PhotoFilterPreset.CYBER -> ColorMatrix(
                floatArrayOf(
                    1.08f, 0f, 0.12f, 0f, 4f,
                    0f, 0.92f, 0.18f, 0f, -4f,
                    0.18f, 0.08f, 1.28f, 0f, 12f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilterPreset.CINEMA -> ColorMatrix(
                floatArrayOf(
                    1.14f, 0.04f, -0.05f, 0f, 6f,
                    0f, 1.02f, 0.06f, 0f, 2f,
                    -0.06f, 0.08f, 1.16f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilterPreset.WARM_FILM -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0.05f, 0f, 0f, 12f,
                    0.02f, 1.04f, 0f, 0f, 6f,
                    0f, 0f, 0.88f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilterPreset.MATTE -> ColorMatrix(
                floatArrayOf(
                    0.92f, 0f, 0f, 0f, 18f,
                    0f, 0.92f, 0f, 0f, 16f,
                    0f, 0f, 0.90f, 0f, 20f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            PhotoFilterPreset.CRISP -> ColorMatrix(
                floatArrayOf(
                    1.28f, 0f, 0f, 0f, -28f,
                    0f, 1.28f, 0f, 0f, -28f,
                    0f, 0f, 1.28f, 0f, -28f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        master.postConcat(presetMatrix)

        // Saturation
        if (state.saturation != 1f) {
            master.postConcat(ColorMatrix().apply { setSaturation(state.saturation) })
        }

        // Exposure (multiplicative gain)
        val expScale = 1f + state.exposure * 0.55f
        // Contrast + Brightness
        val c = state.contrast
        val translate = (-0.5f * c + 0.5f) * 255f + state.brightness * 110f

        // Temperature & Tint
        val rScale = expScale * c * (1f + state.temperature * 0.18f + state.tint * 0.06f)
        val gScale = expScale * c * (1f - state.tint * 0.14f)
        val bScale = expScale * c * (1f - state.temperature * 0.18f + state.tint * 0.06f)

        master.postConcat(
            ColorMatrix(
                floatArrayOf(
                    rScale, 0f, 0f, 0f, translate,
                    0f, gScale, 0f, 0f, translate,
                    0f, 0f, bScale, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        return master
    }

    private fun applyHighlightsAndShadowsInPlace(bitmap: Bitmap, highlights: Float, shadows: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = (p ushr 24) and 0xFF
            var r = (p ushr 16) and 0xFF
            var g = (p ushr 8) and 0xFF
            var b = p and 0xFF
            val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f

            val shadowWeight = (1f - luma).let { it * it }
            val highlightWeight = luma * luma
            val delta = (shadows * 65f * shadowWeight) + (highlights * 65f * highlightWeight)

            if (delta != 0f) {
                r = (r + delta).roundToInt().coerceIn(0, 255)
                g = (g + delta).roundToInt().coerceIn(0, 255)
                b = (b + delta).roundToInt().coerceIn(0, 255)
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun applySharpen(src: Bitmap, amount: Float): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 3 || h < 3) return src
        val inPx = IntArray(w * h)
        val outPx = IntArray(w * h)
        src.getPixels(inPx, 0, w, 0, 0, w, h)
        System.arraycopy(inPx, 0, outPx, 0, inPx.size)

        val k = amount * 1.4f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = inPx[idx]
                val up = inPx[idx - w]
                val down = inPx[idx + w]
                val left = inPx[idx - 1]
                val right = inPx[idx + 1]

                val a = (c ushr 24) and 0xFF
                val rC = (c ushr 16) and 0xFF
                val gC = (c ushr 8) and 0xFF
                val bC = c and 0xFF

                val rBlur = (((up ushr 16) and 0xFF) + ((down ushr 16) and 0xFF) + ((left ushr 16) and 0xFF) + ((right ushr 16) and 0xFF)) / 4
                val gBlur = (((up ushr 8) and 0xFF) + ((down ushr 8) and 0xFF) + ((left ushr 8) and 0xFF) + ((right ushr 8) and 0xFF)) / 4
                val bBlur = ((up and 0xFF) + (down and 0xFF) + (left and 0xFF) + (right and 0xFF)) / 4

                val rOut = (rC + k * (rC - rBlur)).roundToInt().coerceIn(0, 255)
                val gOut = (gC + k * (gC - gBlur)).roundToInt().coerceIn(0, 255)
                val bOut = (bC + k * (bC - bBlur)).roundToInt().coerceIn(0, 255)
                outPx[idx] = (a shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
            }
        }
        return Bitmap.createBitmap(outPx, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun fastBoxBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        val tmp = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val div = radius * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val p = pix[row + i.coerceIn(0, w - 1)]
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until w) {
                val a = (pix[row + x] ushr 24) and 0xFF
                tmp[row + x] = (a shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val pOut = pix[row + (x - radius).coerceIn(0, w - 1)]
                val pIn = pix[row + (x + radius + 1).coerceIn(0, w - 1)]
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val p = tmp[i.coerceIn(0, h - 1) * w + x]
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until h) {
                val idx = y * w + x
                val a = (tmp[idx] ushr 24) and 0xFF
                pix[idx] = (a shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val pOut = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                val pIn = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
        return Bitmap.createBitmap(pix, w, h, Bitmap.Config.ARGB_8888)
    }

    suspend fun saveBitmapToFile(
        bitmap: Bitmap,
        file: File,
        format: Bitmap.CompressFormat,
        quality: Int
    ): File = withContext(Dispatchers.IO) {
        FileOutputStream(file).use { out ->
            bitmap.compress(format, quality.coerceIn(50, 100), out)
        }
        file
    }
}
