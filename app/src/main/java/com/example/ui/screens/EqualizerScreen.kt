package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PresetEntity
import com.example.dsp.AuditionSource
import com.example.dsp.EQ_FREQUENCY_LABELS
import com.example.ui.DspUiState
import com.example.ui.components.EqResponseCanvas
import com.example.ui.components.PrecisionSliderRow
import com.example.ui.components.StereoVuMeter
import com.example.ui.components.StudioHeader
import com.example.ui.theme.LocalDspColors
import com.example.ui.theme.MonoReadoutStyle
import kotlin.math.abs

@Composable
fun EqualizerScreen(
    state: DspUiState,
    presets: List<PresetEntity>,
    onToggleMasterPower: () -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSelectBand: (Int?) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onPreGainChange: (Float) -> Unit,
    onQFactorChange: (Float) -> Unit,
    onFlatten: () -> Unit,
    onApplyPreset: (PresetEntity) -> Unit,
    onImportAutoEq: (Uri) -> Unit,
    onSelectAuditionSource: (AuditionSource) -> Unit,
    onToggleAudition: () -> Unit,
    onPickAudioFile: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val dspColors = LocalDspColors.current
    var showFaders by remember { mutableStateOf(false) }

    val autoEqLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportAutoEq) }

    val audioFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onPickAudioFile) }

    val statusText = when {
        !state.params.masterEnabled -> stringResource(R.string.status_bypassed)
        state.telemetry.isCapturingSystem -> stringResource(R.string.status_capturing)
        state.telemetry.isAuditioning -> stringResource(R.string.status_auditioning)
        state.telemetry.attachedSessionCount > 0 -> stringResource(R.string.status_session_attached)
        else -> stringResource(R.string.status_active)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioHeader(
                title = stringResource(R.string.eq_title),
                subtitle = state.activePresetName + if (state.params.autoEqName != null) " • AutoEQ" else " • 15-Band ISO",
                masterEnabled = state.params.masterEnabled,
                statusLabel = statusText,
                isSignalLive = state.telemetry.isAuditioning || state.telemetry.isCapturingSystem,
                onTogglePower = onToggleMasterPower
            )
        }

        // Main Interactive EQ Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, dspColors.rackBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = !showFaders,
                                onClick = { showFaders = false },
                                label = { Text(stringResource(R.string.eq_view_curve)) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.ShowChart, null, modifier = Modifier.size(16.dp))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = dspColors.signalActive.copy(alpha = 0.16f),
                                    selectedLabelColor = dspColors.signalActive,
                                    selectedLeadingIconColor = dspColors.signalActive
                                ),
                                modifier = Modifier.testTag("eq_mode_curve_chip")
                            )
                            FilterChip(
                                selected = showFaders,
                                onClick = { showFaders = true },
                                label = { Text(stringResource(R.string.eq_view_faders)) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Equalizer, null, modifier = Modifier.size(16.dp))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = dspColors.signalActive.copy(alpha = 0.16f),
                                    selectedLabelColor = dspColors.signalActive,
                                    selectedLeadingIconColor = dspColors.signalActive
                                ),
                                modifier = Modifier.testTag("eq_mode_faders_chip")
                            )
                        }

                        Switch(
                            checked = state.params.eqEnabled,
                            onCheckedChange = onSetEqEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.background,
                                checkedTrackColor = dspColors.signalActive
                            ),
                            modifier = Modifier.testTag("eq_enable_switch")
                        )
                    }

                    if (!showFaders) {
                        EqResponseCanvas(
                            params = state.params,
                            spectrumBands = state.telemetry.spectrumBands,
                            selectedBand = state.selectedBandIndex,
                            onSelectBand = onSelectBand,
                            onBandGainChange = onBandGainChange,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Drag curve nodes to sculpt • Double-tap node to reset 0 dB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    } else {
                        FaderBank15Band(
                            bandsDb = state.params.eqBandsDb,
                            selectedBand = state.selectedBandIndex,
                            enabled = state.params.masterEnabled && state.params.eqEnabled,
                            onSelectBand = onSelectBand,
                            onBandGainChange = onBandGainChange
                        )
                    }

                    // Quick Action Strip: Flatten & AutoEQ
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onFlatten,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, dspColors.rackBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("eq_flatten_button")
                        ) {
                            Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.eq_flatten), maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = { autoEqLauncher.launch(arrayOf("text/plain", "*/*")) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, dspColors.signalActive.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("eq_autoeq_import_button")
                        ) {
                            Icon(
                                Icons.Rounded.FileOpen,
                                null,
                                tint = dspColors.signalActive,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.eq_autoeq),
                                color = dspColors.signalActive,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Pre-Gain & Filter Q Controls
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, dspColors.rackBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PrecisionSliderRow(
                        label = stringResource(R.string.eq_pregain),
                        valueText = "${if (state.params.preGainDb > 0f) "+" else ""}${"%.1f".format(state.params.preGainDb)} dB",
                        value = state.params.preGainDb,
                        valueRange = -12f..12f,
                        onValueChange = onPreGainChange
                    )
                    PrecisionSliderRow(
                        label = "Filter Q Slope",
                        valueText = "${"%.2f".format(state.params.eqQFactor)} Q",
                        value = state.params.eqQFactor,
                        valueRange = 0.5f..3.5f,
                        onValueChange = onQFactorChange,
                        accentColor = dspColors.amberWarm
                    )
                }
            }
        }

        // Quick Preset Chips Strip
        if (presets.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quick Profiles",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(presets.take(8), key = { it.id }) { preset ->
                            val isSelected = state.activePresetName == preset.name
                            Surface(
                                onClick = { onApplyPreset(preset) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) dspColors.signalActive.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) dspColors.signalActive else dspColors.rackBorder
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("quick_preset_${preset.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) dspColors.signalActive else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Signal Audition Card (Real Float32 AudioTrack + DSP Processing!)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (state.telemetry.isAuditioning) dspColors.amberWarm.copy(alpha = 0.6f) else dspColors.rackBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (state.telemetry.isAuditioning) dspColors.amberContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = if (state.telemetry.isAuditioning) dspColors.amberWarm else dspColors.signalActive,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.eq_audition_header),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (state.telemetry.loadedFileName != null &&
                                        state.telemetry.activeAuditionSource == AuditionSource.LOCAL_FILE
                                    ) {
                                        state.telemetry.loadedFileName
                                    } else {
                                        "Hear live EQ & DSP changes on Float32 output"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Button(
                            onClick = onToggleAudition,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.telemetry.isAuditioning) dspColors.amberWarm else dspColors.signalActive,
                                contentColor = MaterialTheme.colorScheme.background
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("audition_play_toggle")
                        ) {
                            Icon(
                                imageVector = if (state.telemetry.isAuditioning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(
                                    if (state.telemetry.isAuditioning) R.string.eq_audition_stop else R.string.eq_audition_play
                                ),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Signal source chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            AuditionSource.WARM_CHORD,
                            AuditionSource.PINK_NOISE,
                            AuditionSource.REFERENCE_PULSE,
                            AuditionSource.SINE_SWEEP
                        ).forEach { src ->
                            val selected = state.telemetry.activeAuditionSource == src
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectAuditionSource(src) },
                                label = { Text(src.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = dspColors.amberWarm.copy(alpha = 0.16f),
                                    selectedLabelColor = dspColors.amberWarm
                                ),
                                modifier = Modifier.testTag("audition_src_${src.name.lowercase()}")
                            )
                        }
                        FilterChip(
                            selected = state.telemetry.activeAuditionSource == AuditionSource.LOCAL_FILE,
                            onClick = { audioFileLauncher.launch(arrayOf("audio/*")) },
                            label = { Text(stringResource(R.string.eq_audition_pick_file)) },
                            leadingIcon = {
                                Icon(Icons.Rounded.AudioFile, null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("audition_pick_audio_file")
                        )
                    }

                    StereoVuMeter(
                        leftRmsDb = state.telemetry.leftRmsDb,
                        rightRmsDb = state.telemetry.rightRmsDb,
                        leftPeakDb = state.telemetry.leftPeakDb,
                        rightPeakDb = state.telemetry.rightPeakDb,
                        limiterGrDb = state.telemetry.limiterGainReductionDb
                    )
                }
            }
        }
    }
}

