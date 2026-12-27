package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.dsp.ReverbProfile
import com.example.ui.DspUiState
import com.example.ui.components.PrecisionSliderRow
import com.example.ui.components.RackModuleCard
import com.example.ui.components.StudioHeader
import com.example.ui.theme.LocalDspColors

@Composable
fun EffectsScreen(
    state: DspUiState,
    onToggleMasterPower: () -> Unit,
    onSetLimiterEnabled: (Boolean) -> Unit,
    onSetLimiterThreshold: (Float) -> Unit,
    onSetLimiterRelease: (Float) -> Unit,
    onSetOutputGain: (Float) -> Unit,
    onSetBassEnabled: (Boolean) -> Unit,
    onSetBassGain: (Float) -> Unit,
    onSetBassFreq: (Float) -> Unit,
    onSetBassQ: (Float) -> Unit,
    onSetTubeEnabled: (Boolean) -> Unit,
    onSetTubeDrive: (Float) -> Unit,
    onSetTubeWarmth: (Float) -> Unit,
    onSetStageEnabled: (Boolean) -> Unit,
    onSetStereoWidth: (Float) -> Unit,
    onSetCrossfeedEnabled: (Boolean) -> Unit,
    onSetCrossfeedCutoff: (Float) -> Unit,
    onSetCrossfeedLevel: (Float) -> Unit,
    onSetCompanderEnabled: (Boolean) -> Unit,
    onSetCompThreshold: (Float) -> Unit,
    onSetCompRatio: (Float) -> Unit,
    onSetCompMakeup: (Float) -> Unit,
    onSetReverbEnabled: (Boolean) -> Unit,
    onSetReverbProfile: (ReverbProfile) -> Unit,
    onSetReverbMix: (Float) -> Unit,
    onImportAutoEq: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val dspColors = LocalDspColors.current
    val p = state.params

    val autoEqLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportAutoEq) }

    val statusText = if (p.masterEnabled) {
        "${p.activeEffectCount} MODULES ACTIVE"
    } else {
        stringResource(R.string.status_bypassed)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioHeader(
                title = stringResource(R.string.fx_title),
                subtitle = stringResource(R.string.fx_subtitle),
                masterEnabled = p.masterEnabled,
                statusLabel = statusText,
                isSignalLive = state.telemetry.isAuditioning || state.telemetry.isCapturingSystem,
                onTogglePower = onToggleMasterPower
            )
        }

        // 1. Dynamic Bass Boost
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                RackModuleCard(
                    title = stringResource(R.string.fx_bass_title),
                    subtitle = stringResource(R.string.fx_bass_desc),
                    enabled = p.bassEnabled,
                    onEnabledChange = onSetBassEnabled,
                    badgeText = "+${"%.1f".format(p.bassGainDb)} dB",
                    accentColor = dspColors.signalActive,
                    testTagPrefix = "bass"
                ) {
                    PrecisionSliderRow(
                        label = "Boost Gain",
                        valueText = "+${"%.1f".format(p.bassGainDb)} dB",
                        value = p.bassGainDb,
                        valueRange = 0f..12f,
                        onValueChange = onSetBassGain
                    )
                    PrecisionSliderRow(
                        label = "Corner Frequency",
                        valueText = "${p.bassFreqHz.toInt()} Hz",
                        value = p.bassFreqHz,
                        valueRange = 35f..160f,
                        onValueChange = onSetBassFreq
                    )
                    PrecisionSliderRow(
                        label = "Resonance (Q)",
                        valueText = "${"%.2f".format(p.bassQ)}",
                        value = p.bassQ,
                        valueRange = 0.4f..2.2f,
                        onValueChange = onSetBassQ
                    )
                }
            }
        }

        // 2. Analog Tube / Valve Simulator
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                RackModuleCard(
                    title = stringResource(R.string.fx_tube_title),
                    subtitle = stringResource(R.string.fx_tube_desc),
                    enabled = p.tubeEnabled,
                    onEnabledChange = onSetTubeEnabled,
                    badgeText = "${(p.tubeDrive * 100).toInt()}% Drive",
                    accentColor = dspColors.amberWarm,
                    testTagPrefix = "tube"
                ) {
                    PrecisionSliderRow(
                        label = "Tube Drive",
                        valueText = "${(p.tubeDrive * 100).toInt()}%",
                        value = p.tubeDrive,
                        valueRange = 0f..1f,
                        onValueChange = onSetTubeDrive,
                        accentColor = dspColors.amberWarm
                    )
                    PrecisionSliderRow(
                        label = "2nd Harmonic Warmth",
                        valueText = "${(p.tubeWarmth * 100).toInt()}%",
                        value = p.tubeWarmth,
                        valueRange = 0f..1f,
                        onValueChange = onSetTubeWarmth,
                        accentColor = dspColors.amberWarm
                    )
                }
            }
        }

        // 3. Stereo Width & BS2B Crossfeed
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                RackModuleCard(
                    title = stringResource(R.string.fx_stage_title),
                    subtitle = stringResource(R.string.fx_stage_desc),
                    enabled = p.stageEnabled,
                    onEnabledChange = onSetStageEnabled,
                    badgeText = "${(p.stereoWidth * 100).toInt()}%",
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    testTagPrefix = "stage"
                ) {
                    PrecisionSliderRow(
                        label = "Stereo Width (M/S)",
                        valueText = "${(p.stereoWidth * 100).toInt()}%",
                        value = p.stereoWidth,
                        valueRange = 0f..2f,
                        onValueChange = onSetStereoWidth,
                        accentColor = MaterialTheme.colorScheme.tertiary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "BS2B Headphone Crossfeed",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Natural speaker-like channel bleed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = p.crossfeedEnabled,
                            onCheckedChange = onSetCrossfeedEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.background,
                                checkedTrackColor = MaterialTheme.colorScheme.tertiary
                            ),
                            modifier = Modifier.testTag("crossfeed_switch")
                        )
                    }
                    if (p.crossfeedEnabled) {
                        PrecisionSliderRow(
                            label = "Crossfeed Cutoff",
                            valueText = "${p.crossfeedCutoffHz.toInt()} Hz",
                            value = p.crossfeedCutoffHz,
                            valueRange = 300f..1500f,
                            onValueChange = onSetCrossfeedCutoff,
                            accentColor = MaterialTheme.colorScheme.tertiary
                        )
                        PrecisionSliderRow(
                            label = "Feed Level",
                            valueText = "${"%.1f".format(p.crossfeedLevelDb)} dB",
                            value = p.crossfeedLevelDb,
                            valueRange = -15f..-1f,
                            onValueChange = onSetCrossfeedLevel,
                            accentColor = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }

        // 4. Dynamic Range Compander
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                RackModuleCard(
                    title = stringResource(R.string.fx_compander_title),
                    subtitle = stringResource(R.string.fx_compander_desc),
                    enabled = p.companderEnabled,
                    onEnabledChange = onSetCompanderEnabled,
                    badgeText = "${"%.1f".format(p.compRatio)}:1",
                    accentColor = dspColors.signalActive,
                    testTagPrefix = "compander"
                ) {
                    PrecisionSliderRow(
                        label = "Threshold",
                        valueText = "${p.compThresholdDb.toInt()} dB",
                        value = p.compThresholdDb,
                        valueRange = -36f..-3f,
                        onValueChange = onSetCompThreshold
                    )
                    PrecisionSliderRow(
                        label = "Compression Ratio",
                        valueText = "${"%.1f".format(p.compRatio)}:1",
                        value = p.compRatio,
                        valueRange = 1.2f..8f,
                        onValueChange = onSetCompRatio
                    )
                    PrecisionSliderRow(
                        label = "Makeup Gain",
                        valueText = "+${"%.1f".format(p.compMakeupDb)} dB",
                        value = p.compMakeupDb,
                        valueRange = 0f..12f,
                        onValueChange = onSetCompMakeup
                    )
                }
            }
        }

        // 5. Acoustic Convolver & Reverb
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                RackModuleCard(
                    title = stringResource(R.string.fx_reverb_title),
                    subtitle = stringResource(R.string.fx_reverb_desc),
                    enabled = p.reverbEnabled,
                    onEnabledChange = onSetReverbEnabled,
                    badgeText = p.reverbProfile.displayName,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    testTagPrefix = "reverb"
                ) {
                    Text(
                        text = "Room Impulse Profile",
                        style = MaterialTheme.typography.titleSmall
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ReverbProfile.entries) { profile ->
                            val selected = p.reverbProfile == profile
                            FilterChip(
                                selected = selected,
                                onClick = { onSetReverbProfile(profile) },
                                label = { Text(profile.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.tertiary
                                ),
                                modifier = Modifier.testTag("reverb_${profile.name.lowercase()}")
                            )
                        }
                    }
                    PrecisionSliderRow(
                        label = "Wet / Dry Mix",
                        valueText = "${(p.reverbMix * 100).toInt()}%",
                        value = p.reverbMix,
                        valueRange = 0f..0.75f,
                        onValueChange = onSetReverbMix,
                        accentColor = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }

        // 6. Master Output & Brickwall Limiter
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                RackModuleCard(
                    title = stringResource(R.string.fx_limiter_title),
                    subtitle = stringResource(R.string.fx_limiter_desc),
                    enabled = p.limiterEnabled,
                    onEnabledChange = onSetLimiterEnabled,
                    badgeText = if (state.telemetry.limiterGainReductionDb > 0.1f) {
                        "-${"%.1f".format(state.telemetry.limiterGainReductionDb)} dB GR"
                    } else {
                        "${"%.1f".format(p.limiterThresholdDb)} dB"
                    },
                    accentColor = dspColors.amberWarm,
                    testTagPrefix = "limiter"
                ) {
                    PrecisionSliderRow(
                        label = "Output Trim",
                        valueText = "${if (p.outputGainDb > 0f) "+" else ""}${"%.1f".format(p.outputGainDb)} dB",
                        value = p.outputGainDb,
                        valueRange = -12f..6f,
                        onValueChange = onSetOutputGain,
                        accentColor = dspColors.amberWarm
                    )
                    PrecisionSliderRow(
                        label = "Ceiling Threshold",
                        valueText = "${"%.1f".format(p.limiterThresholdDb)} dB",
                        value = p.limiterThresholdDb,
                        valueRange = -12f..0f,
                        onValueChange = onSetLimiterThreshold,
                        accentColor = dspColors.amberWarm
                    )
                    PrecisionSliderRow(
                        label = "Release Time",
                        valueText = "${p.limiterReleaseMs.toInt()} ms",
                        value = p.limiterReleaseMs,
                        valueRange = 10f..300f,
                        onValueChange = onSetLimiterRelease,
                        accentColor = dspColors.amberWarm
                    )
                }
            }
        }

        // 7. AutoEQ Headphone Calibration Card (with generated artwork)
        item {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_headphone_calibration)
            } else {
                null
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, dspColors.rackBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = R.drawable.img_headphone_calibration,
                        contentDescription = stringResource(R.string.cd_headphones_art),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 8f)
                            .clip(RoundedCornerShape(20.dp))
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xF00E1014),
                                        Color(0xCC0E1014),
                                        Color(0x330E1014)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = dspColors.signalActive,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (p.autoEqName != null) "Active: ${p.autoEqName}" else "CALIBRATION",
                                style = MaterialTheme.typography.labelSmall,
                                color = dspColors.signalActive
                            )
                        }
                        Text(
                            text = stringResource(R.string.fx_autoeq_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.fx_autoeq_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB7C2D4)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = { autoEqLauncher.launch(arrayOf("text/plain", "*/*")) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = dspColors.signalActive,
                                contentColor = MaterialTheme.colorScheme.background
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("fx_autoeq_import_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import .txt")
                        }
                    }
                }
            }
        }
    }
}
