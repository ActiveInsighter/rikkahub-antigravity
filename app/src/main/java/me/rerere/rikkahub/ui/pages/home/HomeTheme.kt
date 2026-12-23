package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import me.rerere.rikkahub.ui.components.nav.ClaudeSpring1500
import me.rerere.rikkahub.ui.components.nav.ClaudeSpring400
import me.rerere.rikkahub.ui.components.nav.ClaudeSpring800
import me.rerere.rikkahub.ui.theme.surfaceTokens
import kotlin.math.abs
import kotlin.math.pow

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

internal const val CLAUDE_TAB_FLOURISH_DURATION_MS = 460

/**
 * Claude Android v2 verified motion specs for Home bottom bar & controls (REPORT-v2 §2.6, §6.2).
 */
internal object HomeMotion {
    /** Active tab indicator slide ("lit tab"): `Spring(1.0, 1500, threshold = 0.01)`. */
    val litTabSpring: SpringSpec<Float> = ClaudeSpring1500

    /** Active tab indicator opacity ("lit tab alpha"): `Spring(1.0, 400)`. */
    val litTabAlphaSpring: SpringSpec<Float> = ClaudeSpring400

    /** Tab icon ink coloring ("tab ink"): `Spring(1.0, 800)`. */
    val tabInkSpring: SpringSpec<Float> = ClaudeSpring800

    /** Tab icon flourish ramp on selection ("tab flourish"): `tween(460ms, Linear)`. */
    val tabFlourishSpec: TweenSpec<Float> = tween(
        durationMillis = CLAUDE_TAB_FLOURISH_DURATION_MS,
        delayMillis = 0,
        easing = LinearEasing,
    )

    /** Snappy press feedback matching Claude `gk.D = Spring(0.9, 1400)`. */
    val pressSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.9f,
        stiffness = 1400f,
    )

    /** Badge pop-in matching Claude `gj.B = Spring(0.6, 800)`. */
    val badgePopSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.6f,
        stiffness = 800f,
    )
}

@Immutable
internal data class TabPillMetrics(
    val leftPx: Float,
    val widthPx: Float,
)

@Immutable
internal data class PageTransformValues(
    val scale: Float,
    val alpha: Float,
    val parallaxFraction: Float,
)

/**
 * Computes the horizontal bounds of the active "lit tab" indicator (`d48.b94`, REPORT-v2 §2.6).
 *
 * When [maxIndicatorWidthPx] is positive, the indicator is capped and centered inside each equal
 * tab cell for clean visual proportion; when `0f`, it spans the full equal cell width.
 * Mirrors cleanly under RTL.
 */
internal fun calculateLitTabMetrics(
    totalWidthPx: Float,
    tabCount: Int,
    litTabPosition: Float,
    horizontalPaddingPx: Float = 0f,
    itemSpacingPx: Float = 0f,
    maxIndicatorWidthPx: Float = 0f,
    isRtl: Boolean = false,
): TabPillMetrics {
    if (tabCount <= 0 || totalWidthPx <= 0f) return TabPillMetrics(0f, 0f)
    val clampedPos = litTabPosition.coerceIn(0f, (tabCount - 1).toFloat())
    val totalSpacing = itemSpacingPx * (tabCount - 1).coerceAtLeast(0)
    val availableWidth = (totalWidthPx - 2f * horizontalPaddingPx - totalSpacing).coerceAtLeast(0f)
    val cellWidth = availableWidth / tabCount
    val indicatorWidth = if (maxIndicatorWidthPx > 0f) {
        minOf(maxIndicatorWidthPx, cellWidth)
    } else {
        cellWidth
    }
    val cellCenterX = horizontalPaddingPx + clampedPos * (cellWidth + itemSpacingPx) + cellWidth * 0.5f
    val rawLeft = cellCenterX - indicatorWidth * 0.5f
    val left = if (isRtl) {
        (totalWidthPx - rawLeft - indicatorWidth).coerceIn(0f, (totalWidthPx - indicatorWidth).coerceAtLeast(0f))
    } else {
        rawLeft.coerceIn(0f, (totalWidthPx - indicatorWidth).coerceAtLeast(0f))
    }
    return TabPillMetrics(leftPx = left, widthPx = indicatorWidth)
}

/**
 * Continuous selection weight in `[0f, 1f]` for a tab at [tabIndex] given the indicator's fractional position.
 */
internal fun tabSelectionProgress(tabIndex: Int, pagerPosition: Float): Float =
    (1f - abs(pagerPosition - tabIndex)).coerceIn(0f, 1f)

/**
 * Depth, scale, and alpha curves for auxiliary pager surfaces.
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
