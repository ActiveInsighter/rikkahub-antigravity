package me.rerere.rikkahub.ui.components.nav

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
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
import kotlin.math.min
import kotlin.math.roundToInt

// ── Claude Android v2 verified motion & duration tokens (REPORT-v2 §3, §4, §6.2) ───────────────

internal const val CLAUDE_TAB_FADE_DURATION_MS = 300
internal const val CLAUDE_SHORT_FADE_DURATION_MS = 150
internal const val CLAUDE_PUSH_CONTENT_DURATION_MS = 200
internal const val CLAUDE_PUSH_HOST_DURATION_MS = 300
internal const val CLAUDE_PUSH_SEEKABLE_DURATION_MS = 240

internal const val CLAUDE_PUSH_OFFSET_DP = 30f
internal const val CLAUDE_PUSH_SETTLE_SCALE_BOOST = 0.05f

internal const val CLAUDE_WIDE_BREAKPOINT_DP = 600f
internal const val CLAUDE_PHONE_BACK_CORNER_DP = 16f
internal const val CLAUDE_WIDE_BACK_CORNER_DP = 28f
internal const val CLAUDE_WIDE_EDGE_INSET_DP = 8f
internal const val PREDICTIVE_BACK_SHADOW_DP = 16f

/** Standard Material / Claude Fade easing (`d4.bg.B = CubicBezier(0.4, 0, 0.2, 1)`). */
internal val ClaudeFadeEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)

/** Claude Push host-clock easing (`f88.k.H = EaseFade(min(t + 0.10, 1))`). */
internal val ClaudePushHostEasing = Easing { t ->
    ClaudeFadeEasing.transform(min(t + 0.10f, 1f))
}

/** Claude Push 200ms content progress easing (`f88.k.D = min(t + 0.09, 1)`). */
internal val ClaudePush200Easing = Easing { t ->
    min(t + 0.09f, 1f)
}

/** Emphasized curve (`j37.c3.M/N/R = CubicBezier(0.2, 0, 0, 1)`). */
internal val ClaudeEmphasizedEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

/** Tactile predictive-back drag progress remap (`d43.f4.B = CubicBezier(0.1, 0.1, 0, 1)`). */
internal val ClaudePredictiveBackEasing = CubicBezierEasing(0.1f, 0.1f, 0.0f, 1.0f)

private val ClaudePushNormDenominator = ClaudeEmphasizedEasing.transform(2f / 3f)

/**
 * Normalized `CubicBezier(0.2, 0, 0, 1)` curve used by Claude Push (`f5.d9` / `d93.r2`):
 * `bezier(0.2, 0, 0, 1)(p) / bezier(0.2, 0, 0, 1)(2/3)` — reaches `1.0` at `p = 2/3` and
 * `~1.049` at `p = 1.0` (~4.9% micro-overshoot ≈ 1.47dp on a 30dp shift).
 */
internal fun claudePushNormalizedEase(p: Float): Float {
    val clamped = p.coerceIn(0f, 1f)
    return ClaudeEmphasizedEasing.transform(clamped) / ClaudePushNormDenominator
}

/** Claude Animatable default & lit-tab slide spring (`Spring(1.0, 1500, threshold = 0.01)`). */
internal val ClaudeSpring1500: SpringSpec<Float> = spring(
    dampingRatio = 1.0f,
    stiffness = 1500f,
    visibilityThreshold = 0.01f,
)

/** Claude tab ink & tab bar ground spring (`j37.c3.C = Spring(1.0, 800)`). */
internal val ClaudeSpring800: SpringSpec<Float> = spring(
    dampingRatio = 1.0f,
    stiffness = 800f,
)

/** Claude lit-tab alpha spring (`j37.c3.B = Spring(1.0, 400)`). */
internal val ClaudeSpring400: SpringSpec<Float> = spring(
    dampingRatio = 1.0f,
    stiffness = 400f,
)

