package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.GlassThemeId
import com.example.model.SurfaceStyle
import com.example.model.UiDensity

@Immutable
data class GlassThemeTokens(
    val themeId: GlassThemeId,
    val isDark: Boolean,
    val surfaceStyle: SurfaceStyle,
    val density: UiDensity,
    val canvasBg: Color,
    val meshTopLeft: Color,
    val meshTopRight: Color,
    val meshBottomCenter: Color,
    val headerBg: Color,
    val surfaceBg: Color,
    val surfaceStrongBg: Color,
    val controlBg: Color,
    val borderColor: Color,
    val specularTop: Color,
    val glassSheenTop: Color,
    val glassSheenBottom: Color,
    val accent: Color,
    val accentOnPrimary: Color,
    val accentSoft: Color,
    val accentSoftText: Color,
    val colorScheme: ColorScheme
) {
    val isGlass: Boolean get() = surfaceStyle == SurfaceStyle.GLASS
    val isCompact: Boolean get() = density == UiDensity.COMPACT

    // Organic Pixel Pebble geometry
    val cardCornerRadius: Dp get() = if (isCompact) 18.dp else 24.dp
    val controlCornerRadius: Dp get() = if (isCompact) 14.dp else 18.dp
    val cardPadding: Dp get() = if (isCompact) 10.dp else 14.dp
    val itemSpacing: Dp get() = if (isCompact) 8.dp else 10.dp

    fun pebbleFillBrush(strong: Boolean = false, overrideColor: Color? = null): Brush {
        if (overrideColor != null) {
            return if (isGlass) {
                Brush.verticalGradient(
                    colors = listOf(
                        overrideColor.copy(alpha = (overrideColor.alpha + 0.12f).coerceAtMost(0.95f)),
                        overrideColor,
                        overrideColor.copy(alpha = (overrideColor.alpha + 0.06f).coerceAtMost(0.92f))
                    )
                )
            } else {
                Brush.verticalGradient(listOf(overrideColor, overrideColor))
            }
        }
        return if (isGlass) {
            if (strong) {
                Brush.verticalGradient(
                    colors = listOf(
                        surfaceStrongBg.copy(alpha = (surfaceStrongBg.alpha + 0.06f).coerceAtMost(0.96f)),
                        surfaceStrongBg,
                        glassSheenBottom.copy(alpha = (glassSheenBottom.alpha + 0.14f).coerceAtMost(0.94f))
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        glassSheenTop,
                        surfaceBg,
                        glassSheenBottom
                    )
                )
            }
        } else {
            val solid = if (strong) surfaceStrongBg else surfaceBg
            Brush.verticalGradient(listOf(solid, solid))
        }
    }

    fun specularBorder(selected: Boolean = false): BorderStroke {
        if (selected) {
            return BorderStroke(1.6.dp, accent)
        }
        return if (isGlass) {
            BorderStroke(
                width = 1.15.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        specularTop,
                        borderColor,
                        borderColor.copy(alpha = borderColor.alpha * 0.72f)
                    )
                )
            )
        } else {
            BorderStroke(1.dp, borderColor)
        }
    }
}

data class ThemeSwatches(
    val canvas: Color,
    val card: Color,
    val accent: Color
)

object GlassThemeCatalog {
    fun swatchesFor(themeId: GlassThemeId, dark: Boolean): ThemeSwatches = when (themeId) {
        GlassThemeId.GOOGLE_GLASS -> if (dark) {
            ThemeSwatches(Color(0xFF0A1324), Color(0xFF17253B), Color(0xFF8AB4F8))
        } else {
            ThemeSwatches(Color(0xFFEAF2FE), Color(0xFFFFFFFF), Color(0xFF1A73E8))
        }
        GlassThemeId.AERO_SAGE -> if (dark) {
            ThemeSwatches(Color(0xFF0A1813), Color(0xFF142A22), Color(0xFF81C995))
        } else {
            ThemeSwatches(Color(0xFFE9F5EE), Color(0xFFFFFFFF), Color(0xFF137333))
        }
        GlassThemeId.WARM_SAND -> if (dark) {
            ThemeSwatches(Color(0xFF18130D), Color(0xFF282016), Color(0xFFFDD663))
        } else {
            ThemeSwatches(Color(0xFFF7F1E7), Color(0xFFFFFFFF), Color(0xFFB45309))
        }
        GlassThemeId.IRIS_MIST -> if (dark) {
            ThemeSwatches(Color(0xFF100E22), Color(0xFF1E1C38), Color(0xFFA5B4FC))
        } else {
            ThemeSwatches(Color(0xFFEFEEFB), Color(0xFFFFFFFF), Color(0xFF4F46E5))
        }
        GlassThemeId.GRAPHITE_PRO -> if (dark) {
            ThemeSwatches(Color(0xFF0C1017), Color(0xFF18202B), Color(0xFFE8EAED))
        } else {
            ThemeSwatches(Color(0xFFECEFF4), Color(0xFFFFFFFF), Color(0xFF202124))
        }
    }

