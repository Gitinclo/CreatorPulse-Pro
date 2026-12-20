package com.example.audio

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class LoudnessMasterReport(
    val inputLufs: Double,
    val outputLufs: Double,
    val appliedGainDb: Double,
    val peakAfterLimitDbtp: Double,
    val durationSeconds: Double,
    val sampleRateHz: Int,
    val channels: Int
)

/**
 * Two-pass ITU-R BS.1770 K-weighted integrated loudness meter, normalizer (-14.0 LUFS),
 * BGM ducking mixer, and -1.0 dBTP true-peak limiter for 48 kHz 16-bit PCM/WAV audio.
 */
object LoudnessMasterDsp {

    const val TARGET_LUFS = -14.0
    const val TRUE_PEAK_CEILING_DB = -1.0
    val TRUE_PEAK_CEILING_LINEAR = 10.0.pow(TRUE_PEAK_CEILING_DB / 20.0) // ~0.89125

    // ITU-R BS.1770-4 48 kHz Stage 1 (High-shelf pre-filter) & Stage 2 (RLB high-pass) coefficients
    private class KWeightingFilter {
        // Stage 1: +4 dB high-shelf at ~1681 Hz (fs = 48 kHz)
        private val b0s1 = 1.53512485958697
        private val b1s1 = -2.69169618940638
        private val b2s1 = 1.19839281085285
        private val a1s1 = -1.69065929318241
        private val a2s1 = 0.73248077421585

        // Stage 2: RLB high-pass at ~38 Hz (fs = 48 kHz)
        private val b0s2 = 1.0
        private val b1s2 = -2.0
        private val b2s2 = 1.0
        private val a1s2 = -1.99004745483398
        private val a2s2 = 0.99007225036621

        private var x1s1 = 0.0
        private var x2s1 = 0.0
        private var y1s1 = 0.0
        private var y2s1 = 0.0

        private var x1s2 = 0.0
        private var x2s2 = 0.0
        private var y1s2 = 0.0
        private var y2s2 = 0.0

        fun process(x: Double): Double {
            val y1 = b0s1 * x + b1s1 * x1s1 + b2s1 * x2s1 - a1s1 * y1s1 - a2s1 * y2s1
            x2s1 = x1s1
            x1s1 = x
            y2s1 = y1s1
            y1s1 = y1

            val y2 = b0s2 * y1 + b1s2 * x1s2 + b2s2 * x2s2 - a1s2 * y1s2 - a2s2 * y2s2
            x2s2 = x1s2
            x1s2 = y1
            y2s2 = y1s2
            y1s2 = y2
            return y2
        }
    }

    /**
     * Computes ITU-R BS.1770 gated integrated loudness in LUFS for interleaved 16-bit PCM.
     */
    fun measureIntegratedLufs(samples: ShortArray, channels: Int, sampleRateHz: Int): Double {
        if (samples.isEmpty() || channels <= 0 || sampleRateHz <= 0) return -70.0
        val frameCount = samples.size / channels
        if (frameCount == 0) return -70.0

        val filters = Array(channels) { KWeightingFilter() }
        val blockFrames = (sampleRateHz * 0.4).roundToInt().coerceAtLeast(1) // 400 ms block
        val stepFrames = (sampleRateHz * 0.1).roundToInt().coerceAtLeast(1)  // 100 ms hop (75% overlap)

        val weightedEnergy = DoubleArray(frameCount)
        for (f in 0 until frameCount) {
            var frameSum = 0.0
            for (c in 0 until channels) {
                val sampleNorm = samples[f * channels + c] / 32768.0
                val kw = filters[c].process(sampleNorm)
                frameSum += kw * kw
            }
            weightedEnergy[f] = frameSum
        }

        val blockPowers = mutableListOf<Double>()
        var start = 0
        while (start + blockFrames <= frameCount) {
            var sum = 0.0
            for (i in start until start + blockFrames) {
                sum += weightedEnergy[i]
            }
            val meanPower = sum / blockFrames.toDouble()
            blockPowers += meanPower
            start += stepFrames
        }
        if (blockPowers.isEmpty()) {
            val meanPower = weightedEnergy.average()
            return if (meanPower <= 1e-12) -70.0 else (-0.691 + 10.0 * log10(meanPower)).coerceAtLeast(-70.0)
        }

        // Absolute gate: -70 LKFS
        val absThreshold = 10.0.pow((-70.0 + 0.691) / 10.0)
        val absGated = blockPowers.filter { it > absThreshold }
        if (absGated.isEmpty()) return -70.0

        val ungatedMean = absGated.average()
        val gammaA = -0.691 + 10.0 * log10(ungatedMean)
        val relThreshold = 10.0.pow((gammaA - 10.0 + 0.691) / 10.0)

        val relGated = absGated.filter { it > relThreshold }
        val finalMean = if (relGated.isNotEmpty()) relGated.average() else ungatedMean
        return (-0.691 + 10.0 * log10(finalMean.coerceAtLeast(1e-12))).coerceIn(-70.0, 0.0)
    }

