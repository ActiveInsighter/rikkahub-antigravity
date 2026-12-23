package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

internal val HomeTabIconSize = 25.dp

/**
 * Smooth flourish accent impulse over Claude's 460ms linear flourish ramp (`d48.n2`, REPORT-v2 §2.6):
 * rises crisply over the first 35% of the ramp and settles cleanly back to `0` at `t = 1`.
 */
internal fun claudeFlourishImpulse(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    if (t <= 0f || t >= 1f) return 0f
    return if (t < 0.35f) {
        sin((t / 0.35f) * (PI / 2.0)).toFloat()
    } else {
        val decay = (t - 0.35f) / 0.65f
        val smooth = (1f - decay) * (1f - decay)
        smooth
    }
}

/**
 * Bespoke 24dp animated bottom-tab icons aligned with Claude Android's `d48.j0.J` + `d48.n2`
 * multi-layer flourish system (`tab ink` Spring(1.0, 800) + `tab flourish` 460ms Linear / Snap).
 * Both progress values are read strictly inside the Canvas draw phase for zero recompositions.
 */
@Composable
internal fun HomeTabIcon(
    tab: HomeTab,
    inkProvider: () -> Float,
    flourishProvider: () -> Float,
    selectedColor: Color,
    unselectedColor: Color,
    barColor: Color,
    pillColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(HomeTabIconSize)) {
        val ink = inkProvider().coerceIn(0f, 1f)
        val flourish = flourishProvider().coerceIn(0f, 1f)
        val cutoutColor = lerp(barColor, pillColor, ink)
        when (tab) {
            HomeTab.Documents -> drawDocumentsIcon(ink, flourish, selectedColor, unselectedColor)
            HomeTab.Agent -> drawAgentCodeIcon(ink, flourish, selectedColor, unselectedColor, cutoutColor)
            HomeTab.Conversations -> drawConversationsIcon(ink, flourish, selectedColor, unselectedColor, cutoutColor)
            HomeTab.Workflow -> drawWorkflowIcon(ink, flourish, selectedColor, unselectedColor, cutoutColor)
        }
    }
}

/**
 * Documents / Projects icon inspired by Claude `n2` style `M=3` (segmented sheet lift + solid tray).
 */
private fun DrawScope.drawDocumentsIcon(
    ink: Float,
    flourish: Float,
    selectedColor: Color,
    unselectedColor: Color,
) {
    val u = size.minDimension / 24f
    val strokeColor = lerp(unselectedColor, selectedColor, ink)
    val strokeWidth = 1.75f * u
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // Staggered 3-stage segmented flourish matching Claude M=3 cadence.
    val topPulse = claudeFlourishImpulse((flourish / 0.85f).coerceIn(0f, 1f))
    val midPulse = claudeFlourishImpulse(((flourish - 0.12f) / 0.88f).coerceIn(0f, 1f))
    val bodyPulse = claudeFlourishImpulse(((flourish - 0.06f) / 0.94f).coerceIn(0f, 1f))

    val topLift = (1.8f * topPulse + 0.3f * ink) * u
    val midLift = (1.0f * midPulse + 0.15f * ink) * u

    drawLine(
        color = strokeColor,
        start = Offset(9.2f * u, 4.9f * u - topLift),
        end = Offset(14.8f * u, 4.9f * u - topLift),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = strokeColor,
        start = Offset(6.7f * u, 8.0f * u - midLift),
        end = Offset(17.3f * u, 8.0f * u - midLift),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )

    val trayPath = Path().apply {
        moveTo(6.4f * u, 11.1f * u)
        lineTo(17.6f * u, 11.1f * u)
        quadraticTo(19.9f * u, 11.1f * u, 19.6f * u, 13.4f * u)
        lineTo(19.0f * u, 17.5f * u)
        quadraticTo(18.7f * u, 19.7f * u, 16.5f * u, 19.7f * u)
        lineTo(7.5f * u, 19.7f * u)
        quadraticTo(5.3f * u, 19.7f * u, 5.0f * u, 17.5f * u)
        lineTo(4.4f * u, 13.4f * u)
        quadraticTo(4.1f * u, 11.1f * u, 6.4f * u, 11.1f * u)
        close()
    }

    val bodyScale = 1f + 0.05f * bodyPulse
    scale(scale = bodyScale, pivot = Offset(12f * u, 15.5f * u)) {
        if (ink > 0.01f) {
            drawPath(
                path = trayPath,
                color = selectedColor.copy(alpha = ink),
                style = Fill,
            )
        }
        drawPath(
            path = trayPath,
            color = strokeColor,
            style = stroke,
        )
    }
}

