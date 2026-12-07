package me.rerere.rikkahub.ui.components.nav

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.Message01
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.rikkahub.data.datastore.MainTab
import me.rerere.rikkahub.ui.theme.CustomColors

private data class TabItemSpec(
    val tab: MainTab,
    val icon: ImageVector,
    val contentDescription: String,
)

private val MAIN_TAB_ITEMS = listOf(
    TabItemSpec(MainTab.DOCS, HugeIcons.Book02, "Docs"),
    TabItemSpec(MainTab.AGENT, HugeIcons.Sparkles, "Agent"),
    TabItemSpec(MainTab.CHAT, HugeIcons.Message01, "Chat"),
    TabItemSpec(MainTab.WORKFLOWS, HugeIcons.GitFork, "Workflows"),
)

internal val ClaudeTabBarVisibilityEnter = scaleIn(
    initialScale = 0.9f,
    animationSpec = tween(durationMillis = 170, easing = CubicBezierEasing(0f, 0f, 0f, 1f)),
) + fadeIn(
    animationSpec = tween(durationMillis = 170),
    initialAlpha = 0.01f,
)

internal val ClaudeTabBarVisibilityExit = scaleOut(
    targetScale = 0.94f,
    animationSpec = tween(durationMillis = 170, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
) + fadeOut(
    animationSpec = tween(durationMillis = 110),
    targetAlpha = 0.0f,
)

@Composable
fun ClaudeBottomTabBar(
    selectedTab: MainTab,
    visible: Boolean,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = ClaudeTabBarVisibilityEnter,
            exit = ClaudeTabBarVisibilityExit,
        ) {
            ClaudePillTabBarContent(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
            )
        }
    }
}

