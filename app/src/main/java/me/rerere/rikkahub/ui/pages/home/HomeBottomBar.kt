package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.BubbleChat
import me.rerere.hugeicons.stroke.LookTop
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.UserSettings01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.ui.components.ui.UIAvatar

internal val HomeBottomBarHeight = 60.dp
internal val HomeBottomFadeHeight = 14.dp

internal data class HomeHeaderAction(
    val key: String,
    val icon: ImageVector,
    val contentDescriptionRes: Int,
    val onClick: () -> Unit,
)

private enum class HeaderActionLayout {
    SearchAndSettings,
    SearchAndAssistants,
    AssistantsExpanded,
}

private data class HeaderTitleState(
    val tabIndex: Int,
    val assistants: Boolean,
    val titleRes: Int,
)

@Composable
internal fun HomeTopBar(
    tab: HomeTab,
    assistants: Boolean,
    settings: Settings,
    palette: HomePalette,
    liveStatusText: String?,
    onProfile: () -> Unit,
    onSearch: () -> Unit,
    onToggleAssistants: () -> Unit,
    onManageAssistants: () -> Unit,
    onDocsSettings: () -> Unit,
    onAgentSettings: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nickname = settings.displaySetting.userNickname.ifBlank {
        stringResource(R.string.user_default_name)
    }

    val actionLayout = when {
        tab == HomeTab.Conversations && assistants -> HeaderActionLayout.AssistantsExpanded
        tab == HomeTab.Conversations -> HeaderActionLayout.SearchAndAssistants
        else -> HeaderActionLayout.SearchAndSettings
    }

    val onContextSettings = when (tab) {
        HomeTab.Documents -> onDocsSettings
        HomeTab.Agent -> onAgentSettings
        else -> onSettings
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 8.dp, bottom = 14.dp),
    ) {
        // Floating pill row (left circular Profile button + right connected action capsule)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            HeaderProfileButton(
                nickname = nickname,
                settings = settings,
                palette = palette,
                onClick = onProfile,
            )

            AnimatedContent(
                targetState = actionLayout,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)))
                        .togetherWith(fadeOut(tween(130)))
                        .using(SizeTransform(clip = false))
                },
                label = "home_header_actions",
            ) { layout ->
                val currentActions = when (layout) {
                    HeaderActionLayout.SearchAndSettings -> listOf(
                        HomeHeaderAction(
                            key = "search",
                            icon = HugeIcons.Search01,
                            contentDescriptionRes = R.string.chat_page_search_chats,
                            onClick = onSearch,
                        ),
                        HomeHeaderAction(
                            key = "context_settings",
                            icon = HugeIcons.Settings03,
                            contentDescriptionRes = R.string.settings,
                            onClick = onContextSettings,
                        ),
                    )

                    HeaderActionLayout.SearchAndAssistants -> listOf(
                        HomeHeaderAction(
                            key = "search",
                            icon = HugeIcons.Search01,
                            contentDescriptionRes = R.string.chat_page_search_chats,
                            onClick = onSearch,
                        ),
                        HomeHeaderAction(
                            key = "show_assistants",
                            icon = HugeIcons.LookTop,
                            contentDescriptionRes = R.string.home_page_tab_assistants,
                            onClick = onToggleAssistants,
                        ),
                    )

                    HeaderActionLayout.AssistantsExpanded -> listOf(
                        HomeHeaderAction(
                            key = "search",
                            icon = HugeIcons.Search01,
                            contentDescriptionRes = R.string.chat_page_search_chats,
                            onClick = onSearch,
                        ),
                        HomeHeaderAction(
                            key = "manage_assistants",
                            icon = HugeIcons.UserSettings01,
                            contentDescriptionRes = R.string.assistant_page_title,
                            onClick = onManageAssistants,
                        ),
                        HomeHeaderAction(
                            key = "show_chats",
                            icon = HugeIcons.BubbleChat,
                            contentDescriptionRes = R.string.home_page_tab_conversations,
                            onClick = onToggleAssistants,
                        ),
                    )
                }
                HeaderActionCapsule(
                    actions = currentActions,
                    palette = palette,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Editorial bold title row with directional transition & optional live status pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val titleState = HeaderTitleState(
                tabIndex = tab.ordinal,
                assistants = tab == HomeTab.Conversations && assistants,
                titleRes = if (tab == HomeTab.Conversations && assistants) {
                    R.string.home_page_tab_assistants
                } else {
                    tab.labelRes
                },
            )
            AnimatedContent(
                targetState = titleState,
                transitionSpec = {
                    val sameTab = initialState.tabIndex == targetState.tabIndex
                    if (sameTab) {
                        val direction = if (targetState.assistants) 1 else -1
                        (fadeIn(tween(200)) + slideInVertically(tween(220)) { direction * it / 4 })
                            .togetherWith(
                                fadeOut(tween(140)) + slideOutVertically(tween(160)) { -direction * it / 4 }
                            )
                    } else {
                        val direction = if (targetState.tabIndex > initialState.tabIndex) 1 else -1
                        (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { direction * 36 })
                            .togetherWith(
                                fadeOut(tween(140)) +
                                    slideOutHorizontally(tween(180)) { -direction * 28 }
                            )
                    }.using(SizeTransform(clip = false))
                },
                modifier = Modifier.weight(1f),
                label = "home_title",
            ) { state ->
                Text(
                    text = stringResource(state.titleRes),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        lineHeight = 34.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
            }

            AnimatedVisibility(
                visible = liveStatusText != null,
                enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.88f, animationSpec = tween(200)),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.88f, animationSpec = tween(150)),
            ) {
                if (liveStatusText != null) {
                    LiveStatusChip(text = liveStatusText, palette = palette)
                }
            }
        }
    }
}

