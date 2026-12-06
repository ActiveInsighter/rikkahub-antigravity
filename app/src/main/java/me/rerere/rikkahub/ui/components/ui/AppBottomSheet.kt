package me.rerere.rikkahub.ui.components.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.rikkahub.R

internal object AppSheetDefaults {
    val Shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
    val MaxWidth = 640.dp
    val ContentPadding = 20.dp
    val ScrimColor = Color.Black.copy(alpha = 0.34f)

    private val LightContainer = Color(0xFFF8F7F3)
    private val DarkContainer = Color(0xFF232220)
    private val LightHandle = Color(0xFFD1CEC7)
    private val DarkHandle = Color(0xFF5C5851)

    @Composable
    fun containerColor(): Color =
        if (isDarkSurface()) DarkContainer else LightContainer

    @Composable
    fun handleColor(): Color =
        if (isDarkSurface()) DarkHandle else LightHandle

    // Safe mode can run with a plain MaterialTheme instead of the app theme.
    @Composable
    private fun isDarkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
    sheetMaxWidth: Dp = AppSheetDefaults.MaxWidth,
    sheetGesturesEnabled: Boolean = true,
    shape: Shape = AppSheetDefaults.Shape,
    containerColor: Color = AppSheetDefaults.containerColor(),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = AppSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = {
        BottomSheetDefaults.DragHandle(width = 36.dp, height = 5.dp, color = AppSheetDefaults.handleColor())
    },
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.modalWindowInsets },
    properties: ModalBottomSheetProperties = ModalBottomSheetProperties(),
    title: String? = null,
    subtitle: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    showTopBar: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        sheetGesturesEnabled = sheetGesturesEnabled,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = dragHandle,
        contentWindowInsets = contentWindowInsets,
        properties = properties,
    ) {
        if (showTopBar) {
            AppSheetTopBar(
                title = title,
                subtitle = subtitle,
                actions = actions,
                canGoBack = false,
                onNavigate = {
                    scope.launch {
                        sheetState.hide()
                        if (!sheetState.isVisible) onDismissRequest()
                    }
                },
            )
        }
        content()
    }
}