enum class NavTransitionMode {
    Push,
    Pop,
    PredictivePop,
    Fade,
    FadeShort,
    SlideUp,
}

/**
 * Scene role matching Claude Android `k79.b` (`REPORT-v2 §3.3`).
 */
internal enum class ClaudeSceneRole(
    val isEntering: Boolean,
    val isFront: Boolean,
    val zIndex: Float,
) {
    ENTER_FRONT(isEntering = true, isFront = true, zIndex = 0f),
    EXIT_FRONT(isEntering = false, isFront = true, zIndex = 0f),
    ENTER_BACK(isEntering = true, isFront = false, zIndex = -1f),
    EXIT_BACK(isEntering = false, isFront = false, zIndex = -1f),
}

@Immutable
internal data class ClaudePushLayerTransform(
    val alpha: Float,
    val translationX: Float,
    val scale: Float,
    val zIndex: Float,
)

/**
 * Computes Claude Android's verified ±30dp Push/Pop layer transform (`f88.f` + `f5.d9`, REPORT-v2 §3.5):
 *
 * - [progress]: `p` in `[0, 1]` (`0` = resting visible, `1` = off-rest).
 *   - Entering roles travel `1 -> 0`.
 *   - Exiting roles travel `0 -> 1`.
 * - Displacement: `±30dp` scaled by [claudePushNormalizedEase], rounded to whole pixels,
 *   and negated under RTL (`d9`: `layoutDirection != Ltr`).
 * - Subtle settle scale `1 + 0.05 * p` applies when rounded translation hits `0px`.
 * - Front scenes (`ENTER_FRONT` / `EXIT_FRONT`) crossfade with `1 - p`;
 *   back scenes (`ENTER_BACK` / `EXIT_BACK`) remain opaque underneath so no blank backdrop flashes.
 */
internal fun calculateClaudePushLayerTransform(
    progress: Float,
    role: ClaudeSceneRole,
    density: Float,
    isRtl: Boolean = false,
): ClaudePushLayerTransform {
    val p = progress.coerceIn(0f, 1f)
    val eased = claudePushNormalizedEase(p)
    val dirSign = if (role.isFront) 1f else -1f
    val rawTxPx = dirSign * CLAUDE_PUSH_OFFSET_DP * density * eased
    val roundedTx = rawTxPx.roundToInt().toFloat()
    val txPx = if (isRtl) -roundedTx else roundedTx
    val scale = if (roundedTx == 0f) 1f + CLAUDE_PUSH_SETTLE_SCALE_BOOST * p else 1f
    val alpha = if (role.isFront) (1f - p).coerceIn(0f, 1f) else 1f
    return ClaudePushLayerTransform(
        alpha = alpha,
        translationX = txPx,
        scale = scale,
        zIndex = role.zIndex,
    )
}

@Immutable
internal data class DeviceCornerRadiiPx(
    val topStartPx: Float,
    val topEndPx: Float,
    val bottomEndPx: Float,
    val bottomStartPx: Float,
    val topStartFixed: Boolean = false,
    val topEndFixed: Boolean = false,
    val bottomEndFixed: Boolean = false,
    val bottomStartFixed: Boolean = false,
) {
    fun toShape(progress: Float, fallbackCornerPx: Float): Shape {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.001f) return RectangleShape
        val ts = if (topStartFixed) lerp(0f, topStartPx, p) else fallbackCornerPx * p
        val te = if (topEndFixed) lerp(0f, topEndPx, p) else fallbackCornerPx * p
        val be = if (bottomEndFixed) lerp(0f, bottomEndPx, p) else fallbackCornerPx * p
        val bs = if (bottomStartFixed) lerp(0f, bottomStartPx, p) else fallbackCornerPx * p
        return if (ts <= 0.5f && te <= 0.5f && be <= 0.5f && bs <= 0.5f) {
            RectangleShape
        } else {
            RoundedCornerShape(
                topStart = ts,
                topEnd = te,
                bottomEnd = be,
                bottomStart = bs,
            )
        }
    }

    fun maxRadiusAt(progress: Float, fallbackCornerPx: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.001f) return 0f
        val ts = if (topStartFixed) lerp(0f, topStartPx, p) else fallbackCornerPx * p
        val te = if (topEndFixed) lerp(0f, topEndPx, p) else fallbackCornerPx * p
        val be = if (bottomEndFixed) lerp(0f, bottomEndPx, p) else fallbackCornerPx * p
        val bs = if (bottomStartFixed) lerp(0f, bottomStartPx, p) else fallbackCornerPx * p
        return maxOf(ts, te, be, bs)
    }

    companion object {
        fun uniformUnfixed(defaultPx: Float): DeviceCornerRadiiPx = DeviceCornerRadiiPx(
            topStartPx = defaultPx,
            topEndPx = defaultPx,
            bottomEndPx = defaultPx,
            bottomStartPx = defaultPx,
        )
    }
}

