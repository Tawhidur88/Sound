package com.example.dsp

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/**
 * Standard 15-band ISO third-octave center frequencies used by JamesDSP.
 */
val EQ_FREQUENCIES_HZ: FloatArray = floatArrayOf(
    25f, 40f, 63f, 100f, 160f,
    250f, 400f, 630f, 1000f, 1600f,
    2500f, 4000f, 6300f, 10000f, 16000f
)

val EQ_FREQUENCY_LABELS: List<String> = listOf(
    "25", "40", "63", "100", "160",
    "250", "400", "630", "1k", "1.6k",
    "2.5k", "4k", "6.3k", "10k", "16k"
)

enum class ReverbProfile(val displayName: String, val decay: Float, val damping: Float, val preDelayMs: Float) {
    STUDIO("Studio", 0.35f, 0.55f, 8f),
    SMALL_ROOM("Room", 0.48f, 0.48f, 12f),
    WARM_PLATE("Plate", 0.66f, 0.38f, 18f),
    CONCERT_HALL("Hall", 0.80f, 0.42f, 32f),
    OPEN_AIR("Open Air", 0.58f, 0.62f, 22f)
}

enum class AuditionSource(val label: String) {
    WARM_CHORD("Warm Chord"),
    PINK_NOISE("Pink Noise"),
    SINE_SWEEP("Log Sweep"),
    REFERENCE_PULSE("Studio Pulse"),
    LOCAL_FILE("Audio File")
}

enum class EngineMode(val label: String, val subtitle: String) {
    AUDITION("Local DSP Engine", "Float32 real-time processing for reference signals & local audio files"),
    SESSION_FX("Session Effects", "Android DynamicsProcessing attached to active media sessions"),
    ROOTLESS_CAPTURE("Rootless Capture", "Android 10+ AudioPlaybackCapture foreground service")
}