    fun resolve(
        themeId: GlassThemeId,
        dark: Boolean,
        surfaceStyle: SurfaceStyle,
        density: UiDensity
    ): GlassThemeTokens {
        val solid = surfaceStyle == SurfaceStyle.SOLID

        val spec = when (themeId) {
            GlassThemeId.GOOGLE_GLASS -> if (dark) {
                PaletteSpec(
                    canvasBg = Color(0xFF09111E),
                    meshTL = Color(0x524285F4),
                    meshTR = Color(0x3D60A5FA),
                    meshBC = Color(0x3334A853),
                    accent = Color(0xFF5B9BFF),
                    onAccent = Color(0xFF061224),
                    accentSoft = Color(0x3860A5FA),
                    accentSoftText = Color(0xFFBFDBFE),
                    glassHeader = Color(0xCC0D1729),
                    glassSurface = Color(0xA6162236),
                    glassStrong = Color(0xDE162338),
                    sheenTop = Color(0xBD1D2E49),
                    sheenBottom = Color(0xA6121D2E)
                )
            } else {
                PaletteSpec(
                    canvasBg = Color(0xFFEAF1FC),
                    meshTL = Color(0x474285F4),
                    meshTR = Color(0x3B7DD3FC),
                    meshBC = Color(0x3334D399),
                    accent = Color(0xFF1A73E8),
                    onAccent = Color.White,
                    accentSoft = Color(0x2B1A73E8),
                    accentSoftText = Color(0xFF1557B0),
                    glassHeader = Color(0xCCFFFFFF),
                    glassSurface = Color(0xADFFFFFF),
                    glassStrong = Color(0xE8FFFFFF),
                    sheenTop = Color(0xD9FFFFFF),
                    sheenBottom = Color(0xB8F5F9FF)
                )
            }

            GlassThemeId.AERO_SAGE -> if (dark) {
                PaletteSpec(
                    canvasBg = Color(0xFF081510),
                    meshTL = Color(0x4A34D399),
                    meshTR = Color(0x3B2DD4BF),
                    meshBC = Color(0x3010B981),
                    accent = Color(0xFF34D399),
                    onAccent = Color(0xFF052E1C),
                    accentSoft = Color(0x3634D399),
                    accentSoftText = Color(0xFFA7F3D0),
                    glassHeader = Color(0xCC0B1C16),
                    glassSurface = Color(0xA8122720),
                    glassStrong = Color(0xE0142C24),
                    sheenTop = Color(0xBF1A362C),
                    sheenBottom = Color(0xA60F211B)
                )
            } else {
                PaletteSpec(
                    canvasBg = Color(0xFFE8F4ED),
                    meshTL = Color(0x4010B981),
                    meshTR = Color(0x362DD4BF),
                    meshBC = Color(0x2E86EFAC),
                    accent = Color(0xFF137333),
                    onAccent = Color.White,
                    accentSoft = Color(0x29137333),
                    accentSoftText = Color(0xFF0F5C29),
                    glassHeader = Color(0xCCFFFFFF),
                    glassSurface = Color(0xADFFFFFF),
                    glassStrong = Color(0xE8FFFFFF),
                    sheenTop = Color(0xD9FFFFFF),
                    sheenBottom = Color(0xB8F2FBF6)
                )
            }

            GlassThemeId.WARM_SAND -> if (dark) {
                PaletteSpec(
                    canvasBg = Color(0xFF15100B),
                    meshTL = Color(0x4AF59E0B),
                    meshTR = Color(0x38FB923C),
                    meshBC = Color(0x2ED97706),
                    accent = Color(0xFFFBBF24),
                    onAccent = Color(0xFF2B1803),
                    accentSoft = Color(0x36FBBF24),
                    accentSoftText = Color(0xFFFDE68A),
                    glassHeader = Color(0xCC1C160F),
                    glassSurface = Color(0xAB261E16),
                    glassStrong = Color(0xE02A2118),
                    sheenTop = Color(0xBF33281D),
                    sheenBottom = Color(0xA8201912)
                )
            } else {
                PaletteSpec(
                    canvasBg = Color(0xFFF6EFE4),
                    meshTL = Color(0x42F59E0B),
                    meshTR = Color(0x36FDBA74),
                    meshBC = Color(0x2EFDE68A),
                    accent = Color(0xFFB45309),
                    onAccent = Color.White,
                    accentSoft = Color(0x2AB45309),
                    accentSoftText = Color(0xFF92400E),
                    glassHeader = Color(0xD0FFFFFF),
                    glassSurface = Color(0xB3FFFFFF),
                    glassStrong = Color(0xECFFFFFF),
                    sheenTop = Color(0xDCFFFFFF),
                    sheenBottom = Color(0xB8FFF9F0)
                )
            }

            GlassThemeId.IRIS_MIST -> if (dark) {
                PaletteSpec(
                    canvasBg = Color(0xFF0E0D1D),
                    meshTL = Color(0x52818CF8),
                    meshTR = Color(0x3D38BDF8),
                    meshBC = Color(0x36A78BFA),
                    accent = Color(0xFF818CF8),
                    onAccent = Color(0xFF100E2A),
                    accentSoft = Color(0x38818CF8),
                    accentSoftText = Color(0xFFE0E7FF),
                    glassHeader = Color(0xCC141328),
                    glassSurface = Color(0xA81C1B36),
                    glassStrong = Color(0xE0201E3D),
                    sheenTop = Color(0xBF28264A),
                    sheenBottom = Color(0xA617162E)
                )
            } else {
                PaletteSpec(
                    canvasBg = Color(0xFFEEEBFA),
                    meshTL = Color(0x456366F1),
                    meshTR = Color(0x3838BDF8),
                    meshBC = Color(0x33C4B5FD),
                    accent = Color(0xFF4F46E5),
                    onAccent = Color.White,
                    accentSoft = Color(0x2A4F46E5),
                    accentSoftText = Color(0xFF3730A3),
                    glassHeader = Color(0xCCFFFFFF),
                    glassSurface = Color(0xADFFFFFF),
                    glassStrong = Color(0xE8FFFFFF),
                    sheenTop = Color(0xD9FFFFFF),
                    sheenBottom = Color(0xB8F6F4FF)
                )
            }

            GlassThemeId.GRAPHITE_PRO -> if (dark) {
                PaletteSpec(
                    canvasBg = Color(0xFF0B0F16),
                    meshTL = Color(0x3D94A3B8),
                    meshTR = Color(0x3064748B),
                    meshBC = Color(0x28CBD5E1),
                    accent = Color(0xFFE8EAED),
                    onAccent = Color(0xFF111827),
                    accentSoft = Color(0x2CE8EAED),
                    accentSoftText = Color(0xFFF1F5F9),
                    glassHeader = Color(0xD0121822),
                    glassSurface = Color(0xAD19212D),
                    glassStrong = Color(0xE41E2736),
                    sheenTop = Color(0xC2242F40),
                    sheenBottom = Color(0xAB141B25)
                )
            } else {
                PaletteSpec(
                    canvasBg = Color(0xFFE9EDF4),
                    meshTL = Color(0x3364748B),
                    meshTR = Color(0x2E94A3B8),
                    meshBC = Color(0x29CBD5E1),
                    accent = Color(0xFF202124),
                    onAccent = Color.White,
                    accentSoft = Color(0x22202124),
                    accentSoftText = Color(0xFF202124),
                    glassHeader = Color(0xD0FFFFFF),
                    glassSurface = Color(0xB3FFFFFF),
                    glassStrong = Color(0xECFFFFFF),
                    sheenTop = Color(0xDEFFFFFF),
                    sheenBottom = Color(0xB8F3F6FA)
                )
            }
        }

        val headerBg = if (solid) {
            if (dark) Color(0xFF0F172A) else Color.White
        } else {
            spec.glassHeader
        }
        val surfaceBg = if (solid) {
            if (dark) Color(0xFF131B26) else Color.White
        } else {
            spec.glassSurface
        }
        val surfaceStrongBg = if (solid) {
            if (dark) Color(0xFF172130) else Color.White
        } else {
            spec.glassStrong
        }
        val controlBg = if (solid) {
            if (dark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
        } else {
            if (dark) Color(0x7A233146) else Color(0x99FFFFFF)
        }
        val borderColor = if (dark) {
            if (solid) Color(0xFF2B384B) else Color(0x47CBD5E1)
        } else {
            if (solid) Color(0xFFD5DFEA) else Color(0x6694A3B8)
        }
        val specularTop = if (dark) Color(0x52FFFFFF) else Color(0xFAFFFFFF)

        val scheme = if (dark) {
            darkColorScheme(
                primary = spec.accent,
                onPrimary = spec.onAccent,
                primaryContainer = spec.accentSoft,
                onPrimaryContainer = spec.accentSoftText,
                secondary = spec.accentSoftText,
                onSecondary = Color(0xFF0B1220),
                secondaryContainer = Color(0xFF1E293B),
                onSecondaryContainer = Color(0xFFE2E8F0),
                tertiary = StatusGreenTextDark,
                onTertiary = Color(0xFF052E16),
                tertiaryContainer = StatusGreenBgDark,
                onTertiaryContainer = StatusGreenTextDark,
                error = StatusRedTextDark,
                onError = Color(0xFF450A0A),
                errorContainer = StatusRedBgDark,
                onErrorContainer = StatusRedTextDark,
                background = spec.canvasBg,
                onBackground = Color(0xFFF1F5F9),
                surface = surfaceBg,
                onSurface = Color(0xFFF1F5F9),
                surfaceContainer = surfaceStrongBg,
                surfaceContainerHigh = surfaceStrongBg,
                surfaceContainerLow = surfaceBg,
                surfaceVariant = controlBg,
                onSurfaceVariant = Color(0xFFA8B5C8),
                outline = borderColor,
                outlineVariant = Color(0x3394A3B8)
            )
        } else {
            lightColorScheme(
                primary = spec.accent,
                onPrimary = spec.onAccent,
                primaryContainer = spec.accentSoft,
                onPrimaryContainer = spec.accentSoftText,
                secondary = spec.accentSoftText,
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE6EEF9),
                onSecondaryContainer = Color(0xFF1E293B),
                tertiary = StatusGreenTextLight,
                onTertiary = Color.White,
                tertiaryContainer = StatusGreenBgLight,
                onTertiaryContainer = StatusGreenTextLight,
                error = StatusRedTextLight,
                onError = Color.White,
                errorContainer = StatusRedBgLight,
                onErrorContainer = StatusRedTextLight,
                background = spec.canvasBg,
                onBackground = Color(0xFF0F172A),
                surface = surfaceBg,
                onSurface = Color(0xFF0F172A),
                surfaceContainer = surfaceStrongBg,
                surfaceContainerHigh = surfaceStrongBg,
                surfaceContainerLow = surfaceBg,
                surfaceVariant = controlBg,
                onSurfaceVariant = Color(0xFF475569),
                outline = borderColor,
                outlineVariant = Color(0x3064748B)
            )
        }

        return GlassThemeTokens(
            themeId = themeId,
            isDark = dark,
            surfaceStyle = surfaceStyle,
            density = density,
            canvasBg = spec.canvasBg,
            meshTopLeft = spec.meshTL,
            meshTopRight = spec.meshTR,
            meshBottomCenter = spec.meshBC,
            headerBg = headerBg,
            surfaceBg = surfaceBg,
            surfaceStrongBg = surfaceStrongBg,
            controlBg = controlBg,
            borderColor = borderColor,
            specularTop = specularTop,
            glassSheenTop = spec.sheenTop,
            glassSheenBottom = spec.sheenBottom,
            accent = spec.accent,
            accentOnPrimary = spec.onAccent,
            accentSoft = spec.accentSoft,
            accentSoftText = spec.accentSoftText,
            colorScheme = scheme
        )
    }