@Composable
private fun ClaudePillTabBarContent(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val tabCount = MAIN_TAB_ITEMS.size
    val selectedIndex = MAIN_TAB_ITEMS.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)

    val tabBounds = remember {
        mutableStateListOf<Rect>().apply {
            repeat(tabCount) { add(Rect.Zero) }
        }
    }

    val indicatorRect: Animatable<Rect, AnimationVector4D> = remember {
        Animatable(Rect.Zero, Rect.VectorConverter)
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragHoverIndex by remember { mutableIntStateOf(selectedIndex) }
    var activeItemPressed by remember { mutableStateOf(false) }

    val activeDisplayIndex = if (isDragging) dragHoverIndex else selectedIndex

    val indicatorAlpha by animateFloatAsState(
        targetValue = if (tabBounds[selectedIndex] != Rect.Zero) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "indicatorAlpha",
    )

    val capsuleMorphProgress by animateFloatAsState(
        targetValue = if (isDragging || activeItemPressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 600f),
        label = "capsuleMorph",
    )

    // 选中索引变化或首次测量完成时，平滑驱动单个 Animatable<Rect> 指示器
    LaunchedEffect(selectedIndex, tabBounds[selectedIndex], isDragging) {
        if (isDragging) return@LaunchedEffect
        val target = tabBounds[selectedIndex]
        if (target == Rect.Zero) return@LaunchedEffect
        if (indicatorRect.value == Rect.Zero) {
            indicatorRect.snapTo(target)
        } else {
            indicatorRect.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f),
            )
        }
    }

    val containerColor = CustomColors.listItemColors.containerColor
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val capsuleFillColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val activeHighlightBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val cornerArcColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

    BoxWithConstraints(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val pillMaxWidth = if (maxWidth > 640.dp) 480.dp else maxWidth

        Surface(
            modifier = Modifier.widthIn(max = pillMaxWidth).fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = containerColor,
            shadowElevation = 6.dp,
            tonalElevation = 2.dp,
            border = BorderStroke(0.5.dp, borderColor),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .selectableGroup()
                    .pointerInput(tabCount) {
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                val validBounds = tabBounds.filter { it != Rect.Zero }
                                if (validBounds.size != tabCount) return@detectHorizontalDragGestures
                                isDragging = true
                                val initialIdx = findNearestTabIndex(startOffset.x, tabBounds)
                                dragHoverIndex = initialIdx
                            },
                            onDragEnd = {
                                if (!isDragging) return@detectHorizontalDragGestures
                                val targetIdx = dragHoverIndex.coerceIn(0, tabCount - 1)
                                isDragging = false
                                val targetTab = MAIN_TAB_ITEMS[targetIdx].tab
                                if (targetTab != selectedTab) {
                                    onSelectTab(targetTab)
                                } else {
                                    val targetRect = tabBounds[targetIdx]
                                    if (targetRect != Rect.Zero) {
                                        scope.launch {
                                            indicatorRect.animateTo(
                                                targetRect,
                                                spring(dampingRatio = 0.85f, stiffness = 700f),
                                            )
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                isDragging = false
                                val targetRect = tabBounds[selectedIndex]
                                if (targetRect != Rect.Zero) {
                                    scope.launch {
                                        indicatorRect.animateTo(
                                            targetRect,
                                            spring(dampingRatio = 0.85f, stiffness = 700f),
                                        )
                                    }
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val validBounds = tabBounds.filter { it != Rect.Zero }
                                if (validBounds.size != tabCount) return@detectHorizontalDragGestures

                                val firstRect = tabBounds.first()
                                val lastRect = tabBounds.last()
                                val halfW = firstRect.width / 2f
                                val minCenter = minOf(firstRect.center.x, lastRect.center.x)
                                val maxCenter = maxOf(firstRect.center.x, lastRect.center.x)
                                val clampedCenterX = change.position.x.coerceIn(minCenter, maxCenter)

                                val slidingRect = Rect(
                                    left = clampedCenterX - halfW,
                                    top = firstRect.top,
                                    right = clampedCenterX + halfW,
                                    bottom = firstRect.bottom,
                                )
                                scope.launch { indicatorRect.snapTo(slidingRect) }

                                val nearestIdx = findNearestTabIndex(clampedCenterX, tabBounds)
                                if (nearestIdx != dragHoverIndex) {
                                    dragHoverIndex = nearestIdx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                        )
                    }
                    .drawBehind {
                        val rect = indicatorRect.value
                        if (rect != Rect.Zero && indicatorAlpha > 0f) {
                            val radiusDp = 24.dp + (capsuleMorphProgress * 8f).dp
                            val cornerRadiusPx = with(density) { radiusDp.toPx() }
                            val cr = CornerRadius(cornerRadiusPx, cornerRadiusPx)

                            drawRoundRect(
                                color = capsuleFillColor.copy(alpha = capsuleFillColor.alpha * indicatorAlpha),
                                topLeft = rect.topLeft,
                                size = rect.size,
                                cornerRadius = cr,
                            )

                            val highlightBorderAlpha = (0.35f + 0.65f * capsuleMorphProgress) * indicatorAlpha
                            drawRoundRect(
                                color = activeHighlightBorderColor.copy(
                                    alpha = activeHighlightBorderColor.alpha * highlightBorderAlpha,
                                ),
                                topLeft = rect.topLeft,
                                size = rect.size,
                                cornerRadius = cr,
                                style = Stroke(width = with(density) { 1.5.dp.toPx() }),
                            )

                            // 玻璃态边角高光弧线：startAngle = 12° (RTL 102°), sweepAngle = 66°
                            if (capsuleMorphProgress > 0.02f) {
                                val arcInset = with(density) { (5.dp + 2.dp * capsuleMorphProgress).toPx() }
                                val arcDiameter = (cornerRadiusPx - arcInset).coerceAtLeast(4f) * 2f
                                val startAngle = if (isRtl) 102f else 12f
                                val topLeftArc = if (isRtl) {
                                    Offset(rect.left + arcInset, rect.top + arcInset)
                                } else {
                                    Offset(rect.right - arcInset - arcDiameter, rect.top + arcInset)
                                }
                                drawArc(
                                    color = cornerArcColor.copy(alpha = cornerArcColor.alpha * capsuleMorphProgress),
                                    startAngle = startAngle,
                                    sweepAngle = 66f,
                                    useCenter = false,
                                    topLeft = topLeftArc,
                                    size = Size(arcDiameter, arcDiameter),
                                    style = Stroke(
                                        width = with(density) { 1.5.dp.toPx() },
                                        cap = StrokeCap.Round,
                                    ),
                                )
                            }
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MAIN_TAB_ITEMS.forEachIndexed { index, spec ->
                    val isSelected = index == activeDisplayIndex
                    val interactionSource = remember { MutableInteractionSource() }
                    val isPressed by interactionSource.collectIsPressedAsState()

                    LaunchedEffect(isPressed, isSelected) {
                        if (isSelected) {
                            activeItemPressed = isPressed
                        }
                    }

                    ClaudeTabBarItem(
                        spec = spec,
                        selected = isSelected,
                        hovered = isDragging && index == dragHoverIndex,
                        pressed = isPressed,
                        interactionSource = interactionSource,
                        onClick = {
                            if (spec.tab != selectedTab) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectTab(spec.tab)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .onGloballyPositioned { coords ->
                                val bounds = coords.boundsInParent()
                                if (tabBounds[index] != bounds) {
                                    tabBounds[index] = bounds
                                }
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun ClaudeTabBarItem(
    spec: TabItemSpec,
    selected: Boolean,
    hovered: Boolean,
    pressed: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 3 个独立阻尼弹簧：选中态、悬停/拖拽态、按压回弹态
    val selectionProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f),
        label = "tabSelection",
    )
    val hoverProgress by animateFloatAsState(
        targetValue = if (hovered) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 600f),
        label = "tabHover",
    )
    val pressProgress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 800f),
        label = "tabPress",
    )

    val scale = (maxOf(hoverProgress, pressProgress) * 0.025f + 1.0f)
    val unselectedTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    val selectedTint = MaterialTheme.colorScheme.onSurface
    val iconTint = lerp(unselectedTint, selectedTint, selectionProgress)

    Box(
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                scaleX = scale
                scaleY = scale
            }
            .selectable(
                selected = selected,
                onClick = onClick,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
            )
            .semantics {
                contentDescription = spec.contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                fadeIn(
                    animationSpec = tween(durationMillis = 170),
                    initialAlpha = 0.01f,
                ) togetherWith fadeOut(
                    animationSpec = tween(durationMillis = 110),
                    targetAlpha = 0.0f,
                ) using SizeTransform(clip = false)
            },
            label = "tabIconContent",
        ) { isActive ->
            Icon(
                imageVector = spec.icon,
                contentDescription = null,
                tint = if (isActive) iconTint else unselectedTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

private fun findNearestTabIndex(x: Float, bounds: List<Rect>): Int {
    var bestIdx = 0
    var bestDist = Float.MAX_VALUE
    bounds.forEachIndexed { index, rect ->
        if (rect != Rect.Zero) {
            val dist = kotlin.math.abs(x - rect.center.x)
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = index
            }
        }
    }
    return bestIdx
}
