package com.example.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Stereo biquad filter implementing Robert Bristow-Johnson's Audio EQ Cookbook formulas.
 * Thread-safe coefficient updates via volatile coefficient swap for glitch-free audio thread tuning.
 */
class StereoBiquad {
    @Volatile private var b0 = 1.0
    @Volatile private var b1 = 0.0
    @Volatile private var b2 = 0.0
    @Volatile private var a1 = 0.0
    @Volatile private var a2 = 0.0

    // Direct Form II Transposed state per channel
    private var z1L = 0.0
    private var z2L = 0.0
    private var z1R = 0.0
    private var z2R = 0.0

    fun setPeakingEq(freqHz: Float, sampleRate: Int, q: Float, gainDb: Float) {
        if (kotlin.math.abs(gainDb) < 0.01f) {
            setBypass()
            return
        }
        val safeFreq = freqHz.toDouble().coerceIn(10.0, sampleRate * 0.47)
        val a = 10.0.pow(gainDb.toDouble() / 40.0)
        val omega = 2.0 * PI * safeFreq / sampleRate.toDouble()
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * q.toDouble().coerceIn(0.2, 8.0))

        val a0 = 1.0 + alpha / a
        b0 = (1.0 + alpha * a) / a0
        b1 = (-2.0 * cosW) / a0
        b2 = (1.0 - alpha * a) / a0
        a1 = (-2.0 * cosW) / a0
        a2 = (1.0 - alpha / a) / a0
    }

    fun setLowShelf(freqHz: Float, sampleRate: Int, q: Float, gainDb: Float) {
        if (kotlin.math.abs(gainDb) < 0.01f) {
            setBypass()
            return
        }
        val safeFreq = freqHz.toDouble().coerceIn(15.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb.toDouble() / 40.0)
        val omega = 2.0 * PI * safeFreq / sampleRate.toDouble()
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * q.toDouble().coerceIn(0.2, 4.0))
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
        b0 = (a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)) / a0
        b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)) / a0
        b2 = (a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)) / a0
        a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) / a0
        a2 = ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / a0
    }

    fun setLowPass(freqHz: Float, sampleRate: Int, q: Float = 0.707f) {
        val safeFreq = freqHz.toDouble().coerceIn(20.0, sampleRate * 0.45)
        val omega = 2.0 * PI * safeFreq / sampleRate.toDouble()
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * q.toDouble().coerceIn(0.2, 4.0))

        val a0 = 1.0 + alpha
        b0 = ((1.0 - cosW) * 0.5) / a0
        b1 = (1.0 - cosW) / a0
        b2 = ((1.0 - cosW) * 0.5) / a0
        a1 = (-2.0 * cosW) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun setBypass() {
        b0 = 1.0
        b1 = 0.0
        b2 = 0.0
        a1 = 0.0
        a2 = 0.0
    }

    fun reset() {
        z1L = 0.0
        z2L = 0.0
        z1R = 0.0
        z2R = 0.0
    }

    fun processLeft(input: Float): Float {
        val x = input.toDouble()
        val y = b0 * x + z1L
        z1L = b1 * x - a1 * y + z2L
        z2L = b2 * x - a2 * y
        return y.toFloat()
    }

    fun processRight(input: Float): Float {
        val x = input.toDouble()
        val y = b0 * x + z1R
        z1R = b1 * x - a1 * y + z2R
        z2R = b2 * x - a2 * y
        return y.toFloat()
    }

    /**
     * Exact analytical magnitude response in dB at [freqHz].
     */
    fun magnitudeDbAt(freqHz: Float, sampleRate: Int): Double {
        val omega = 2.0 * PI * freqHz.toDouble() / sampleRate.toDouble()
        val cos1 = cos(omega)
        val sin1 = sin(omega)
        val cos2 = cos(2.0 * omega)
        val sin2 = sin(2.0 * omega)

        val numRe = b0 + b1 * cos1 + b2 * cos2
        val numIm = -(b1 * sin1 + b2 * sin2)
        val denRe = 1.0 + a1 * cos1 + a2 * cos2
        val denIm = -(a1 * sin1 + a2 * sin2)

        val numMagSq = numRe * numRe + numIm * numIm
        val denMagSq = denRe * denRe + denIm * denIm
        val mag = sqrt((numMagSq / denMagSq).coerceAtLeast(1e-12))
        return 20.0 * kotlin.math.log10(mag)
    }

    companion object {
        /**
         * Computes the combined analytical frequency response curve of the active EQ + Bass Boost
         * chain in dB across a list of frequencies. Used by the interactive Canvas EQ graph.
         */
        fun computeCombinedResponseDb(
            params: DspParameters,
            frequenciesHz: FloatArray,
            sampleRate: Int = 48000
        ): FloatArray {
            if (!params.masterEnabled) {
                return FloatArray(frequenciesHz.size) { 0f }
            }
            val filters = mutableListOf<StereoBiquad>()
            if (params.eqEnabled) {
                for (i in EQ_FREQUENCIES_HZ.indices) {
                    val gain = params.eqBandsDb.getOrElse(i) { 0f }
                    if (kotlin.math.abs(gain) >= 0.05f) {
                        val bq = StereoBiquad()
                        bq.setPeakingEq(EQ_FREQUENCIES_HZ[i], sampleRate, params.eqQFactor, gain)
                        filters.add(bq)
                    }
                }
            }
            if (params.bassEnabled && params.bassGainDb > 0.05f) {
                val bass = StereoBiquad()
                bass.setLowShelf(params.bassFreqHz, sampleRate, params.bassQ, params.bassGainDb)
                filters.add(bass)
            }

            val baseOffset = if (params.eqEnabled) params.preGainDb else 0f
            return FloatArray(frequenciesHz.size) { idx ->
                var db = baseOffset.toDouble()
                val f = frequenciesHz[idx]
                for (filter in filters) {
                    db += filter.magnitudeDbAt(f, sampleRate)
                }
                db.toFloat()
            }
        }
    }
}
