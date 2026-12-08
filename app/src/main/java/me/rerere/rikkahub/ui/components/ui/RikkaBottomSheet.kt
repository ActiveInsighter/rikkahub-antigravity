package me.rerere.rikkahub.ui.components.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.components.richtext.IsolatedSelectionBoundary

object RikkaBottomSheetDefaults {
    val TopCornerRadius: Dp = 44.dp
    val Shape: Shape = RoundedCornerShape(topStart = TopCornerRadius, topEnd = TopCornerRadius)
    val DragHandleWidth: Dp = 36.dp
    val DragHandleHeight: Dp = 5.dp

    const val NAVIGATION_SLIDE_DURATION_MS = 250
    const val NAVIGATION_FADE_OUT_DURATION_MS = 87
    const val NAVIGATION_FADE_IN_DURATION_MS =
        NAVIGATION_SLIDE_DURATION_MS - NAVIGATION_FADE_OUT_DURATION_MS

    val NavigationSlideEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val NavigationFadeInEasing = CubicBezierEasing(0.0f, 0.0f, 0.0f, 1.0f)

    fun <T> navFadeInSpec(): FiniteAnimationSpec<T> = tween(
        durationMillis = NAVIGATION_FADE_IN_DURATION_MS,
        delayMillis = NAVIGATION_FADE_OUT_DURATION_MS,
        easing = NavigationFadeInEasing,
    )

    fun <T> navFadeOutSpec(): FiniteAnimationSpec<T> = tween(
        durationMillis = NAVIGATION_FADE_OUT_DURATION_MS,
        easing = LinearEasing,
    )

    fun navSlideSpec(): FiniteAnimationSpec<IntOffset> = tween(
        durationMillis = NAVIGATION_SLIDE_DURATION_MS,
        easing = NavigationSlideEasing,
    )

    fun <T> sizeSpringSpec(visibilityThreshold: T? = null): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.9f,
        stiffness = 700f,
        visibilityThreshold = visibilityThreshold,
    )
}

@Composable
fun rememberRikkaBottomSheetState(
    allowPartialExpand: Boolean = false,
    confirmValueChange: (SheetValue) -> Boolean = { true },
): SheetState = rememberModalBottomSheetState(
    skipPartiallyExpanded = !allowPartialExpand,
    confirmValueChange = confirmValueChange,
)