@Immutable
internal data class ClaudePredictiveBackLayerTransform(
    val scale: Float,
    val alpha: Float,
    val translationX: Float,
    val translationY: Float,
    val cornerProgress: Float,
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
 * Remaps raw gesture progress through Claude's tactile predictive-back curve
 * (`d43.f4.B = CubicBezier(0.1, 0.1, 0.0, 1.0)`).
 */
internal fun remapPredictiveBackProgress(rawProgress: Float): Float =
    min(1f, ClaudePredictiveBackEasing.transform(rawProgress.coerceIn(0f, 1f)))

/**
 * Computes a rock-solid, C0-continuous predictive-back frame combining Claude's `d43.f3/k80.p`
 * card physics with full-bleed background safety:
 *
 * - **Foreground (`EXIT_FRONT`)**: remains 100% opaque throughout drag (never vanishing at 5%),
 *   scales smoothly `1.0 -> 0.90`, rounds corners to physical display curvature (`28dp` wide /
 *   display corner on phone), shifts away from the swiped edge toward an `8dp` far-edge inset,
 *   tracks finger vertical drift (`h/20 - 8dp`), and on commit glides further (`±0.24w`) while
 *   gently continuing to shrink (`-> 0.86`) and dissolving cleanly.
 * - **Background (`ENTER_BACK`)**: stays 100% full-bleed (`scale = 1.0`, `tx = 0`, `ty = 0`,
 *   `corner = 0`, `alpha = 1.0`) so no shrunk floating cards or edge gaps ever appear, while a
 *   subtle depth scrim clears smoothly to `0`.
 */
internal fun calculateClaudePredictiveBackFrame(
    dragProgress: Float,
    commitProgress: Float,
    swipeEdge: Int,
    widthPx: Float,
    heightPx: Float,
    density: Float,
    deltaTouchYPx: Float = 0f,
    cornerRadiusMaxPx: Float = CLAUDE_WIDE_BACK_CORNER_DP * density,
    maxScrimAlpha: Float = 0.22f,
    isRtl: Boolean = false,
): ClaudePredictiveBackFrame {
    val p = dragProgress.coerceIn(0f, 1f)
    val t = commitProgress.coerceIn(0f, 1f)

    val swipeSign = when (swipeEdge) {
        NavigationEvent.EDGE_LEFT -> 1f
        NavigationEvent.EDGE_RIGHT -> -1f
        else -> if (isRtl) -1f else 1f
    }

    val fgDragScale = lerp(1.0f, 0.90f, p)
    val fgScale = lerp(fgDragScale, 0.86f, t)

    val edgeInsetPx = CLAUDE_WIDE_EDGE_INSET_DP * density
    val maxHorizontalShift = if (widthPx > 0f) {
        ((widthPx - fgDragScale * widthPx) * 0.5f - p * edgeInsetPx).coerceAtLeast(0f)
    } else {
        0f
    }
    val fgDragTx = if (swipeEdge == NavigationEvent.EDGE_NONE) 0f else swipeSign * maxHorizontalShift
    val fgCommitTx = swipeSign * widthPx * 0.24f
    val fgTx = lerp(fgDragTx, fgCommitTx, t)

    val maxVerticalShift = if (heightPx > 0f) {
        ((heightPx / 20f) - edgeInsetPx).coerceAtLeast(0f)
    } else {
        0f
    }
    val normalizedDy = if (heightPx > 0f) {
        (deltaTouchYPx / heightPx).coerceIn(-0.6f, 0.6f)
    } else {
        0f
    }
    val fgDragTy = normalizedDy * min(p * 3f, 1f) * maxVerticalShift
    val fgTy = lerp(fgDragTy, 0f, t)

    // Keep card 100% opaque while dragging; dissolve cleanly across the first 85% of commit.
    val fgAlpha = (1f - (t / 0.85f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
    val fgCornerPx = cornerRadiusMaxPx * p
    val fgShadowPx = (PREDICTIVE_BACK_SHADOW_DP * density) * p * (1f - t)

    val bgDragScrim = lerp(maxScrimAlpha, maxScrimAlpha * 0.20f, p)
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
            cornerProgress = p,
            cornerRadiusPx = fgCornerPx,
            shadowElevationPx = fgShadowPx,
            scrimAlpha = 0f,
        ),
        background = ClaudePredictiveBackLayerTransform(
            scale = 1f,
            alpha = 1f,
            translationX = 0f,
            translationY = 0f,
            cornerProgress = 0f,
            cornerRadiusPx = 0f,
            shadowElevationPx = 0f,
            scrimAlpha = bgScrim,
        ),
    )
}

/**
 * Resolves `(dragProgress, commitProgress)` deterministically from a single [NavDisplay]
 * `SeekableTransitionState` raw fraction (`0..1`), guaranteeing C0 continuity across drag,
 * cancel unwind, and commit release with zero competing spring coroutines.
 */
internal fun resolveNavPredictivePhases(
    rawFraction: Float,
    isCommitted: Boolean,
    commitStartRawFraction: Float,
): Pair<Float, Float> {
    val raw = rawFraction.coerceIn(0f, 1f)
    if (!isCommitted) {
        return remapPredictiveBackProgress(raw) to 0f
    }
    val startRaw = commitStartRawFraction.coerceIn(0f, 0.95f)
    val baseDragP = remapPredictiveBackProgress(startRaw)
    val rawCommit = ((raw - startRaw) / (1f - startRaw).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
    val commitT = ClaudeEmphasizedEasing.transform(rawCommit)
    val dragP = lerp(baseDragP, 1f, commitT)
    return dragP to commitT
}

/**
 * Snapshot-backed transition & gesture tracker shared between [NavDisplay] transition specs,
 * `onBack`, and [PredictiveBackSceneDecoratorStrategy].
 *
 * Touch coordinates and commit flags are read strictly inside draw / `graphicsLayer` phases so
 * drag gestures produce zero recompositions and never get stuck on cancelled or rapid gestures.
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

    private var dispatcherDragging: Boolean = false
    private var dispatcherStartTouchY: Float = 0f
    private var dispatcherCurrentTouchY: Float = 0f

    fun beginPush() {
        mode = NavTransitionMode.Push
        clearGestureState()
    }

    fun beginPop() {
        if (isPredictiveCommitInFlight) return
        mode = NavTransitionMode.Pop
        clearGestureState()
    }

    fun beginFade() {
        mode = NavTransitionMode.Fade
        clearGestureState()
    }

    fun beginFadeShort() {
        mode = NavTransitionMode.FadeShort
        clearGestureState()
    }

    fun beginSlideUp() {
        mode = NavTransitionMode.SlideUp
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
     * back stack so predictive-back commits hand off smoothly into the glide-and-dissolve phase.
     */
    fun onBackInvoked() {
        if (mode == NavTransitionMode.PredictivePop && (isGestureDragging || lastObservedRawProgress > 0.001f)) {
            isGestureCommitted = true
            isPredictiveCommitInFlight = true
            commitStartRawProgress = lastObservedRawProgress.coerceIn(0f, 0.95f)
            isGestureDragging = false
        }
    }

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
 * Resolves physical display rounded corners on Android 12+ (`n30.j5.V`, REPORT-v2 §4.2),
 * swapping start/end under RTL.
 */
@Composable
internal fun rememberDeviceCornerRadiiPx(): DeviceCornerRadiiPx {
    val density = LocalDensity.current
    val view = LocalView.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return remember(view, density, isRtl) {
        val fallbackPx = with(density) { CLAUDE_WIDE_BACK_CORNER_DP.dp.toPx() }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return@remember DeviceCornerRadiiPx.uniformUnfixed(fallbackPx)
        }
        val insets = view.rootWindowInsets ?: return@remember DeviceCornerRadiiPx.uniformUnfixed(fallbackPx)
        val minPx = with(density) { 20.dp.toPx() }
        val maxPx = with(density) { 42.dp.toPx() }
        fun readCorner(pos: Int): Float {
            val r = insets.getRoundedCorner(pos)?.radius?.toFloat() ?: 0f
            return if (r > 1f) r.coerceIn(minPx, maxPx) else 0f
        }
        val tl = readCorner(RoundedCorner.POSITION_TOP_LEFT)
        val tr = readCorner(RoundedCorner.POSITION_TOP_RIGHT)
        val br = readCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)
        val bl = readCorner(RoundedCorner.POSITION_BOTTOM_LEFT)

        val topStart = if (isRtl) tr else tl
        val topEnd = if (isRtl) tl else tr
        val bottomEnd = if (isRtl) bl else br
        val bottomStart = if (isRtl) br else bl

        DeviceCornerRadiiPx(
            topStartPx = if (topStart > 1f) topStart else fallbackPx,
            topEndPx = if (topEnd > 1f) topEnd else fallbackPx,
            bottomEndPx = if (bottomEnd > 1f) bottomEnd else fallbackPx,
            bottomStartPx = if (bottomStart > 1f) bottomStart else fallbackPx,
            topStartFixed = topStart > 1f,
            topEndFixed = topEnd > 1f,
            bottomEndFixed = bottomEnd > 1f,
            bottomStartFixed = bottomStart > 1f,
        )
    }
}

