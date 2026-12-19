package com.example.ui.theme

import androidx.compose.runtime.Immutable
import kotlin.math.max
import kotlin.math.min

/**
 * Pure, deterministic responsive layout metrics derived from available viewport
 * width/height (in dp) and system font scale. Used across Task Tracker, Calendar Planner,
 * Kanban/Timeline views, and NovaPad so every screen adapts smoothly to any aspect ratio,
 * display size, font scale, or orientation (portrait/landscape/foldable/tablet).
 */
@Immutable
data class ResponsiveMetrics(
    val widthDp: Float,
    val heightDp: Float,
    val fontScale: Float,
    val effectiveWidthDp: Float,
    val isLandscape: Boolean,
    val useNavigationRail: Boolean,
    val compactTopHeader: Boolean,
    val kpiColumns: Int,
    val listGridColumns: Int,
    val calendarWeekColumns: Int,
    val calendarDayTwoPane: Boolean,
    val segmentedSwitcherCompact: Boolean,
    val kanbanColumnWidthDp: Float,
    val horizontalPaddingDp: Float,
    val maxContentWidthDp: Float,
    val novaSplitPreview: Boolean
) {
    companion object {
        fun compute(
            widthDp: Float,
            heightDp: Float,
            fontScale: Float = 1f
        ): ResponsiveMetrics {
            val safeW = max(240f, widthDp)
            val safeH = max(240f, heightDp)
            val clampedScale = fontScale.coerceIn(0.85f, 1.5f)
            val effectiveW = safeW / max(1f, clampedScale)
            val isLandscape = safeW > safeH

            val useRail = safeW >= 600f
            val compactHeader = effectiveW < 480f
            val kpiCols = if (effectiveW >= 540f) 5 else 3
            val listCols = when {
                safeW >= 1040f -> 3
                safeW >= 640f -> 2
                else -> 1
            }
            val weekCols = when {
                safeW >= 960f -> 7
                safeW >= 600f -> 2
                else -> 1
            }
            val dayTwoPane = safeW >= 720f
            val compactSwitcher = effectiveW < 440f
            val kanbanColW = when {
                safeW >= 900f -> 320f
                safeW >= 600f -> 288f
                else -> min(300f, max(244f, safeW * 0.84f))
            }
            val hPad = when {
                safeW >= 840f -> 20f
                safeW >= 600f -> 16f
                else -> 12f
            }

            return ResponsiveMetrics(
                widthDp = safeW,
                heightDp = safeH,
                fontScale = clampedScale,
                effectiveWidthDp = effectiveW,
                isLandscape = isLandscape,
                useNavigationRail = useRail,
                compactTopHeader = compactHeader,
                kpiColumns = kpiCols,
                listGridColumns = listCols,
                calendarWeekColumns = weekCols,
                calendarDayTwoPane = dayTwoPane,
                segmentedSwitcherCompact = compactSwitcher,
                kanbanColumnWidthDp = kanbanColW,
                horizontalPaddingDp = hPad,
                maxContentWidthDp = 1280f,
                novaSplitPreview = safeW >= 600f
            )
        }
    }
}
