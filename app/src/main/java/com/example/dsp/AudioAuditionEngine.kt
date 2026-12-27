package com.example.dsp

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Process
import android.provider.OpenableColumns
import android.util.Log
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time stereo Float32 AudioTrack playback engine running [DspProcessor] on either:
 * 1. Built-in studio reference generators (Warm Chord, Pink Noise, Log Sweep, Studio Pulse)
 * 2. User-picked local audio files via zero-permission SAF (`OpenDocument`) decoded with MediaCodec.
 */
class AudioAuditionEngine(
    private val context: Context,
    private val processor: DspProcessor
) {
    private val tag = "AudioAuditionEngine"

    @Volatile var isPlaying: Boolean = false
        private set

    @Volatile var currentSource: AuditionSource = AuditionSource.WARM_CHORD
        private set

    @Volatile var loadedFileName: String? = null
        private set

    @Volatile private var selectedFileUri: Uri? = null
    @Volatile private var targetSampleRate: Int = 48000
    @Volatile private var targetBufferFrames: Int = 512

    private var workerThread: Thread? = null

    fun setSource(source: AuditionSource) {
        currentSource = source
    }

    fun setLocalAudioUri(uri: Uri): String? {
        selectedFileUri = uri
        val name = queryDisplayName(uri) ?: "Selected Audio"
        loadedFileName = name
        currentSource = AuditionSource.LOCAL_FILE
        return name
    }

    fun updateAudioConfig(sampleRate: Int, bufferFrames: Int) {
        val changed = sampleRate != targetSampleRate || bufferFrames != targetBufferFrames
        targetSampleRate = sampleRate
        targetBufferFrames = bufferFrames
        processor.updateSampleRate(sampleRate)
        if (changed && isPlaying) {
            stop()
            start()
        }
    }

    fun start() {
        if (isPlaying) return
        isPlaying = true
        val sr = targetSampleRate
        val bufFrames = targetBufferFrames
        val source = currentSource
        val fileUri = selectedFileUri

        workerThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            runPlaybackLoop(sr, bufFrames, source, fileUri)
        }, "JamesDSP-Audition").apply { start() }
    }

    fun stop() {
        isPlaying = false
        val t = workerThread
        workerThread = null
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(350) }
        }
        processor.resetState()
    }

    private fun runPlaybackLoop(
        sampleRate: Int,
        bufferFrames: Int,
        source: AuditionSource,
        fileUri: Uri?
    ) {
        processor.updateSampleRate(sampleRate)
        if (source == AuditionSource.LOCAL_FILE && fileUri != null) {
            runDecodedFileLoop(fileUri, bufferFrames)
            return
        }

        val track = createFloatAudioTrack(sampleRate, bufferFrames) ?: run {
            isPlaying = false
            return
        }

        val interleaved = FloatArray(bufferFrames * 2)
        // Pink noise Paul Kellet filter state
        var b0 = 0f; var b1 = 0f; var b2 = 0f; var b3 = 0f; var b4 = 0f; var b5 = 0f; var b6 = 0f
        var sampleIndex = 0L
        val rng = Random(42)

        try {
            track.play()
            while (isPlaying) {
                val activeSrc = currentSource
                if (activeSrc == AuditionSource.LOCAL_FILE && selectedFileUri != null) {
                    track.stop()
                    track.release()
                    runDecodedFileLoop(selectedFileUri!!, bufferFrames)
                    return
                }

                when (activeSrc) {
                    AuditionSource.PINK_NOISE -> {
                        for (i in 0 until bufferFrames) {
                            val whiteL = rng.nextFloat() * 2f - 1f
                            b0 = 0.99886f * b0 + whiteL * 0.0555179f
                            b1 = 0.99332f * b1 + whiteL * 0.0750759f
                            b2 = 0.96900f * b2 + whiteL * 0.1538520f
                            b3 = 0.86650f * b3 + whiteL * 0.3104856f
                            b4 = 0.55000f * b4 + whiteL * 0.5329522f
                            b5 = -0.7616f * b5 - whiteL * 0.0168980f
                            val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + whiteL * 0.5362f) * 0.06f
                            b6 = whiteL * 0.115926f
                            val pan = sin(2.0 * PI * sampleIndex / (sampleRate * 6.0)).toFloat() * 0.2f
                            interleaved[i * 2] = pink * (1f - pan)
                            interleaved[i * 2 + 1] = pink * (1f + pan)
                            sampleIndex++
                        }
                    }

                    AuditionSource.SINE_SWEEP -> {
                        val sweepPeriod = sampleRate * 5.0
                        for (i in 0 until bufferFrames) {
                            val norm = (sampleIndex % sweepPeriod.toLong()).toDouble() / sweepPeriod
                            val freq = 30.0 * (16000.0 / 30.0).pow(norm)
                            val phase = 2.0 * PI * freq * (sampleIndex.toDouble() / sampleRate)
                            val v = (sin(phase) * 0.28).toFloat()
                            interleaved[i * 2] = v
                            interleaved[i * 2 + 1] = v
                            sampleIndex++
                        }
                    }

                    AuditionSource.REFERENCE_PULSE -> {
                        val beatSamples = (sampleRate * 0.5).toLong() // 120 BPM
                        for (i in 0 until bufferFrames) {
                            val pos = sampleIndex % beatSamples
                            val tSec = pos.toDouble() / sampleRate
                            // Kick sub-thump
                            val kickEnv = exp(-tSec * 14.0)
                            val kickFreq = 52.0 + 95.0 * exp(-tSec * 28.0)
                            val kick = sin(2.0 * PI * kickFreq * tSec) * kickEnv * 0.42
                            // Crisp offbeat acoustic hat/transient
                            val hatEnv = exp(-((pos + beatSamples / 2) % beatSamples).toDouble() / sampleRate * 55.0)
                            val hat = (rng.nextFloat() * 2f - 1f) * hatEnv * 0.14
                            val l = (kick + hat * 0.9).toFloat()
                            val r = (kick + hat * 1.1).toFloat()
                            interleaved[i * 2] = l
                            interleaved[i * 2 + 1] = r
                            sampleIndex++
                        }
                    }

                    else -> {
                        // Warm Chord: rich stereo Rhodes-like Maj9 pad with subtle bass & air harmonics
                        val freqs = doubleArrayOf(55.0, 110.0, 164.81, 220.0, 277.18, 329.63, 493.88, 987.77)
                        val amps = doubleArrayOf(0.14, 0.12, 0.08, 0.09, 0.06, 0.07, 0.04, 0.025)
                        for (i in 0 until bufferFrames) {
                            val t = sampleIndex.toDouble() / sampleRate
                            val pulse = 0.72 + 0.28 * sin(2.0 * PI * 0.35 * t)
                            var l = 0.0
                            var r = 0.0
                            for (k in freqs.indices) {
                                val detune = (k - 3.5) * 0.35
                                val sL = sin(2.0 * PI * (freqs[k] + detune) * t) * amps[k]
                                val sR = sin(2.0 * PI * (freqs[k] - detune) * t) * amps[k]
                                if (k % 2 == 0) {
                                    l += sL * 1.05; r += sR * 0.92
                                } else {
                                    l += sL * 0.92; r += sR * 1.05
                                }
                            }
                            interleaved[i * 2] = (l * pulse).toFloat()
                            interleaved[i * 2 + 1] = (r * pulse).toFloat()
                            sampleIndex++
                        }
                    }
                }

                processor.processStereoInPlace(interleaved, bufferFrames)
                track.write(interleaved, 0, interleaved.size, AudioTrack.WRITE_BLOCKING)
            }
        } catch (t: Throwable) {
            Log.e(tag, "Audition loop failed", t)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
            isPlaying = false
        }
    }

    private fun runDecodedFileLoop(uri: Uri, bufferFrames: Int) {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var track: AudioTrack? = null
        try {
            extractor = MediaExtractor().apply { setDataSource(context, uri, null) }
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                isPlaying = false
                return
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            processor.updateSampleRate(sampleRate)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }
            track = createFloatAudioTrack(sampleRate, bufferFrames) ?: return
            track.play()

            val info = MediaCodec.BufferInfo()
            var sawInputEos = false
            var floatBuf = FloatArray(bufferFrames * 2)

            while (isPlaying) {
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            // Loop smoothly for continuous DSP A/B testing
                            extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                            val retry = extractor.readSampleData(inBuf, 0)
                            if (retry <= 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, retry, extractor.sampleTime, 0)
                                extractor.advance()
                            }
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
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortCount = info.size / 2
                        val frameCount = shortCount / channels
                        if (floatBuf.size < frameCount * 2) {
                            floatBuf = FloatArray(frameCount * 2)
                        }
                        for (f in 0 until frameCount) {
                            val sL = outBuf.short / 32768f
                            val sR = if (channels >= 2) outBuf.short / 32768f else sL
                            for (extra in 2 until channels) outBuf.short
                            floatBuf[f * 2] = sL
                            floatBuf[f * 2 + 1] = sR
                        }
                        processor.processStereoInPlace(floatBuf, frameCount)
                        track.write(floatBuf, 0, frameCount * 2, AudioTrack.WRITE_BLOCKING)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } catch (t: Throwable) {
            Log.e(tag, "Local file DSP playback failed", t)
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
            isPlaying = false
        }
    }

    private fun createFloatAudioTrack(sampleRate: Int, bufferFrames: Int): AudioTrack? {
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(bufferFrames * 2 * 4)
        val bufferBytes = maxOf(minBytes, bufferFrames * 2 * 4 * 2)

        return runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.onFailure {
            Log.e(tag, "Unable to construct float AudioTrack", it)
        }.getOrNull()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