    /**
     * Applies deterministic gain and -1.0 dBTP true-peak soft limiting in-place, returning peak dBTP.
     */
    fun applyGainAndPeakLimit(samples: ShortArray, gainDb: Double): Double {
        val gainLinear = 10.0.pow(gainDb / 20.0)
        var maxPeak = 0.0
        for (i in samples.indices) {
            val scaled = (samples[i] / 32768.0) * gainLinear
            val absVal = abs(scaled)
            val limited = if (absVal > TRUE_PEAK_CEILING_LINEAR) {
                val sign = if (scaled >= 0.0) 1.0 else -1.0
                val knee = TRUE_PEAK_CEILING_LINEAR * 0.92
                val excess = absVal - knee
                val compressed = knee + (TRUE_PEAK_CEILING_LINEAR - knee) * (1.0 - kotlin.math.exp(-excess / (TRUE_PEAK_CEILING_LINEAR - knee)))
                sign * min(TRUE_PEAK_CEILING_LINEAR, compressed)
            } else {
                scaled
            }
            maxPeak = max(maxPeak, abs(limited))
            samples[i] = (limited * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return if (maxPeak <= 1e-9) -90.0 else 20.0 * log10(maxPeak)
    }

    /**
     * Reads a 16-bit PCM WAV file, optionally mixes ducked synthetic ambient BGM bed under speech,
     * normalizes integrated loudness to -14.0 LUFS with -1.0 dBTP peak limiting, and writes 48 kHz stereo WAV.
     */
    fun masterWavToYouTubeSpec(
        inputWav: File,
        outputWav: File,
        addDuckedAmbientBed: Boolean = false
    ): LoudnessMasterReport {
        val parsed = readPcm16Wav(inputWav)
        var samples = parsed.samples
        var channels = parsed.channels
        var sampleRate = parsed.sampleRateHz

        // Resample to 48 kHz stereo if source differs (e.g. 24 kHz mono from TTS)
        if (sampleRate != 48_000 || channels != 2) {
            samples = convertTo48kStereo(samples, channels, sampleRate)
            sampleRate = 48_000
            channels = 2
        }

        if (addDuckedAmbientBed) {
            mixDuckedAmbientBed(samples, sampleRate)
        }

        val inputLufs = measureIntegratedLufs(samples, channels, sampleRate)
        val rawGainDb = if (inputLufs <= -65.0) 0.0 else (TARGET_LUFS - inputLufs).coerceIn(-24.0, 24.0)
        val peakDb = applyGainAndPeakLimit(samples, rawGainDb)
        val outputLufs = measureIntegratedLufs(samples, channels, sampleRate)

        writePcm16Wav(outputWav, samples, sampleRate, channels)
        val durationSec = samples.size.toDouble() / (sampleRate * channels).toDouble()

        return LoudnessMasterReport(
            inputLufs = (inputLufs * 10.0).roundToInt() / 10.0,
            outputLufs = (outputLufs * 10.0).roundToInt() / 10.0,
            appliedGainDb = (rawGainDb * 10.0).roundToInt() / 10.0,
            peakAfterLimitDbtp = (peakDb * 10.0).roundToInt() / 10.0,
            durationSeconds = (durationSec * 100.0).roundToInt() / 100.0,
            sampleRateHz = sampleRate,
            channels = channels
        )
    }

    /**
     * Synthesizes a subtle warm pad bed and sidechain-ducks it by -12 dB whenever narration RMS rises.
     */
    private fun mixDuckedAmbientBed(stereoSamples: ShortArray, sampleRate: Int) {
        val frames = stereoSamples.size / 2
        var envelope = 0.0
        val attack = 1.0 - kotlin.math.exp(-1.0 / (0.015 * sampleRate))
        val release = 1.0 - kotlin.math.exp(-1.0 / (0.25 * sampleRate))

        for (f in 0 until frames) {
            val l = stereoSamples[f * 2] / 32768.0
            val r = stereoSamples[f * 2 + 1] / 32768.0
            val level = max(abs(l), abs(r))
            envelope = if (level > envelope) {
                envelope + attack * (level - envelope)
            } else {
                envelope + release * (level - envelope)
            }
            val duckFactor = (1.0 - (envelope * 6.0)).coerceIn(0.20, 1.0)
            val t = f.toDouble() / sampleRate.toDouble()
            // Warm subtle chord (A2 + E3 + B3) at -28 dBFS nominal before ducking
            val pad = (kotlin.math.sin(2.0 * Math.PI * 110.0 * t) * 0.5 +
                kotlin.math.sin(2.0 * Math.PI * 164.81 * t) * 0.3 +
                kotlin.math.sin(2.0 * Math.PI * 246.94 * t) * 0.2) * 0.032 * duckFactor

            stereoSamples[f * 2] = ((l + pad) * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
            stereoSamples[f * 2 + 1] = ((r + pad) * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

    fun convertTo48kStereo(
        input: ShortArray,
        inChannels: Int,
        inSampleRate: Int
    ): ShortArray {
        val inFrames = input.size / inChannels.coerceAtLeast(1)
        if (inFrames == 0) return ShortArray(0)
        val ratio = 48_000.0 / inSampleRate.coerceAtLeast(8000).toDouble()
        val outFrames = (inFrames * ratio).roundToInt().coerceAtLeast(1)
        val out = ShortArray(outFrames * 2)

        for (f in 0 until outFrames) {
            val srcPos = f / ratio
            val idx0 = srcPos.toInt().coerceIn(0, inFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, inFrames - 1)
            val frac = srcPos - idx0

            val l0 = input[idx0 * inChannels].toDouble()
            val l1 = input[idx1 * inChannels].toDouble()
            val lSample = (l0 + (l1 - l0) * frac).roundToInt().coerceIn(-32768, 32767).toShort()

            val rSample = if (inChannels >= 2) {
                val r0 = input[idx0 * inChannels + 1].toDouble()
                val r1 = input[idx1 * inChannels + 1].toDouble()
                (r0 + (r1 - r0) * frac).roundToInt().coerceIn(-32768, 32767).toShort()
            } else {
                lSample
            }
            out[f * 2] = lSample
            out[f * 2 + 1] = rSample
        }
        return out
    }

    data class ParsedWav(val samples: ShortArray, val sampleRateHz: Int, val channels: Int)

    fun readPcm16Wav(file: File): ParsedWav {
        val bytes = file.readBytes()
        if (bytes.size < 44) {
            // Treat as raw 24 kHz mono PCM fallback if headerless
            return ParsedWav(bytesToShorts(bytes), 24_000, 1)
        }
        val header = String(bytes, 0, 4, Charsets.US_ASCII)
        if (header != "RIFF") {
            return ParsedWav(bytesToShorts(bytes), 24_000, 1)
        }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val channels = bb.getShort(22).toInt().coerceAtLeast(1)
        val sampleRate = bb.getInt(24).coerceAtLeast(8000)

        // Locate "data" chunk cleanly
        var offset = 12
        var dataStart = 44
        var dataLen = bytes.size - 44
        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(offset + 4).coerceAtLeast(0)
            if (chunkId == "data") {
                dataStart = offset + 8
                dataLen = min(chunkSize, bytes.size - dataStart)
                break
            }
            offset += 8 + chunkSize + (chunkSize and 1)
        }
        val pcmBytes = bytes.copyOfRange(dataStart, dataStart + dataLen)
        return ParsedWav(bytesToShorts(pcmBytes), sampleRate, channels)
    }

    fun writePcm16Wav(file: File, samples: ShortArray, sampleRateHz: Int, channels: Int) {
        file.parentFile?.mkdirs()
        val dataBytes = samples.size * 2
        val byteRate = sampleRateHz * channels * 2
        val blockAlign = channels * 2

        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0L)
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataBytes)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM fmt chunk size
                putShort(1.toShort()) // AudioFormat = 1 (PCM)
                putShort(channels.toShort())
                putInt(sampleRateHz)
                putInt(byteRate)
                putShort(blockAlign.toShort())
                putShort(16.toShort()) // BitsPerSample
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataBytes)
            }.array()
            raf.write(header)

            val pcmBuffer = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) pcmBuffer.putShort(s)
            raf.write(pcmBuffer.array())
        }
    }

    private fun bytesToShorts(bytes: ByteArray): ShortArray {
        val count = bytes.size / 2
        val out = ShortArray(count)
        ByteBuffer.wrap(bytes, 0, count * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(out)
        return out
    }
}

/**
 * Real-time Media3 AudioProcessor enforcing linear gain and -1.0 dBTP peak ceiling during Transformer export.
 */
@UnstableApi
class PeakLimiterAndGainAudioProcessor(
    private val gainDb: Double = 0.0
) : BaseAudioProcessor() {

    private val gainLinear = 10.0.pow(gainDb / 20.0)
    private val ceiling = LoudnessMasterDsp.TRUE_PEAK_CEILING_LINEAR

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        output.order(ByteOrder.LITTLE_ENDIAN)
        val readBuf = inputBuffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)

        while (readBuf.remaining() >= 2) {
            val s = readBuf.short / 32768.0
            val limited = (s * gainLinear).coerceIn(-ceiling, ceiling)
            output.putShort((limited * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }
}