@Composable
internal fun rememberDeviceCornerRadiusPx(maxWidthDp: Float = 0f): Float {
    val density = LocalDensity.current
    val radii = rememberDeviceCornerRadiiPx()
    return remember(radii, density, maxWidthDp) {
        if (maxWidthDp >= CLAUDE_WIDE_BREAKPOINT_DP) {
            return@remember with(density) { CLAUDE_WIDE_BACK_CORNER_DP.dp.toPx() }
        }
        val fallbackPx = with(density) { CLAUDE_WIDE_BACK_CORNER_DP.dp.toPx() }
        if (radii.topStartFixed) radii.topStartPx else fallbackPx
    }
}

/**
 * Claude `Fade` transition (`f88.l.Fade`, REPORT-v2 §3.1/§3.4):
 * 300ms pure cross-fade with `CubicBezier(0.4, 0, 0.2, 1)`, zero translation, zero scale.
 */
fun appFadeTransitionSpec(
    directionState: NavTransitionDirectionState,
    targetZIndex: Float = 1f,
): ContentTransform {
    directionState.beginFade()
    return ContentTransform(
        targetContentEnter = fadeIn(tween(CLAUDE_TAB_FADE_DURATION_MS, easing = ClaudeFadeEasing)),
        initialContentExit = fadeOut(tween(CLAUDE_TAB_FADE_DURATION_MS, easing = ClaudeFadeEasing)),
        targetContentZIndex = targetZIndex,
    )
}

