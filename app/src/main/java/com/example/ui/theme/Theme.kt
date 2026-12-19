package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.example.model.GlassThemeId
import com.example.model.SurfaceStyle
import com.example.model.UiDensity
import com.example.model.WorkspaceSettings

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun TaskTrackerTheme(
    workspaceSettings: WorkspaceSettings = WorkspaceSettings(),
    darkThemeOverride: Boolean? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val resolvedDark = darkThemeOverride ?: workspaceSettings.resolveDarkTheme(systemDark)
    val tokens = remember(
        workspaceSettings.themeId,
        resolvedDark,
        workspaceSettings.surfaceStyle,
        workspaceSettings.density
    ) {
        GlassThemeCatalog.resolve(
            themeId = workspaceSettings.themeId,
            dark = resolvedDark,
            surfaceStyle = workspaceSettings.surfaceStyle,
            density = workspaceSettings.density
        )
    }

    CompositionLocalProvider(LocalGlassTokens provides tokens) {
        MaterialTheme(
            colorScheme = tokens.colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

@Composable
fun TaskTrackerTheme(
    darkTheme: Boolean,
    themeId: GlassThemeId = GlassThemeId.GOOGLE_GLASS,
    surfaceStyle: SurfaceStyle = SurfaceStyle.GLASS,
    density: UiDensity = UiDensity.COMFORTABLE,
    content: @Composable () -> Unit
) {
    TaskTrackerTheme(
        workspaceSettings = WorkspaceSettings(
            themeId = themeId,
            surfaceStyle = surfaceStyle,
            density = density
        ),
        darkThemeOverride = darkTheme,
        content = content
    )
}

