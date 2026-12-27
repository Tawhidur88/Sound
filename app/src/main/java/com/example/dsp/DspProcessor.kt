package com.example.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * High-precision Float32 stereo DSP processing chain replicating the core JamesDSP architecture:
 * Pre-Gain -> 15-Band Biquad EQ -> Dynamic Bass Boost -> Analog Tube Simulator ->
 * Dynamic Range Compander -> Stereo Width & BS2B Crossfeed -> Schroeder Stereo Reverb ->
 * Brickwall Output Limiter + 256-pt Radix-2 FFT telemetry analyzer.
 */
class DspProcessor(initialSampleRate: Int = 48000) {

    @Volatile
    private var sampleRate: Int = initialSampleRate.coerceIn(16000, 96000)

    @Volatile
    private var params: DspParameters = DspParameters()

    private val eqFilters = Array(15) { StereoBiquad() }
    private val bassShelf = StereoBiquad()
    private val crossfeedLpf = StereoBiquad()

    // Crossfeed micro-delay (~0.25ms head shadowing ITD)
    private var crossDelaySamples = 12
    private val crossDelayL = FloatArray(128)
    private val crossDelayR = FloatArray(128)
    private var crossDelayIdx = 0

    // Compander RMS envelope follower state
    private var compEnvelope = 0f

    // Limiter gain-smoothing state
    private var limiterGain = 1f
    @Volatile var lastGainReductionDb: Float = 0f
        private set

    // Stereo Schroeder reverb (4 parallel combs + 2 series all-passes per channel)
    private val combDelaysL = intArrayOf(1557, 1617, 1491, 1422)
    private val combDelaysR = intArrayOf(1580, 1640, 1514, 1445)
    private val combBuffersL = Array(4) { FloatArray(combDelaysL[it] * 2) }
    private val combBuffersR = Array(4) { FloatArray(combDelaysR[it] * 2) }
    private val combIdxL = IntArray(4)
    private val combIdxR = IntArray(4)
    private val combFilterL = FloatArray(4)
    private val combFilterR = FloatArray(4)

    private val allPassDelaysL = intArrayOf(225, 556)
    private val allPassDelaysR = intArrayOf(248, 579)
    private val allPassBuffersL = Array(2) { FloatArray(allPassDelaysL[it] * 2) }
    private val allPassBuffersR = Array(2) { FloatArray(allPassDelaysR[it] * 2) }
    private val allPassIdxL = IntArray(2)
    private val allPassIdxR = IntArray(2)