/**
 * Claude short `Fade` transition (`k02.fz.B`, REPORT-v2 §3.2):
 * 150ms cross-fade for container-transform entries (e.g. MediaCreation).
 */
fun appShortFadeTransitionSpec(
    directionState: NavTransitionDirectionState,
    targetZIndex: Float = 1f,
): ContentTransform {
    directionState.beginFadeShort()
    return ContentTransform(
        targetContentEnter = fadeIn(tween(CLAUDE_SHORT_FADE_DURATION_MS, easing = ClaudeFadeEasing)),
        initialContentExit = fadeOut(tween(CLAUDE_SHORT_FADE_DURATION_MS, easing = ClaudeFadeEasing)),
        targetContentZIndex = targetZIndex,
    )
}

/**
 * Claude `SlideUp` transition (`f88.l.SlideUp`, REPORT-v2 §3.1/§3.2):
 * 300ms vertical entry with `CubicBezier(0.4, 0, 0.2, 1)`.
 */
fun appSlideUpTransitionSpec(
    directionState: NavTransitionDirectionState,
    targetZIndex: Float = 1f,
): ContentTransform {
    directionState.beginSlideUp()
    return ContentTransform(
        targetContentEnter = slideInVertically(tween(CLAUDE_TAB_FADE_DURATION_MS, easing = ClaudeFadeEasing)) { it / 6 } +
            fadeIn(tween(CLAUDE_TAB_FADE_DURATION_MS, easing = ClaudeFadeEasing)),
        initialContentExit = fadeOut(tween(CLAUDE_TAB_FADE_DURATION_MS, easing = ClaudeFadeEasing)),
        targetContentZIndex = targetZIndex,
    )
}