@Composable
fun RikkaBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    allowPartialExpand: Boolean = false,
    sheetState: SheetState = rememberRikkaBottomSheetState(
        allowPartialExpand = allowPartialExpand,
    ),
    title: String? = null,
    subtitle: String? = null,
    canNavigateBack: Boolean = false,
    onNavigateBack: (() -> Unit)? = null,
    showTopBar: Boolean = true,
    showDragHandle: Boolean = true,
    showNavigationButton: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    sheetGesturesEnabled: Boolean = true,
    shape: Shape = RikkaBottomSheetDefaults.Shape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.modalWindowInsets },
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)
    var isDismissing by remember { mutableStateOf(false) }
    val navigateBack = onNavigateBack.takeIf { canNavigateBack }
    val backProgress = remember { Animatable(0f) }
    val backMotion = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val interceptExpandedBack =
        properties.shouldDismissOnBackPress &&
            navigateBack == null &&
            sheetState.currentValue == SheetValue.Expanded &&
            sheetState.hasPartiallyExpandedState

    val dismissWithAnimation: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                try {
                    sheetState.hide()
                    if (!sheetState.isVisible) {
                        currentOnDismissRequest()
                    } else {
                        backProgress.animateTo(0f, backMotion)
                    }
                } finally {
                    if (!sheetState.isVisible) {
                        backProgress.snapTo(0f)
                    }
                    isDismissing = false
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = currentOnDismissRequest,
        modifier = modifier
            .composed {
                // Reserve the top inset outside the draggable surface. Inside the sheet it is
                // consumed as the offset changes, which can resize wrap-content sheets mid-drag.
                Modifier.windowInsetsPadding(contentWindowInsets().only(WindowInsetsSides.Top))
            }
            .graphicsLayer {
                val progress = backProgress.value
                if (progress > 0f) {
                    val scale = 1f - 0.06f * progress
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
            },
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        sheetGesturesEnabled = sheetGesturesEnabled,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = null,
        contentWindowInsets = contentWindowInsets,
        properties = properties,
    ) {
        // Pop in-sheet destinations first; at root, let Material 3 handle predictive dismissal
        // unless the sheet is Expanded with a PartiallyExpanded anchor (which M3 would collapse
        // instead of dismissing).
        BackHandler(enabled = properties.shouldDismissOnBackPress && navigateBack != null) {
            navigateBack?.invoke()
        }
        PredictiveBackHandler(enabled = interceptExpandedBack) { events ->
            try {
                events.collect { event ->
                    if (!isDismissing) {
                        backProgress.snapTo(event.progress)
                    }
                }
            } catch (cancelled: CancellationException) {
                if (!isDismissing) {
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        backProgress.animateTo(0f, backMotion)
                    }
                }
                throw cancelled
            }
            dismissWithAnimation()
        }
        if (showDragHandle) {
            RikkaBottomSheetDragHandle()
        }
        if (showTopBar) {
            RikkaBottomSheetTopBar(
                title = title,
                subtitle = subtitle,
                canNavigateBack = canNavigateBack,
                showNavigationButton = showNavigationButton,
                onNavigationClick = navigateBack ?: dismissWithAnimation,
                actions = actions,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
        ) {
            IsolatedSelectionBoundary {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun RikkaBottomSheetDragHandle(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(
                width = RikkaBottomSheetDefaults.DragHandleWidth,
                height = RikkaBottomSheetDefaults.DragHandleHeight,
            ),
            shape = CircleShape,
            color = color,
        ) {}
    }
}

private enum class TopBarSlot { Left, Center, Right }

@Composable
fun RikkaBottomSheetTopBar(
    title: String? = null,
    subtitle: String? = null,
    canNavigateBack: Boolean = false,
    showNavigationButton: Boolean = true,
    onNavigationClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val hasSubtitle = !subtitle.isNullOrBlank()
    val minHeight = if (hasSubtitle) 60.dp else 52.dp

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .padding(horizontal = 12.dp)
            .padding(bottom = 6.dp),
        content = {
            Box(
                modifier = Modifier.layoutId(TopBarSlot.Left),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (showNavigationButton) {
                    IconButton(
                        onClick = onNavigationClick,
                        modifier = Modifier.size(48.dp),
                    ) {
                        AnimatedContent(
                            targetState = canNavigateBack,
                            transitionSpec = {
                                (
                                    fadeIn(RikkaBottomSheetDefaults.navFadeInSpec()) +
                                        scaleIn(
                                            initialScale = 0.82f,
                                            animationSpec = tween(
                                                durationMillis = RikkaBottomSheetDefaults.NAVIGATION_SLIDE_DURATION_MS,
                                                easing = RikkaBottomSheetDefaults.NavigationSlideEasing,
                                            ),
                                        )
                                    ) togetherWith (
                                    fadeOut(RikkaBottomSheetDefaults.navFadeOutSpec()) +
                                        scaleOut(
                                            targetScale = 0.82f,
                                            animationSpec = RikkaBottomSheetDefaults.navFadeOutSpec(),
                                        )
                                    )
                            },
                            label = "SheetNavIcon",
                        ) { isBack ->
                            Icon(
                                imageVector = if (isBack) HugeIcons.ArrowLeft01 else HugeIcons.Cancel01,
                                contentDescription = stringResource(
                                    if (isBack) R.string.back else R.string.update_card_close,
                                ),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier.layoutId(TopBarSlot.Center),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = title to subtitle,
                    transitionSpec = {
                        fadeIn(RikkaBottomSheetDefaults.navFadeInSpec()) togetherWith
                            fadeOut(RikkaBottomSheetDefaults.navFadeOutSpec()) using
                            SizeTransform(clip = false)
                    },
                    contentAlignment = Alignment.Center,
                    label = "SheetTopBarTitle",
                ) { (currentTitle, currentSubtitle) ->
                    if (!currentTitle.isNullOrBlank() || !currentSubtitle.isNullOrBlank()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (!currentTitle.isNullOrBlank()) {
                                Text(
                                    text = currentTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 19.sp,
                                        lineHeight = 24.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            if (!currentSubtitle.isNullOrBlank()) {
                                Text(
                                    text = currentSubtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 1.dp),
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.layoutId(TopBarSlot.Right),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = actions,
            )
        },
    ) { measurables, constraints ->
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val leftPlaceable = measurables.first { it.layoutId == TopBarSlot.Left }.measure(looseConstraints)
        val rightPlaceable = measurables.first { it.layoutId == TopBarSlot.Right }.measure(looseConstraints)

        val gap = 8.dp.roundToPx()
        val availableCenterWidth = (
            constraints.maxWidth - leftPlaceable.width - rightPlaceable.width - gap * 2
            ).coerceAtLeast(0)
        val centerPlaceable = measurables.first { it.layoutId == TopBarSlot.Center }.measure(
            looseConstraints.copy(maxWidth = availableCenterWidth),
        )

        val height = maxOf(
            constraints.minHeight,
            leftPlaceable.height,
            centerPlaceable.height,
            rightPlaceable.height,
        )

        layout(constraints.maxWidth, height) {
            leftPlaceable.placeRelative(
                x = 0,
                y = (height - leftPlaceable.height) / 2,
            )
            rightPlaceable.placeRelative(
                x = constraints.maxWidth - rightPlaceable.width,
                y = (height - rightPlaceable.height) / 2,
            )

            val minCenterX = leftPlaceable.width + gap
            val maxCenterX = constraints.maxWidth - rightPlaceable.width - gap - centerPlaceable.width
            val centeredX = (constraints.maxWidth - centerPlaceable.width) / 2
            val centerX = if (centeredX in minCenterX..maxCenterX) {
                centeredX
            } else {
                minCenterX + ((availableCenterWidth - centerPlaceable.width) / 2).coerceAtLeast(0)
            }

            centerPlaceable.placeRelative(
                x = centerX,
                y = (height - centerPlaceable.height) / 2,
            )
        }
    }
}

@Stable
class RikkaSheetNavigator<T : Any>(
    initialDestination: T,
) {
    private val _backStack = mutableStateListOf(initialDestination)
    val backStack: List<T> get() = _backStack
    val current: T get() = _backStack.last()
    val canGoBack: Boolean get() = _backStack.size > 1
    var isForward: Boolean by mutableStateOf(true)
        private set

    fun push(destination: T) {
        if (current == destination) return
        isForward = true
        _backStack.add(destination)
    }

    fun pop(): Boolean {
        if (_backStack.size <= 1) return false
        isForward = false
        _backStack.removeAt(_backStack.lastIndex)
        return true
    }

    fun popToRoot() {
        if (_backStack.size <= 1) return
        isForward = false
        while (_backStack.size > 1) {
            _backStack.removeAt(_backStack.lastIndex)
        }
    }

    fun replace(destination: T) {
        if (current == destination) return
        isForward = true
        _backStack[_backStack.lastIndex] = destination
    }
}

@Composable
fun <T : Any> rememberRikkaSheetNavigator(
    initialDestination: T,
): RikkaSheetNavigator<T> = remember(initialDestination) {
    RikkaSheetNavigator(initialDestination)
}

@Composable
fun <T : Any> RikkaBottomSheetStack(
    navigator: RikkaSheetNavigator<T>,
    modifier: Modifier = Modifier,
    content: @Composable (destination: T) -> Unit,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val directionMultiplier = if (isRtl) -1 else 1

    AnimatedContent(
        targetState = navigator.current,
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
            val slideSpec = RikkaBottomSheetDefaults.navSlideSpec()
            val fadeInSpec = RikkaBottomSheetDefaults.navFadeInSpec<Float>()
            val fadeOutSpec = RikkaBottomSheetDefaults.navFadeOutSpec<Float>()

            val transform: ContentTransform = if (navigator.isForward) {
                (
                    slideInHorizontally(slideSpec) { it * directionMultiplier } +
                        fadeIn(fadeInSpec)
                    ) togetherWith (
                    slideOutHorizontally(slideSpec) { -(it / 3) * directionMultiplier } +
                        fadeOut(fadeOutSpec)
                    )
            } else {
                (
                    slideInHorizontally(slideSpec) { -(it / 3) * directionMultiplier } +
                        fadeIn(fadeInSpec)
                    ) togetherWith (
                    slideOutHorizontally(slideSpec) { it * directionMultiplier } +
                        fadeOut(fadeOutSpec)
                    )
            }

            ContentTransform(
                targetContentEnter = transform.targetContentEnter,
                initialContentExit = transform.initialContentExit,
                targetContentZIndex = if (navigator.isForward) 1f else -1f,
                sizeTransform = SizeTransform(
                    clip = true,
                    sizeAnimationSpec = { _, _ ->
                        RikkaBottomSheetDefaults.sizeSpringSpec(
                            visibilityThreshold = IntSize.VisibilityThreshold,
                        )
                    },
                ),
            )
        },
        label = "RikkaBottomSheetStack",
    ) { destination ->
        content(destination)
    }
}

@Composable
fun <T : Any> RikkaMultiLevelBottomSheet(
    navigator: RikkaSheetNavigator<T>,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    allowPartialExpand: Boolean = false,
    sheetState: SheetState = rememberRikkaBottomSheetState(
        allowPartialExpand = allowPartialExpand,
    ),
    title: @Composable (T) -> String? = { null },
    subtitle: @Composable (T) -> String? = { null },
    actions: @Composable RowScope.(T) -> Unit = {},
    showDragHandle: Boolean = true,
    showNavigationButton: Boolean = true,
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    sheetGesturesEnabled: Boolean = true,
    shape: Shape = RikkaBottomSheetDefaults.Shape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.modalWindowInsets },
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties,
    content: @Composable (T) -> Unit,
) {
    val current = navigator.current
    RikkaBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        allowPartialExpand = allowPartialExpand,
        sheetState = sheetState,
        title = title(current),
        subtitle = subtitle(current),
        canNavigateBack = navigator.canGoBack,
        onNavigateBack = { navigator.pop() },
        showTopBar = true,
        showDragHandle = showDragHandle,
        showNavigationButton = showNavigationButton,
        actions = { actions(current) },
        sheetMaxWidth = sheetMaxWidth,
        sheetGesturesEnabled = sheetGesturesEnabled,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        contentWindowInsets = contentWindowInsets,
        properties = properties,
    ) {
        RikkaBottomSheetStack(navigator = navigator) { destination ->
            content(destination)
        }
    }
}