@Composable
private fun HeaderProfileButton(
    nickname: String,
    settings: Settings,
    palette: HomePalette,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = HomeMotion.pressSpring,
        label = "profile_btn_scale",
    )

    Surface(
        shape = CircleShape,
        color = palette.headerPill,
        border = BorderStroke(0.75.dp, palette.headerPillBorder),
        shadowElevation = 0.5.dp,
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            UIAvatar(
                name = nickname,
                value = settings.displaySetting.userAvatar,
                shape = CircleShape,
                modifier = Modifier.size(36.dp),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    ),
            )
        }
    }
}

@Composable
private fun HeaderActionCapsule(
    actions: List<HomeHeaderAction>,
    palette: HomePalette,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEachIndexed { index, action ->
            val shape = segmentedPillShape(index = index, count = actions.size)
            HeaderPillIconButton(
                action = action,
                shape = shape,
                palette = palette,
                widthDp = if (actions.size == 1) 44 else 46,
            )
        }
    }
}

internal fun segmentedPillShape(index: Int, count: Int): Shape {
    if (count <= 1) return CircleShape
    val outer = 22.dp
    val inner = 7.dp
    return when (index) {
        0 -> RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
        count - 1 -> RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

@Composable
private fun HeaderPillIconButton(
    action: HomeHeaderAction,
    shape: Shape,
    palette: HomePalette,
    widthDp: Int,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = HomeMotion.pressSpring,
        label = "header_action_scale_${action.key}",
    )

    Surface(
        onClick = action.onClick,
        interactionSource = interactionSource,
        shape = shape,
        color = palette.headerPill,
        border = BorderStroke(0.75.dp, palette.headerPillBorder),
        shadowElevation = 0.5.dp,
        modifier = Modifier
            .size(width = widthDp.dp, height = 44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = action.icon,
                contentDescription = stringResource(action.contentDescriptionRes),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LiveStatusChip(
    text: String,
    palette: HomePalette,
) {
    val pulseTransition = rememberInfiniteTransition(label = "live_status_dot")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "live_status_dot_alpha",
    )

    Surface(
        shape = CircleShape,
        color = palette.statusPillBg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .background(palette.statusDot, CircleShape),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = palette.statusPillContent,
                maxLines = 1,
            )
        }
    }
}

/**
 * Claude-style sleek high-contrast dark pill extended FAB (`+ 新对话` / `+ 新建任务`).
 */
@Composable
internal fun HomeActionPillFab(
    tab: HomeTab,
    palette: HomePalette,
    onNewChat: () -> Unit,
    onNewAgent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = tab == HomeTab.Conversations || tab == HomeTab.Agent
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = HomeMotion.pressSpring,
        label = "home_fab_press",
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) +
            scaleIn(initialScale = 0.86f, animationSpec = HomeMotion.pressSpring) +
            slideInVertically(tween(220)) { it / 3 },
        exit = fadeOut(tween(140)) +
            scaleOut(targetScale = 0.88f, animationSpec = tween(140)) +
            slideOutVertically(tween(160)) { it / 3 },
        modifier = modifier,
    ) {
        val isChat = tab == HomeTab.Conversations
        Surface(
            onClick = { if (isChat) onNewChat() else onNewAgent() },
            interactionSource = interactionSource,
            shape = CircleShape,
            color = palette.fabContainer,
            contentColor = palette.fabContent,
            shadowElevation = 6.dp,
            modifier = Modifier
                .height(48.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .animateContentSize(
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = HugeIcons.Add01,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                AnimatedContent(
                    targetState = if (isChat) R.string.home_new_chat else R.string.home_new_task,
                    transitionSpec = {
                        (fadeIn(tween(160)) + slideInVertically(tween(180)) { it / 3 })
                            .togetherWith(fadeOut(tween(110)) + slideOutVertically(tween(120)) { -it / 3 })
                    },
                    label = "home_fab_label",
                ) { labelRes ->
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.sp,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Claude-style docked icon bottom navigation bar:
 * - Compact 60dp bar height seamlessly blending into the content sheet with a soft top fade
 * - Continuous draw-phase sliding & velocity-stretching pill indicator synchronized 1:1 with the pager
 * - Bespoke outline-to-solid animated Canvas icons with tactile spring bounce & haptics
 */
@Composable
internal fun HomeBottomBar(
    selectedTab: HomeTab,
    pagerPositionProvider: () -> Float,
    generatingCount: Int,
    activeCount: Int,
    palette: HomePalette,
    onSelect: (HomeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = HomeTab.entries
    val haptic = LocalHapticFeedback.current

    Column(modifier = modifier.fillMaxWidth()) {
        // Subtle vertical gradient dissolves scrolling content cleanly into the bottom bar
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeBottomFadeHeight)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, palette.sheet),
                    )
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sheet)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeBottomBarHeight)
                    .padding(horizontal = 16.dp)
                    .selectableGroup()
                    .drawBehind {
                        val metrics = calculateSlidingPillMetrics(
                            rowWidthPx = size.width,
                            tabCount = tabs.size,
                            position = pagerPositionProvider(),
                            maxPillWidthPx = 74.dp.toPx(),
                            minInsetPx = 6.dp.toPx(),
                        )
                        val pillHeight = 42.dp.toPx().coerceAtMost(size.height - 8.dp.toPx())
                        val pillTop = (size.height - pillHeight) / 2f
                        val radius = pillHeight / 2f
                        drawRoundRect(
                            color = palette.activeTabPill,
                            topLeft = Offset(metrics.leftPx, pillTop),
                            size = Size(metrics.widthPx, pillHeight),
                            cornerRadius = CornerRadius(radius, radius),
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val badgeCount = when (tab) {
                        HomeTab.Conversations -> generatingCount
                        HomeTab.Agent -> activeCount
                        else -> 0
                    }
                    HomeBottomTabItem(
                        tab = tab,
                        selected = isSelected,
                        selectionProvider = { tabSelectionProgress(tab.ordinal, pagerPositionProvider()) },
                        badgeCount = badgeCount,
                        palette = palette,
                        onClick = {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelect(tab)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeBottomTabItem(
    tab: HomeTab,
    selected: Boolean,
    selectionProvider: () -> Float,
    badgeCount: Int,
    palette: HomePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(tab.labelRes)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.89f else 1f,
        animationSpec = HomeMotion.pressSpring,
        label = "tab_press_scale_${tab.name}",
    )

    // Re-triggerable playful micro-bounce whenever this tab becomes active or is re-tapped.
    var tapCount by remember { mutableIntStateOf(0) }
    var initialized by remember { mutableStateOf(false) }
    val bounce = remember { Animatable(0f) }
    LaunchedEffect(selected, tapCount) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (selected) {
            bounce.snapTo(0f)
            bounce.animateTo(1f, animationSpec = HomeMotion.iconBounceUp)
            bounce.animateTo(0f, animationSpec = HomeMotion.iconBounceSettle)
        } else {
            bounce.animateTo(0f, animationSpec = tween(140))
        }
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = label
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (selected) tapCount++
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
            contentAlignment = Alignment.Center,
        ) {
            HomeTabIcon(
                tab = tab,
                selectionProvider = selectionProvider,
                bounceProvider = { bounce.value },
                selectedColor = palette.iconSelected,
                unselectedColor = palette.iconUnselected,
                barColor = palette.sheet,
                pillColor = palette.activeTabPill,
            )

            // Crisp minimal corner badge when conversations are replying or agent tasks are running.
            AnimatedVisibility(
                visible = badgeCount > 0,
                enter = scaleIn(HomeMotion.iconBounceUp) + fadeIn(tween(150)),
                exit = scaleOut(tween(120)) + fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 7.dp, y = (-5).dp),
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                        .background(palette.statusDot, CircleShape)
                        .border(1.5.dp, if (selected) palette.activeTabPill else palette.sheet, CircleShape)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 11.sp,
                        ),
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
