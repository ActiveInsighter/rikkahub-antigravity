package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Immutable
data class HomePalette(
    val backdrop: Color,
    val sheet: Color,
    val sheetBorder: Color,
    val headerPill: Color,
    val headerPillBorder: Color,
    val activeTabPill: Color,
    val cardSurface: Color,
    val cardHighlight: Color,
    val divider: Color,
    val fabContainer: Color,
    val fabContent: Color,
    val iconSelected: Color,
    val iconUnselected: Color,
    val statusDot: Color,
    val statusPillBg: Color,
    val statusPillContent: Color,
)

@Composable
fun rememberHomePalette(): HomePalette {
    val colors = MaterialTheme.colorScheme
    val dark = LocalDarkMode.current
    return remember(colors, dark) {
        if (!dark) {
            HomePalette(
                backdrop = colors.surfaceContainer,
                sheet = colors.surfaceBright,
                sheetBorder = colors.outlineVariant.copy(alpha = 0.42f),
                headerPill = colors.surfaceBright,
                headerPillBorder = colors.outlineVariant.copy(alpha = 0.55f),
                activeTabPill = colors.surfaceContainer,
                cardSurface = colors.surfaceContainerLow,
                cardHighlight = colors.surfaceContainer,
                divider = colors.outlineVariant.copy(alpha = 0.50f),
                fabContainer = colors.onSurface,
                fabContent = colors.surfaceBright,
                iconSelected = colors.onSurface,
                iconUnselected = colors.onSurfaceVariant.copy(alpha = 0.85f),
                statusDot = colors.primary,
                statusPillBg = colors.primaryContainer.copy(alpha = 0.72f),
                statusPillContent = colors.onPrimaryContainer,
            )
        } else {
            HomePalette(
                backdrop = colors.background,
                sheet = colors.surfaceContainerLow,
                sheetBorder = colors.outlineVariant.copy(alpha = 0.40f),
                headerPill = colors.surfaceContainerHigh,
                headerPillBorder = colors.outlineVariant.copy(alpha = 0.45f),
                activeTabPill = colors.surfaceContainerHigh,
                cardSurface = colors.surfaceContainer,
                cardHighlight = colors.surfaceContainerHigh,
                divider = colors.outlineVariant.copy(alpha = 0.40f),
                fabContainer = colors.onSurface,
                fabContent = colors.surface,
                iconSelected = colors.onSurface,
                iconUnselected = colors.onSurfaceVariant.copy(alpha = 0.76f),
                statusDot = colors.primary,
                statusPillBg = colors.primaryContainer.copy(alpha = 0.60f),
                statusPillContent = colors.onPrimaryContainer,
            )
        }
    }
}

internal object HomeMotion {
    fun pagerSpring(distance: Int): SpringSpec<Float> = spring(
        dampingRatio = if (distance > 1) 0.90f else 0.86f,
        stiffness = if (distance > 1) 520f else 420f,
    )

    val pressSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.65f,
        stiffness = 700f,
    )

    val iconBounceUp: SpringSpec<Float> = spring(
        dampingRatio = 0.52f,
        stiffness = 620f,
    )

    val iconBounceSettle: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = 380f,
    )
}

internal data class TabPillMetrics(
    val leftPx: Float,
    val widthPx: Float,
)

internal data class PageTransformValues(
    val scale: Float,
    val alpha: Float,
    val parallaxFraction: Float,
)

/**
 * Computes the continuous horizontal bounds of the active tab indicator pill.
 * The pill glides smoothly across slots and subtly elongates mid-transition for a fluid feel.
 */
internal fun calculateSlidingPillMetrics(
    rowWidthPx: Float,
    tabCount: Int,
    position: Float,
    maxPillWidthPx: Float,
    minInsetPx: Float,
): TabPillMetrics {
    if (tabCount <= 0 || rowWidthPx <= 0f) return TabPillMetrics(0f, 0f)
    val clampedPos = position.coerceIn(0f, (tabCount - 1).toFloat())
    val slotWidth = rowWidthPx / tabCount
    val baseWidth = minOf(maxPillWidthPx, (slotWidth - minInsetPx * 2f).coerceAtLeast(slotWidth * 0.55f))
    val fraction = clampedPos - kotlin.math.floor(clampedPos)
    val stretchFactor = 1f + 0.16f * sin(PI * fraction).toFloat()
    val width = (baseWidth * stretchFactor).coerceAtMost(slotWidth * 1.15f).coerceAtMost(rowWidthPx)
    val centerX = (clampedPos + 0.5f) * slotWidth
    val left = (centerX - width / 2f).coerceIn(0f, (rowWidthPx - width).coerceAtLeast(0f))
    return TabPillMetrics(leftPx = left, widthPx = width)
}

/**
 * Continuous selection weight in [0f, 1f] for a tab at [tabIndex] given the pager's fractional position.
 */
internal fun tabSelectionProgress(tabIndex: Int, pagerPosition: Float): Float =
    (1f - abs(pagerPosition - tabIndex)).coerceIn(0f, 1f)

/**
 * Depth, scale, and alpha curves for each page inside the home HorizontalPager.
 */
internal fun pageTransitionValues(pageOffset: Float): PageTransformValues {
    val absOffset = abs(pageOffset).coerceIn(0f, 1f)
    val scale = 1f - 0.038f * absOffset
    val alpha = 1f - 0.52f * absOffset
    return PageTransformValues(
        scale = scale,
        alpha = alpha,
        parallaxFraction = -pageOffset.coerceIn(-1f, 1f),
    )
}