    private data class PaletteSpec(
        val canvasBg: Color,
        val meshTL: Color,
        val meshTR: Color,
        val meshBC: Color,
        val accent: Color,
        val onAccent: Color,
        val accentSoft: Color,
        val accentSoftText: Color,
        val glassHeader: Color,
        val glassSurface: Color,
        val glassStrong: Color,
        val sheenTop: Color,
        val sheenBottom: Color
    )
}

val LocalGlassTokens = staticCompositionLocalOf<GlassThemeTokens> {
    GlassThemeCatalog.resolve(
        themeId = GlassThemeId.GOOGLE_GLASS,
        dark = false,
        surfaceStyle = SurfaceStyle.GLASS,
        density = UiDensity.COMFORTABLE
    )
}

/**
 * Pixel-inspired luminous ambient mesh canvas behind frosted glass pebbles.
 * Soft radial orbs create authentic depth so translucent glass cards visibly refract color.
 */
@Composable
fun GlassCanvasBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.canvasBg)
    ) {
        if (tokens.isGlass) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val baseRadius = maxOf(w, h)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tokens.meshTopLeft, Color.Transparent),
                        center = Offset(w * 0.08f, h * 0.08f),
                        radius = baseRadius * 0.62f
                    ),
                    radius = baseRadius * 0.62f,
                    center = Offset(w * 0.08f, h * 0.08f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tokens.meshTopRight, Color.Transparent),
                        center = Offset(w * 0.94f, h * 0.24f),
                        radius = baseRadius * 0.56f
                    ),
                    radius = baseRadius * 0.56f,
                    center = Offset(w * 0.94f, h * 0.24f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tokens.meshBottomCenter, Color.Transparent),
                        center = Offset(w * 0.30f, h * 0.88f),
                        radius = baseRadius * 0.58f
                    ),
                    radius = baseRadius * 0.58f,
                    center = Offset(w * 0.30f, h * 0.88f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tokens.meshTopLeft.copy(alpha = tokens.meshTopLeft.alpha * 0.72f), Color.Transparent),
                        center = Offset(w * 0.88f, h * 0.92f),
                        radius = baseRadius * 0.46f
                    ),
                    radius = baseRadius * 0.46f,
                    center = Offset(w * 0.88f, h * 0.92f)
                )
            }
        }
        content()
    }
}

