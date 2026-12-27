package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.dsp.DspParameters
import com.example.dsp.EQ_FREQUENCIES_HZ
import com.example.dsp.EQ_FREQUENCY_LABELS
import com.example.dsp.StereoBiquad
import com.example.ui.theme.LocalDspColors
import com.example.ui.theme.MonoReadoutStyle
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

@Composable
fun StudioHeader(
    title: String,
    subtitle: String,
    masterEnabled: Boolean,
    statusLabel: String,
    isSignalLive: Boolean,
    onTogglePower: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dspColors = LocalDspColors.current
    val accentColor by animateColorAsState(
        targetValue = when {
            !masterEnabled -> MaterialTheme.colorScheme.outline
            isSignalLive -> dspColors.amberWarm
            else -> dspColors.signalActive
        },
        label = "statusAccent"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        val powerCd = stringResource(R.string.cd_master_power)
        Surface(
            onClick = onTogglePower,
            shape = CircleShape,
            color = if (masterEnabled) {
                dspColors.signalActive.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            border = BorderStroke(
                width = 1.5.dp,
                color = if (masterEnabled) dspColors.signalActive else MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag("master_power_button")
                .semantics { contentDescription = powerCd }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = if (masterEnabled) dspColors.signalActive else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

private val CURVE_FREQS: FloatArray = FloatArray(112) { i ->
    val minLog = ln(20f)
    val maxLog = ln(20000f)
    exp(minLog + (maxLog - minLog) * i / 111f)
}

@Composable
fun EqResponseCanvas(
    params: DspParameters,
    spectrumBands: List<Float>,
    selectedBand: Int?,
    onSelectBand: (Int?) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val dspColors = LocalDspColors.current
    val activeColor = if (params.masterEnabled && params.eqEnabled) {
        dspColors.signalActive
    } else {
        MaterialTheme.colorScheme.outline
    }
    val secondaryColor = dspColors.amberWarm

    val responseDb = remember(
        params.masterEnabled,
        params.eqEnabled,
        params.preGainDb,
        params.eqBandsDb,
        params.eqQFactor,
        params.bassEnabled,
        params.bassGainDb,
        params.bassFreqHz,
        params.bassQ
    ) {
        StereoBiquad.computeCombinedResponseDb(params, CURVE_FREQS, 48000)
    }

    val minLog = ln(20f)
    val maxLog = ln(20000f)
    val maxDb = 15f

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(dspColors.meterBg)
                .border(1.dp, dspColors.rackBorder, RoundedCornerShape(16.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 14.dp)
                    .pointerInput(params.eqBandsDb) {
                        detectTapGestures(
                            onDoubleTap = { offset ->
                                val xNorm = (offset.x / size.width).coerceIn(0f, 1f)
                                val freq = exp(minLog + xNorm * (maxLog - minLog))
                                val nearest = EQ_FREQUENCIES_HZ.indices.minByOrNull {
                                    abs(ln(EQ_FREQUENCIES_HZ[it]) - ln(freq))
                                } ?: return@detectTapGestures
                                onSelectBand(nearest)
                                onBandGainChange(nearest, 0f)
                            },
                            onTap = { offset ->
                                val xNorm = (offset.x / size.width).coerceIn(0f, 1f)
                                val freq = exp(minLog + xNorm * (maxLog - minLog))
                                val nearest = EQ_FREQUENCIES_HZ.indices.minByOrNull {
                                    abs(ln(EQ_FREQUENCIES_HZ[it]) - ln(freq))
                                }
                                onSelectBand(nearest)
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        var activeDragBand = -1
                        detectDragGestures(
                            onDragStart = { start ->
                                val xNorm = (start.x / size.width).coerceIn(0f, 1f)
                                val freq = exp(minLog + xNorm * (maxLog - minLog))
                                activeDragBand = EQ_FREQUENCIES_HZ.indices.minByOrNull {
                                    abs(ln(EQ_FREQUENCIES_HZ[it]) - ln(freq))
                                } ?: -1
                                onSelectBand(activeDragBand.takeIf { it >= 0 })
                            },
                            onDragEnd = { activeDragBand = -1 },
                            onDragCancel = { activeDragBand = -1 },
                            onDrag = { change, _ ->
                                change.consume()
                                if (activeDragBand >= 0) {
                                    val yNorm = (change.position.y / size.height).coerceIn(0f, 1f)
                                    val gainDb = ((0.5f - yNorm) * 2f * maxDb).coerceIn(-12f, 12f)
                                    onBandGainChange(activeDragBand, gainDb)
                                }
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                val midY = h * 0.5f

                // Horizontal dB grid lines
                val dbLines = listOf(-12f, -6f, 0f, 6f, 12f)
                dbLines.forEach { db ->
                    val y = midY - (db / maxDb) * (h * 0.46f)
                    val isZero = db == 0f
                    drawLine(
                        color = if (isZero) dspColors.gridMajor else dspColors.gridLine,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (isZero) 1.5.dp.toPx() else 0.75.dp.toPx(),
                        pathEffect = if (isZero) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    )
                }

                // Logarithmic frequency grid lines
                val majorFreqs = listOf(31.5f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
                majorFreqs.forEach { f ->
                    val x = ((ln(f) - minLog) / (maxLog - minLog)) * w
                    drawLine(
                        color = dspColors.gridLine,
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 0.75.dp.toPx()
                    )
                }

                // Live FFT spectrum underlay when active
                if (spectrumBands.any { it > 0.01f }) {
                    val barCount = spectrumBands.size
                    val barW = (w / barCount) * 0.72f
                    val step = w / barCount
                    spectrumBands.forEachIndexed { idx, level ->
                        val barH = level.coerceIn(0f, 1f) * h * 0.92f
                        val x = idx * step + (step - barW) * 0.5f
                        drawRoundRect(
                            color = activeColor.copy(alpha = 0.14f + level * 0.18f),
                            topLeft = Offset(x, h - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(3f, 3f)
                        )
                    }
                }

                // Analytical EQ curve path
                val linePath = Path()
                val fillPath = Path()
                responseDb.forEachIndexed { idx, db ->
                    val x = (idx.toFloat() / (responseDb.lastIndex)) * w
                    val clampedDb = db.coerceIn(-maxDb, maxDb)
                    val y = midY - (clampedDb / maxDb) * (h * 0.46f)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, midY)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(w, midY)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.28f),
                            activeColor.copy(alpha = 0.03f),
                            activeColor.copy(alpha = 0.18f)
                        )
                    )
                )

                // Soft glow under curve
                drawPath(
                    path = linePath,
                    color = activeColor.copy(alpha = 0.28f),
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = linePath,
                    color = activeColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // 15 draggable band handles
                EQ_FREQUENCIES_HZ.forEachIndexed { idx, f ->
                    val gain = params.eqBandsDb.getOrElse(idx) { 0f }
                    val x = ((ln(f) - minLog) / (maxLog - minLog)) * w
                    val y = midY - (gain / maxDb) * (h * 0.46f)
                    val isSelected = selectedBand == idx
                    val isMoved = abs(gain) > 0.15f
                    val nodeColor = if (isSelected) secondaryColor else activeColor

                    if (isSelected) {
                        drawCircle(
                            color = secondaryColor.copy(alpha = 0.26f),
                            radius = 12.dp.toPx(),
                            center = Offset(x, y)
                        )
                    }
                    drawCircle(
                        color = dspColors.meterBg,
                        radius = if (isSelected) 6.dp.toPx() else if (isMoved) 4.5.dp.toPx() else 3.2.dp.toPx(),
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = if (isSelected || isMoved) nodeColor else nodeColor.copy(alpha = 0.6f),
                        radius = if (isSelected) 6.dp.toPx() else if (isMoved) 4.5.dp.toPx() else 3.2.dp.toPx(),
                        center = Offset(x, y),
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                }
            }

            // Corner dB scale labels
            Text(
                text = "+12",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, top = 6.dp)
            )
            Text(
                text = "0 dB",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
            )
            Text(
                text = "-12",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 8.dp, bottom = 6.dp)
            )

            // Active node readout chip
            if (selectedBand != null && selectedBand in EQ_FREQUENCIES_HZ.indices) {
                val freqLbl = EQ_FREQUENCY_LABELS[selectedBand]
                val gainVal = params.eqBandsDb.getOrElse(selectedBand) { 0f }
                val sign = if (gainVal > 0.05f) "+" else ""
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = dspColors.amberContainer,
                    border = BorderStroke(1.dp, dspColors.amberWarm.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "$freqLbl Hz  $sign${"%.1f".format(gainVal)} dB",
                        style = MonoReadoutStyle.copy(fontSize = 11.sp),
                        color = dspColors.amberWarm,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Frequency axis labels below canvas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("25", "63", "160", "400", "1k", "2.5k", "6.3k", "16k").forEach { lbl ->
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@Composable
fun MiniEqCurvePreview(
    params: DspParameters,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val dspColors = LocalDspColors.current
    val strokeColor = if (isActive) dspColors.signalActive else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    val freqs = remember {
        FloatArray(36) { i ->
            val minLog = ln(25f)
            val maxLog = ln(16000f)
            exp(minLog + (maxLog - minLog) * i / 35f)
        }
    }
    val response = remember(params) {
        StereoBiquad.computeCombinedResponseDb(params.copy(masterEnabled = true), freqs, 48000)
    }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(dspColors.meterBg)
            .border(1.dp, dspColors.gridLine, RoundedCornerShape(10.dp))
    ) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f

        drawLine(
            color = dspColors.gridMajor.copy(alpha = 0.55f),
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.dp.toPx()
        )

        val path = Path()
        val fill = Path()
        response.forEachIndexed { idx, db ->
            val x = (idx.toFloat() / response.lastIndex) * w
            val y = midY - (db.coerceIn(-12f, 12f) / 14f) * (h * 0.44f)
            if (idx == 0) {
                path.moveTo(x, y)
                fill.moveTo(x, midY)
                fill.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(w, midY)
        fill.close()

        drawPath(
            path = fill,
            color = strokeColor.copy(alpha = if (isActive) 0.22f else 0.10f)
        )
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun StereoVuMeter(
    leftRmsDb: Float,
    rightRmsDb: Float,
    leftPeakDb: Float,
    rightPeakDb: Float,
    limiterGrDb: Float = 0f,
    modifier: Modifier = Modifier
) {
    val dspColors = LocalDspColors.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VuChannelRow("L", leftRmsDb, leftPeakDb, dspColors.signalActive, dspColors.amberWarm, dspColors.clipAlert, dspColors.meterBg)
        VuChannelRow("R", rightRmsDb, rightPeakDb, dspColors.signalActive, dspColors.amberWarm, dspColors.clipAlert, dspColors.meterBg)
        if (limiterGrDb > 0.05f) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "GR",
                    style = MaterialTheme.typography.labelSmall,
                    color = dspColors.amberWarm,
                    modifier = Modifier.width(18.dp)
                )
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(dspColors.meterBg)
                ) {
                    val norm = (limiterGrDb / 12f).coerceIn(0f, 1f)
                    val barW = size.width * norm
                    drawRoundRect(
                        color = dspColors.amberWarm,
                        topLeft = Offset(size.width - barW, 0f),
                        size = Size(barW, size.height),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
                Text(
                    text = "-${"%.1f".format(limiterGrDb)} dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = dspColors.amberWarm,
                    modifier = Modifier.width(50.dp)
                )
            }
        }
    }
}

@Composable
private fun VuChannelRow(
    label: String,
    rmsDb: Float,
    peakDb: Float,
    teal: Color,
    amber: Color,
    coral: Color,
    bg: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(18.dp)
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(bg)
        ) {
            val segments = 24
            val gap = 2.dp.toPx()
            val segW = (size.width - gap * (segments - 1)) / segments
            val rmsNorm = ((rmsDb + 60f) / 60f).coerceIn(0f, 1f)
            val peakNorm = ((peakDb + 60f) / 60f).coerceIn(0f, 1f)
            val litCount = (rmsNorm * segments).toInt()
            val peakIdx = (peakNorm * (segments - 1)).toInt()

            for (i in 0 until segments) {
                val frac = i.toFloat() / segments
                val segColor = when {
                    frac > 0.88f -> coral
                    frac > 0.70f -> amber
                    else -> teal
                }
                val active = i < litCount || (i == peakIdx && peakDb > -55f)
                drawRoundRect(
                    color = if (active) segColor else segColor.copy(alpha = 0.12f),
                    topLeft = Offset(i * (segW + gap), 0f),
                    size = Size(segW, size.height),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }
        Text(
            text = if (peakDb <= -58f) "-∞ dB" else "${"%.1f".format(peakDb)} dB",
            style = MaterialTheme.typography.labelSmall,
            color = if (peakDb > -2f) coral else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(50.dp)
        )
    }
}

@Composable
fun SpectrumAnalyzerCanvas(
    bands: List<Float>,
    isLive: Boolean,
    modifier: Modifier = Modifier
) {
    val dspColors = LocalDspColors.current
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(dspColors.meterBg)
            .border(1.dp, dspColors.gridLine, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        val count = bands.size.coerceAtLeast(1)
        val gap = 3.dp.toPx()
        val barW = (size.width - gap * (count - 1)) / count
        bands.forEachIndexed { idx, value ->
            val v = if (isLive) value.coerceIn(0.03f, 1f) else 0.03f
            val h = size.height * v
            val x = idx * (barW + gap)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        if (v > 0.82f) dspColors.clipAlert else dspColors.amberWarm,
                        dspColors.signalActive
                    ),
                    startY = size.height - h,
                    endY = size.height
                ),
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(3f, 3f),
                alpha = if (isLive) 0.92f else 0.25f
            )
        }
    }
}

@Composable
fun RackModuleCard(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    badgeText: String? = null,
    accentColor: Color = LocalDspColors.current.signalActive,
    testTagPrefix: String = "module",
    content: @Composable ColumnScope.() -> Unit
) {
    val dspColors = LocalDspColors.current
    val borderColor by animateColorAsState(
        targetValue = if (enabled) accentColor.copy(alpha = 0.45f) else dspColors.rackBorder,
        label = "rackBorder"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Subtle LED accent rail along top when enabled
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(
                        if (enabled) {
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    accentColor,
                                    Color.Transparent
                                )
                            )
                        } else {
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Switch) { onEnabledChange(!enabled) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (enabled) accentColor else MaterialTheme.colorScheme.outline)
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (badgeText != null && enabled) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = accentColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.background,
                        checkedTrackColor = accentColor,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                        uncheckedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_switch")
                )
            }

            AnimatedVisibility(
                visible = enabled,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun PrecisionSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    accentColor: Color = LocalDspColors.current.signalActive,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = valueText,
                    style = MonoReadoutStyle.copy(fontSize = 11.sp),
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
