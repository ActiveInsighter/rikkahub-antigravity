package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import me.rerere.rikkahub.ui.theme.surfaceTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/**
 * Semantic color projection for the Home shell, derived strictly from [MaterialTheme.surfaceTokens]
 * and [MaterialTheme.colorScheme] so every surface stays consistent across Light, Dark, and AMOLED.
 */
@Immutable
data class HomePalette(
    val shellBackdrop: Color,
    val contentSheet: Color,
    val topBarControl: Color,
    val bottomBar: Color,
    val activeTabPill: Color,
    val cardMuted: Color,
    val cardHighlight: Color,
    val divider: Color,
    val fabContainer: Color,
    val fabContent: Color,
    val iconSelected: Color,
    val iconUnselected: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val statusDot: Color,
    val statusPillBg: Color,
    val statusPillContent: Color,
    val demoBadgeBg: Color,
    val demoBadgeContent: Color,
)

@Composable
fun rememberHomePalette(): HomePalette {
    val tokens = MaterialTheme.surfaceTokens
    val colors = MaterialTheme.colorScheme
    return remember(tokens, colors) {
        HomePalette(
            shellBackdrop = tokens.shellBackdrop,
            contentSheet = tokens.contentSheet,
            topBarControl = tokens.topBarControlSurface,
            bottomBar = tokens.contentSheet,
            activeTabPill = tokens.activeTabPill,
            cardMuted = tokens.cardMuted,
            cardHighlight = tokens.cardSelected,
            divider = tokens.hairline,
            fabContainer = tokens.primaryActionContainer,
            fabContent = tokens.primaryActionContent,
            iconSelected = tokens.inkPrimary,
            iconUnselected = tokens.inkSecondary,
            inkPrimary = tokens.inkPrimary,
            inkSecondary = tokens.inkSecondary,
            statusDot = colors.primary,
            statusPillBg = tokens.cardMuted,
            statusPillContent = tokens.inkPrimary,
            demoBadgeBg = tokens.secondaryActionContainer,
            demoBadgeContent = tokens.inkSecondary,
        )
    }
}

internal object HomeMotion {
    fun pagerSpring(distance: Int): SpringSpec<Float> = spring(
        dampingRatio = if (distance > 1) 0.90f else 0.86f,
        stiffness = if (distance > 1) 460f else 420f,
    )

    val pillGlideSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.80f,
        stiffness = 480f,
    )

    val pressSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.68f,
        stiffness = 740f,
    )

    val iconBounceUp: SpringSpec<Float> = spring(
        dampingRatio = 0.58f,
        stiffness = 620f,
    )

    val iconBounceSettle: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = 440f,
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
 * The pill glides smoothly across slots and subtly elongates mid-transition for a liquid feel.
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
    val baseWidth = minOf(maxPillWidthPx, (slotWidth - minInsetPx * 2f).coerceAtLeast(slotWidth * 0.58f))
    val fraction = clampedPos - floor(clampedPos)
    val stretchFactor = 1f + 0.16f * sin(PI * fraction).toFloat()
    val width = (baseWidth * stretchFactor).coerceAtMost(slotWidth * 1.14f).coerceAtMost(rowWidthPx)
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
 * Uses a gentle nonlinear damping curve so pages feel solid during swipes and whisper cleanly
 * past intermediate slots during multi-tab jumps.
 */
internal fun pageTransitionValues(
    pageOffset: Float,
    attenuateAsIntermediate: Boolean = false,
): PageTransformValues {
    val absOffset = abs(pageOffset).coerceIn(0f, 1f)
    val eased = absOffset.pow(1.15f)
    val scale = 1f - 0.030f * eased
    val baseAlpha = 1f - 0.44f * eased
    val alpha = if (attenuateAsIntermediate) (baseAlpha * 0.18f).coerceIn(0f, 1f) else baseAlpha
    return PageTransformValues(
        scale = scale,
        alpha = alpha,
        parallaxFraction = -pageOffset.coerceIn(-1f, 1f),
    )
}
