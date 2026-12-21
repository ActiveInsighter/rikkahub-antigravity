package me.rerere.rikkahub.ui.components.nav

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneDecoratorStrategy
import androidx.navigation3.scene.SceneDecoratorStrategyScope
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.surfaceTokens
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val PREDICTIVE_BACK_CORNER_RADIUS_DP = 28f
internal const val PREDICTIVE_BACK_SHADOW_DP = 16f
internal const val PREDICTIVE_BACK_EDGE_INSET_DP = 8f

internal const val PUSH_TRANSITION_DURATION_MS = 340
internal const val POP_TRANSITION_DURATION_MS = 300
internal const val PREDICTIVE_POP_DURATION_MS = 360
internal const val FADE_IN_TRANSITION_DURATION_MS = 210
internal const val FADE_OUT_TRANSITION_DURATION_MS = 140

/**
 * Claude Android's signature emphasized deceleration curve (`cubic-bezier(0.2, 0, 0, 1)`),
 * used for forward push, pop settle, and clean cross-fade transitions.
 */
internal val ClaudeEmphasizedEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

/**
 * Claude Android's predictive-back drag progress remapping curve (`cubic-bezier(0.1, 0.1, 0, 1)`):
 * gives immediate tactile detachment right as the finger leaves the screen edge, then gently
 * cushions toward full drag depth.
 */
internal val ClaudePredictiveBackEasing = CubicBezierEasing(0.1f, 0.1f, 0.0f, 1.0f)

/**
 * Keeps a shrinking card opaque throughout the interactive drag (`0..0.72`), dissolving cleanly
 * during completion (`0.72..1.0`). Retained for fallback & compatibility metrics.
 */
internal val PredictiveBackLateFadeEasing = Easing { fraction ->
    ((fraction - 0.72f) / 0.28f).coerceIn(0f, 1f)
}

/**
 * Ramps card corner rounding up early during non-gesture pops so corners appear naturally as
 * soon as the page lifts.
 */
internal val PredictiveBackEarlyCornerEasing = Easing { fraction ->
    (fraction / 0.35f).coerceIn(0f, 1f)
}

enum class NavTransitionMode {
    Push,
    Pop,
    PredictivePop,
    Fade,
}

@Immutable
internal data class PredictiveEdgeTransform(
    val targetScale: Float,
    val pivotX: Float,
    val incomingSlideFraction: Float,
)

/**
 * Asymmetric edge parameters inspired by Claude Android's predictive back:
 * - [NavigationEvent.EDGE_LEFT]: foreground shifts right toward an 8dp edge inset (effectively
 *   pivoting right) to open a generous preview of the previous screen on the left.
 * - [NavigationEvent.EDGE_RIGHT]: foreground stays balanced/centered while STILL revealing the
 *   previous screen on the left and pulling cleanly away from the right-edge thumb.
 */
internal fun predictiveEdgeTransform(swipeEdge: Int): PredictiveEdgeTransform = when (swipeEdge) {
    NavigationEvent.EDGE_LEFT -> PredictiveEdgeTransform(
        targetScale = 0.90f,
        pivotX = 0.78f,
        incomingSlideFraction = -0.18f,
    )
    NavigationEvent.EDGE_RIGHT -> PredictiveEdgeTransform(
        targetScale = 0.90f,
        pivotX = 0.42f,
        incomingSlideFraction = -0.18f,
    )
    else -> PredictiveEdgeTransform(
        targetScale = 0.90f,
        pivotX = 0.50f,
        incomingSlideFraction = -0.18f,
    )
}

@Immutable
internal data class ClaudePredictiveBackLayerTransform(
    val scale: Float,
    val alpha: Float,
    val translationX: Float,
    val translationY: Float,
    val cornerRadiusPx: Float,
    val shadowElevationPx: Float,
    val scrimAlpha: Float,
)

@Immutable
internal data class ClaudePredictiveBackFrame(
    val foreground: ClaudePredictiveBackLayerTransform,
    val background: ClaudePredictiveBackLayerTransform,
)

