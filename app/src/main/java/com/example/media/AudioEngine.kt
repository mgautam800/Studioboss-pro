package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class DecodedAudio(
    val samples: ShortArray,
    val sampleRate: Int = 44100
) {
    val durationMs: Long get() = (samples.size * 1000L) / sampleRate.coerceAtLeast(1)
}

enum class VoiceFxPreset(val label: String) {
    NATURAL("Natural"),
    STUDIO_WARM("Studio Warm"),
    DEEP_VOICE("Deep Bass"),
    RADIO_BROADCAST("Radio FX"),
    HIGH_PITCH("Chipmunk")
}

object AudioEngine {
    const val DEFAULT_SAMPLE_RATE = 44100

    fun recordVoiceToWav(
        outputFile: File,
        isRecordingCheck: () -> Boolean
    ): Flow<Float> = flow {
        val sampleRate = DEFAULT_SAMPLE_RATE
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        @Suppress("MissingPermission")
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("Microphone AudioRecord failed to initialize")
        }

        val buffer = ShortArray(minBuf / 2)
        val pcmBytes = ByteArrayOutputStream()
        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive && isRecordingCheck()) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    var sumSq = 0.0
                    val byteBuf = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until read) {
                        val s = buffer[i]
                        byteBuf.putShort(s)
                        sumSq += s.toDouble() * s.toDouble()
                    }
                    pcmBytes.write(byteBuf.array())
                    val rms = sqrt(sumSq / read) / 32768.0
                    emit(rms.toFloat().coerceIn(0f, 1f))
                }
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }

        val rawBytes = pcmBytes.toByteArray()
        writeWavBytes(outputFile, rawBytes, sampleRate, 1)
    }.flowOn(Dispatchers.IO)

    suspend fun decodeUriToPcm(context: Context, uri: Uri): DecodedAudio = withContext(Dispatchers.IO) {
        tryDecodeWavPcm(context, uri)?.let { return@withContext it }

        val extractor = MediaExtractor()
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("Cannot open audio file")
        pfd.use { descriptor ->
            extractor.setDataSource(descriptor.fileDescriptor)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) {
                extractor.release()
                throw IllegalArgumentException("No audio track found in selected file")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val sourceSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val sourceChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val monoSamples = ArrayList<Short>(sourceSampleRate * 10)
            val info = MediaCodec.BufferInfo()
            var sawInputEOS = false
            var sawOutputEOS = false
            val maxSamples = DEFAULT_SAMPLE_RATE * 180 // Cap at 3 mins safe memory for editing

            try {
                while (!sawOutputEOS && monoSamples.size < maxSamples) {
                    if (!sawInputEOS) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEOS = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val frameCount = shortBuf.remaining() / sourceChannels
                            for (f in 0 until frameCount) {
                                var sum = 0
                                for (c in 0 until sourceChannels) {
                                    sum += shortBuf.get().toInt()
                                }
                                monoSamples.add((sum / sourceChannels).toShort())
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEOS = true
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                codec.release()
                extractor.release()
            }

            val rawArray = ShortArray(monoSamples.size) { monoSamples[it] }
            val normalized = if (sourceSampleRate != DEFAULT_SAMPLE_RATE && rawArray.isNotEmpty()) {
                resamplePcm(rawArray, sourceSampleRate, DEFAULT_SAMPLE_RATE)
            } else {
                rawArray
            }
            DecodedAudio(normalized, DEFAULT_SAMPLE_RATE)
        }
    }

    private fun tryDecodeWavPcm(context: Context, uri: Uri): DecodedAudio? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            if (bytes.size < 44) return null
            val riff = String(bytes, 0, 4, Charsets.US_ASCII)
            val wave = String(bytes, 8, 4, Charsets.US_ASCII)
            if (riff != "RIFF" || wave != "WAVE") return null

            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var pos = 12
            var audioFormat = 0
            var channels = 1
            var sampleRate = DEFAULT_SAMPLE_RATE
            var bitsPerSample = 16
            var dataOffset = -1
            var dataSize = 0

            while (pos + 8 <= bytes.size) {
                val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
                val chunkSize = bb.getInt(pos + 4)
                val payloadStart = pos + 8
                if (chunkSize < 0 || payloadStart + chunkSize > bytes.size) break
                when (chunkId) {
                    "fmt " -> if (chunkSize >= 16) {
                        audioFormat = bb.getShort(payloadStart).toInt() and 0xFFFF
                        channels = (bb.getShort(payloadStart + 2).toInt() and 0xFFFF).coerceAtLeast(1)
                        sampleRate = bb.getInt(payloadStart + 4).coerceAtLeast(8000)
                        bitsPerSample = bb.getShort(payloadStart + 14).toInt() and 0xFFFF
                    }
                    "data" -> {
                        dataOffset = payloadStart
                        dataSize = chunkSize
                        break
                    }
                }
                pos = payloadStart + chunkSize + (chunkSize and 1)
            }

            if (audioFormat != 1 || bitsPerSample != 16 || dataOffset < 0 || dataSize <= 0) return null
            val totalFrames = (dataSize / (2 * channels)).coerceAtMost(DEFAULT_SAMPLE_RATE * 180)
            if (totalFrames <= 0) return null

            val monoSamples = ShortArray(totalFrames)
            var cursor = dataOffset
            for (f in 0 until totalFrames) {
                var sum = 0
                for (c in 0 until channels) {
                    sum += bb.getShort(cursor).toInt()
                    cursor += 2
                }
                monoSamples[f] = (sum / channels).toShort()
            }
            val normalized = if (sampleRate != DEFAULT_SAMPLE_RATE && monoSamples.isNotEmpty()) {
                resamplePcm(monoSamples, sampleRate, DEFAULT_SAMPLE_RATE)
            } else {
                monoSamples
            }
            DecodedAudio(normalized, DEFAULT_SAMPLE_RATE)
        } catch (_: Exception) {
            null
        }
    }

    fun extractWaveformPeaks(samples: ShortArray, buckets: Int = 96): List<Float> {
        if (samples.isEmpty() || buckets <= 0) return List(buckets.coerceAtLeast(1)) { 0.05f }
        val step = max(1, samples.size / buckets)
        val result = ArrayList<Float>(buckets)
        for (b in 0 until buckets) {
            val start = b * step
            if (start >= samples.size) {
                result.add(0.05f)
                continue
            }
            val end = min(samples.size, start + step)
            var peak = 0
            for (i in start until end) {
                val v = abs(samples[i].toInt())
                if (v > peak) peak = v
            }
            result.add((peak / 32768f).coerceIn(0.04f, 1f))
        }
        return result
    }

    fun trimPcm(samples: ShortArray, startFraction: Float, endFraction: Float): ShortArray {
        if (samples.isEmpty()) return samples
        val sIdx = (startFraction.coerceIn(0f, 0.98f) * samples.size).toInt()
        val eIdx = (endFraction.coerceIn(0.02f, 1f) * samples.size).toInt()
        if (eIdx <= sIdx) return samples
        return samples.copyOfRange(sIdx, eIdx)
    }

    fun cutPcm(samples: ShortArray, startFraction: Float, endFraction: Float): ShortArray {
        if (samples.isEmpty()) return samples
        val sIdx = (startFraction.coerceIn(0f, 0.98f) * samples.size).toInt()
        val eIdx = (endFraction.coerceIn(0.02f, 1f) * samples.size).toInt()
        if (eIdx <= sIdx || (sIdx == 0 && eIdx >= samples.size)) return samples
        val left = samples.copyOfRange(0, sIdx)
        val right = samples.copyOfRange(eIdx, samples.size)
        return left + right
    }

    fun mergePcm(first: ShortArray, second: ShortArray): ShortArray {
        return first + second
    }

    fun processEffects(
        samples: ShortArray,
        volumeGain: Float,
        fadeInMs: Int,
        fadeOutMs: Int,
        speed: Float,
        bassDb: Float = 0f,
        midDb: Float = 0f,
        trebleDb: Float = 0f,
        echoStrength: Float = 0f,
        normalize: Boolean = false,
        voiceFx: VoiceFxPreset = VoiceFxPreset.NATURAL,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples

        // 1. Apply Pitch/Speed FX + Tempo speed
        val fxPitchFactor = when (voiceFx) {
            VoiceFxPreset.DEEP_VOICE -> 0.78f
            VoiceFxPreset.HIGH_PITCH -> 1.32f
            else -> 1.0f
        }
        val netSpeed = (speed * fxPitchFactor).coerceIn(0.45f, 2.5f)
        val resampled = if (abs(netSpeed - 1f) > 0.02f) {
            val targetRate = (sampleRate / netSpeed).roundToInt()
            resamplePcm(samples, sampleRate, targetRate)
        } else {
            samples.copyOf()
        }

        // 2. Apply VoiceFX preset EQ biases + user 3-Band EQ (Bass/Mid/Treble)
        val effBass = bassDb + when (voiceFx) {
            VoiceFxPreset.STUDIO_WARM -> 4.0f
            VoiceFxPreset.DEEP_VOICE -> 5.0f
            VoiceFxPreset.RADIO_BROADCAST -> -7.0f
            else -> 0f
        }
        val effMid = midDb + when (voiceFx) {
            VoiceFxPreset.RADIO_BROADCAST -> 5.5f
            else -> 0f
        }
        val effTreble = trebleDb + when (voiceFx) {
            VoiceFxPreset.STUDIO_WARM -> 2.5f
            VoiceFxPreset.RADIO_BROADCAST -> 3.0f
            else -> 0f
        }

        val working = DoubleArray(resampled.size) { resampled[it].toDouble() }

        if (abs(effBass) > 0.25f || abs(effMid) > 0.25f || abs(effTreble) > 0.25f) {
            val bassMult = 10.0.pow(effBass / 20.0)
            val midMult = 10.0.pow(effMid / 20.0)
            val trebleMult = 10.0.pow(effTreble / 20.0)
            // First-order crossover split (~240 Hz low, ~3200 Hz high)
            var lpLow = 0.0
            var lpHigh = 0.0
            val aLow = 0.034
            val aHigh = 0.36
            for (i in working.indices) {
                val x = working[i]
                lpLow += aLow * (x - lpLow)
                lpHigh += aHigh * (x - lpHigh)
                val lowBand = lpLow
                val highBand = x - lpHigh
                val midBand = lpHigh - lpLow
                working[i] = lowBand * bassMult + midBand * midMult + highBand * trebleMult
            }
        }

        // 3. Apply Echo / Reverb delay feedback
        if (echoStrength > 0.03f) {
            val delaySamples = (sampleRate * 0.22).roundToInt().coerceAtLeast(1)
            val fb = echoStrength.coerceIn(0f, 0.7f).toDouble()
            for (i in delaySamples until working.size) {
                working[i] += working[i - delaySamples] * fb
            }
        }

        // 4. Peak normalization if enabled
        var normMult = 1.0
        if (normalize) {
            var maxPeak = 1.0
            for (v in working) {
                val av = abs(v)
                if (av > maxPeak) maxPeak = av
            }
            normMult = (31000.0 / maxPeak).coerceIn(0.2, 4.0)
        }

        // 5. Volume gain + Fade In / Fade Out
        val fadeInSamples = ((fadeInMs / 1000f) * sampleRate).toInt().coerceIn(0, working.size)
        val fadeOutSamples = ((fadeOutMs / 1000f) * sampleRate).toInt().coerceIn(0, working.size)

        for (i in working.indices) {
            var factor = volumeGain.toDouble() * normMult
            if (fadeInSamples > 0 && i < fadeInSamples) {
                factor *= i.toDouble() / fadeInSamples
            }
            if (fadeOutSamples > 0 && i >= working.size - fadeOutSamples) {
                val remaining = working.size - 1 - i
                factor *= remaining.toDouble() / fadeOutSamples
            }
            resampled[i] = (working[i] * factor).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return resampled
    }

    private fun resamplePcm(input: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (input.isEmpty() || fromRate <= 0 || toRate <= 0) return input
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outLen = max(1, (input.size / ratio).roundToInt())
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, input.size - 1)
            val next = (idx + 1).coerceIn(0, input.size - 1)
            val frac = pos - idx
            val sample = input[idx] * (1.0 - frac) + input[next] * frac
            out[i] = sample.roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    suspend fun writeWavFromSamples(
        file: File,
        samples: ShortArray,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): File = withContext(Dispatchers.IO) {
        val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { buf.putShort(it) }
        writeWavBytes(file, buf.array(), sampleRate, 1)
        file
    }

    private fun writeWavBytes(
        file: File,
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int
    ) {
        val byteRate = sampleRate * channels * 2
        val totalDataLen = pcmData.size + 36
        FileOutputStream(file).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(totalDataLen)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16) // PCM chunk size
                putShort(1) // AudioFormat = 1 (PCM)
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort((channels * 2).toShort())
                putShort(16) // BitsPerSample
                put("data".toByteArray())
                putInt(pcmData.size)
            }
            out.write(header.array())
            out.write(pcmData)
        }
    }

    suspend fun exportM4aFromSamples(
        file: File,
        samples: ShortArray,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): File = withContext(Dispatchers.IO) {
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val encoder = MediaCodec.createEncoderByType(mime)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()

        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false

        val pcmBytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            samples.forEach { putShort(it) }
        }.array()

        var offset = 0
        var inputDone = false
        var outputDone = false
        val info = MediaCodec.BufferInfo()

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = encoder.getInputBuffer(inIdx)!!
                        buf.clear()
                        if (offset >= pcmBytes.size) {
                            encoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val chunkSize = min(buf.capacity(), pcmBytes.size - offset)
                            buf.put(pcmBytes, offset, chunkSize)
                            val ptsUs = (offset / 2L) * 1_000_000L / sampleRate
                            encoder.queueInputBuffer(inIdx, 0, chunkSize, ptsUs, 0)
                            offset += chunkSize
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { encoder.stop() }
            encoder.release()
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            muxer.release()
        }
        file
    }

    /**
     * Real polyphonic DSP synthesizer rendering Gemini's structured music score
     * (BPM, chord MIDI notes, melody MIDI notes, drum pattern) into playable PCM audio!
     */
    suspend fun synthesizeScoreToPcm(
        bpm: Int,
        chordMidis: List<List<Int>>,
        melodyMidis: List<Int>,
        includeDrums: Boolean,
        bars: Int = 4
    ): DecodedAudio = withContext(Dispatchers.Default) {
        val safeBpm = bpm.coerceIn(60, 180)
        val sampleRate = DEFAULT_SAMPLE_RATE
        val beatSec = 60.0 / safeBpm
        val totalBeats = bars * 4
        val totalSamples = (totalBeats * beatSec * sampleRate).roundToInt()
        val mix = DoubleArray(totalSamples)

        fun midiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

        // 1. Warm pad chords per bar
        val barSamples = (4 * beatSec * sampleRate).roundToInt()
        for (bar in 0 until bars) {
            val chord = chordMidis.getOrNull(bar % chordMidis.size.coerceAtLeast(1)) ?: listOf(60, 64, 67)
            val start = bar * barSamples
            val end = min(totalSamples, start + barSamples)
            for (i in start until end) {
                val t = (i - start) / sampleRate.toDouble()
                val dur = (end - start) / sampleRate.toDouble()
                val env = min(1.0, t / 0.08) * min(1.0, (dur - t) / 0.12)
                var sum = 0.0
                for (note in chord) {
                    val f = midiToFreq(note)
                    sum += 0.14 * sin(2 * PI * f * t) + 0.05 * sin(2 * PI * f * 2 * t)
                }
                // Warm sub-bass root
                val bassFreq = midiToFreq((chord.firstOrNull() ?: 60) - 24)
                sum += 0.22 * sin(2 * PI * bassFreq * t)
                mix[i] += sum * env
            }
        }

        // 2. Pluck / Synth lead melody (8th notes)
        if (melodyMidis.isNotEmpty()) {
            val stepSec = beatSec / 2.0
            val stepSamples = (stepSec * sampleRate).roundToInt()
            val totalSteps = totalBeats * 2
            for (step in 0 until totalSteps) {
                val midi = melodyMidis[step % melodyMidis.size]
                if (midi <= 0) continue
                val start = step * stepSamples
                val end = min(totalSamples, start + (stepSamples * 1.4).roundToInt())
                val f = midiToFreq(midi)
                for (i in start until end) {
                    val t = (i - start) / sampleRate.toDouble()
                    val env = min(1.0, t / 0.01) * exp(-t * 4.5)
                    val tone = sin(2 * PI * f * t) + 0.35 * sin(2 * PI * f * 2 * t) + 0.15 * sin(2 * PI * f * 3 * t)
                    mix[i] += 0.26 * tone * env
                }
            }
        }

        // 3. Kick & Snare/Hat drums
        if (includeDrums) {
            val eighthSamples = ((beatSec / 2.0) * sampleRate).roundToInt()
            for (step in 0 until totalBeats * 2) {
                val start = step * eighthSamples
                val isKick = step % 4 == 0
                val isSnare = step % 4 == 2
                if (isKick) {
                    val len = min(totalSamples - start, (0.18 * sampleRate).roundToInt())
                    for (j in 0 until len) {
                        val t = j / sampleRate.toDouble()
                        val freq = 135.0 * exp(-t * 18.0) + 42.0
                        val env = exp(-t * 12.0)
                        mix[start + j] += 0.45 * sin(2 * PI * freq * t) * env
                    }
                } else if (isSnare) {
                    val len = min(totalSamples - start, (0.14 * sampleRate).roundToInt())
                    for (j in 0 until len) {
                        val t = j / sampleRate.toDouble()
                        val env = exp(-t * 22.0)
                        val noise = ((j * 1103515245 + 12345) and 0x7FFF) / 16384.0 - 1.0
                        mix[start + j] += (0.22 * noise + 0.15 * sin(2 * PI * 190.0 * t)) * env
                    }
                } else {
                    // Crisp hi-hat
                    val len = min(totalSamples - start, (0.045 * sampleRate).roundToInt())
                    for (j in 0 until len) {
                        val t = j / sampleRate.toDouble()
                        val env = exp(-t * 65.0)
                        val noise = ((j * 1664525 + 1013904223) and 0x7FFF) / 16384.0 - 1.0
                        mix[start + j] += 0.08 * noise * env
                    }
                }
            }
        }

        val out = ShortArray(totalSamples)
        for (i in mix.indices) {
            val clamped = mix[i].coerceIn(-0.95, 0.95)
            out[i] = (clamped * 32767.0).roundToInt().toShort()
        }
        DecodedAudio(out, sampleRate)
    }
}