@Composable
private fun FaderBank15Band(
    bandsDb: List<Float>,
    selectedBand: Int?,
    enabled: Boolean,
    onSelectBand: (Int?) -> Unit,
    onBandGainChange: (Int, Float) -> Unit
) {
    val dspColors = LocalDspColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(228.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(dspColors.meterBg)
            .border(1.dp, dspColors.rackBorder, RoundedCornerShape(16.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        bandsDb.forEachIndexed { idx, gain ->
            val isSelected = selectedBand == idx
            val accent = if (isSelected) dspColors.amberWarm else if (enabled) dspColors.signalActive else MaterialTheme.colorScheme.outline
            val norm = ((gain + 12f) / 24f).coerceIn(0f, 1f)

            Column(
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clickable { onSelectBand(idx) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${if (gain > 0.05f) "+" else ""}${"%.1f".format(gain)}",
                    style = MonoReadoutStyle.copy(fontSize = 10.sp),
                    color = if (abs(gain) > 0.1f) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )

                // Interactive vertical track
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .weight(1f)
                        .padding(vertical = 8.dp)
                        .pointerInput(idx) {
                            detectTapGestures(
                                onDoubleTap = { onBandGainChange(idx, 0f) },
                                onTap = { offset ->
                                    onSelectBand(idx)
                                    val yNorm = (offset.y / size.height).coerceIn(0f, 1f)
                                    onBandGainChange(idx, (0.5f - yNorm) * 24f)
                                }
                            )
                        }
                        .pointerInput(idx) {
                            detectVerticalDragGestures(
                                onDragStart = { onSelectBand(idx) },
                                onVerticalDrag = { change, _ ->
                                    change.consume()
                                    val yNorm = (change.position.y / size.height).coerceIn(0f, 1f)
                                    onBandGainChange(idx, (0.5f - yNorm) * 24f)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Track rail
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp))
                            .background(dspColors.gridMajor)
                    )
                    // Center 0dB tick
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(1.5.dp)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                    )
                    // Precision thumb cap and active bar positioned proportionally
                    androidx.compose.foundation.layout.BoxWithConstraints(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val thumbSize = 18.dp
                        val usable = (maxHeight - thumbSize).coerceAtLeast(0.dp)
                        val topOffset = usable * (1f - norm)
                        val zeroY = maxHeight * 0.5f
                        val thumbCenterY = topOffset + thumbSize * 0.5f
                        val barTop = minOf(zeroY, thumbCenterY)
                        val barH = abs(thumbCenterY.value - zeroY.value).dp

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = barTop)
                                .width(5.dp)
                                .height(barH)
                                .clip(RoundedCornerShape(3.dp))
                                .background(accent)
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = topOffset)
                                .size(width = 22.dp, height = thumbSize)
                                .clip(RoundedCornerShape(6.dp))
                                .background(accent)
                                .border(1.5.dp, dspColors.meterBg, RoundedCornerShape(6.dp))
                        )
                    }
                }

                Text(
                    text = EQ_FREQUENCY_LABELS.getOrElse(idx) { "" },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) dspColors.amberWarm else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
