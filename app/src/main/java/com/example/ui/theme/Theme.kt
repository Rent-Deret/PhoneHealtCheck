package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SemanticColors(
    val healthy: Color,
    val info: Color,
    val warning: Color,
    val serious: Color,
    val critical: Color,
    val unsupported: Color,
    val cyanAccent: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val chartGrid: Color,
    val minorAnomalyYellow: Color,
    val surfacePending: Color,
    val surfaceInsufficient: Color,
)

private val DarkSemanticColors = SemanticColors(
    healthy = PrecisionGreenDark,
    info = StatusInfoDark,
    warning = StatusWarningDark,
    serious = StatusSeriousDark,
    critical = StatusCriticalDark,
    unsupported = StatusNeutralDark,
    cyanAccent = PrecisionCyanDark,
    heroStart = Color(0xFF0A1628),
    heroEnd = Color(0xFF0C223A),
    chartGrid = Color(0xFF1F324D),
    minorAnomalyYellow = StatusYellowDark,
    surfacePending = SurfacePendingDark,
    surfaceInsufficient = SurfaceInsufficientDark,
)

private val LightSemanticColors = SemanticColors(
    healthy = PrecisionGreenLight,
    info = StatusInfoLight,
    warning = StatusWarningLight,
    serious = StatusSeriousLight,
    critical = StatusCriticalLight,
    unsupported = StatusNeutralLight,
    cyanAccent = PrecisionCyanLight,
    heroStart = Color(0xFF0B1F3A),
    heroEnd = Color(0xFF0F3558),
    chartGrid = Color(0xFFD5E0EE),
    minorAnomalyYellow = StatusYellowLight,
    surfacePending = SurfacePendingLight,
    surfaceInsufficient = SurfaceInsufficientLight,
)

val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticColors }

object PhoneCareColors {
    val semantic: SemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSemanticColors.current
}

private val DarkColorScheme = darkColorScheme(
    primary = PrecisionBlueDark,
    onPrimary = Color(0xFF00295B),
    primaryContainer = Color(0xFF0A3A70),
    onPrimaryContainer = Color(0xFFD5E6FF),
    secondary = PrecisionCyanDark,
    onSecondary = Color(0xFF00363C),
    secondaryContainer = Color(0xFF004F58),
    onSecondaryContainer = Color(0xFFCCF8FC),
    tertiary = PrecisionGreenDark,
    onTertiary = Color(0xFF003824),
    tertiaryContainer = Color(0xFF005236),
    onTertiaryContainer = Color(0xFFBDF7DF),
    error = StatusCriticalDark,
    onError = Color(0xFF47000A),
    errorContainer = Color(0xFF690D18),
    onErrorContainer = Color(0xFFFFDAD9),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainerHigh,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = PrecisionBlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E7FF),
    onPrimaryContainer = Color(0xFF001C45),
    secondary = PrecisionCyanLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC8F3F8),
    onSecondaryContainer = Color(0xFF00262B),
    tertiary = PrecisionGreenLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC9F5E3),
    onTertiaryContainer = Color(0xFF002B1A),
    error = StatusCriticalLight,
    onError = Color.White,
    errorContainer = Color(0xFFFFDADC),
    onErrorContainer = Color(0xFF4A000B),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainerHigh,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
)

val PhoneCareShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PhoneCareTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PhoneCareTypography,
            shapes = PhoneCareShapes,
            content = content,
        )
    }
}
