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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import kotlinx.coroutines.flow.filter
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.surfaceTokens
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val PREDICTIVE_BACK_CORNER_RADIUS_DP = 28f
internal const val PREDICTIVE_BACK_SHADOW_DP = 18f
internal const val PREDICTIVE_BACK_EDGE_INSET_DP = 8f

internal const val PUSH_TRANSITION_DURATION_MS = 310
internal const val POP_TRANSITION_DURATION_MS = 280
internal const val PREDICTIVE_POP_DURATION_MS = 340
internal const val FADE_IN_TRANSITION_DURATION_MS = 190
internal const val FADE_OUT_TRANSITION_DURATION_MS = 140

/**
 * Emphasized deceleration curve (`cubic-bezier(0.2, 0, 0, 1)`) matching Material 3 & Claude Android
 * for crisp push, pop, and predictive-back commit settle motion.
 */
internal val ClaudeEmphasizedEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

/**
 * Tactile predictive-back drag progress curve (`cubic-bezier(0.1, 0.1, 0, 1)`):
 * immediate detachment right as the finger leaves the edge, cushioning smoothly at full depth.
 */
internal val ClaudePredictiveBackEasing = CubicBezierEasing(0.1f, 0.1f, 0.0f, 1.0f)

/**
 * Keeps a shrinking card opaque throughout interactive drag (`0..0.72`) and dissolves cleanly
 * during completion (`0.72..1.0`).
 */
internal val PredictiveBackLateFadeEasing = Easing { fraction ->
    ((fraction - 0.72f) / 0.28f).coerceIn(0f, 1f)
}

/**
 * Ramps card corner rounding up early when a page lifts.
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
 * Edge-aware predictive back geometry descriptor:
 * - [NavigationEvent.EDGE_LEFT]: foreground shifts right toward an 8dp far-edge inset, revealing
 *   the previous screen on the left.
 * - [NavigationEvent.EDGE_RIGHT]: foreground shifts left toward an 8dp far-edge inset, pulling
 *   cleanly away from the right-edge thumb and revealing the previous screen on the right.
 */
