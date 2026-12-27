package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class DspExtraColors(
    val signalActive: Color,
    val signalGlow: Color,
    val amberWarm: Color,
    val amberContainer: Color,
    val clipAlert: Color,
    val clipContainer: Color,
    val gridLine: Color,
    val gridMajor: Color,
    val rackBorder: Color,
    val meterBg: Color
)

val LocalDspColors = staticCompositionLocalOf {
    DspExtraColors(
        signalActive = SignalTeal,
        signalGlow = SignalTeal.copy(alpha = 0.25f),
        amberWarm = TubeAmber,
        amberContainer = TubeAmberContainer,
        clipAlert = MeterClipCoral,
        clipContainer = MeterClipContainer,
        gridLine = RackOutlineSubtle,
        gridMajor = RackOutline,
        rackBorder = RackOutline,
        meterBg = ObsidianCanvas
    )
}

private val StudioDarkColorScheme = darkColorScheme(
    primary = SignalTeal,
    onPrimary = OnSignalTeal,
    primaryContainer = SignalTealContainer,
    onPrimaryContainer = SignalTeal,
    secondary = TubeAmber,
    onSecondary = OnTubeAmber,
    secondaryContainer = TubeAmberContainer,
    onSecondaryContainer = TubeAmber,
    tertiary = Color(0xFF6BA6FF),
    onTertiary = Color(0xFF001C3B),
    background = ObsidianCanvas,
    onBackground = SlateIce,
    surface = RackSurface,
    onSurface = SlateIce,
    surfaceVariant = RackSurfaceElevated,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = RackSurface,
    surfaceContainer = RackSurfaceElevated,
    surfaceContainerHigh = RackSurfaceBright,
    surfaceContainerHighest = Color(0xFF2C3442),
    outline = RackOutline,
    outlineVariant = RackOutlineSubtle,
    error = MeterClipCoral,
    onError = Color(0xFF3F000B),
    errorContainer = MeterClipContainer,
    onErrorContainer = MeterClipCoral
)

private val StudioLightColorScheme = lightColorScheme(
    primary = StudioLightTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFF5ED),
    onPrimaryContainer = Color(0xFF002D25),
    secondary = StudioLightAmber,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7C2),
    onSecondaryContainer = Color(0xFF361E00),
    background = StudioLightBg,
    onBackground = StudioLightInk,
    surface = StudioLightSurface,
    onSurface = StudioLightInk,
    surfaceVariant = StudioLightVariant,
    onSurfaceVariant = StudioLightMuted,
    outline = StudioLightOutline,
    outlineVariant = Color(0xFFDCE3ED),
    error = Color(0xFFC42D3E),
    onError = Color.White
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RootlessJamesDSPTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> StudioDarkColorScheme
        else -> StudioLightColorScheme
    }

    val extra = DspExtraColors(
        signalActive = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) colorScheme.primary else SignalTeal,
        signalGlow = (if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) colorScheme.primary else SignalTeal).copy(alpha = 0.24f),
        amberWarm = TubeAmber,
        amberContainer = TubeAmberContainer,
        clipAlert = MeterClipCoral,
        clipContainer = MeterClipContainer,
        gridLine = if (darkTheme) Color(0xFF1F2531) else Color(0xFFDDE4EE),
        gridMajor = if (darkTheme) Color(0xFF2E3849) else Color(0xFFC2CDDC),
        rackBorder = if (darkTheme) RackOutline else StudioLightOutline,
        meterBg = if (darkTheme) Color(0xFF0A0C10) else Color(0xFFE9EEF5)
    )

    CompositionLocalProvider(LocalDspColors provides extra) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = StudioShapes,
            content = content
        )
    }
}