@Composable
private fun AppSheetTopBar(
    title: String?,
    subtitle: String?,
    actions: (@Composable RowScope.() -> Unit)?,
    canGoBack: Boolean,
    onNavigate: () -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 2.dp),
        content = {
            IconButton(onClick = onNavigate) {
                Icon(
                    imageVector = if (canGoBack) HugeIcons.ArrowLeft01 else HugeIcons.Cancel01,
                    contentDescription = stringResource(if (canGoBack) R.string.back else R.string.bottom_sheet_close),
                    modifier = Modifier.graphicsLayer {
                        scaleX = if (canGoBack && rtl) -1f else 1f
                    },
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (title != null) {
                    Text(
                        text = title,
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                actions?.invoke(this)
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val navigation = measurables[0].measure(loose.copy(maxWidth = width / 2))
        val toolbar = measurables[2].measure(loose.copy(maxWidth = width / 2))
        val gap = 6.dp.roundToPx()
        val titleStart = (navigation.width + gap).coerceAtMost(width / 2)
        val titleEnd = (width - toolbar.width - gap).coerceAtLeast(width / 2)
        val centeredWidth = width - 2 * maxOf(titleStart, width - titleEnd)
        // Use the space between the buttons on small screens with wide toolbars.
        val titleWidth = if (centeredWidth >= 96.dp.roundToPx()) centeredWidth else titleEnd - titleStart
        val titleBlock = measurables[1].measure(loose.copy(maxWidth = titleWidth))
        val titleX = ((width - titleBlock.width) / 2).coerceIn(titleStart, titleEnd - titleBlock.width)
        val height = maxOf(constraints.minHeight, navigation.height, toolbar.height, titleBlock.height)

        layout(width, height) {
            navigation.placeRelative(0, (height - navigation.height) / 2)
            titleBlock.placeRelative(titleX, (height - titleBlock.height) / 2)
            toolbar.placeRelative(width - toolbar.width, (height - toolbar.height) / 2)
        }
    }
}

internal class SheetNavigation<Destination : Enum<Destination>>(initialPath: List<Destination>) {
    var path by mutableStateOf(initialPath)
        private set

    val canGoBack: Boolean
        get() = path.size > 1

    fun push(destination: Destination) {
        val existingIndex = path.indexOf(destination)
        path = if (existingIndex >= 0) path.take(existingIndex + 1) else path + destination
    }

    fun pop() {
        if (canGoBack) path = path.dropLast(1)
    }
}

@Composable
internal inline fun <reified Destination : Enum<Destination>> rememberSheetNavigation(
    root: Destination,
): SheetNavigation<Destination> = rememberSaveable(
    root,
    saver = listSaver(
        save = { it.path.map { route -> route.name } },
        restore = { saved ->
            val path = saved.mapNotNull { name -> enumValues<Destination>().find { it.name == name } }
            SheetNavigation(if (path.firstOrNull() == root) path else listOf(root))
        },
    ),
) {
    SheetNavigation(listOf(root))
}

private const val PageTransitionMillis = 250
private const val PageExitMillis = 87
private val PageSlideEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val PageEnterEasing = CubicBezierEasing(0f, 0f, 0f, 1f)
private val PageExitEasing = CubicBezierEasing(0.3f, 0f, 1f, 1f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <Destination : Enum<Destination>> NavigableBottomSheet(
    navigation: SheetNavigation<Destination>,
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    ),
    title: @Composable (Destination) -> String?,
    subtitle: @Composable (Destination) -> String? = { null },
    actions: (@Composable RowScope.(Destination) -> Unit)? = null,
    content: @Composable (Destination) -> Unit,
) {
    val scope = rememberCoroutineScope()
    AppBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !navigation.canGoBack),
        showTopBar = false,
    ) {
        val focusManager = LocalFocusManager.current

        fun navigateUp() {
            focusManager.clearFocus()
            if (navigation.canGoBack) {
                navigation.pop()
            } else {
                scope.launch {
                    sheetState.hide()
                    if (!sheetState.isVisible) onDismissRequest()
                }
            }
        }

        BackHandler(enabled = navigation.canGoBack, onBack = ::navigateUp)
        val layoutDirection = LocalLayoutDirection.current
        val pageState = rememberSaveableStateHolder()
        AnimatedContent(
            targetState = navigation.path,
            modifier = Modifier.fillMaxWidth(),
            contentKey = { it.last() },
            transitionSpec = {
                val movingForward = targetState.size >= initialState.size
                val direction = if (movingForward == (layoutDirection == LayoutDirection.Ltr)) 1 else -1
                // Use the same timeline for both fades so text from adjacent pages never overlaps.
                (slideInHorizontally(tween(PageTransitionMillis, easing = PageSlideEasing)) { direction * it / 4 } +
                    fadeIn(tween(PageTransitionMillis - PageExitMillis, PageExitMillis, PageEnterEasing)))
                    .togetherWith(
                        slideOutHorizontally(tween(PageTransitionMillis, easing = PageSlideEasing)) { -direction * it / 4 } +
                            fadeOut(tween(PageExitMillis, easing = PageExitEasing))
                    ).using(SizeTransform(clip = true) { _, _ -> tween(PageTransitionMillis, easing = PageSlideEasing) })
            },
            label = "Sheet destination",
        ) { path ->
            val destination = path.last()
            val active = destination == navigation.path.last()
            // AnimatedContent keeps the outgoing screen composed during its exit.
            val inputModifier = if (active) Modifier else Modifier
                .focusProperties { canFocus = false }
                .semantics { hideFromAccessibility() }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    }
                }

            Box(inputModifier) {
                pageState.SaveableStateProvider(destination.name) {
                    Column(Modifier.fillMaxWidth()) {
                        AppSheetTopBar(
                            title = title(destination),
                            subtitle = subtitle(destination),
                            actions = actions?.let { toolbar -> { toolbar(destination) } },
                            canGoBack = path.size > 1,
                            onNavigate = ::navigateUp,
                        )
                        content(destination)
                    }
                }
            }
        }
    }
}