internal fun predictiveEdgeTransform(swipeEdge: Int): PredictiveEdgeTransform = when (swipeEdge) {
    NavigationEvent.EDGE_LEFT -> PredictiveEdgeTransform(
        targetScale = 0.90f,
        pivotX = 0.78f,
        incomingSlideFraction = 0f,
    )
    NavigationEvent.EDGE_RIGHT -> PredictiveEdgeTransform(
        targetScale = 0.90f,
        pivotX = 0.22f,
        incomingSlideFraction = 0f,
    )
    else -> PredictiveEdgeTransform(
        targetScale = 0.90f,
        pivotX = 0.50f,
        incomingSlideFraction = 0f,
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
 * Computes the predictive-back frame for both the exiting foreground page and the full-bleed
 * entering background page:
 *
 * - [dragProgress]: eased drag progress `p` in `[0, 1]` (via [ClaudePredictiveBackEasing]).
 * - [commitProgress]: eased commit/release progress `t` in `[0, 1]`: stays `0` throughout drag
 *   and cancel unwind, then animates `0 -> 1` upon commit release with exact C0 continuity.
 * - **Foreground**: remains 100% opaque while dragging, scales smoothly `1.0 -> 0.90`, rounds to
 *   the physical display corner radius, tracks finger vertical drift with bounded parallax, and
 *   shifts cleanly away from the active swipe edge (LEFT -> shifts right to 8dp inset; RIGHT ->
 *   shifts left to 8dp inset). On commit it glides further in the swipe direction while gently
 *   continuing to shrink (`-> 0.85`) and dissolving cleanly (never popping back larger).
 * - **Background**: stays 100% full-bleed (`scale = 1.0`, `tx = 0`, `ty = 0`) so no empty backdrop
 *   gaps ever appear around edges, while its depth scrim smoothly **clears** from dimmed to bright
 *   as the user pulls back and reaches `0` on commit.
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
    maxScrimAlpha: Float = 0.24f,
    isRtl: Boolean = false,
): ClaudePredictiveBackFrame {
    val p = dragProgress.coerceIn(0f, 1f)
    val t = commitProgress.coerceIn(0f, 1f)

    // Direction the foreground card moves away from the edge being swiped:
    // - EDGE_LEFT  -> moves right (+1f)
    // - EDGE_RIGHT -> moves left  (-1f)
    // - EDGE_NONE  -> follows reading direction (+1f in LTR, -1f in RTL)
    val swipeDirSign = when (swipeEdge) {
        NavigationEvent.EDGE_LEFT -> 1f
        NavigationEvent.EDGE_RIGHT -> -1f
        else -> if (isRtl) -1f else 1f
    }

    val fgDragScale = lerp(1.0f, 0.90f, p)
    val fgScale = lerp(fgDragScale, 0.85f, t)

    val edgeInsetPx = PREDICTIVE_BACK_EDGE_INSET_DP * density
    val maxHorizontalShift = if (widthPx > 0f) {
        ((widthPx - fgDragScale * widthPx) * 0.5f - (p * edgeInsetPx)).coerceAtLeast(0f)
    } else {
        0f
    }
    val fgDragTx = if (swipeEdge == NavigationEvent.EDGE_NONE) {
        0f
    } else {
        swipeDirSign * maxHorizontalShift
    }
    val fgCommitTargetTx = swipeDirSign * widthPx * 0.28f
    val fgTx = lerp(fgDragTx, fgCommitTargetTx, t)

    val maxVerticalShift = if (heightPx > 0f) {
        ((heightPx / 22f) - (8f * density)).coerceAtLeast(0f)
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

    // Stay 100% opaque throughout drag; dissolve cleanly over the first 82% of commit release.
    val fgAlpha = (1f - (t / 0.82f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
    val fgCornerPx = cornerRadiusMaxPx * p
    val fgShadowPx = (PREDICTIVE_BACK_SHADOW_DP * density) * p * (1f - t)

    // Background stays full-bleed with zero exposed voids; scrim brightens smoothly as user pulls.
    val bgDragScrim = lerp(maxScrimAlpha, maxScrimAlpha * 0.22f, p)
    val bgScrim = if (p <= 0.001f && t <= 0.001f) {
        0f
    } else {
        (bgDragScrim * (1f - t)).coerceIn(0f, 1f)
    }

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
            scale = 1f,
            alpha = 1f,
            translationX = 0f,
            translationY = 0f,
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
 * Snapshot-backed transition & gesture tracker shared between [NavDisplay] transition specs,
 * `onBack`, and [PredictiveBackSceneDecoratorStrategy].
 *
 * Gesture coordinates and commit flags are backed by Compose snapshot state and read **only**
 * inside draw / `graphicsLayer` phases so drag gestures produce zero recompositions while still
 * updating at display refresh rate when vertical finger position changes.
 */
@Stable
class NavTransitionDirectionState {
    var mode: NavTransitionMode by mutableStateOf(NavTransitionMode.Push)
        private set

    var isPopping: Boolean
        get() = mode == NavTransitionMode.Pop || mode == NavTransitionMode.PredictivePop
        set(value) {
            mode = if (value) NavTransitionMode.Pop else NavTransitionMode.Push
        }

    internal var isGestureDragging: Boolean by mutableStateOf(false)
    internal var isGestureCommitted: Boolean by mutableStateOf(false)
    internal var isPredictiveCommitInFlight: Boolean = false
    internal var gestureSwipeEdge: Int by mutableIntStateOf(NavigationEvent.EDGE_NONE)
    internal var gestureStartTouchY: Float by mutableFloatStateOf(0f)
    internal var gestureCurrentTouchY: Float by mutableFloatStateOf(0f)
    internal var lastObservedRawProgress: Float = 0f
    internal var commitStartRawProgress: Float by mutableFloatStateOf(0f)

    // Latest raw touch coordinates observed from the activity's NavigationEventDispatcher.
    private var dispatcherDragging: Boolean = false
    private var dispatcherStartTouchY: Float = 0f
    private var dispatcherCurrentTouchY: Float = 0f

    fun beginPush() {
        mode = NavTransitionMode.Push
        clearGestureState()
    }

    fun beginPop() {
        // Guard against NavDisplay re-evaluating popTransitionSpec on the exact frame a predictive
        // back gesture commits (inPredictiveBack flips false while isPop flips true).
        if (isPredictiveCommitInFlight) return
        mode = NavTransitionMode.Pop
        clearGestureState()
    }

    fun beginFade() {
        mode = NavTransitionMode.Fade
        clearGestureState()
    }

    fun beginPredictivePop(swipeEdge: Int) {
        if (isPredictiveCommitInFlight) return
        mode = NavTransitionMode.PredictivePop
        gestureSwipeEdge = swipeEdge
        isGestureCommitted = false
        commitStartRawProgress = 0f
        if (dispatcherDragging) {
            isGestureDragging = true
            gestureStartTouchY = dispatcherStartTouchY
            gestureCurrentTouchY = dispatcherCurrentTouchY
        } else if (!isGestureDragging) {
            lastObservedRawProgress = 0f
            gestureStartTouchY = 0f
            gestureCurrentTouchY = 0f
        }
    }

    /**
     * Must be invoked synchronously inside `NavDisplay`'s `onBack` callback before popping the
     * back stack so predictive-back commits transition seamlessly into the glide-and-dissolve
     * phase, while cancelled gestures unwind cleanly back to 0 without fading.
     */
    fun onBackInvoked() {
        if (mode == NavTransitionMode.PredictivePop && (isGestureDragging || lastObservedRawProgress > 0.001f)) {
            isGestureCommitted = true
            isPredictiveCommitInFlight = true
            commitStartRawProgress = lastObservedRawProgress.coerceIn(0f, 0.95f)
            isGestureDragging = false
        }
    }

    /**
     * Called when `NavDisplay`'s `AnimatedContent` transition finishes running so cancelled or
     * completed predictive gestures never leak stale state into subsequent button pops.
     */
    internal fun onTransitionSettled() {
        if (mode == NavTransitionMode.PredictivePop) {
            clearGestureState()
        }
    }

    internal fun onNavigationEventState(state: NavigationEventTransitionState) {
        when (state) {
            is NavigationEventTransitionState.InProgress -> {
                if (state.direction == NavigationEventTransitionState.TRANSITIONING_BACK) {
                    val event = state.latestEvent
                    if (!dispatcherDragging) {
                        dispatcherDragging = true
                        dispatcherStartTouchY = event.touchY
                    }
                    dispatcherCurrentTouchY = event.touchY
                    // Only mirror live touch coordinates when NavDisplay itself owns this gesture.
                    if (mode == NavTransitionMode.PredictivePop && !isGestureCommitted) {
                        if (!isGestureDragging) {
                            isGestureDragging = true
                            gestureStartTouchY = dispatcherStartTouchY
                        }
                        gestureCurrentTouchY = event.touchY
                        gestureSwipeEdge = event.swipeEdge
                        lastObservedRawProgress = event.progress.coerceIn(0f, 1f)
                    }
                }
            }
            NavigationEventTransitionState.Idle -> {
                dispatcherDragging = false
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
        isPredictiveCommitInFlight = false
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
 * card range) so predictive-back corners match the physical screen curvature.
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
 * Clean cross-fade transition for root swaps, classic-mode chat switches, and container-transform entries.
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
 * Forward push transition: crisp full-width horizontal slide-in (`cubic-bezier(0.2, 0, 0, 1)`)
 * while the underlying page glides smoothly left with parallax and depth scrim (staying full
 * scale so no backdrop gaps ever show around screen edges).
 */
fun appPushTransitionSpec(
    directionState: NavTransitionDirectionState,
): ContentTransform {
    directionState.beginPush()
    return slideInHorizontally(
        tween(PUSH_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
    ) { it } togetherWith slideOutHorizontally(
        tween(PUSH_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
    ) { -(it * 0.18f).roundToInt() }
}

/**
 * Standard (button / non-gesture) back pop transition symmetrical with [appPushTransitionSpec]:
 * exiting page glides cleanly off the trailing edge while the previous page returns from parallax
 * as its depth scrim clears.
 */
fun appPopTransitionSpec(
    directionState: NavTransitionDirectionState,
): ContentTransform {
    if (directionState.isPredictiveCommitInFlight) {
        return predictiveNeutralTransform()
    }
    directionState.beginPop()
    return slideInHorizontally(
        tween(POP_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
    ) { -(it * 0.18f).roundToInt() } togetherWith slideOutHorizontally(
        tween(POP_TRANSITION_DURATION_MS, easing = ClaudeEmphasizedEasing),
    ) { it }
}

/**
 * Navigation 3 predictive-back transition spec paired with [PredictiveBackSceneDecoratorStrategy].
 * Keeps `SeekableTransitionState` strictly linear over [PREDICTIVE_POP_DURATION_MS] while the
 * scene decorator owns all finger-tracked geometry, rounded corners, shadow, scrim, and commit
 * dissolve with zero double-transforms.
 */
fun appPredictivePopTransitionSpec(
    directionState: NavTransitionDirectionState,
    swipeEdge: Int,
): ContentTransform {
    directionState.beginPredictivePop(swipeEdge)
    return predictiveNeutralTransform()
}

private fun predictiveNeutralTransform(): ContentTransform = fadeIn(
    animationSpec = tween(PREDICTIVE_POP_DURATION_MS, easing = LinearEasing),
    initialAlpha = 0.999f,
) togetherWith fadeOut(
    animationSpec = tween(PREDICTIVE_POP_DURATION_MS, easing = LinearEasing),
    targetAlpha = 0.999f,
)

/**
 * Navigation 3 [SceneDecoratorStrategy] that renders edge-aware predictive back (live symmetric
 * left/right edge translation, vertical finger parallax, display-matched rounded corners, shadow,
 * opaque drag -> glide-and-dissolve commit, and full-bleed background with clearing scrim) plus
 * push/pop depth polish. At rest (`Visible -> Visible`), zero clipping, shadow, or scrim overhead
 * is applied.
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
        val maxBackScrimAlpha = if (darkMode) 0.42f else 0.24f

        LaunchedEffect(transition, directionState) {
            var sawRunning = false
            snapshotFlow { transition.isRunning }.collect { running ->
                if (running) {
                    sawRunning = true
                } else if (sawRunning) {
                    sawRunning = false
                    directionState.onTransitionSettled()
                }
            }
        }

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
                            // Full-bleed background stays crisp at identity transform; depth scrim
                            // is drawn in drawWithContent.
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
                        }

                        mode == NavTransitionMode.Pop && isExiting -> {
                            val arc = sin(PI * exitProgress.coerceIn(0f, 1f)).toFloat()
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = (12f * arc).dp.toPx()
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
                            val frame = calculateClaudePredictiveBackFrame(
                                dragProgress = dragP,
                                commitProgress = commitT,
                                swipeEdge = directionState.gestureSwipeEdge,
                                widthPx = size.width,
                                heightPx = size.height,
                                density = density,
                                deltaTouchYPx = 0f,
                                cornerRadiusMaxPx = cornerRadiusMaxPx,
                                maxScrimAlpha = maxBackScrimAlpha,
                                isRtl = isRtl,
                            )
                            frame.background.scrimAlpha
                        }

                        mode == NavTransitionMode.Pop && enterProgress > 0.001f -> {
                            tokens.transitionBackdropScrim.alpha * 0.85f *
                                ClaudeEmphasizedEasing.transform(enterProgress)
                        }

                        mode == NavTransitionMode.Push && exitProgress > 0.001f -> {
                            tokens.transitionBackdropScrim.alpha * 0.75f *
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