/**
 * Computes Claude Android's exact asymmetric predictive-back frame for both the exiting foreground
 * screen and the entering background screen.
 *
 * - [dragProgress]: eased drag progress `p` in `[0, 1]` (via [ClaudePredictiveBackEasing]).
 * - [commitProgress]: eased commit/release progress `t` in `[0, 1]`: stays `0` throughout the
 *   entire drag and cancel unwind, then animates `0 -> 1` upon release commit.
 * - Foreground stays 100% opaque while dragging, shrinks to `0.90`, rounds to the display corner
 *   radius, follows finger vertical drift with bounded parallax, and shifts asymmetrically by
 *   [swipeEdge] (`EDGE_LEFT` hugs the far edge at 8dp inset; `EDGE_RIGHT` stays balanced/centered).
 * - Background peeks out on the start side (`-18% -> -10%` while dragging, settling to `0%` on
 *   commit), subtly recessed (`0.94`) behind a smooth depth scrim that clears on commit.
 */
internal fun calculateClaudePredictiveBackFrame(
    dragProgress: Float,
    commitProgress: Float,
    swipeEdge: Int,
    widthPx: Float,
    heightPx: Float,
    density: Float,
    deltaTouchYPx: Float = 0f,
    cornerRadiusMaxPx: Float = PREDICTIVE_BACK_CORNER_RADIUS_DP * density,
    maxScrimAlpha: Float = 0.25f,
    isRtl: Boolean = false,
): ClaudePredictiveBackFrame {
    val p = dragProgress.coerceIn(0f, 1f)
    val t = commitProgress.coerceIn(0f, 1f)
    val dirSign = if (isRtl) -1f else 1f
    val isStartEdge = if (!isRtl) {
        swipeEdge == NavigationEvent.EDGE_LEFT
    } else {
        swipeEdge == NavigationEvent.EDGE_RIGHT
    }

    val fgDragScale = lerp(1.0f, 0.90f, p)
    val fgScale = lerp(fgDragScale, 0.94f, t)

    val edgeInsetPx = PREDICTIVE_BACK_EDGE_INSET_DP * density
    val fgDragTx = if (widthPx > 0f && isStartEdge) {
        val rightShift = ((widthPx - fgDragScale * widthPx) * 0.5f) - (p * edgeInsetPx)
        dirSign * rightShift.coerceAtLeast(0f)
    } else {
        0f
    }
    val fgTx = lerp(fgDragTx, dirSign * widthPx * 0.22f, t)

    val maxVerticalShift = if (heightPx > 0f) {
        ((heightPx / 20f) - (8f * density)).coerceAtLeast(0f)
    } else {
        0f
    }
    val normalizedDeltaY = if (heightPx > 0f) {
        (deltaTouchYPx / heightPx).coerceIn(-0.6f, 0.6f)
    } else {
        0f
    }
    val verticalRamp = (p * 3f).coerceAtMost(1f)
    val fgDragTy = normalizedDeltaY * verticalRamp * maxVerticalShift
    val fgTy = lerp(fgDragTy, 0f, t)

    val fgAlpha = (1f - t).coerceIn(0f, 1f)
    val fgCornerPx = cornerRadiusMaxPx * p
    val fgShadowPx = (PREDICTIVE_BACK_SHADOW_DP * density) * p * (1f - t)

    val bgDragScale = lerp(1.0f, 0.94f, p)
    val bgScale = lerp(bgDragScale, 1.0f, t)
    val bgDragTx = -dirSign * widthPx * lerp(0.18f, 0.10f, p)
    val bgTx = lerp(bgDragTx, 0f, t)
    val bgTy = lerp(fgDragTy * 0.35f, 0f, t)
    val bgScrim = (maxScrimAlpha * (p * 2.5f).coerceAtMost(1f) * (1f - t)).coerceIn(0f, 1f)

    return ClaudePredictiveBackFrame(
        foreground = ClaudePredictiveBackLayerTransform(
            scale = fgScale,
            alpha = fgAlpha,
            translationX = fgTx,
            translationY = fgTy,
            cornerRadiusPx = fgCornerPx,
            shadowElevationPx = fgShadowPx,
            scrimAlpha = 0f,
        ),
        background = ClaudePredictiveBackLayerTransform(
            scale = bgScale,
            alpha = 1f,
            translationX = bgTx,
            translationY = bgTy,
            cornerRadiusPx = 0f,
            shadowElevationPx = 0f,
            scrimAlpha = bgScrim,
        ),
    )
}

