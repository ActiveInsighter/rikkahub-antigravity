package me.rerere.rikkahub.ui.components.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.ui.theme.surfaceTokens

@Immutable
internal data class DrawerRecessMetrics(
    val scale: Float,
    val cornerRadiusDp: Float,
    val translationXFraction: Float,
    val backdropAlpha: Float,
    val cardScrimMultiplier: Float,
    val shadowElevationDp: Float,
)

/**
 * Converts Material 3's [DrawerState.currentOffset] (ranging from `-drawerWidthPx` when closed
 * to `0f` when fully open) into a normalized `[0f, 1f]` openness progress.
 */
internal fun calculateDrawerRecessProgress(
    currentOffset: Float,
    drawerWidthPx: Float,
    fallbackOpen: Boolean,
): Float {
    if (currentOffset.isNaN() || drawerWidthPx <= 0f) {
        return if (fallbackOpen) 1f else 0f
    }
    return (1f + currentOffset / drawerWidthPx).coerceIn(0f, 1f)
}

/**
 * Computes the recessed card transformation applied to the underlying page while the modal
 * navigation drawer slides open: gentle scale-down, rounded card corners, subtle rightward
 * inset so the rounded right edge peeks behind the drawer, and layered backdrop/card dimming.
 */
internal fun calculateDrawerRecessMetrics(progress: Float): DrawerRecessMetrics {
    val p = progress.coerceIn(0f, 1f)
    val easedCorners = 1f - (1f - p) * (1f - p)
    return DrawerRecessMetrics(
        scale = 1f - 0.075f * p,
        cornerRadiusDp = 28f * easedCorners,
        translationXFraction = 0.004f * p,
        backdropAlpha = p,
        cardScrimMultiplier = p,
        shadowElevationDp = 12f * p,
    )
}

/**
 * Drop-in [ModalNavigationDrawer] wrapper that applies a Claude-inspired recessed card transform
 * to the underlying screen as the drawer opens, reading [DrawerState.currentOffset] strictly inside
 * the draw/layer phase for zero recompositions during drag gestures.
 */
@Composable
fun RecessedModalNavigationDrawer(
    drawerContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    drawerState: DrawerState = rememberDrawerState(DrawerValue.Closed),
    gesturesEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val tokens = MaterialTheme.surfaceTokens
    val fallbackWidthPx = with(LocalDensity.current) { 316.dp.toPx() }
    val deviceCornerRadiusPx = rememberDeviceCornerRadiusPx()
    var measuredDrawerWidthPx by remember { mutableFloatStateOf(fallbackWidthPx) }

    fun currentProgress(): Float = calculateDrawerRecessProgress(
        currentOffset = drawerState.currentOffset,
        drawerWidthPx = measuredDrawerWidthPx,
        fallbackOpen = drawerState.currentValue == DrawerValue.Open,
    )

    ModalNavigationDrawer(
        drawerContent = {
            Box(
                modifier = Modifier.onSizeChanged { size ->
                    if (size.width > 0) {
                        measuredDrawerWidthPx = size.width.toFloat()
                    }
                },
            ) {
                drawerContent()
            }
        },
        modifier = modifier,
        drawerState = drawerState,
        gesturesEnabled = gesturesEnabled,
        // Keep M3's tap-to-dismiss scrim hit layer active while our layered backdrop & recessed
        // card handle the visual dimming without double-washing the page.
        scrimColor = Color.Transparent,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val metrics = calculateDrawerRecessMetrics(currentProgress())
                    if (metrics.backdropAlpha > 0.001f) {
                        drawRect(tokens.drawerRecessBackdrop.copy(alpha = metrics.backdropAlpha))
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val metrics = calculateDrawerRecessMetrics(currentProgress())
                        scaleX = metrics.scale
                        scaleY = metrics.scale
                        translationX = metrics.translationXFraction * size.width
                        val radiusPx = deviceCornerRadiusPx * (metrics.cornerRadiusDp / 28f).coerceIn(0f, 1f)
                        if (radiusPx > 0.5f) {
                            shape = RoundedCornerShape(radiusPx)
                            clip = true
                            shadowElevation = metrics.shadowElevationDp.dp.toPx()
                        } else {
                            shape = RectangleShape
                            clip = false
                            shadowElevation = 0f
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        val metrics = calculateDrawerRecessMetrics(currentProgress())
                        val scrimAlpha = tokens.drawerRecessCardScrim.alpha * metrics.cardScrimMultiplier
                        if (scrimAlpha > 0.001f) {
                            drawRect(tokens.drawerRecessCardScrim.copy(alpha = scrimAlpha))
                        }
                    },
            ) {
                content()
            }
        }
    }
}
