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

/**
 * Bespoke animated bottom-tab icons inspired by Claude Android's crisp outline-to-solid craft.
 * Continuous selection progress and bounce impulse are read inside the draw phase to avoid
 * recompositions during swipes and spring transitions.
 */
@Composable
internal fun HomeTabIcon(
    tab: HomeTab,
    selectionProvider: () -> Float,
    bounceProvider: () -> Float,
    selectedColor: Color,
    unselectedColor: Color,
    barColor: Color,
    pillColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(28.dp)) {
        val selection = selectionProvider().coerceIn(0f, 1f)
        val bounce = bounceProvider()
        val cutoutColor = lerp(barColor, pillColor, selection)
        when (tab) {
            HomeTab.Documents -> drawDocumentsIcon(selection, bounce, selectedColor, unselectedColor)
            HomeTab.Agent -> drawAgentCodeIcon(selection, bounce, selectedColor, unselectedColor, cutoutColor)
            HomeTab.Conversations -> drawConversationsIcon(selection, bounce, selectedColor, unselectedColor, cutoutColor)
            HomeTab.Workflow -> drawWorkflowIcon(selection, bounce, selectedColor, unselectedColor, cutoutColor)
        }
    }
}

private fun DrawScope.drawDocumentsIcon(
    selection: Float,
    bounce: Float,
    selectedColor: Color,
    unselectedColor: Color,
) {
    val u = size.minDimension / 24f
    val strokeColor = lerp(unselectedColor, selectedColor, selection)
    val strokeWidth = 1.75f * u
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // Upper stacked sheets subtly fan upward when selected/tapped.
    val topLift = (1.6f * bounce + 0.35f * selection) * u
    val midLift = (0.9f * bounce + 0.15f * selection) * u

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

    // Tapered rounded document tray matching Claude's Projects silhouette.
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

    val bodyScale = 1f + 0.055f * bounce
    scale(scale = bodyScale, pivot = Offset(12f * u, 15.5f * u)) {
        if (selection > 0.01f) {
            drawPath(
                path = trayPath,
                color = selectedColor.copy(alpha = selection),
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

private fun DrawScope.drawAgentCodeIcon(
    selection: Float,
    bounce: Float,
    selectedColor: Color,
    unselectedColor: Color,
    cutoutColor: Color,
) {
    val u = size.minDimension / 24f
    val strokeColor = lerp(unselectedColor, selectedColor, selection)
    val stroke = Stroke(width = 1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val chevronPhase = ((selection - 0.2f) / 0.55f).coerceIn(0f, 1f)
    val chevronColor = lerp(unselectedColor, cutoutColor, chevronPhase)
    val chevronStroke = Stroke(width = 1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

    val boxTopLeft = Offset(3.8f * u, 5.1f * u)
    val boxSize = Size(16.4f * u, 13.8f * u)
    val corner = CornerRadius(3.8f * u, 3.8f * u)

    val pivot = Offset(12f * u, 12f * u)
    rotate(degrees = -3.5f * bounce, pivot = pivot) {
        scale(scale = 1f + 0.07f * bounce, pivot = pivot) {
            if (selection > 0.01f) {
                drawRoundRect(
                    color = selectedColor.copy(alpha = selection),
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

            // Crisp `< >` code chevrons breathe outward on selection impulse.
            val spread = 1.15f * bounce * u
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
}

private fun DrawScope.drawConversationsIcon(
    selection: Float,
    bounce: Float,
    selectedColor: Color,
    unselectedColor: Color,
    cutoutColor: Color,
) {
    val u = size.minDimension / 24f
    val strokeColor = lerp(unselectedColor, selectedColor, selection)
    val primaryStroke = Stroke(width = 1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val secondaryStroke = Stroke(width = 1.65f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // Secondary companion bubble nestled at lower-right.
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

    translate(left = 1.05f * bounce * u, top = 0.75f * bounce * u) {
        rotate(degrees = 4.5f * bounce, pivot = Offset(15.6f * u, 14.5f * u)) {
            if (selection > 0.01f) {
                drawPath(
                    path = secondaryBubble,
                    color = selectedColor.copy(alpha = 0.14f * selection),
                    style = Fill,
                )
            }
            drawPath(
                path = secondaryBubble,
                color = strokeColor,
                style = secondaryStroke,
            )
        }
    }

    // Primary upper-left chat bubble with crisp cutout halo for clean overlap.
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

    scale(scale = 1f + 0.07f * bounce, pivot = Offset(10f * u, 10f * u)) {
        // Mask out underlying secondary stroke so both bubbles read cleanly.
        drawPath(path = primaryBubble, color = cutoutColor, style = Fill)
        drawPath(
            path = primaryBubble,
            color = cutoutColor,
            style = Stroke(width = 3.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        if (selection > 0.01f) {
            drawPath(
                path = primaryBubble,
                color = selectedColor.copy(alpha = selection),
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

private fun DrawScope.drawWorkflowIcon(
    selection: Float,
    bounce: Float,
    selectedColor: Color,
    unselectedColor: Color,
    cutoutColor: Color,
) {
    val u = size.minDimension / 24f
    val strokeColor = lerp(unselectedColor, selectedColor, selection)
    val stroke = Stroke(width = 1.75f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val backStroke = Stroke(width = 1.65f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // Back card fans gently clockwise when selected/tapped.
    val backTopLeft = Offset(10.1f * u, 4.5f * u)
    val backSize = Size(8.8f * u, 11.4f * u)
    val backCorner = CornerRadius(2.2f * u, 2.2f * u)

    translate(left = (0.35f * selection + 0.7f * bounce) * u, top = (-0.4f * bounce) * u) {
        rotate(
            degrees = 6.5f + 3.5f * selection + 6.0f * bounce,
            pivot = Offset(11.5f * u, 15.0f * u),
        ) {
            if (selection > 0.01f) {
                drawRoundRect(
                    color = selectedColor.copy(alpha = 0.13f * selection),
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

    // Front card with crisp knockout mask and solid ink fill when active.
    val frontTopLeft = Offset(5.0f * u, 7.6f * u)
    val frontSize = Size(9.0f * u, 11.8f * u)
    val frontCorner = CornerRadius(2.3f * u, 2.3f * u)
    val frontPivot = Offset(9.5f * u, 13.5f * u)

    rotate(degrees = -2.0f - 1.5f * selection - 3.5f * bounce, pivot = frontPivot) {
        scale(scale = 1f + 0.055f * bounce, pivot = frontPivot) {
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
            if (selection > 0.01f) {
                drawRoundRect(
                    color = selectedColor.copy(alpha = selection),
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
