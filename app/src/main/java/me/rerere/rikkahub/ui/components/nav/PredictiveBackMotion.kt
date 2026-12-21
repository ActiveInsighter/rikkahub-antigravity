package me.rerere.rikkahub.ui.components.nav

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneDecoratorStrategy
import androidx.navigation3.scene.SceneDecoratorStrategyScope
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEvent
import me.rerere.rikkahub.ui.theme.surfaceTokens

internal const val PREDICTIVE_BACK_CORNER_RADIUS_DP = 28f
internal const val PREDICTIVE_BACK_SHADOW_DP = 14f

/**
 * Keeps the shrinking foreground card 100% opaque throughout the interactive predictive-back drag
 * (progress 0..0.72), then dissolves cleanly on release completion (progress 0.72..1.0).
 */
internal val PredictiveBackLateFadeEasing = Easing { fraction ->
    ((fraction - 0.72f) / 0.28f).coerceIn(0f, 1f)
}

/**
 * Ramps card corner rounding up early during the gesture so rounded corners appear naturally as
 * soon as the page detaches from the screen edge.
 */
internal val PredictiveBackEarlyCornerEasing = Easing { fraction ->
    (fraction / 0.35f).coerceIn(0f, 1f)
}

@Immutable
internal data class PredictiveEdgeTransform(
    val targetScale: Float,
    val pivotX: Float,
    val incomingSlideFraction: Float,
)

/**
 * Computes Material 3 predictive-back scale & pivot parameters for the active swipe edge.
 *
 * - [NavigationEvent.EDGE_LEFT]: scales toward the right (`pivotX = 0.78f`), pulling away from the
 *   left-edge thumb and exposing a generous preview of the previous screen on the left.
 * - [NavigationEvent.EDGE_RIGHT]: scales toward the left (`pivotX = 0.38f`), pulling away from the
 *   right-edge thumb while keeping the entire shrinking card framed inside the viewport.
 * - Other / [NavigationEvent.EDGE_NONE]: balanced centered scale-down (`pivotX = 0.50f`).
 */
internal fun predictiveEdgeTransform(swipeEdge: Int): PredictiveEdgeTransform = when (swipeEdge) {
    NavigationEvent.EDGE_LEFT -> PredictiveEdgeTransform(
        targetScale = 0.84f,
        pivotX = 0.78f,
        incomingSlideFraction = -0.09f,
    )
    NavigationEvent.EDGE_RIGHT -> PredictiveEdgeTransform(
        targetScale = 0.84f,
        pivotX = 0.38f,
        incomingSlideFraction = -0.06f,
    )
    else -> PredictiveEdgeTransform(
        targetScale = 0.85f,
        pivotX = 0.50f,
        incomingSlideFraction = -0.07f,
    )
}

/**
 * Lightweight, non-recomposition direction tracker shared between [NavDisplay] transition specs
 * and [PredictiveBackSceneDecoratorStrategy].
 */
@Stable
class NavTransitionDirectionState {
    var isPopping: Boolean = false
}

@Composable
fun rememberNavTransitionDirectionState(): NavTransitionDirectionState = remember {
    NavTransitionDirectionState()
}

/**
 * Forward push transition: crisp horizontal entry on top while the previous page recedes subtly.
 */
fun appPushTransitionSpec(
    directionState: NavTransitionDirectionState,
): ContentTransform {
    directionState.isPopping = false
    return (
        slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it } +
            fadeIn(tween(180))
        ) togetherWith (
        slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 5 } +
            scaleOut(tween(300, easing = FastOutSlowInEasing), targetScale = 0.95f)
        )
}

/**
 * Standard (non-gesture) back pop transition harmonized with predictive back's scale-and-settle feel.
 */
fun appPopTransitionSpec(
    directionState: NavTransitionDirectionState,
): ContentTransform {
    directionState.isPopping = true
    return (
        slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 6 } +
            scaleIn(tween(280, easing = FastOutSlowInEasing), initialScale = 0.95f)
        ) togetherWith (
        slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 } +
            scaleOut(
                animationSpec = tween(280, easing = FastOutSlowInEasing),
                targetScale = 0.88f,
                transformOrigin = TransformOrigin(0.72f, 0.5f),
            ) +
            fadeOut(tween(240, easing = FastOutSlowInEasing))
        )
}

/**
 * Official Material 3 / Navigation 3 predictive-back transition driven continuously by the user's
 * swipe gesture and [swipeEdge] ([NavigationEvent.EDGE_LEFT] vs [NavigationEvent.EDGE_RIGHT]).
 *
 * Pair with [PredictiveBackSceneDecoratorStrategy] so the shrinking outgoing screen also animates
 * live rounded corners, shadow elevation, and an underlying scrim in lockstep with the drag.
 */
fun appPredictivePopTransitionSpec(
    directionState: NavTransitionDirectionState,
    swipeEdge: Int,
): ContentTransform {
    directionState.isPopping = true
    val edge = predictiveEdgeTransform(swipeEdge)
    val duration = 300
    return (
        slideInHorizontally(tween(duration, easing = LinearEasing)) { width ->
            (width * edge.incomingSlideFraction).toInt()
        } + scaleIn(
            animationSpec = tween(duration, easing = LinearEasing),
            initialScale = 0.95f,
        )
        ) togetherWith (
        scaleOut(
            animationSpec = tween(duration, easing = LinearEasing),
            targetScale = edge.targetScale,
            transformOrigin = TransformOrigin(edge.pivotX, 0.5f),
        ) + fadeOut(
            animationSpec = tween(duration, easing = PredictiveBackLateFadeEasing),
        )
        )
}

/**
 * Navigation 3 [SceneDecoratorStrategy] that renders live finger-tracked rounded corners and
 * elevation on exiting pages during predictive back / pop, plus a subtle depth scrim on the
 * recessed underlying screen. At rest (`Visible -> Visible`), zero clipping or scrim is applied.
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

        val exitProgress by transition.animateFloat(
            transitionSpec = { tween(durationMillis = 300, easing = LinearEasing) },
            label = "scene_exit_progress",
        ) { state ->
            if (state == EnterExitState.PostExit) 1f else 0f
        }

        val enterProgress by transition.animateFloat(
            transitionSpec = { tween(durationMillis = 300, easing = LinearEasing) },
            label = "scene_enter_progress",
        ) { state ->
            if (state == EnterExitState.PreEnter) 1f else 0f
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val popExit = if (directionState.isPopping) exitProgress else 0f
                    if (popExit > 0.001f) {
                        val cornerFraction = PredictiveBackEarlyCornerEasing.transform(popExit)
                        val radiusPx = (PREDICTIVE_BACK_CORNER_RADIUS_DP * cornerFraction).dp.toPx()
                        shape = RoundedCornerShape(radiusPx)
                        clip = true
                        shadowElevation = (PREDICTIVE_BACK_SHADOW_DP * cornerFraction).dp.toPx()
                    } else {
                        shape = RectangleShape
                        clip = false
                        shadowElevation = 0f
                    }
                }
                .drawWithContent {
                    drawContent()
                    val scrimFactor = if (directionState.isPopping) {
                        enterProgress
                    } else {
                        exitProgress * 0.75f
                    }
                    val scrimAlpha = tokens.transitionBackdropScrim.alpha * scrimFactor
                    if (scrimAlpha > 0.001f) {
                        drawRect(tokens.transitionBackdropScrim.copy(alpha = scrimAlpha))
                    }
                },
        ) {
            delegate.content()
        }
    }
}