/**
 * Agent / Code icon inspired by Claude `n2` style `M=4`: mirrored chevron expansion
 * (`translateX = ±1.3 * impulse * scale`) inside a solidifying code frame.
 */
private fun DrawScope.drawAgentCodeIcon(
    ink: Float,
    flourish: Float,
    selectedColor: Color,
    unselectedColor: Color,
    cutoutColor: Color,
) {
    val u = size.minDimension / 24f
    val pulse = claudeFlourishImpulse(flourish)
    val strokeColor = lerp(unselectedColor, selectedColor, ink)
    val stroke = Stroke(width = 1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val chevronPhase = ((ink - 0.2f) / 0.55f).coerceIn(0f, 1f)
    val chevronColor = lerp(unselectedColor, cutoutColor, chevronPhase)
    val chevronStroke = Stroke(width = 1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

    val boxTopLeft = Offset(3.8f * u, 5.1f * u)
    val boxSize = Size(16.4f * u, 13.8f * u)
    val corner = CornerRadius(3.8f * u, 3.8f * u)
    val pivot = Offset(12f * u, 12f * u)

    scale(scale = 1f + 0.05f * pulse, pivot = pivot) {
        if (ink > 0.01f) {
            drawRoundRect(
                color = selectedColor.copy(alpha = ink),
                topLeft = boxTopLeft,
                size = boxSize,
                cornerRadius = corner,
                style = Fill,
            )
        }
        drawRoundRect(
            color = strokeColor,
            topLeft = boxTopLeft,
            size = boxSize,
            cornerRadius = corner,
            style = stroke,
        )

        // Mirrored `< >` chevrons shift ±1.3u on flourish (Claude M=4).
        val spread = 1.3f * pulse * u
        val leftChevron = Path().apply {
            moveTo(10.2f * u - spread, 9.6f * u)
            lineTo(7.7f * u - spread, 12.0f * u)
            lineTo(10.2f * u - spread, 14.4f * u)
        }
        val rightChevron = Path().apply {
            moveTo(13.8f * u + spread, 9.6f * u)
            lineTo(16.3f * u + spread, 12.0f * u)
            lineTo(13.8f * u + spread, 14.4f * u)
        }
        drawPath(path = leftChevron, color = chevronColor, style = chevronStroke)
        drawPath(path = rightChevron, color = chevronColor, style = chevronStroke)
    }
}

/**
 * Conversations / Chat icon inspired by Claude `n2` style `M=2`: staggered two-layer bubbles
 * (`fB2 = min(flourish / 0.88, 1)`, `fB3 = max((flourish - 0.12) / 0.88, 0)`).
 */
private fun DrawScope.drawConversationsIcon(
    ink: Float,
    flourish: Float,
    selectedColor: Color,
    unselectedColor: Color,
    cutoutColor: Color,
) {
    val u = size.minDimension / 24f
    val strokeColor = lerp(unselectedColor, selectedColor, ink)
    val primaryStroke = Stroke(width = 1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val secondaryStroke = Stroke(width = 1.65f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

    val primaryPulse = claudeFlourishImpulse((flourish / 0.88f).coerceIn(0f, 1f))
    val secondaryPulse = claudeFlourishImpulse(((flourish - 0.12f) / 0.88f).coerceIn(0f, 1f))

    val secondaryBubble = Path().apply {
        moveTo(15.6f * u, 10.7f * u)
        cubicTo(18.5f * u, 10.7f * u, 20.3f * u, 12.3f * u, 20.3f * u, 14.4f * u)
        cubicTo(20.3f * u, 15.4f * u, 19.9f * u, 16.3f * u, 19.3f * u, 17.0f * u)
        lineTo(20.2f * u, 18.8f * u)
        lineTo(17.9f * u, 18.0f * u)
        cubicTo(17.2f * u, 18.2f * u, 16.4f * u, 18.3f * u, 15.6f * u, 18.3f * u)
        cubicTo(12.8f * u, 18.3f * u, 11.0f * u, 16.7f * u, 11.0f * u, 14.5f * u)
        cubicTo(11.0f * u, 12.3f * u, 12.8f * u, 10.7f * u, 15.6f * u, 10.7f * u)
        close()
    }

    translate(left = 0.9f * secondaryPulse * u, top = -1.6f * secondaryPulse * u) {
        if (ink > 0.01f) {
            drawPath(
                path = secondaryBubble,
                color = selectedColor.copy(alpha = 0.14f * ink),
                style = Fill,
            )
        }
        drawPath(
            path = secondaryBubble,
            color = strokeColor,
            style = secondaryStroke,
        )
    }

    val primaryBubble = Path().apply {
        moveTo(10.0f * u, 4.7f * u)
        cubicTo(13.8f * u, 4.7f * u, 16.4f * u, 7.0f * u, 16.4f * u, 9.9f * u)
        cubicTo(16.4f * u, 12.8f * u, 13.8f * u, 15.1f * u, 10.0f * u, 15.1f * u)
        cubicTo(8.8f * u, 15.1f * u, 7.6f * u, 14.9f * u, 6.7f * u, 14.5f * u)
        lineTo(3.8f * u, 15.6f * u)
        lineTo(4.9f * u, 13.3f * u)
        cubicTo(4.1f * u, 12.4f * u, 3.6f * u, 11.2f * u, 3.6f * u, 9.9f * u)
        cubicTo(3.6f * u, 7.0f * u, 6.2f * u, 4.7f * u, 10.0f * u, 4.7f * u)
        close()
    }

    translate(left = 0f, top = -1.8f * primaryPulse * u) {
        scale(scale = 1f + 0.055f * primaryPulse, pivot = Offset(10f * u, 10f * u)) {
            drawPath(path = primaryBubble, color = cutoutColor, style = Fill)
            drawPath(
                path = primaryBubble,
                color = cutoutColor,
                style = Stroke(width = 3.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            if (ink > 0.01f) {
                drawPath(
                    path = primaryBubble,
                    color = selectedColor.copy(alpha = ink),
                    style = Fill,
                )
            }
            drawPath(
                path = primaryBubble,
                color = strokeColor,
                style = primaryStroke,
            )
        }
    }
}

/**
 * Workflow / Artifacts icon inspired by Claude `n2` style `M=5`: opposing vertical layer flourish
 * with fanning background card and solid foreground card.
 */
private fun DrawScope.drawWorkflowIcon(
    ink: Float,
    flourish: Float,
    selectedColor: Color,
    unselectedColor: Color,
    cutoutColor: Color,
) {
    val u = size.minDimension / 24f
    val pulse = claudeFlourishImpulse(flourish)
    val strokeColor = lerp(unselectedColor, selectedColor, ink)
    val stroke = Stroke(width = 1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val backStroke = Stroke(width = 1.65f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

    val backTopLeft = Offset(10.1f * u, 4.5f * u)
    val backSize = Size(8.8f * u, 11.4f * u)
    val backCorner = CornerRadius(2.2f * u, 2.2f * u)

    translate(left = (0.35f * ink + 0.8f * pulse) * u, top = (-1.4f * pulse) * u) {
        rotate(
            degrees = 6.5f + 3.5f * ink + 5.5f * pulse,
            pivot = Offset(11.5f * u, 15.0f * u),
        ) {
            if (ink > 0.01f) {
                drawRoundRect(
                    color = selectedColor.copy(alpha = 0.13f * ink),
                    topLeft = backTopLeft,
                    size = backSize,
                    cornerRadius = backCorner,
                    style = Fill,
                )
            }
            drawRoundRect(
                color = strokeColor,
                topLeft = backTopLeft,
                size = backSize,
                cornerRadius = backCorner,
                style = backStroke,
            )
        }
    }

    val frontTopLeft = Offset(5.0f * u, 7.6f * u)
    val frontSize = Size(9.0f * u, 11.8f * u)
    val frontCorner = CornerRadius(2.3f * u, 2.3f * u)
    val frontPivot = Offset(9.5f * u, 13.5f * u)

    translate(left = 0f, top = 0.9f * pulse * u) {
        rotate(degrees = -2.0f - 1.5f * ink - 3.0f * pulse, pivot = frontPivot) {
            scale(scale = 1f + 0.05f * pulse, pivot = frontPivot) {
                drawRoundRect(
                    color = cutoutColor,
                    topLeft = frontTopLeft,
                    size = frontSize,
                    cornerRadius = frontCorner,
                    style = Fill,
                )
                drawRoundRect(
                    color = cutoutColor,
                    topLeft = frontTopLeft,
                    size = frontSize,
                    cornerRadius = frontCorner,
                    style = Stroke(width = 3.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                if (ink > 0.01f) {
                    drawRoundRect(
                        color = selectedColor.copy(alpha = ink),
                        topLeft = frontTopLeft,
                        size = frontSize,
                        cornerRadius = frontCorner,
                        style = Fill,
                    )
                }
                drawRoundRect(
                    color = strokeColor,
                    topLeft = frontTopLeft,
                    size = frontSize,
                    cornerRadius = frontCorner,
                    style = stroke,
                )
            }
        }
    }
}
