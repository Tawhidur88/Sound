package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.dsp.EngineMode
import com.example.ui.DspUiState
import com.example.ui.components.SpectrumAnalyzerCanvas
import com.example.ui.components.StereoVuMeter
import com.example.ui.components.StudioHeader
import com.example.ui.theme.LocalDspColors
import com.example.ui.theme.MonoReadoutStyle

@Composable
fun EngineScreen(
    state: DspUiState,
    onToggleMasterPower: () -> Unit,
    onSelectEngineMode: (EngineMode) -> Unit,
    onAttachGlobalSession: () -> Unit,
    onStartCaptureResult: (Int, Intent) -> Unit,
    onStopCapture: () -> Unit,
    onUpdateAudioConfig: (Int, Int) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onResetAll: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dspColors = LocalDspColors.current
    val isLive = state.telemetry.isAuditioning || state.telemetry.isCapturingSystem

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            onStartCaptureResult(result.resultCode, result.data!!)
        } else {
            onNotify("Screen/audio capture permission cancelled")
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val recordOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (recordOk) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                projectionLauncher.launch(mgr.createScreenCaptureIntent())
            } else {
                onNotify("Rootless playback capture requires Android 10+")
            }
        } else {
            onNotify("Audio permission is required for rootless playback capture")
        }
    }

    fun launchCaptureFlow() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projectionLauncher.launch(mgr.createScreenCaptureIntent())
        } else {
            onNotify("Rootless playback capture requires Android 10+")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioHeader(
                title = stringResource(R.string.engine_title),
                subtitle = stringResource(R.string.engine_subtitle),
                masterEnabled = state.params.masterEnabled,
                statusLabel = when {
                    !state.params.masterEnabled -> stringResource(R.string.status_bypassed)
                    state.telemetry.isCapturingSystem -> stringResource(R.string.status_capturing)
                    state.telemetry.isAuditioning -> stringResource(R.string.status_auditioning)
                    else -> stringResource(R.string.status_standby)
                },
                isSignalLive = isLive,
                onTogglePower = onToggleMasterPower
            )
        }

        // Live Signal Analyzer & Telemetry Card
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
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Real-Time Signal Analyzer",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isLive) dspColors.signalActive.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (isLive) "LIVE 256-PT FFT" else "IDLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLive) dspColors.signalActive else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    SpectrumAnalyzerCanvas(
                        bands = state.telemetry.spectrumBands,
                        isLive = isLive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                    )

                    StereoVuMeter(
                        leftRmsDb = state.telemetry.leftRmsDb,
                        rightRmsDb = state.telemetry.rightRmsDb,
                        leftPeakDb = state.telemetry.leftPeakDb,
                        rightPeakDb = state.telemetry.rightPeakDb,
                        limiterGrDb = state.telemetry.limiterGainReductionDb
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryTile(
                            label = "RATE",
                            value = "${state.sampleRateHz / 1000f} kHz".replace(".0", ""),
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryTile(
                            label = "FORMAT",
                            value = "Float32",
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryTile(
                            label = "LATENCY",
                            value = "${"%.1f".format(state.telemetry.latencyMs)} ms",
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryTile(
                            label = "FX ON",
                            value = "${state.params.activeEffectCount}/7",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Signal Chain Visualizer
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("DSP Signal Chain Order", style = MaterialTheme.typography.titleMedium)
                    val p = state.params
                    val nodes = listOf(
                        "IN" to true,
                        "EQ 15" to (p.masterEnabled && p.eqEnabled),
                        "BASS" to (p.masterEnabled && p.bassEnabled),
                        "TUBE" to (p.masterEnabled && p.tubeEnabled),
                        "COMP" to (p.masterEnabled && p.companderEnabled),
                        "STAGE" to (p.masterEnabled && p.stageEnabled),
                        "REVERB" to (p.masterEnabled && p.reverbEnabled),
                        "LIMIT" to (p.masterEnabled && p.limiterEnabled),
                        "OUT" to true
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        nodes.forEachIndexed { idx, (label, active) ->
                            val isWarm = label == "TUBE" || label == "LIMIT"
                            val nodeColor = if (isWarm) dspColors.amberWarm else dspColors.signalActive
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) nodeColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) nodeColor.copy(alpha = 0.65f) else dspColors.rackBorder
                                )
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) nodeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                            if (idx < nodes.lastIndex) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Rootless Routing Backend Card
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
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = dspColors.signalActive,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Rootless Processing Backend", style = MaterialTheme.typography.titleMedium)
                    }

                    EngineMode.entries.forEach { mode ->
                        val selected = state.engineMode == mode
                        Surface(
                            onClick = { onSelectEngineMode(mode) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) dspColors.signalActive.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) dspColors.signalActive else dspColors.rackBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("engine_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) dspColors.signalActive else MaterialTheme.colorScheme.outline)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) dspColors.signalActive else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Action Buttons for System Capture & Session FX
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (state.telemetry.isCapturingSystem) onStopCapture() else launchCaptureFlow()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.telemetry.isCapturingSystem) dspColors.clipAlert else dspColors.signalActive,
                                contentColor = MaterialTheme.colorScheme.background
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("rootless_capture_toggle")
                        ) {
                            Icon(
                                imageVector = if (state.telemetry.isCapturingSystem) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.telemetry.isCapturingSystem) "Stop Capture" else "Capture Audio",
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = onAttachGlobalSession,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, dspColors.rackBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("attach_global_session_button")
                        ) {
                            Icon(Icons.Rounded.Link, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Session FX", maxLines = 1)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                tint = dspColors.signalActive,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Session status: ${state.telemetry.sessionFxStatus}",
                                    style = MonoReadoutStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.engine_capture_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Engine Configuration & Preferences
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
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = dspColors.amberWarm,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Engine Parameters & UI", style = MaterialTheme.typography.titleMedium)
                    }

                    Text("Target Sample Rate", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(44100 to "44.1 kHz", 48000 to "48 kHz").forEach { (sr, label) ->
                            FilterChip(
                                selected = state.sampleRateHz == sr,
                                onClick = { onUpdateAudioConfig(sr, state.bufferFrames) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = dspColors.signalActive.copy(alpha = 0.16f),
                                    selectedLabelColor = dspColors.signalActive
                                ),
                                modifier = Modifier.testTag("sr_${sr}")
                            )
                        }
                    }

                    Text("Processing Buffer Size", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(256, 512, 1024, 2048).forEach { frames ->
                            FilterChip(
                                selected = state.bufferFrames == frames,
                                onClick = { onUpdateAudioConfig(state.sampleRateHz, frames) },
                                label = { Text("$frames f") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = dspColors.amberWarm.copy(alpha = 0.16f),
                                    selectedLabelColor = dspColors.amberWarm
                                ),
                                modifier = Modifier.testTag("buf_${frames}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.engine_dynamic_color),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Adapt accent palette to Android 12+ wallpaper",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.dynamicColor,
                            onCheckedChange = onSetDynamicColor,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.background,
                                checkedTrackColor = dspColors.signalActive
                            ),
                            modifier = Modifier.testTag("dynamic_color_switch")
                        )
                    }

                    OutlinedButton(
                        onClick = onResetAll,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, dspColors.clipAlert.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("reset_all_dsp_button")
                    ) {
                        Icon(
                            Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = dspColors.clipAlert,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.engine_reset_dsp),
                            color = dspColors.clipAlert
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(label: String, value: String, modifier: Modifier = Modifier) {
    val dspColors = LocalDspColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = dspColors.meterBg,
        border = BorderStroke(1.dp, dspColors.gridLine),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MonoReadoutStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