/**
 * Resolves `(dragProgress, commitProgress)` from a single [NavDisplay] `SeekableTransitionState`
 * raw fraction (`0..1`), keeping the card C0-continuous across drag, cancel, and commit release.
 */
internal fun resolveNavPredictivePhases(
    rawFraction: Float,
    isCommitted: Boolean,
    commitStartRawFraction: Float,
): Pair<Float, Float> {
    val raw = rawFraction.coerceIn(0f, 1f)
    if (!isCommitted) {
        return ClaudePredictiveBackEasing.transform(raw) to 0f
    }
    val startRaw = commitStartRawFraction.coerceIn(0f, 0.95f)
    val baseDragP = ClaudePredictiveBackEasing.transform(startRaw)
    val rawCommit = ((raw - startRaw) / (1f - startRaw).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
    val commitT = ClaudeEmphasizedEasing.transform(rawCommit)
    val dragP = lerp(baseDragP, 1f, commitT)
    return dragP to commitT
}

/**
 * Non-recomposition transition & gesture tracker shared between [NavDisplay] transition specs,
 * `onBack`, and [PredictiveBackSceneDecoratorStrategy].
 */
@Stable
class NavTransitionDirectionState {
    var mode: NavTransitionMode = NavTransitionMode.Push
    var isPopping: Boolean
        get() = mode == NavTransitionMode.Pop || mode == NavTransitionMode.PredictivePop
        set(value) {
            mode = if (value) NavTransitionMode.Pop else NavTransitionMode.Push
        }

    internal var isGestureDragging: Boolean = false
    internal var isGestureCommitted: Boolean = false
    internal var gestureSwipeEdge: Int = NavigationEvent.EDGE_NONE
    internal var gestureStartTouchY: Float = 0f
    internal var gestureCurrentTouchY: Float = 0f
    internal var lastObservedRawProgress: Float = 0f
    internal var commitStartRawProgress: Float = 0f

    fun beginPush() {
        mode = NavTransitionMode.Push
        clearGestureState()
    }

    fun beginPop() {
        mode = NavTransitionMode.Pop
        clearGestureState()
    }

    fun beginFade() {
        mode = NavTransitionMode.Fade
        clearGestureState()
    }

    fun beginPredictivePop(swipeEdge: Int) {
        mode = NavTransitionMode.PredictivePop
        gestureSwipeEdge = swipeEdge
        isGestureCommitted = false
        commitStartRawProgress = 0f
        if (!isGestureDragging) {
            lastObservedRawProgress = 0f
            gestureStartTouchY = 0f
            gestureCurrentTouchY = 0f
        }
    }

    /**
     * Must be invoked synchronously inside `NavDisplay`'s `onBack` callback before popping the
     * back stack so predictive-back commits transition smoothly into the glide-and-dissolve phase,
     * while cancelled gestures unwind cleanly back to 0 without fading.
     */
    fun onBackInvoked() {
        if (mode == NavTransitionMode.PredictivePop || isGestureDragging) {
            isGestureCommitted = true
            commitStartRawProgress = lastObservedRawProgress.coerceIn(0f, 0.95f)
            isGestureDragging = false
        }
    }

    internal fun onNavigationEventState(state: NavigationEventTransitionState) {
        when (state) {
            is NavigationEventTransitionState.InProgress -> {
                if (state.direction == NavigationEventTransitionState.TRANSITIONING_BACK) {
                    val event = state.latestEvent
                    if (!isGestureDragging) {
                        isGestureDragging = true
                        isGestureCommitted = false
                        gestureStartTouchY = event.touchY
                        commitStartRawProgress = 0f
                    }
                    gestureCurrentTouchY = event.touchY
                    gestureSwipeEdge = event.swipeEdge
                    lastObservedRawProgress = event.progress.coerceIn(0f, 1f)
                }
            }
            NavigationEventTransitionState.Idle -> {
                isGestureDragging = false
            }
        }
    }

    internal fun recordLivePredictiveRaw(rawFraction: Float) {
        if (!isGestureCommitted) {
            lastObservedRawProgress = rawFraction.coerceIn(0f, 1f)
        }
    }

    internal fun clearGestureState() {
        isGestureDragging = false
        isGestureCommitted = false
        gestureStartTouchY = 0f
        gestureCurrentTouchY = 0f
        lastObservedRawProgress = 0f
        commitStartRawProgress = 0f
    }
}

@Composable
fun rememberNavTransitionDirectionState(): NavTransitionDirectionState {
    val state = remember { NavTransitionDirectionState() }
    val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    LaunchedEffect(dispatcher, state) {
        dispatcher?.transitionState?.collect { transitionState ->
            state.onNavigationEventState(transitionState)
        }
    }
    return state
}

/**
 * Resolves the device display's top rounded corner radius on Android 12+ (clamped to a refined
 * card range) so predictive-back corners match the physical screen curvature like Claude Android.
 */
@Composable
internal fun rememberDeviceCornerRadiusPx(maxWidthDp: Float = 0f): Float {
    val density = LocalDensity.current
    val view = LocalView.current
    return remember(view, density, maxWidthDp) {
        if (maxWidthDp >= 600f) {
            return@remember with(density) { PREDICTIVE_BACK_CORNER_RADIUS_DP.dp.toPx() }
        }
        val deviceRadiusPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat()
        } else {
            null
        }
        val minPx = with(density) { 24.dp.toPx() }
        val maxPx = with(density) { 36.dp.toPx() }
        val fallbackPx = with(density) { PREDICTIVE_BACK_CORNER_RADIUS_DP.dp.toPx() }
        if (deviceRadiusPx != null && deviceRadiusPx > 1f) {
            deviceRadiusPx.coerceIn(minPx, maxPx)
        } else {
            fallbackPx
        }
    }
}