/**
 * Claude `Push` forward transition (`f88.l.Push`, REPORT-v2 §3.5):
 * Uses stack-depth [targetZIndex] so entering pages always stack above exiting pages across
 * arbitrary depths, while [PredictiveBackSceneDecoratorStrategy] owns the exact 200ms ±30dp
 * displacement + normalized bezier overshoot + alpha with zero double-transforms.
 */
fun appPushTransitionSpec(
    directionState: NavTransitionDirectionState,
    wideHost: Boolean = false,
    targetZIndex: Float = 2f,
): ContentTransform {
    directionState.beginPush()
    val hostDuration = if (wideHost) CLAUDE_PUSH_CONTENT_DURATION_MS else CLAUDE_PUSH_HOST_DURATION_MS
    return ContentTransform(
        targetContentEnter = fadeIn(
            animationSpec = tween(hostDuration, easing = ClaudePushHostEasing),
            initialAlpha = 0.999f,
        ),
        initialContentExit = fadeOut(
            animationSpec = tween(hostDuration, easing = ClaudePushHostEasing),
            targetAlpha = 0.999f,
        ),
        targetContentZIndex = targetZIndex,
    )
}

/**
 * Claude `Pop` (non-gesture back) transition (`f88.l.Push` in pop roles `EXIT_FRONT` + `ENTER_BACK`):
 * Pass stack-depth [targetZIndex] (`backStack.size.toFloat()`) so exiting screens strictly outrank
 * revealed screens even across multiple consecutive pops (`3 -> 2 -> 1`).
 */
fun appPopTransitionSpec(
    directionState: NavTransitionDirectionState,
    wideHost: Boolean = false,
    targetZIndex: Float = 1f,
): ContentTransform {
    if (directionState.isPredictiveCommitInFlight) {
        return predictiveNeutralTransform(targetZIndex)
    }
    directionState.beginPop()
    val hostDuration = if (wideHost) CLAUDE_PUSH_CONTENT_DURATION_MS else CLAUDE_PUSH_HOST_DURATION_MS
    return ContentTransform(
        targetContentEnter = fadeIn(
            animationSpec = tween(hostDuration, easing = ClaudePushHostEasing),
            initialAlpha = 0.999f,
        ),
        initialContentExit = fadeOut(
            animationSpec = tween(hostDuration, easing = ClaudePushHostEasing),
            targetAlpha = 0.999f,
        ),
        targetContentZIndex = targetZIndex,
    )
}

