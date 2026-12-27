package com.example.dsp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Bridges DSP parameters to Android's native hardware-accelerated audio effect framework:
 * - API 28+: Uses [DynamicsProcessing] with 15-band Pre-EQ, Multi-Band Compressor, and Limiter
 * - API 24-27 / fallback: Uses [Equalizer], [BassBoost], and [Virtualizer]
 * Listens for media player session open/close broadcasts and attaches cleanly.
 */
class AudioSessionFxBridge(private val context: Context) {

    private val tag = "AudioSessionFxBridge"

    private data class SessionHandle(
        val dynamics: DynamicsProcessing? = null,
        val legacyEq: Equalizer? = null,
        val bassBoost: BassBoost? = null,
        val virtualizer: Virtualizer? = null
    ) {
        fun release() {
            runCatching { dynamics?.release() }
            runCatching { legacyEq?.release() }
            runCatching { bassBoost?.release() }
            runCatching { virtualizer?.release() }
        }
    }

    private val activeSessions = mutableMapOf<Int, SessionHandle>()
    private var latestParams: DspParameters = DspParameters()
    private var receiverRegistered = false

    @Volatile var statusText: String = "Standby"
        private set

    val attachedCount: Int
        get() = activeSessions.size

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR_BAD_VALUE)
            if (sessionId <= 0) return

            when (action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> attachToSession(sessionId)
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> detachSession(sessionId)
            }
        }
    }

    fun startListening() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                sessionReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
            statusText = if (activeSessions.isNotEmpty()) {
                "${activeSessions.size} session(s) active"
            } else {
                "Listening for audio sessions"
            }
        }.onFailure {
            Log.w(tag, "Unable to register session receiver", it)
            statusText = "Session listener unavailable"
        }
    }

    fun stopListening() {
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(sessionReceiver) }
            receiverRegistered = false
        }
        activeSessions.values.forEach { it.release() }
        activeSessions.clear()
        statusText = "Standby"
    }

    fun attachGlobalOutputSession(): Boolean {
        return attachToSession(0)
    }

    fun attachToSession(sessionId: Int): Boolean {
        if (activeSessions.containsKey(sessionId)) {
            applyParamsToHandle(activeSessions[sessionId]!!, latestParams)
            return true
        }
        val handle = createSessionHandle(sessionId)
        if (handle != null) {
            activeSessions[sessionId] = handle
            applyParamsToHandle(handle, latestParams)
            statusText = if (sessionId == 0) {
                "Global mix attached"
            } else {
                "${activeSessions.size} session(s) attached"
            }
            return true
        }
        statusText = if (sessionId == 0) {
            "Global mix restricted by OEM"
        } else {
            "Effect unsupported on session"
        }
        return false
    }

    fun detachSession(sessionId: Int) {
        activeSessions.remove(sessionId)?.release()
        statusText = if (activeSessions.isEmpty()) {
            if (receiverRegistered) "Listening for audio sessions" else "Standby"
        } else {
            "${activeSessions.size} session(s) attached"
        }
    }

    fun updateParameters(params: DspParameters) {
        latestParams = params
        activeSessions.values.forEach { handle ->
            applyParamsToHandle(handle, params)
        }
    }

    private fun createSessionHandle(sessionId: Int): SessionHandle? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dp = runCatching {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    true,
                    15,
                    true,
                    1,
                    false,
                    0,
                    true
                ).build()
                DynamicsProcessing(0, sessionId, config)
            }.onFailure {
                Log.w(tag, "DynamicsProcessing init failed on session $sessionId", it)
            }.getOrNull()

            if (dp != null) {
                return SessionHandle(dynamics = dp)
            }
        }

        // Legacy fallback for API 24-27 or restricted OEM HALs
        val eq = runCatching { Equalizer(0, sessionId) }.getOrNull()
        val bass = runCatching { BassBoost(0, sessionId) }.getOrNull()
        val virt = runCatching { Virtualizer(0, sessionId) }.getOrNull()
        return if (eq != null || bass != null || virt != null) {
            SessionHandle(legacyEq = eq, bassBoost = bass, virtualizer = virt)
        } else {
            null
        }
    }

    private fun applyParamsToHandle(handle: SessionHandle, p: DspParameters) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            handle.dynamics?.let { dp ->
                runCatching {
                    dp.enabled = p.masterEnabled
                    val totalGain = (if (p.eqEnabled) p.preGainDb else 0f) + p.outputGainDb
                    dp.setInputGainAllChannelsTo(totalGain.coerceIn(-18f, 12f))

                    // 15-band Pre-EQ + dynamic bass shelf approximation on bottom bands
                    val preEq = DynamicsProcessing.Eq(true, p.eqEnabled || p.bassEnabled, 15)
                    for (i in 0 until 15) {
                        val freq = EQ_FREQUENCIES_HZ[i]
                        var gain = if (p.eqEnabled) p.eqBandsDb.getOrElse(i) { 0f } else 0f
                        if (p.bassEnabled && freq <= p.bassFreqHz * 1.6f) {
                            val weight = (1f - (freq / (p.bassFreqHz * 1.8f))).coerceIn(0f, 1f)
                            gain += p.bassGainDb * weight
                        }
                        val cutoff = if (i < 14) {
                            kotlin.math.sqrt(EQ_FREQUENCIES_HZ[i] * EQ_FREQUENCIES_HZ[i + 1])
                        } else {
                            20000f
                        }
                        val band = DynamicsProcessing.EqBand(true, cutoff, gain.coerceIn(-15f, 15f))
                        preEq.setBand(i, band)
                    }
                    dp.setPreEqAllChannelsTo(preEq)

                    // Multi-band compressor mapped from Compander
                    val mbc = DynamicsProcessing.Mbc(true, p.companderEnabled, 1)
                    mbc.setBand(
                        0,
                        DynamicsProcessing.MbcBand(
                            p.companderEnabled,
                            20000f,
                            p.compAttackMs,
                            p.compReleaseMs,
                            p.compRatio,
                            p.compThresholdDb,
                            4f,
                            -90f,
                            0f,
                            0f,
                            p.compMakeupDb
                        )
                    )
                    dp.setMbcAllChannelsTo(mbc)

                    // Output brickwall limiter
                    val limiter = DynamicsProcessing.Limiter(
                        true,
                        p.limiterEnabled,
                        0,
                        1f,
                        p.limiterReleaseMs,
                        10f,
                        p.limiterThresholdDb,
                        0f
                    )
                    dp.setLimiterAllChannelsTo(limiter)
                }.onFailure {
                    Log.w(tag, "Failed to update DynamicsProcessing params", it)
                }
            }
        }

        handle.legacyEq?.let { eq ->
            runCatching {
                eq.enabled = p.masterEnabled && p.eqEnabled
                val range = eq.bandLevelRange
                val numBands = eq.numberOfBands.toInt()
                for (b in 0 until numBands) {
                    val centerHz = eq.getCenterFreq(b.toShort()) / 1000f
                    val nearestIdx = EQ_FREQUENCIES_HZ.indices.minByOrNull {
                        kotlin.math.abs(EQ_FREQUENCIES_HZ[it] - centerHz)
                    } ?: 0
                    val gainMb = (p.eqBandsDb.getOrElse(nearestIdx) { 0f } * 100f).toInt()
                    eq.setBandLevel(b.toShort(), gainMb.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
                }
            }
        }

        handle.bassBoost?.let { bb ->
            runCatching {
                bb.enabled = p.masterEnabled && p.bassEnabled
                if (bb.strengthSupported) {
                    val strength = ((p.bassGainDb / 12f) * 1000f).toInt().coerceIn(0, 1000)
                    bb.setStrength(strength.toShort())
                }
            }
        }

        handle.virtualizer?.let { vz ->
            runCatching {
                vz.enabled = p.masterEnabled && p.stageEnabled
                if (vz.strengthSupported) {
                    val strength = (((p.stereoWidth - 0.5f) / 1.5f) * 1000f).toInt().coerceIn(0, 1000)
                    vz.setStrength(strength.toShort())
                }
            }
        }
    }
}