/**
 * Clean fade transition for root swaps, classic-mode chat switches, and container-transform entries.
 */
fun appFadeTransitionSpec(
    directionState: NavTransitionDirectionState,
): ContentTransform {
    directionState.beginFade()
    return fadeIn(
        tween(FADE_IN_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
    ) togetherWith fadeOut(
        tween(FADE_OUT_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
    )
}

/**
 * Forward push transition inspired by Claude Android:
 * Decisive horizontal slide with fast early fade-in (`cubic-bezier(0.2, 0, 0, 1)`) while the
 * underlying page recedes gracefully with parallax and subtle scale depth.
 */
fun appPushTransitionSpec(
    directionState: NavTransitionDirectionState,
): ContentTransform {
    directionState.beginPush()
    return (
        slideInHorizontally(
            tween(PUSH_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
        ) { it } + fadeIn(
            tween(150, easing = ClaudeEmphasizedEasing),
        )
        ) togetherWith (
        slideOutHorizontally(
            tween(PUSH_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
        ) { -(it * 0.22f).roundToInt() } + scaleOut(
            tween(PUSH_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
            targetScale = 0.94f,
        )
        )
}

/**
 * Standard (button / non-gesture) back pop transition harmonized with predictive back's gentle
 * scale-and-glide exit.
 */
fun appPopTransitionSpec(
    directionState: NavTransitionDirectionState,
): ContentTransform {
    directionState.beginPop()
    return (
        slideInHorizontally(
            tween(POP_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
        ) { -(it * 0.20f).roundToInt() } + scaleIn(
            tween(POP_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
            initialScale = 0.94f,
        )
        ) togetherWith (
        slideOutHorizontally(
            tween(POP_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
        ) { (it * 0.28f).roundToInt() } + scaleOut(
            tween(POP_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
            targetScale = 0.91f,
        ) + fadeOut(
            tween(210, easing = ClaudeEmphasizedEasing),
        )
        )
}

/**
 * Navigation 3 predictive-back transition spec paired with [PredictiveBackSceneDecoratorStrategy].
 * Keeps the `SeekableTransitionState` timeline strictly linear over [PREDICTIVE_POP_DURATION_MS]
 * while the scene decorator applies the live finger-tracked asymmetric Claude geometry, vertical
 * parallax, rounded corners, elevation, and commit dissolve with zero double-transforms.
 */
fun appPredictivePopTransitionSpec(
    directionState: NavTransitionDirectionState,
    swipeEdge: Int,
): ContentTransform {
    directionState.beginPredictivePop(swipeEdge)
    return fadeIn(
        animationSpec = tween(PREDICTIVE_POP_DURATION_MS, easing = LinearEasing),
        initialAlpha = 0.999f,
    ) togetherWith fadeOut(
        animationSpec = tween(PREDICTIVE_POP_DURATION_MS, easing = LinearEasing),
        targetAlpha = 0.999f,
    )
}

/**
 * Navigation 3 [SceneDecoratorStrategy] that renders Claude-calibrated asymmetric predictive back
 * (live edge-aware translation, vertical finger parallax, display-matched rounded corners, shadow,
 * opaque drag -> glide-and-dissolve commit, and receding depth scrim) plus push/pop polish.
 * At rest (`Visible -> Visible`), zero clipping, shadow, or scrim overhead is applied.
 */
class PredictiveBackSceneDecoratorStrategy<T : Any>(
    private val directionState: NavTransitionDirectionState,
) : SceneDecoratorStrategy<T> {
    override fun SceneDecoratorStrategyScope<T>.decorateScene(scene: Scene<T>): Scene<T> =
        PredictiveBackDecoratedScene(scene, directionState)
}

@Composable
fun <T : Any> rememberPredictiveBackSceneDecoratorStrategy(
    directionState: NavTransitionDirectionState,
): PredictiveBackSceneDecoratorStrategy<T> = remember(directionState) {
    PredictiveBackSceneDecoratorStrategy(directionState)
}

private class PredictiveBackDecoratedScene<T : Any>(
    private val delegate: Scene<T>,
    private val directionState: NavTransitionDirectionState,
) : Scene<T> by delegate {
    override val content: @Composable () -> Unit = {
        val transition = LocalNavAnimatedContentScope.current.transition
        val tokens = MaterialTheme.surfaceTokens
        val darkMode = LocalDarkMode.current
        val layoutDirection = LocalLayoutDirection.current
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val cornerRadiusMaxPx = rememberDeviceCornerRadiusPx()
        val maxBackScrimAlpha = if (darkMode) 0.42f else 0.25f

        val durationMs = when (directionState.mode) {
            NavTransitionMode.PredictivePop -> PREDICTIVE_POP_DURATION_MS
            NavTransitionMode.Push -> PUSH_TRANSITION_DURATION_MS
            NavTransitionMode.Pop -> POP_TRANSITION_DURATION_MS
            NavTransitionMode.Fade -> FADE_IN_TRANSITION_DURATION_MS
        }

        val exitProgress by transition.animateFloat(
            transitionSpec = { tween(durationMillis = durationMs, easing = LinearEasing) },
            label = "scene_exit_progress",
        ) { state ->
            if (state == EnterExitState.PostExit) 1f else 0f
        }

        val enterProgress by transition.animateFloat(
            transitionSpec = { tween(durationMillis = durationMs, easing = LinearEasing) },
            label = "scene_enter_progress",
        ) { state ->
            if (state == EnterExitState.PreEnter) 1f else 0f
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val mode = directionState.mode
                    val isExiting = exitProgress > 0.001f
                    val isEntering = enterProgress > 0.001f

                    when {
                        !isExiting && !isEntering -> {
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
                        }

                        mode == NavTransitionMode.PredictivePop && isExiting -> {
                            directionState.recordLivePredictiveRaw(exitProgress)
                            val (dragP, commitT) = resolveNavPredictivePhases(
                                rawFraction = exitProgress,
                                isCommitted = directionState.isGestureCommitted,
                                commitStartRawFraction = directionState.commitStartRawProgress,
                            )
                            val frame = calculateClaudePredictiveBackFrame(
                                dragProgress = dragP,
                                commitProgress = commitT,
                                swipeEdge = directionState.gestureSwipeEdge,
                                widthPx = size.width,
                                heightPx = size.height,
                                density = density,
                                deltaTouchYPx = directionState.gestureCurrentTouchY - directionState.gestureStartTouchY,
                                cornerRadiusMaxPx = cornerRadiusMaxPx,
                                maxScrimAlpha = maxBackScrimAlpha,
                                isRtl = isRtl,
                            )
                            val fg = frame.foreground
                            alpha = fg.alpha
                            scaleX = fg.scale
                            scaleY = fg.scale
                            translationX = fg.translationX
                            translationY = fg.translationY
                            if (fg.cornerRadiusPx > 0.5f) {
                                shape = RoundedCornerShape(fg.cornerRadiusPx)
                                clip = true
                                shadowElevation = fg.shadowElevationPx
                            } else {
                                shape = RectangleShape
                                clip = false
                                shadowElevation = 0f
                            }
                        }

                        mode == NavTransitionMode.PredictivePop && isEntering -> {
                            val raw = (1f - enterProgress).coerceIn(0f, 1f)
                            val (dragP, commitT) = resolveNavPredictivePhases(
                                rawFraction = raw,
                                isCommitted = directionState.isGestureCommitted,
                                commitStartRawFraction = directionState.commitStartRawProgress,
                            )
                            val frame = calculateClaudePredictiveBackFrame(
                                dragProgress = dragP,
                                commitProgress = commitT,
                                swipeEdge = directionState.gestureSwipeEdge,
                                widthPx = size.width,
                                heightPx = size.height,
                                density = density,
                                deltaTouchYPx = directionState.gestureCurrentTouchY - directionState.gestureStartTouchY,
                                cornerRadiusMaxPx = cornerRadiusMaxPx,
                                maxScrimAlpha = maxBackScrimAlpha,
                                isRtl = isRtl,
                            )
                            val bg = frame.background
                            alpha = bg.alpha
                            scaleX = bg.scale
                            scaleY = bg.scale
                            translationX = bg.translationX
                            translationY = bg.translationY
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
                        }

                        mode == NavTransitionMode.Pop && isExiting -> {
                            val cornerFraction = PredictiveBackEarlyCornerEasing.transform(exitProgress)
                            val radiusPx = (24f * cornerFraction).dp.toPx()
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            if (radiusPx > 0.5f) {
                                shape = RoundedCornerShape(radiusPx)
                                clip = true
                                shadowElevation = (12f * (1f - exitProgress)).dp.toPx()
                            } else {
                                shape = RectangleShape
                                clip = false
                                shadowElevation = 0f
                            }
                        }

                        mode == NavTransitionMode.Push && isEntering -> {
                            val arc = sin(PI * enterProgress.coerceIn(0f, 1f)).toFloat()
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = (12f * arc).dp.toPx()
                        }

                        else -> {
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
                        }
                    }
                }
                .drawWithContent {
                    drawContent()
                    val mode = directionState.mode
                    val scrimAlpha = when {
                        mode == NavTransitionMode.PredictivePop && enterProgress > 0.001f -> {
                            val raw = (1f - enterProgress).coerceIn(0f, 1f)
                            val (dragP, commitT) = resolveNavPredictivePhases(
                                rawFraction = raw,
                                isCommitted = directionState.isGestureCommitted,
                                commitStartRawFraction = directionState.commitStartRawProgress,
                            )
                            (maxBackScrimAlpha * (dragP * 2.5f).coerceAtMost(1f) * (1f - commitT)).coerceIn(0f, 1f)
                        }

                        mode == NavTransitionMode.Pop && enterProgress > 0.001f -> {
                            tokens.transitionBackdropScrim.alpha * 0.85f * enterProgress
                        }

                        mode == NavTransitionMode.Push && exitProgress > 0.001f -> {
                            tokens.transitionBackdropScrim.alpha * 0.72f *
                                ClaudeEmphasizedEasing.transform(exitProgress)
                        }

                        else -> 0f
                    }
                    if (scrimAlpha > 0.001f) {
                        drawRect(Color.Black.copy(alpha = scrimAlpha))
                    }
                },
        ) {
            delegate.content()
        }
    }
}
