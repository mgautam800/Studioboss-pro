package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiStudioRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class AiVideoDirectorPlan(
    val title: String,
    val hookLine: String,
    val captions: List<String>,
    val scenes: List<String>,
    val suggestedBrightness: Float,
    val suggestedContrast: Float,
    val suggestedSaturation: Float,
    val editingNotes: String
)

data class AiMusicScore(
    val title: String,
    val genre: String,
    val bpm: Int,
    val musicalKey: String,
    val chordProgressions: List<List<Int>>,
    val melodyNotes: List<Int>,
    val lyrics: String,
    val productionNotes: String
)

class AiStudioRepository {

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTextModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val imageGenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val videoDirectorSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short punchy production title"),
            "hookLine" to Schema.string("Opening 3-second hook caption"),
            "captions" to Schema.array(Schema.string(), "Timed subtitle lines for the video"),
            "scenes" to Schema.array(Schema.string(), "3 to 4 vivid visual scene prompts"),
            "suggestedBrightness" to Schema.double("Recommended brightness adjustment from -0.3 to 0.3"),
            "suggestedContrast" to Schema.double("Recommended contrast adjustment from -0.3 to 0.3"),
            "suggestedSaturation" to Schema.double("Recommended saturation adjustment from -40.0 to 40.0"),
            "editingNotes" to Schema.string("Brief pacing and transition recommendation")
        )
    )

    private fun videoPlanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = videoDirectorSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryVideoDirectorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = videoPlanConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackVideoDirectorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = videoPlanConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val musicScoreSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Track title"),
            "genre" to Schema.string("Music style/genre"),
            "bpm" to Schema.integer("Tempo in BPM between 70 and 160"),
            "musicalKey" to Schema.string("Musical key e.g. C Minor"),
            "chords" to Schema.array(
                Schema.array(Schema.integer(), "3 to 4 MIDI note numbers e.g. 60, 64, 67"),
                "4 chord voicings in MIDI integers (48..76)"
            ),
            "melodyNotes" to Schema.array(
                Schema.integer(),
                "16 MIDI note numbers for lead synth melody (60..84, or 0 for rest)"
            ),
            "lyrics" to Schema.string("Original lyrics or instrumental arrangement cues"),
            "productionNotes" to Schema.string("Mixing and sound design notes")
        )
    )

    private fun musicConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = musicScoreSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryMusicModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = musicConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackMusicModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = musicConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryTextModel,
        fallback: GenerativeModel = fallbackTextModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateImageFromPrompt(prompt: String): Bitmap {
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageGenModel.generateContent(prompt)
            val image = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
            image ?: throw IllegalStateException("No image was returned by Gemini Nano Banana 2.1.")
        }
    }

    suspend fun editImageWithPrompt(inputBitmap: Bitmap, instruction: String): Bitmap {
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageGenModel.generateContent(
                content {
                    image(inputBitmap)
                    text(instruction)
                }
            )
            val image = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
            image ?: throw IllegalStateException("No edited image was returned by the model.")
        }
    }

    suspend fun generateVideoDirectorPlan(
        prompt: String,
        referenceFrame: Bitmap? = null
    ): AiVideoDirectorPlan {
        val jsonStr = runWithFallback(primaryVideoDirectorModel, fallbackVideoDirectorModel) { model ->
            val buffer = StringBuilder()
            val stream = if (referenceFrame != null) {
                model.generateContentStream(
                    content {
                        image(referenceFrame)
                        text(
                            "Analyze this video frame and request. Create a short video production plan, timed captions, 3 visual scene prompts, and color grading adjustments. Request: $prompt"
                        )
                    }
                )
            } else {
                model.generateContentStream(
                    "Create a short video production plan, timed captions, 3 vivid visual scene prompts for storyboard-to-video rendering, and color grading recommendations for: $prompt"
                )
            }
            stream.collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("AI Video Director returned an empty response.")

        val obj = JSONObject(jsonStr)
        val captionsArr = obj.optJSONArray("captions")
        val captions = buildList {
            if (captionsArr != null) {
                for (i in 0 until captionsArr.length()) add(captionsArr.getString(i))
            }
        }
        val scenesArr = obj.optJSONArray("scenes")
        val scenes = buildList {
            if (scenesArr != null) {
                for (i in 0 until scenesArr.length()) add(scenesArr.getString(i))
            }
        }
        return AiVideoDirectorPlan(
            title = obj.optString("title", "StudioBoss Reel"),
            hookLine = obj.optString("hookLine", ""),
            captions = captions,
            scenes = scenes,
            suggestedBrightness = obj.optDouble("suggestedBrightness", 0.05).toFloat().coerceIn(-0.4f, 0.4f),
            suggestedContrast = obj.optDouble("suggestedContrast", 0.1).toFloat().coerceIn(-0.4f, 0.4f),
            suggestedSaturation = obj.optDouble("suggestedSaturation", 12.0).toFloat().coerceIn(-60f, 60f),
            editingNotes = obj.optString("editingNotes", "")
        )
    }

    suspend fun generateAiMusicScore(
        prompt: String,
        instrumentalOnly: Boolean
    ): AiMusicScore {
        val modeNote = if (instrumentalOnly) {
            "This is an INSTRUMENTAL track. Put arrangement cues in lyrics."
        } else {
            "Include original singable verse and chorus lyrics."
        }
        val jsonStr = runWithFallback(primaryMusicModel, fallbackMusicModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(
                "Compose an original musical score in JSON with valid MIDI integer chords (48..76) and 16-step melody MIDI notes (60..84, or 0 for rest). $modeNote Prompt: $prompt"
            ).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("AI Music Studio returned an empty composition.")

        val obj = JSONObject(jsonStr)
        val chordsArr = obj.optJSONArray("chords")
        val chords = mutableListOf<List<Int>>()
        if (chordsArr != null) {
            for (i in 0 until chordsArr.length()) {
                val inner = chordsArr.optJSONArray(i) ?: continue
                val notes = mutableListOf<Int>()
                for (j in 0 until inner.length()) {
                    notes.add(inner.getInt(j).coerceIn(36, 84))
                }
                if (notes.isNotEmpty()) chords.add(notes)
            }
        }
        if (chords.isEmpty()) {
            chords.addAll(
                listOf(
                    listOf(57, 60, 64),
                    listOf(53, 57, 60),
                    listOf(60, 64, 67),
                    listOf(55, 59, 62)
                )
            )
        }

        val melodyArr = obj.optJSONArray("melodyNotes")
        val melody = mutableListOf<Int>()
        if (melodyArr != null) {
            for (i in 0 until melodyArr.length()) {
                val n = melodyArr.getInt(i)
                melody.add(if (n <= 0) 0 else n.coerceIn(48, 92))
            }
        }
        if (melody.isEmpty()) {
            melody.addAll(listOf(69, 72, 76, 0, 74, 72, 69, 0, 67, 69, 72, 74, 76, 72, 69, 0))
        }

        return AiMusicScore(
            title = obj.optString("title", "AI Studio Session"),
            genre = obj.optString("genre", "Electronic"),
            bpm = obj.optInt("bpm", 116).coerceIn(60, 175),
            musicalKey = obj.optString("musicalKey", "A Minor"),
            chordProgressions = chords,
            melodyNotes = melody,
            lyrics = obj.optString("lyrics", ""),
            productionNotes = obj.optString("productionNotes", "")
        )
    }

    suspend fun analyzeMediaPrompt(prompt: String, bitmap: Bitmap? = null): String {
        return runWithFallback { model ->
            val buffer = StringBuilder()
            val stream = if (bitmap != null) {
                model.generateContentStream(content {
                    image(bitmap)
                    text(prompt)
                })
            } else {
                model.generateContentStream(prompt)
            }
            stream.collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
    }
}
