package me.rerere.rikkahub.ui.components.nav

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateTo
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.ui.theme.surfaceTokens
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

internal const val LARGE_TOP_BAR_PINNED_HEIGHT_DP = 64f
internal const val LARGE_TOP_BAR_EXTRA_HEIGHT_DP = 56f
internal const val LARGE_TOP_BAR_SUBTITLE_EXTRA_HEIGHT_DP = 76f
internal const val LARGE_TITLE_EXPANDED_SP = 30f
internal const val LARGE_TITLE_COLLAPSED_SP = 19.5f
internal const val LARGE_TITLE_COLLAPSED_SCALE = LARGE_TITLE_COLLAPSED_SP / LARGE_TITLE_EXPANDED_SP

@Immutable
internal data class LargeTitleMorphMetrics(
    val scale: Float,
    val startXPx: Float,
    val centerYPx: Float,
    val subtitleAlpha: Float,
    val subtitleTranslationYPx: Float,
)

/**
 * Computes continuous single-node title morph geometry from expanded large-title placement to
 * collapsed pinned-bar placement.
 *
 * The horizontal glide uses an accelerating arc (`1 - (1 - f)^2.35`) so the title sweeps smoothly
 * past the bottom-right corner of the circular navigation button without ever grazing it, while
 * vertical position and scale track the scroll fraction linearly for tight finger-locked physics.
 */
internal fun calculateLargeTitleMorphMetrics(
    collapsedFraction: Float,
    expandedStartXPx: Float,
    collapsedStartXPx: Float,
    expandedCenterYPx: Float,
    collapsedCenterYPx: Float,
    density: Float,
): LargeTitleMorphMetrics {
    val f = collapsedFraction.coerceIn(0f, 1f)
    // Gentle accelerating horizontal arc clears the circular navigation button without lurching
    // sideways at the very beginning of a scroll gesture.
    val xProgress = 1f - (1f - f).pow(1.55f)
    val scale = lerp(1f, LARGE_TITLE_COLLAPSED_SCALE, f)
    val startX = lerp(expandedStartXPx, collapsedStartXPx, xProgress)
    val centerY = lerp(expandedCenterYPx, collapsedCenterYPx, f)
    val subtitleAlpha = (1f - f * 2.2f).coerceIn(0f, 1f)
    val subtitleTranslationY = -f * 16f * density
    return LargeTitleMorphMetrics(
        scale = scale,
        startXPx = startX,
        centerYPx = centerY,
        subtitleAlpha = subtitleAlpha,
        subtitleTranslationYPx = subtitleTranslationY,
    )
}

/**
 * Computes subtle bottom hairline opacity once scrolled content passes underneath the top bar.
 */
internal fun calculateTopBarDividerAlpha(
    contentOffsetPx: Float,
    collapsedFraction: Float,
    density: Float,
): Float {
    val thresholdPx = (24f * density).coerceAtLeast(1f)
    val contentFraction = (-contentOffsetPx / thresholdPx).coerceIn(0f, 1f)
    val f = collapsedFraction.coerceIn(0f, 1f)
    return (contentFraction * (0.35f + 0.65f * f)).coerceIn(0f, 1f)
}

/**
 * Claude-inspired collapsing large top app bar with **single-node continuous title morphing**.
 *
 * Unlike Material 3's default `LargeFlexibleTopAppBar` (which fades out one text slot and suddenly
 * swaps in a second collapsed text slot), this bar renders a single title composable that glides
 * and scales continuously with subpixel precision in `graphicsLayer` from the expanded display
 * position right beside the pinned circular navigation button, with zero recompositions during
 * scroll.
 *
 * Drop-in compatible with `Scaffold` + `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()`.
 */