data class DspParameters(
    val masterEnabled: Boolean = true,

    // 15-band EQ (-12 dB .. +12 dB)
    val eqEnabled: Boolean = true,
    val preGainDb: Float = 0f,
    val eqBandsDb: List<Float> = List(15) { 0f },
    val eqQFactor: Float = 1.41f,

    // Dynamic Bass Boost
    val bassEnabled: Boolean = false,
    val bassGainDb: Float = 4.5f,
    val bassFreqHz: Float = 80f,
    val bassQ: Float = 0.85f,

    // Analog Tube / Valve Simulator
    val tubeEnabled: Boolean = false,
    val tubeDrive: Float = 0.28f,       // 0..1
    val tubeWarmth: Float = 0.45f,      // 2nd harmonic bias 0..1

    // Stereo Width & BS2B Crossfeed
    val stageEnabled: Boolean = false,
    val stereoWidth: Float = 1.15f,     // 0.0 (mono) .. 2.0 (wide)
    val crossfeedEnabled: Boolean = true,
    val crossfeedCutoffHz: Float = 700f,
    val crossfeedLevelDb: Float = -6.0f,

    // Dynamic Range Compander
    val companderEnabled: Boolean = false,
    val compThresholdDb: Float = -18f,
    val compRatio: Float = 2.5f,
    val compAttackMs: Float = 12f,
    val compReleaseMs: Float = 140f,
    val compMakeupDb: Float = 2.0f,

    // Acoustic Convolver / Reverb
    val reverbEnabled: Boolean = false,
    val reverbProfile: ReverbProfile = ReverbProfile.STUDIO,
    val reverbMix: Float = 0.18f,       // 0..0.85

    // Master Output & Brickwall Limiter
    val limiterEnabled: Boolean = true,
    val limiterThresholdDb: Float = -1.0f,
    val limiterReleaseMs: Float = 60f,
    val outputGainDb: Float = 0f,

    // AutoEQ metadata
    val autoEqName: String? = null
) {
    val activeEffectCount: Int
        get() = listOf(
            eqEnabled,
            bassEnabled,
            tubeEnabled,
            stageEnabled,
            companderEnabled,
            reverbEnabled,
            limiterEnabled
        ).count { it }

    fun toJsonString(presetName: String = "Current"): String {
        val obj = JSONObject()
        obj.put("name", presetName)
        obj.put("version", 1)
        obj.put("masterEnabled", masterEnabled)
        obj.put("eqEnabled", eqEnabled)
        obj.put("preGainDb", preGainDb.toDouble())
        obj.put("eqQFactor", eqQFactor.toDouble())
        val bands = JSONArray()
        eqBandsDb.forEach { bands.put(it.toDouble()) }
        obj.put("eqBandsDb", bands)
        obj.put("bassEnabled", bassEnabled)
        obj.put("bassGainDb", bassGainDb.toDouble())
        obj.put("bassFreqHz", bassFreqHz.toDouble())
        obj.put("bassQ", bassQ.toDouble())
        obj.put("tubeEnabled", tubeEnabled)
        obj.put("tubeDrive", tubeDrive.toDouble())
        obj.put("tubeWarmth", tubeWarmth.toDouble())
        obj.put("stageEnabled", stageEnabled)
        obj.put("stereoWidth", stereoWidth.toDouble())
        obj.put("crossfeedEnabled", crossfeedEnabled)
        obj.put("crossfeedCutoffHz", crossfeedCutoffHz.toDouble())
        obj.put("crossfeedLevelDb", crossfeedLevelDb.toDouble())
        obj.put("companderEnabled", companderEnabled)
        obj.put("compThresholdDb", compThresholdDb.toDouble())
        obj.put("compRatio", compRatio.toDouble())
        obj.put("compAttackMs", compAttackMs.toDouble())
        obj.put("compReleaseMs", compReleaseMs.toDouble())
        obj.put("compMakeupDb", compMakeupDb.toDouble())
        obj.put("reverbEnabled", reverbEnabled)
        obj.put("reverbProfile", reverbProfile.name)
        obj.put("reverbMix", reverbMix.toDouble())
        obj.put("limiterEnabled", limiterEnabled)
        obj.put("limiterThresholdDb", limiterThresholdDb.toDouble())
        obj.put("limiterReleaseMs", limiterReleaseMs.toDouble())
        obj.put("outputGainDb", outputGainDb.toDouble())
        autoEqName?.let { obj.put("autoEqName", it) }
        return obj.toString(2)
    }

    companion object {
        fun fromJsonString(json: String): Pair<String, DspParameters>? {
            return runCatching {
                val obj = JSONObject(json)
                val name = obj.optString("name", "Imported Preset").take(48).ifBlank { "Imported Preset" }
                val bandsArr = obj.optJSONArray("eqBandsDb")
                val bands = MutableList(15) { i ->
                    if (bandsArr != null && i < bandsArr.length()) {
                        bandsArr.optDouble(i, 0.0).toFloat().coerceIn(-12f, 12f)
                    } else 0f
                }
                val profileName = obj.optString("reverbProfile", ReverbProfile.STUDIO.name)
                val profile = ReverbProfile.entries.firstOrNull { it.name == profileName } ?: ReverbProfile.STUDIO
                name to DspParameters(
                    masterEnabled = obj.optBoolean("masterEnabled", true),
                    eqEnabled = obj.optBoolean("eqEnabled", true),
                    preGainDb = obj.optDouble("preGainDb", 0.0).toFloat().coerceIn(-12f, 12f),
                    eqBandsDb = bands,
                    eqQFactor = obj.optDouble("eqQFactor", 1.41).toFloat().coerceIn(0.4f, 4.0f),
                    bassEnabled = obj.optBoolean("bassEnabled", false),
                    bassGainDb = obj.optDouble("bassGainDb", 4.5).toFloat().coerceIn(0f, 12f),
                    bassFreqHz = obj.optDouble("bassFreqHz", 80.0).toFloat().coerceIn(35f, 160f),
                    bassQ = obj.optDouble("bassQ", 0.85).toFloat().coerceIn(0.4f, 2.5f),
                    tubeEnabled = obj.optBoolean("tubeEnabled", false),
                    tubeDrive = obj.optDouble("tubeDrive", 0.28).toFloat().coerceIn(0f, 1f),
                    tubeWarmth = obj.optDouble("tubeWarmth", 0.45).toFloat().coerceIn(0f, 1f),
                    stageEnabled = obj.optBoolean("stageEnabled", false),
                    stereoWidth = obj.optDouble("stereoWidth", 1.15).toFloat().coerceIn(0f, 2f),
                    crossfeedEnabled = obj.optBoolean("crossfeedEnabled", true),
                    crossfeedCutoffHz = obj.optDouble("crossfeedCutoffHz", 700.0).toFloat().coerceIn(300f, 1500f),
                    crossfeedLevelDb = obj.optDouble("crossfeedLevelDb", -6.0).toFloat().coerceIn(-15f, -1f),
                    companderEnabled = obj.optBoolean("companderEnabled", false),
                    compThresholdDb = obj.optDouble("compThresholdDb", -18.0).toFloat().coerceIn(-36f, -3f),
                    compRatio = obj.optDouble("compRatio", 2.5).toFloat().coerceIn(1.2f, 8f),
                    compAttackMs = obj.optDouble("compAttackMs", 12.0).toFloat().coerceIn(1f, 80f),
                    compReleaseMs = obj.optDouble("compReleaseMs", 140.0).toFloat().coerceIn(20f, 500f),
                    compMakeupDb = obj.optDouble("compMakeupDb", 2.0).toFloat().coerceIn(0f, 12f),
                    reverbEnabled = obj.optBoolean("reverbEnabled", false),
                    reverbProfile = profile,
                    reverbMix = obj.optDouble("reverbMix", 0.18).toFloat().coerceIn(0f, 0.85f),
                    limiterEnabled = obj.optBoolean("limiterEnabled", true),
                    limiterThresholdDb = obj.optDouble("limiterThresholdDb", -1.0).toFloat().coerceIn(-12f, 0f),
                    limiterReleaseMs = obj.optDouble("limiterReleaseMs", 60.0).toFloat().coerceIn(10f, 300f),
                    outputGainDb = obj.optDouble("outputGainDb", 0.0).toFloat().coerceIn(-12f, 6f),
                    autoEqName = obj.optString("autoEqName", "").takeIf { it.isNotBlank() }
                )
            }.getOrNull()
        }

        /**
         * Parses an AutoEQ GraphicEQ `.txt` file ("GraphicEQ: 25 -1.2; 40 -0.5; ...")
         * or EqualizerAPO preamp + filter lines into 15-band interpolated gains + preamp.
         */
        fun parseAutoEqText(content: String, fallbackName: String): Pair<Float, List<Float>>? {
            val points = mutableListOf<Pair<Float, Float>>()
            var preampDb = 0f

            val preampRegex = Regex("""Preamp:\s*([+-]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
            preampRegex.find(content)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.let {
                preampDb = it.coerceIn(-12f, 12f)
            }

            // GraphicEQ format: GraphicEQ: freq gain; freq gain; ...
            val graphicLine = content.lines().firstOrNull {
                it.trim().startsWith("GraphicEQ:", ignoreCase = true)
            }
            if (graphicLine != null) {
                val pairs = graphicLine.substringAfter(":").split(";")
                for (pair in pairs) {
                    val tokens = pair.trim().split(Regex("""\s+"""))
                    if (tokens.size >= 2) {
                        val f = tokens[0].toFloatOrNull()
                        val g = tokens[1].toFloatOrNull()
                        if (f != null && g != null && f > 0f) {
                            points.add(f to g)
                        }
                    }
                }
            } else {
                // Fallback: EqualizerAPO Filter lines
                val filterRegex = Regex(
                    """Fc\s+(\d+(?:\.\d+)?)\s*Hz.*?Gain\s+([+-]?\d+(?:\.\d+)?)\s*dB""",
                    RegexOption.IGNORE_CASE
                )
                for (line in content.lines()) {
                    val match = filterRegex.find(line)
                    if (match != null) {
                        val f = match.groupValues[1].toFloatOrNull()
                        val g = match.groupValues[2].toFloatOrNull()
                        if (f != null && g != null) points.add(f to g)
                    }
                }
            }

            if (points.isEmpty()) return null
            points.sortBy { it.first }

            val interpolated = EQ_FREQUENCIES_HZ.map { targetHz ->
                val logTarget = ln(targetHz)
                when {
                    targetHz <= points.first().first -> points.first().second
                    targetHz >= points.last().first -> points.last().second
                    else -> {
                        val idx = points.indexOfLast { it.first <= targetHz }.coerceIn(0, points.lastIndex - 1)
                        val p0 = points[idx]
                        val p1 = points[idx + 1]
                        val t = ((logTarget - ln(p0.first)) / (ln(p1.first) - ln(p0.first))).coerceIn(0f, 1f)
                        p0.second + t * (p1.second - p0.second)
                    }
                }.coerceIn(-12f, 12f)
            }

            // Auto-reduce preamp safely if max boost exceeds 0 dB and no preamp line was given
            if (preampDb == 0f) {
                val maxBoost = interpolated.maxOrNull() ?: 0f
                if (maxBoost > 0.5f) {
                    preampDb = (-maxBoost).coerceIn(-12f, 0f)
                }
            }
            return preampDb to interpolated
        }
    }
}

data class DspTelemetry(
    val leftRmsDb: Float = -60f,
    val rightRmsDb: Float = -60f,
    val leftPeakDb: Float = -60f,
    val rightPeakDb: Float = -60f,
    val limiterGainReductionDb: Float = 0f,
    val spectrumBands: List<Float> = List(32) { 0f },
    val isAuditioning: Boolean = false,
    val activeAuditionSource: AuditionSource = AuditionSource.WARM_CHORD,
    val loadedFileName: String? = null,
    val isCapturingSystem: Boolean = false,
    val sessionFxStatus: String = "Standby",
    val attachedSessionCount: Int = 0,
    val sampleRateHz: Int = 48000,
    val bufferFrames: Int = 512
) {
    val latencyMs: Float
        get() = (bufferFrames.toFloat() / sampleRateHz.toFloat()) * 1000f
}

internal fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)
internal fun linearToDb(linear: Float): Float = if (linear <= 1e-6f) -120f else 20f * kotlin.math.log10(abs(linear))
