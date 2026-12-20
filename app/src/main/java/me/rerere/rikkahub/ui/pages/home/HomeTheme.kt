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
import kotlin.math.floor
import kotlin.math.sin

/**
 * RikkaHub Material 3 Expressive home palette.
 * Adapts naturally to every preset theme and dynamic color in Light, Dark, and AMOLED modes.
 */
@Immutable
data class HomePalette(
    val canvas: Color,
    val topBarScrolled: Color,
    val bottomBar: Color,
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
    val demoBadgeBg: Color,
    val demoBadgeContent: Color,
)

@Composable
fun rememberHomePalette(): HomePalette {
    val colors = MaterialTheme.colorScheme
    val dark = LocalDarkMode.current
    return remember(colors, dark) {
        if (!dark) {
            HomePalette(
                canvas = colors.surface,
                topBarScrolled = colors.surfaceContainerLow,
                bottomBar = colors.surface,
                activeTabPill = colors.secondaryContainer.copy(alpha = 0.88f),
                cardSurface = colors.surfaceBright,
                cardHighlight = colors.secondaryContainer.copy(alpha = 0.55f),
                divider = colors.outlineVariant.copy(alpha = 0.45f),
                fabContainer = colors.primaryContainer,
                fabContent = colors.onPrimaryContainer,
                iconSelected = colors.onSecondaryContainer,
                iconUnselected = colors.onSurfaceVariant.copy(alpha = 0.78f),
                statusDot = colors.primary,
                statusPillBg = colors.primaryContainer.copy(alpha = 0.75f),
                statusPillContent = colors.onPrimaryContainer,
                demoBadgeBg = colors.tertiaryContainer.copy(alpha = 0.72f),
                demoBadgeContent = colors.onTertiaryContainer,
            )
        } else {
            HomePalette(
                canvas = colors.surface,
                topBarScrolled = colors.surfaceContainerLow,
                bottomBar = colors.surface,
                activeTabPill = colors.secondaryContainer.copy(alpha = 0.82f),
                cardSurface = colors.surfaceContainerLow,
                cardHighlight = colors.secondaryContainer.copy(alpha = 0.45f),
                divider = colors.outlineVariant.copy(alpha = 0.36f),
                fabContainer = colors.primaryContainer,
                fabContent = colors.onPrimaryContainer,
                iconSelected = colors.onSecondaryContainer,
                iconUnselected = colors.onSurfaceVariant.copy(alpha = 0.72f),
                statusDot = colors.primary,
                statusPillBg = colors.primaryContainer.copy(alpha = 0.65f),
                statusPillContent = colors.onPrimaryContainer,
                demoBadgeBg = colors.tertiaryContainer.copy(alpha = 0.62f),
                demoBadgeContent = colors.onTertiaryContainer,
            )
        }
    }
}

internal object HomeMotion {
    fun pagerSpring(distance: Int): SpringSpec<Float> = spring(
        dampingRatio = if (distance > 1) 0.88f else 0.84f,
        stiffness = if (distance > 1) 500f else 430f,
    )

    val pillGlideSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.78f,
        stiffness = 460f,
    )

    val pressSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.66f,
        stiffness = 720f,
    )

    val iconBounceUp: SpringSpec<Float> = spring(
        dampingRatio = 0.56f,
        stiffness = 640f,
    )

    val iconBounceSettle: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = 420f,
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
    val fraction = clampedPos - floor(clampedPos)
    val stretchFactor = 1f + 0.14f * sin(PI * fraction).toFloat()
    val width = (baseWidth * stretchFactor).coerceAtMost(slotWidth * 1.12f).coerceAtMost(rowWidthPx)
    val centerX = (clampedPos + 0.5f) * slotWidth
    val left = (centerX - width / 2f).coerceIn(0f, (rowWidthPx - width).coerceAtLeast(0f))
    return TabPillMetrics(leftPx = left, widthPx = width)
}

/**
 * Continuous selection weight in [0f, 1f] for a tab at [tabIndex] given the indicator's fractional position.
 */
internal fun tabSelectionProgress(tabIndex: Int, pagerPosition: Float): Float =
    (1f - abs(pagerPosition - tabIndex)).coerceIn(0f, 1f)

/**
 * Depth, scale, and alpha curves for each page inside the home HorizontalPager.
 */
internal fun pageTransitionValues(pageOffset: Float): PageTransformValues {
    val absOffset = abs(pageOffset).coerceIn(0f, 1f)
    val scale = 1f - 0.032f * absOffset
    val alpha = 1f - 0.48f * absOffset
    return PageTransformValues(
        scale = scale,
        alpha = alpha,
        parallaxFraction = -pageOffset.coerceIn(-1f, 1f),
    )
}