@Composable
fun SmoothLargeTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    colors: TopAppBarColors = CustomColors.topBarColors,
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    val density = LocalDensity.current
    val tokens = MaterialTheme.surfaceTokens
    val hasSubtitle = subtitle != null

    val pinnedHeightPx = with(density) { LARGE_TOP_BAR_PINNED_HEIGHT_DP.dp.toPx() }
    val defaultExtraHeightPx = with(density) {
        (if (hasSubtitle) LARGE_TOP_BAR_SUBTITLE_EXTRA_HEIGHT_DP else LARGE_TOP_BAR_EXTRA_HEIGHT_DP).dp.toPx()
    }
    val heightLimitRef = androidx.compose.runtime.remember { floatArrayOf(-defaultExtraHeightPx) }

    SideEffect {
        val state = scrollBehavior?.state ?: return@SideEffect
        val desiredLimit = heightLimitRef[0].takeIf { it < 0f } ?: -defaultExtraHeightPx
        if (abs(state.heightOffsetLimit - desiredLimit) > 0.5f) {
            state.heightOffsetLimit = desiredLimit
        }
    }

    val dragModifier = if (scrollBehavior != null && !scrollBehavior.isPinned) {
        Modifier.draggable(
            orientation = Orientation.Vertical,
            state = rememberDraggableState { delta ->
                scrollBehavior.state.heightOffset += delta
            },
            onDragStopped = { velocity ->
                settleSmoothTopAppBar(
                    state = scrollBehavior.state,
                    velocity = velocity,
                    flingAnimationSpec = scrollBehavior.flingAnimationSpec,
                    snapAnimationSpec = scrollBehavior.snapAnimationSpec,
                )
            },
        )
    } else {
        Modifier
    }

    val titleBaseStyle = MaterialTheme.typography.headlineMedium.copy(
        fontSize = LARGE_TITLE_EXPANDED_SP.sp,
        lineHeight = (LARGE_TITLE_EXPANDED_SP + 6f).sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp,
    )
    val subtitleBaseStyle = MaterialTheme.typography.bodyMedium

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(dragModifier)
            .clipToBounds()
            .drawBehind {
                val f = scrollBehavior?.state?.collapsedFraction?.coerceIn(0f, 1f) ?: 0f
                drawRect(lerp(colors.containerColor, colors.scrolledContainerColor, f))
            }
            .drawWithContent {
                drawContent()
                val dividerAlpha = calculateTopBarDividerAlpha(
                    contentOffsetPx = scrollBehavior?.state?.contentOffset ?: 0f,
                    collapsedFraction = scrollBehavior?.state?.collapsedFraction ?: 0f,
                    density = this.density,
                )
                if (dividerAlpha > 0.001f) {
                    val strokePx = 0.5.dp.toPx()
                    drawLine(
                        color = tokens.hairline.copy(alpha = tokens.hairline.alpha * dividerAlpha),
                        start = Offset(0f, size.height - strokePx / 2f),
                        end = Offset(size.width, size.height - strokePx / 2f),
                        strokeWidth = strokePx,
                    )
                }
            },
    ) {
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(windowInsets),
            content = {
                Box(
                    modifier = Modifier.layoutId(LAYOUT_ID_NAV),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    CompositionLocalProvider(LocalContentColor provides colors.navigationIconContentColor) {
                        navigationIcon()
                    }
                }

                Row(
                    modifier = Modifier.layoutId(LAYOUT_ID_ACTIONS),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    content = {
                        CompositionLocalProvider(LocalContentColor provides colors.actionIconContentColor) {
                            actions()
                        }
                    },
                )

                Box(
                    modifier = Modifier
                        .layoutId(LAYOUT_ID_TITLE)
                        .semantics { heading() },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    CompositionLocalProvider(LocalContentColor provides colors.titleContentColor) {
                        ProvideTextStyle(value = titleBaseStyle, content = title)
                    }
                }

                if (subtitle != null) {
                    Box(
                        modifier = Modifier.layoutId(LAYOUT_ID_SUBTITLE),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                            ProvideTextStyle(value = subtitleBaseStyle, content = subtitle)
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val layoutWidth = constraints.maxWidth
            val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val horizontalEdgePx = 12.dp.roundToPx()
            val expandedTitleStartPx = 20.dp.toPx()
            val titleGapAfterNavPx = 8.dp.toPx()
            val titleGapBeforeActionsPx = 8.dp.toPx()
            val pinnedHeightInt = pinnedHeightPx.roundToInt()

            val navPlaceable = measurables
                .first { it.layoutId == LAYOUT_ID_NAV }
                .measure(looseConstraints.copy(maxHeight = pinnedHeightInt))

            val actionsPlaceable = measurables
                .first { it.layoutId == LAYOUT_ID_ACTIONS }
                .measure(looseConstraints.copy(maxHeight = pinnedHeightInt))

            val collapsedStartPx = if (navPlaceable.width > 0) {
                horizontalEdgePx + navPlaceable.width + titleGapAfterNavPx
            } else {
                expandedTitleStartPx
            }
            val actionsReservedPx = if (actionsPlaceable.width > 0) {
                horizontalEdgePx + actionsPlaceable.width + titleGapBeforeActionsPx
            } else {
                expandedTitleStartPx
            }

            val expandedMaxTitleWidth = (layoutWidth - expandedTitleStartPx - expandedTitleStartPx)
                .roundToInt()
                .coerceAtLeast(1)
            val collapsedAvailableWidth = (layoutWidth - collapsedStartPx - actionsReservedPx)
                .roundToInt()
                .coerceAtLeast(1)
            val titleMaxWidth = minOf(
                expandedMaxTitleWidth,
                (collapsedAvailableWidth / LARGE_TITLE_COLLAPSED_SCALE).roundToInt().coerceAtLeast(1),
            )
            val titleMaxHeight = (pinnedHeightPx / LARGE_TITLE_COLLAPSED_SCALE).roundToInt()

            val titlePlaceable = measurables
                .first { it.layoutId == LAYOUT_ID_TITLE }
                .measure(
                    Constraints(
                        minWidth = 0,
                        maxWidth = titleMaxWidth,
                        minHeight = 0,
                        maxHeight = titleMaxHeight,
                    ),
                )

            val subtitlePlaceable = measurables
                .firstOrNull { it.layoutId == LAYOUT_ID_SUBTITLE }
                ?.measure(
                    Constraints(
                        minWidth = 0,
                        maxWidth = expandedMaxTitleWidth,
                        minHeight = 0,
                        maxHeight = looseConstraints.maxHeight,
                    ),
                )

            val subtitleGapPx = 4.dp.toPx()
            val expandedTopPaddingPx = 4.dp.toPx()
            val expandedBottomPaddingPx = 12.dp.toPx()
            val minRequiredExtraPx = expandedTopPaddingPx + titlePlaceable.height +
                (if (subtitlePlaceable != null) subtitleGapPx + subtitlePlaceable.height else 0f) +
                expandedBottomPaddingPx
            val effectiveExtraPx = maxOf(defaultExtraHeightPx, minRequiredExtraPx)
            heightLimitRef[0] = -effectiveExtraPx

            val heightOffset = scrollBehavior?.state?.heightOffset ?: 0f
            val currentHeightPx = (pinnedHeightPx + effectiveExtraPx + heightOffset)
                .roundToInt()
                .coerceIn(pinnedHeightInt, (pinnedHeightPx + effectiveExtraPx).roundToInt())

            val expandedCenterYPx = if (subtitlePlaceable != null) {
                pinnedHeightPx + expandedTopPaddingPx + titlePlaceable.height / 2f
            } else {
                maxOf(
                    pinnedHeightPx + effectiveExtraPx * 0.44f,
                    pinnedHeightPx + expandedTopPaddingPx + titlePlaceable.height / 2f,
                )
            }
            val collapsedCenterYPx = pinnedHeightPx * 0.5f
            val isRtl = layoutDirection == LayoutDirection.Rtl

            layout(layoutWidth, currentHeightPx) {
                // Navigation icon: pinned vertically centered in the top row.
                val navY = (pinnedHeightInt - navPlaceable.height) / 2
                navPlaceable.placeRelative(x = horizontalEdgePx, y = navY)

                // Actions row: pinned vertically centered at the end of the top row.
                val actionsY = (pinnedHeightInt - actionsPlaceable.height) / 2
                actionsPlaceable.placeRelative(
                    x = (layoutWidth - horizontalEdgePx - actionsPlaceable.width).coerceAtLeast(0),
                    y = actionsY,
                )

                val fraction = scrollBehavior?.state?.collapsedFraction?.coerceIn(0f, 1f) ?: 0f
                val morph = calculateLargeTitleMorphMetrics(
                    collapsedFraction = fraction,
                    expandedStartXPx = expandedTitleStartPx,
                    collapsedStartXPx = collapsedStartPx,
                    expandedCenterYPx = expandedCenterYPx,
                    collapsedCenterYPx = collapsedCenterYPx,
                    density = this@Layout.density,
                )

                // Single continuous morphing title placed at origin with subpixel graphicsLayer motion.
                titlePlaceable.placeWithLayer(x = 0, y = 0) {
                    transformOrigin = TransformOrigin(if (isRtl) 1f else 0f, 0.5f)
                    scaleX = morph.scale
                    scaleY = morph.scale
                    translationX = if (isRtl) {
                        layoutWidth - morph.startXPx - titlePlaceable.width
                    } else {
                        morph.startXPx
                    }
                    translationY = morph.centerYPx - titlePlaceable.height / 2f
                }

                if (subtitlePlaceable != null && morph.subtitleAlpha > 0.001f) {
                    val subtitleTopY = expandedCenterYPx + titlePlaceable.height / 2f + subtitleGapPx
                    subtitlePlaceable.placeWithLayer(x = 0, y = 0) {
                        alpha = morph.subtitleAlpha
                        translationX = if (isRtl) {
                            layoutWidth - expandedTitleStartPx - subtitlePlaceable.width
                        } else {
                            expandedTitleStartPx
                        }
                        translationY = subtitleTopY + morph.subtitleTranslationYPx
                    }
                }
            }
        }
    }
}

private const val LAYOUT_ID_NAV = "nav"
private const val LAYOUT_ID_ACTIONS = "actions"
private const val LAYOUT_ID_TITLE = "title"
private const val LAYOUT_ID_SUBTITLE = "subtitle"

private suspend fun settleSmoothTopAppBar(
    state: TopAppBarState,
    velocity: Float,
    flingAnimationSpec: DecayAnimationSpec<Float>?,
    snapAnimationSpec: AnimationSpec<Float>?,
) {
    if (state.collapsedFraction < 0.01f || state.collapsedFraction == 1f) return
    var remainingVelocity = velocity
    if (flingAnimationSpec != null && abs(velocity) > 1f) {
        var lastValue = 0f
        AnimationState(
            initialValue = 0f,
            initialVelocity = velocity,
        ).animateDecay(flingAnimationSpec) {
            val delta = value - lastValue
            val initialHeightOffset = state.heightOffset
            state.heightOffset = initialHeightOffset + delta
            val consumed = abs(initialHeightOffset - state.heightOffset)
            lastValue = value
            remainingVelocity = this.velocity
            if (abs(delta - consumed) > 0.5f) this.cancelAnimation()
        }
    }
    if (snapAnimationSpec != null && state.heightOffset < 0f && state.heightOffset > state.heightOffsetLimit) {
        val targetOffset = if (state.collapsedFraction < 0.5f) 0f else state.heightOffsetLimit
        AnimationState(initialValue = state.heightOffset, initialVelocity = remainingVelocity).animateTo(
            targetValue = targetOffset,
            animationSpec = snapAnimationSpec,
        ) {
            state.heightOffset = value
        }
    }
}
