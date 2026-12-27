package com.example.data

import com.example.dsp.DspParameters
import com.example.dsp.ReverbProfile

object PresetSeeds {
    fun builtInPresets(): List<PresetEntity> {
        val entries = listOf(
            Triple(
                "Flat Reference",
                "Studio",
                "Transparent neutral signal path with brickwall limiting"
            ) to DspParameters(
                eqEnabled = true,
                preGainDb = 0f,
                eqBandsDb = List(15) { 0f },
                limiterEnabled = true,
                limiterThresholdDb = -0.5f
            ),
            Triple(
                "Harman Target",
                "Studio",
                "Smooth sub-bass shelf and natural ear-gain treble curve"
            ) to DspParameters(
                eqEnabled = true,
                preGainDb = -3.0f,
                eqBandsDb = listOf(3.2f, 3.0f, 2.4f, 1.4f, 0.3f, -0.4f, -0.6f, -0.2f, 0.4f, 1.2f, 2.4f, 2.8f, 1.8f, 0.6f, -0.5f),
                limiterEnabled = true,
                limiterThresholdDb = -1.0f
            ),
            Triple(
                "Deep Bass Studio",
                "Bass",
                "Punchy sub-harmonic extension with clean midrange separation"
            ) to DspParameters(
                eqEnabled = true,
                preGainDb = -4.0f,
                eqBandsDb = listOf(4.5f, 4.2f, 3.0f, 1.6f, 0.2f, -1.0f, -0.8f, 0.0f, 0.2f, 0.5f, 1.2f, 1.5f, 1.0f, 0.8f, 0.4f),
                bassEnabled = true,
                bassGainDb = 4.0f,
                bassFreqHz = 72f,
                bassQ = 0.9f,
                limiterEnabled = true,
                limiterThresholdDb = -1.2f
            ),
            Triple(
                "Vocal Presence",
                "Vocal",
                "Forward vocal clarity and reduced low-mid muddiness"
            ) to DspParameters(
                eqEnabled = true,
                preGainDb = -2.5f,
                eqBandsDb = listOf(-1.5f, -1.0f, -0.5f, -0.4f, -1.0f, -1.6f, -0.6f, 1.0f, 2.2f, 3.2f, 3.4f, 2.2f, 1.0f, 0.5f, 0.2f),
                stageEnabled = true,
                stereoWidth = 1.08f,
                crossfeedEnabled = true,
                limiterEnabled = true
            ),
            Triple(
                "V-Shape Dynamic",
                "Bass",
                "Energetic lows and airy shimmering upper harmonics"
            ) to DspParameters(
                eqEnabled = true,
                preGainDb = -4.5f,
                eqBandsDb = listOf(4.8f, 4.0f, 2.8f, 1.2f, -0.4f, -1.8f, -2.2f, -1.6f, -0.5f, 0.8f, 2.2f, 3.4f, 4.2f, 3.8f, 2.6f),
                tubeEnabled = true,
                tubeDrive = 0.18f,
                tubeWarmth = 0.35f,
                limiterEnabled = true
            ),
            Triple(
                "Late Night Warmth",
                "Vocal",
                "Silky analog tube glow with gentle loudness compander"
            ) to DspParameters(
                eqEnabled = true,
                preGainDb = -2.0f,
                eqBandsDb = listOf(2.2f, 2.5f, 2.0f, 1.2f, 0.8f, 0.2f, 0.0f, 0.4f, 0.6f, 0.4f, 0.0f, -0.8f, -1.6f, -2.2f, -2.8f),
                tubeEnabled = true,
                tubeDrive = 0.42f,
                tubeWarmth = 0.68f,
                companderEnabled = true,
                compThresholdDb = -22f,
                compRatio = 3.0f,
                compMakeupDb = 3.0f,
                stageEnabled = true,
                stereoWidth = 0.96f,
                crossfeedEnabled = true,
                crossfeedCutoffHz = 720f,
                crossfeedLevelDb = -5.5f,
                limiterEnabled = true
            ),
            Triple(
                "Soundstage Wide",
                "Spatial",
                "Expanded stereo image with BS2B crossfeed and studio air"
            ) to DspParameters(
                eqEnabled = true,
                preGainDb = -2.0f,
                eqBandsDb = listOf(0.8f, 1.0f, 0.8f, 0.2f, 0.0f, -0.4f, -0.2f, 0.2f, 0.8f, 1.0f, 1.6f, 2.0f, 2.6f, 2.8f, 2.2f),
                stageEnabled = true,
                stereoWidth = 1.48f,
                crossfeedEnabled = true,
                crossfeedCutoffHz = 650f,
                crossfeedLevelDb = -7.0f,
                reverbEnabled = true,
                reverbProfile = ReverbProfile.STUDIO,
                reverbMix = 0.16f,
                limiterEnabled = true
            ),
            Triple(
                "Acoustic Live",
                "Spatial",
                "Concert hall resonance tailored for strings and live recordings"
            ) to DspParameters(
                eqEnabled = true,
                preGainDb = -2.5f,
                eqBandsDb = listOf(0.5f, 1.2f, 1.6f, 1.0f, 0.2f, -0.6f, -0.2f, 0.6f, 1.2f, 1.8f, 2.0f, 1.8f, 2.2f, 1.8f, 1.2f),
                tubeEnabled = true,
                tubeDrive = 0.22f,
                tubeWarmth = 0.50f,
                reverbEnabled = true,
                reverbProfile = ReverbProfile.CONCERT_HALL,
                reverbMix = 0.26f,
                limiterEnabled = true
            )
        )

        return entries.mapIndexed { idx, (meta, params) ->
            PresetEntity(
                name = meta.first,
                category = meta.second,
                description = meta.third,
                paramsJson = params.toJsonString(meta.first),
                isBuiltIn = true,
                updatedAt = 1000L + (entries.size - idx)
            )
        }
    }
}