/**
 * Navigation 3 predictive-back transition spec paired with [PredictiveBackSceneDecoratorStrategy].
 * Pass stack-depth [targetZIndex] (`backStack.size.toFloat()`) so the exiting foreground card
 * always renders above the full-bleed background scene regardless of how many pops precede it.
 */
fun appPredictivePopTransitionSpec(
    directionState: NavTransitionDirectionState,
    swipeEdge: Int,
    targetZIndex: Float = 1f,
): ContentTransform {
    directionState.beginPredictivePop(swipeEdge)
    return predictiveNeutralTransform(targetZIndex)
}

private fun predictiveNeutralTransform(targetZIndex: Float): ContentTransform = ContentTransform(
    targetContentEnter = fadeIn(
        animationSpec = tween(CLAUDE_PUSH_SEEKABLE_DURATION_MS, easing = LinearEasing),
        initialAlpha = 0.999f,
    ),
    initialContentExit = fadeOut(
        animationSpec = tween(CLAUDE_PUSH_SEEKABLE_DURATION_MS, easing = LinearEasing),
        targetAlpha = 0.999f,
    ),
    targetContentZIndex = targetZIndex,
)

/**
 * Navigation 3 [SceneDecoratorStrategy] applying:
 * - **Push / Pop**: Claude v2 ±30dp rounded-pixel shared-axis motion (`200ms`, `min(t + 0.09, 1)`,
 *   normalized `bezier(0.2, 0, 0, 1)` ~4.9% overshoot, `scale = 1 + 0.05*p` settle).
 * - **Predictive Back**: deterministic, finger-locked foreground card (`1.0 -> 0.90` opaque drag,
 *   edge-aware shift, vertical parallax, physical display rounded corners, elevation, C0-continuous
 *   commit dissolve) over a **100% full-bleed** background with smoothly clearing depth scrim.
 * - **At rest**: zero clipping, zero shadow, zero scrim draw overhead.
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
        val darkMode = LocalDarkMode.current
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val wide600 = LocalConfiguration.current.screenWidthDp >= CLAUDE_WIDE_BREAKPOINT_DP
        val deviceCorners = rememberDeviceCornerRadiiPx()
        val maxScrimAlpha = if (darkMode) 0.36f else 0.20f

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

        val exitProgress by transition.animateFloat(
            transitionSpec = {
                when (directionState.mode) {
                    NavTransitionMode.Push, NavTransitionMode.Pop ->
                        tween(CLAUDE_PUSH_CONTENT_DURATION_MS, easing = ClaudePush200Easing)
                    NavTransitionMode.PredictivePop ->
                        tween(CLAUDE_PUSH_SEEKABLE_DURATION_MS, easing = LinearEasing)
                    NavTransitionMode.FadeShort ->
                        tween(CLAUDE_SHORT_FADE_DURATION_MS, easing = ClaudeFadeEasing)
                    NavTransitionMode.Fade, NavTransitionMode.SlideUp ->
                        tween(CLAUDE_TAB_FADE_DURATION_MS, easing = ClaudeFadeEasing)
                }
            },
            label = "scene_exit_progress",
        ) { state ->
            if (state == EnterExitState.PostExit) 1f else 0f
        }

        val enterProgress by transition.animateFloat(
            transitionSpec = {
                when (directionState.mode) {
                    NavTransitionMode.Push, NavTransitionMode.Pop ->
                        tween(CLAUDE_PUSH_CONTENT_DURATION_MS, easing = ClaudePush200Easing)
                    NavTransitionMode.PredictivePop ->
                        tween(CLAUDE_PUSH_SEEKABLE_DURATION_MS, easing = LinearEasing)
                    NavTransitionMode.FadeShort ->
                        tween(CLAUDE_SHORT_FADE_DURATION_MS, easing = ClaudeFadeEasing)
                    NavTransitionMode.Fade, NavTransitionMode.SlideUp ->
                        tween(CLAUDE_TAB_FADE_DURATION_MS, easing = ClaudeFadeEasing)
                }
            },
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
                            val fallbackCornerPx = CLAUDE_WIDE_BACK_CORNER_DP * density
                            val frame = calculateClaudePredictiveBackFrame(
                                dragProgress = dragP,
                                commitProgress = commitT,
                                swipeEdge = directionState.gestureSwipeEdge,
                                widthPx = size.width,
                                heightPx = size.height,
                                density = density,
                                deltaTouchYPx = directionState.gestureCurrentTouchY - directionState.gestureStartTouchY,
                                cornerRadiusMaxPx = fallbackCornerPx,
                                maxScrimAlpha = maxScrimAlpha,
                                isRtl = isRtl,
                            )
                            val fg = frame.foreground
                            alpha = fg.alpha
                            scaleX = fg.scale
                            scaleY = fg.scale
                            translationX = fg.translationX
                            translationY = fg.translationY
                            val cornerShape = if (wide600) {
                                if (fg.cornerRadiusPx > 0.5f) RoundedCornerShape(fg.cornerRadiusPx) else RectangleShape
                            } else {
                                deviceCorners.toShape(fg.cornerProgress, fallbackCornerPx)
                            }
                            shape = cornerShape
                            clip = cornerShape !== RectangleShape
                            shadowElevation = if (clip) fg.shadowElevationPx else 0f
                        }

                        mode == NavTransitionMode.PredictivePop && isEntering -> {
                            // Full-bleed background stays crisp at identity transform; depth scrim
                            // clears smoothly in drawWithContent.
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
                        }

                        mode == NavTransitionMode.Push && isEntering -> {
                            val t = calculateClaudePushLayerTransform(
                                progress = enterProgress,
                                role = ClaudeSceneRole.ENTER_FRONT,
                                density = density,
                                isRtl = isRtl,
                            )
                            alpha = t.alpha
                            scaleX = t.scale
                            scaleY = t.scale
                            translationX = t.translationX
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
                        }

                        mode == NavTransitionMode.Push && isExiting -> {
                            val t = calculateClaudePushLayerTransform(
                                progress = exitProgress,
                                role = ClaudeSceneRole.EXIT_BACK,
                                density = density,
                                isRtl = isRtl,
                            )
                            alpha = t.alpha
                            scaleX = t.scale
                            scaleY = t.scale
                            translationX = t.translationX
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
                        }

                        mode == NavTransitionMode.Pop && isExiting -> {
                            val t = calculateClaudePushLayerTransform(
                                progress = exitProgress,
                                role = ClaudeSceneRole.EXIT_FRONT,
                                density = density,
                                isRtl = isRtl,
                            )
                            alpha = t.alpha
                            scaleX = t.scale
                            scaleY = t.scale
                            translationX = t.translationX
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
                        }

                        mode == NavTransitionMode.Pop && isEntering -> {
                            val t = calculateClaudePushLayerTransform(
                                progress = enterProgress,
                                role = ClaudeSceneRole.ENTER_BACK,
                                density = density,
                                isRtl = isRtl,
                            )
                            alpha = t.alpha
                            scaleX = t.scale
                            scaleY = t.scale
                            translationX = t.translationX
                            translationY = 0f
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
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
                    if (directionState.mode == NavTransitionMode.PredictivePop && enterProgress > 0.001f) {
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
                            maxScrimAlpha = maxScrimAlpha,
                            isRtl = isRtl,
                        )
                        if (frame.background.scrimAlpha > 0.001f) {
                            drawRect(Color.Black.copy(alpha = frame.background.scrimAlpha))
                        }
                    }
                },
        ) {
            delegate.content()
        }
    }
}