/**
 * True Google / Pixel Glassy Pebble Card.
 * Crucially uses ZERO shadowElevation on translucent surfaces (preventing Android's murky
 * shadow-bleed artifact through alpha layers) and instead paints layered glass gradient fill
 * plus a crisp specular top-edge rim highlight.
 */
@Composable
fun GlassSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    selected: Boolean = false,
    strong: Boolean = false,
    overrideColor: Color? = null,
    content: @Composable () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val resolvedShape = shape ?: RoundedCornerShape(tokens.cardCornerRadius)
    val fillBrush = tokens.pebbleFillBrush(strong = strong, overrideColor = overrideColor)
    val borderStroke = tokens.specularBorder(selected = selected)

    Box(
        modifier = modifier
            .clip(resolvedShape)
            .background(brush = fillBrush, shape = resolvedShape)
            .border(border = borderStroke, shape = resolvedShape)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

/**
 * Full-pill Pixel Glassy Pebble capsule for floating controls, dock, pills, and chips.
 */
@Composable
fun GlassPebbleCapsule(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    strong: Boolean = false,
    overrideColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalGlassTokens.current
    val pillShape = RoundedCornerShape(999.dp)
    val fillBrush = tokens.pebbleFillBrush(strong = strong, overrideColor = overrideColor)
    val borderStroke = tokens.specularBorder(selected = selected)

    Box(
        modifier = modifier
            .clip(pillShape)
            .background(brush = fillBrush, shape = pillShape)
            .border(border = borderStroke, shape = pillShape),
        content = content
    )
}

/**
 * Pixel-style Glassy Pebble Segmented Control replacing boxy Material segmented rows.
 */
@Composable
fun <T> GlassPebbleSegmentedControl(
    items: List<T>,
    selectedItem: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
) {
    val tokens = LocalGlassTokens.current
    val pillShape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(pillShape)
            .background(tokens.controlBg, pillShape)
            .border(tokens.specularBorder(), pillShape)
            .padding(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item == selectedItem
                val itemShape = RoundedCornerShape(999.dp)
                val activeBrush = Brush.verticalGradient(
                    colors = listOf(
                        tokens.accent.copy(alpha = 0.94f),
                        tokens.accent
                    )
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(itemShape)
                        .then(
                            if (selected) {
                                Modifier
                                    .background(activeBrush, itemShape)
                                    .border(
                                        width = 1.dp,
                                        brush = Brush.verticalGradient(
                                            listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)
                                        ),
                                        shape = itemShape
                                    )
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onSelect(item) }
                        .padding(itemPadding)
                ) {
                    Text(
                        text = labelOf(item),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) tokens.accentOnPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Tactile Pixel Glassy Pebble Chip for filters, quick-picks, and view defaults.
 */
@Composable
fun GlassPebbleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: (@Composable () -> Unit)? = null
) {
    val tokens = LocalGlassTokens.current
    val pillShape = RoundedCornerShape(999.dp)
    val bgBrush = if (selected) {
        Brush.verticalGradient(
            listOf(
                tokens.accentSoft.copy(alpha = (tokens.accentSoft.alpha + 0.08f).coerceAtMost(0.45f)),
                tokens.accentSoft
            )
        )
    } else {
        tokens.pebbleFillBrush(strong = false, overrideColor = tokens.controlBg)
    }
    val borderStroke = if (selected) {
        BorderStroke(1.2.dp, tokens.accent.copy(alpha = 0.55f))
    } else {
        tokens.specularBorder()
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(pillShape)
            .background(bgBrush, pillShape)
            .border(borderStroke, pillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        if (leadingContent != null) {
            leadingContent()
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) tokens.accentSoftText else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