    // Metering & FFT buffers (256-point Radix-2 Cooley-Tukey)
    private val fftSize = 256
    private val fftReal = DoubleArray(fftSize)
    private val fftImag = DoubleArray(fftSize)
    private val fftWindow = DoubleArray(fftSize) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))
    }
    private val fftRing = FloatArray(fftSize)
    private var fftWritePos = 0
    private val spectrumSmooth = FloatArray(32)

    @Volatile var leftRmsDb: Float = -60f
        private set
    @Volatile var rightRmsDb: Float = -60f
        private set
    @Volatile var leftPeakDb: Float = -60f
        private set
    @Volatile var rightPeakDb: Float = -60f
        private set
    @Volatile var spectrumSnapshot: List<Float> = List(32) { 0f }
        private set

    private var peakHoldL = 0f
    private var peakHoldR = 0f

    init {
        reconfigureFilters(params, sampleRate)
    }

    fun updateParameters(newParams: DspParameters) {
        val old = params
        params = newParams
        if (old.eqBandsDb != newParams.eqBandsDb ||
            old.eqQFactor != newParams.eqQFactor ||
            old.bassFreqHz != newParams.bassFreqHz ||
            old.bassGainDb != newParams.bassGainDb ||
            old.bassQ != newParams.bassQ ||
            old.crossfeedCutoffHz != newParams.crossfeedCutoffHz
        ) {
            reconfigureFilters(newParams, sampleRate)
        }
    }

    fun updateSampleRate(newSampleRate: Int) {
        val clamped = newSampleRate.coerceIn(16000, 96000)
        if (clamped != sampleRate) {
            sampleRate = clamped
            reconfigureFilters(params, clamped)
        }
    }

    private fun reconfigureFilters(p: DspParameters, sr: Int) {
        for (i in eqFilters.indices) {
            eqFilters[i].setPeakingEq(
                freqHz = EQ_FREQUENCIES_HZ[i],
                sampleRate = sr,
                q = p.eqQFactor,
                gainDb = p.eqBandsDb.getOrElse(i) { 0f }
            )
        }
        bassShelf.setLowShelf(p.bassFreqHz, sr, p.bassQ, p.bassGainDb)
        crossfeedLpf.setLowPass(p.crossfeedCutoffHz, sr, 0.707f)
        crossDelaySamples = ((sr * 0.00026f).toInt()).coerceIn(4, 120)
    }

    fun resetState() {
        eqFilters.forEach { it.reset() }
        bassShelf.reset()
        crossfeedLpf.reset()
        crossDelayL.fill(0f)
        crossDelayR.fill(0f)
        compEnvelope = 0f
        limiterGain = 1f
        lastGainReductionDb = 0f
        combBuffersL.forEach { it.fill(0f) }
        combBuffersR.forEach { it.fill(0f) }
        allPassBuffersL.forEach { it.fill(0f) }
        allPassBuffersR.forEach { it.fill(0f) }
        combFilterL.fill(0f)
        combFilterR.fill(0f)
        peakHoldL = 0f
        peakHoldR = 0f
        spectrumSmooth.fill(0f)
    }

    /**
     * Processes interleaved stereo Float32 buffer in-place and updates live metering + FFT telemetry.
     */
    fun processStereoInPlace(buffer: FloatArray, frameCount: Int) {
        val p = params
        val sr = sampleRate.toFloat()

        val preGain = if (p.masterEnabled && p.eqEnabled) dbToLinear(p.preGainDb) else 1f
        val outGain = if (p.masterEnabled) dbToLinear(p.outputGainDb) else 1f
        val crossFeedLin = dbToLinear(p.crossfeedLevelDb)

        // Compander coefficients
        val compAttackCoeff = exp(-1f / (sr * (p.compAttackMs.coerceAtLeast(0.5f) / 1000f)))
        val compReleaseCoeff = exp(-1f / (sr * (p.compReleaseMs.coerceAtLeast(5f) / 1000f)))
        val compMakeupLin = dbToLinear(p.compMakeupDb)

        // Limiter coefficients
        val limThreshLin = dbToLinear(p.limiterThresholdDb)
        val limReleaseCoeff = exp(-1f / (sr * (p.limiterReleaseMs.coerceAtLeast(5f) / 1000f)))
        var maxGrThisBlock = 0f

        var sumSqL = 0.0
        var sumSqR = 0.0
        var blockPeakL = 0f
        var blockPeakR = 0f

        val tubeDriveAmt = 1f + p.tubeDrive * 5.2f
        val tubeBias = p.tubeWarmth * 0.14f
        val tubeNorm = 1f / tanh(tubeDriveAmt.toDouble()).toFloat().coerceAtLeast(0.1f)

        val reverbDecay = p.reverbProfile.decay
        val reverbDamp = p.reverbProfile.damping
        val reverbWet = p.reverbMix
        val reverbDry = 1f - reverbWet * 0.35f

        for (i in 0 until frameCount) {
            var l = buffer[i * 2]
            var r = buffer[i * 2 + 1]

            if (p.masterEnabled) {
                // 1. Pre-gain + 15-band Biquad EQ
                if (p.eqEnabled) {
                    l *= preGain
                    r *= preGain
                    for (b in 0 until 15) {
                        l = eqFilters[b].processLeft(l)
                        r = eqFilters[b].processRight(r)
                    }
                }

                // 2. Dynamic Bass Boost (low-shelf + subtle sub harmonic presence)
                if (p.bassEnabled && p.bassGainDb > 0.05f) {
                    l = bassShelf.processLeft(l)
                    r = bassShelf.processRight(r)
                }

                // 3. Analog Tube / Valve Simulator (asymmetric soft saturation + 2nd harmonic warmth)
                if (p.tubeEnabled && p.tubeDrive > 0.01f) {
                    val wl = tanh((l * tubeDriveAmt + tubeBias).toDouble()).toFloat() - tanh(tubeBias.toDouble()).toFloat()
                    val wr = tanh((r * tubeDriveAmt + tubeBias).toDouble()).toFloat() - tanh(tubeBias.toDouble()).toFloat()
                    l = wl * tubeNorm * 0.92f + l * (1f - p.tubeDrive * 0.65f) * 0.25f
                    r = wr * tubeNorm * 0.92f + r * (1f - p.tubeDrive * 0.65f) * 0.25f
                }

                // 4. Dynamic Range Compander
                if (p.companderEnabled) {
                    val detector = max(abs(l), abs(r))
                    compEnvelope = if (detector > compEnvelope) {
                        compAttackCoeff * compEnvelope + (1f - compAttackCoeff) * detector
                    } else {
                        compReleaseCoeff * compEnvelope + (1f - compReleaseCoeff) * detector
                    }
                    val envDb = linearToDb(compEnvelope)
                    val gainDb = if (envDb > p.compThresholdDb) {
                        val over = envDb - p.compThresholdDb
                        over * (1f / p.compRatio - 1f)
                    } else {
                        0f
                    }
                    val compLin = dbToLinear(gainDb) * compMakeupLin
                    l *= compLin
                    r *= compLin
                }

                // 5. Stereo Width (Mid/Side matrix) & BS2B Crossfeed
                if (p.stageEnabled) {
                    val mid = (l + r) * 0.5f
                    val side = (l - r) * 0.5f * p.stereoWidth
                    l = mid + side
                    r = mid - side

                    if (p.crossfeedEnabled) {
                        val cfL = crossfeedLpf.processLeft(l) * crossFeedLin
                        val cfR = crossfeedLpf.processRight(r) * crossFeedLin
                        crossDelayL[crossDelayIdx] = cfL
                        crossDelayR[crossDelayIdx] = cfR
                        val readIdx = (crossDelayIdx - crossDelaySamples + crossDelayL.size) % crossDelayL.size
                        l += crossDelayR[readIdx]
                        r += crossDelayL[readIdx]
                        crossDelayIdx = (crossDelayIdx + 1) % crossDelayL.size
                    }
                }

                // 6. Stereo Schroeder Reverb / Room Convolver
                if (p.reverbEnabled && reverbWet > 0.01f) {
                    val monoIn = (l + r) * 0.22f
                    var outL = 0f
                    var outR = 0f

                    for (c in 0 until 4) {
                        val bufL = combBuffersL[c]
                        val idxL = combIdxL[c]
                        val dL = bufL[idxL]
                        combFilterL[c] = dL * (1f - reverbDamp) + combFilterL[c] * reverbDamp
                        bufL[idxL] = monoIn + combFilterL[c] * reverbDecay
                        combIdxL[c] = (idxL + 1) % combDelaysL[c]
                        outL += dL

                        val bufR = combBuffersR[c]
                        val idxR = combIdxR[c]
                        val dR = bufR[idxR]
                        combFilterR[c] = dR * (1f - reverbDamp) + combFilterR[c] * reverbDamp
                        bufR[idxR] = monoIn + combFilterR[c] * reverbDecay
                        combIdxR[c] = (idxR + 1) % combDelaysR[c]
                        outR += dR
                    }

                    for (a in 0 until 2) {
                        val bufL = allPassBuffersL[a]
                        val idxL = allPassIdxL[a]
                        val dL = bufL[idxL]
                        bufL[idxL] = outL + dL * 0.5f
                        outL = dL - outL
                        allPassIdxL[a] = (idxL + 1) % allPassDelaysL[a]

                        val bufR = allPassBuffersR[a]
                        val idxR = allPassIdxR[a]
                        val dR = bufR[idxR]
                        bufR[idxR] = outR + dR * 0.5f
                        outR = dR - outR
                        allPassIdxR[a] = (idxR + 1) % allPassDelaysR[a]
                    }

                    l = l * reverbDry + outL * reverbWet * 0.25f
                    r = r * reverbDry + outR * reverbWet * 0.25f
                }

                // 7. Master Output Gain
                l *= outGain
                r *= outGain

                // 8. Brickwall Output Limiter
                if (p.limiterEnabled) {
                    val peak = max(abs(l), abs(r))
                    val targetGain = if (peak > limThreshLin && peak > 1e-6f) {
                        limThreshLin / peak
                    } else {
                        1f
                    }
                    limiterGain = if (targetGain < limiterGain) {
                        targetGain // Instant brickwall attack
                    } else {
                        limReleaseCoeff * limiterGain + (1f - limReleaseCoeff) * 1f
                    }
                    l *= limiterGain
                    r *= limiterGain
                    val grDb = -linearToDb(limiterGain).coerceAtMost(0f)
                    if (grDb > maxGrThisBlock) maxGrThisBlock = grDb
                } else {
                    limiterGain = 1f
                }
            }

            // Hard safety clamp against NaN / DAC overflow
            l = if (l.isFinite()) l.coerceIn(-1f, 1f) else 0f
            r = if (r.isFinite()) r.coerceIn(-1f, 1f) else 0f
            buffer[i * 2] = l
            buffer[i * 2 + 1] = r

            // Metering accumulation
            sumSqL += (l * l).toDouble()
            sumSqR += (r * r).toDouble()
            val al = abs(l)
            val ar = abs(r)
            if (al > blockPeakL) blockPeakL = al
            if (ar > blockPeakR) blockPeakR = ar

            // Feed mono mix into FFT ring buffer
            fftRing[fftWritePos] = (l + r) * 0.5f
            fftWritePos = (fftWritePos + 1) % fftSize
        }

        if (frameCount > 0) {
            val rmsL = sqrt(sumSqL / frameCount).toFloat()
            val rmsR = sqrt(sumSqR / frameCount).toFloat()
            leftRmsDb = linearToDb(rmsL).coerceIn(-60f, 0f)
            rightRmsDb = linearToDb(rmsR).coerceIn(-60f, 0f)
            peakHoldL = max(blockPeakL, peakHoldL * 0.88f)
            peakHoldR = max(blockPeakR, peakHoldR * 0.88f)
            leftPeakDb = linearToDb(peakHoldL).coerceIn(-60f, 0f)
            rightPeakDb = linearToDb(peakHoldR).coerceIn(-60f, 0f)
            lastGainReductionDb = maxGrThisBlock.coerceIn(0f, 24f)

            computeSpectrum()
        }
    }

    private fun computeSpectrum() {
        for (i in 0 until fftSize) {
            val idx = (fftWritePos + i) % fftSize
            fftReal[i] = fftRing[idx].toDouble() * fftWindow[i]
            fftImag[i] = 0.0
        }
        fftInPlace(fftReal, fftImag)

        val bins = fftSize / 2
        val minLog = ln(1.0)
        val maxLog = ln(bins.toDouble())
        val updated = MutableList(32) { 0f }

        for (b in 0 until 32) {
            val startF = exp(minLog + (maxLog - minLog) * b / 32.0).toInt().coerceIn(1, bins - 1)
            val endF = exp(minLog + (maxLog - minLog) * (b + 1) / 32.0).toInt().coerceIn(startF + 1, bins)
            var magSum = 0.0
            for (k in startF until endF) {
                val m = sqrt(fftReal[k] * fftReal[k] + fftImag[k] * fftImag[k]) / (fftSize * 0.5)
                if (m > magSum) magSum = m
            }
            val db = if (magSum <= 1e-6) -65.0 else 20.0 * kotlin.math.log10(magSum)
            val norm = ((db + 60.0) / 56.0).toFloat().coerceIn(0f, 1f)
            spectrumSmooth[b] = max(norm, spectrumSmooth[b] * 0.78f)
            updated[b] = spectrumSmooth[b]
        }
        spectrumSnapshot = updated
    }

    /**
     * Iterative Radix-2 Cooley-Tukey FFT.
     */
    private fun fftInPlace(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenR = cos(ang)
            val wLenI = sin(ang)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until len / 2) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + len / 2] * wR - imag[i + k + len / 2] * wI
                    val vI = real[i + k + len / 2] * wI + imag[i + k + len / 2] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + len / 2] = uR - vR
                    imag[i + k + len / 2] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }
}
