package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = StatusBlueBgLight,
    onPrimaryContainer = NavyPrimary,
    secondary = NavySecondary,
    onSecondary = Color.White,
    secondaryContainer = StatusGreyBgLight,
    onSecondaryContainer = TrackerTextLight,
    tertiary = StatusGreenTextLight,
    onTertiary = Color.White,
    tertiaryContainer = StatusGreenBgLight,
    onTertiaryContainer = StatusGreenTextLight,
    error = StatusRedTextLight,
    onError = Color.White,
    errorContainer = StatusRedBgLight,
    onErrorContainer = StatusRedTextLight,
    background = TrackerBgLight,
    onBackground = TrackerTextLight,
    surface = TrackerCardLight,
    onSurface = TrackerTextLight,
    surfaceVariant = Color(0xFFEEF2F7),
    onSurfaceVariant = TrackerMutedLight,
    outline = TrackerLineLight,
    outlineVariant = Color(0xFFEDF2F7)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0A1929),
    primaryContainer = NavyPrimary,
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = TrackerLineDark,
    onSecondaryContainer = TrackerTextDark,
    tertiary = StatusGreenTextDark,
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = StatusGreenBgDark,
    onTertiaryContainer = StatusGreenTextDark,
    error = StatusRedTextDark,
    onError = Color(0xFF450A0A),
    errorContainer = StatusRedBgDark,
    onErrorContainer = StatusRedTextDark,
    background = TrackerBgDark,
    onBackground = TrackerTextDark,
    surface = TrackerCardDark,
    onSurface = TrackerTextDark,
    surfaceVariant = Color(0xFF283548),
    onSurfaceVariant = TrackerMutedDark,
    outline = TrackerLineDark,
    outlineVariant = Color(0xFF293548)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun TaskTrackerTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
