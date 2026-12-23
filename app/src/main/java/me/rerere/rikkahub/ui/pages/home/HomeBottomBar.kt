package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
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
import me.rerere.rikkahub.ui.components.nav.ClaudeEmphasizedEasing
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.theme.LocalDarkMode

// Balanced Claude-inspired docked bottom bar geometry:
// 56dp height above navigation bar insets with centered 64dp x 38dp (12dp radius) lit-tab capsule.
internal val HomeBottomBarHorizontalPadding = 12.dp
internal val HomeBottomBarItemSpacing = 4.dp
internal val HomeBottomBarIndicatorWidth = 64.dp
internal val HomeBottomBarIndicatorHeight = 38.dp
internal val HomeBottomBarItemCornerRadius = 12.dp
internal val HomeBottomBarHeight = 56.dp
internal val HomeBottomFadeHeight = 14.dp

private data class HeaderTitleState(
    val tabIndex: Int,
    val assistants: Boolean,
    val titleRes: Int,
)

private data class TopBarActionItem(
    val icon: ImageVector,
    val contentDescription: String,
    val highlighted: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Claude-aligned neutral shell top bar:
 * Sits on [HomePalette.shellBackdrop] above the rounded white content sheet, featuring a crisp
 * circular profile avatar on the left, directional animated title + optional status chip, and
 * floating white segmented split-pill action buttons on the right.
 */
@Composable
internal fun HomeTopBar(
    tab: HomeTab,
    assistants: Boolean,
    scrolled: Boolean,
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
    animateTransitions: Boolean = true,
) {
    val nickname = settings.displaySetting.userNickname.ifBlank {
        stringResource(R.string.user_default_name)
    }

    val onContextSettings = when (tab) {
        HomeTab.Documents -> onDocsSettings
        HomeTab.Agent -> onAgentSettings
        else -> onSettings
    }

    val searchDesc = stringResource(R.string.chat_page_search_chats)
    val settingsDesc = stringResource(R.string.settings)
    val assistantsDesc = stringResource(R.string.home_page_tab_assistants)
    val manageAssistantsDesc = stringResource(R.string.assistant_page_title)
    val conversationsDesc = stringResource(R.string.home_page_tab_conversations)

    val actions = when {
        tab == HomeTab.Conversations && assistants -> listOf(
            TopBarActionItem(HugeIcons.Search01, searchDesc, onClick = onSearch),
            TopBarActionItem(HugeIcons.UserSettings01, manageAssistantsDesc, onClick = onManageAssistants),
            TopBarActionItem(HugeIcons.BubbleChat, conversationsDesc, highlighted = true, onClick = onToggleAssistants),
        )
        tab == HomeTab.Conversations -> listOf(
            TopBarActionItem(HugeIcons.Search01, searchDesc, onClick = onSearch),
            TopBarActionItem(HugeIcons.LookTop, assistantsDesc, onClick = onToggleAssistants),
        )
        else -> listOf(
            TopBarActionItem(HugeIcons.Search01, searchDesc, onClick = onSearch),
            TopBarActionItem(HugeIcons.Settings03, settingsDesc, onClick = onContextSettings),
        )
    }

    val titleState = HeaderTitleState(
        tabIndex = tab.ordinal,
        assistants = tab == HomeTab.Conversations && assistants,
        titleRes = if (tab == HomeTab.Conversations && assistants) {
            R.string.home_page_tab_assistants
        } else {
            tab.labelRes
        },
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.shellBackdrop)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatarButton(
                nickname = nickname,
                settings = settings,
                palette = palette,
                onClick = onProfile,
            )

            Spacer(Modifier.width(12.dp))

            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedContent(
                    targetState = titleState,
                    transitionSpec = {
                        if (!animateTransitions) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val sameTab = initialState.tabIndex == targetState.tabIndex
                            if (sameTab) {
                                val direction = if (targetState.assistants) 1 else -1
                                (fadeIn(tween(180, easing = ClaudeEmphasizedEasing)) +
                                    slideInVertically(tween(200, easing = ClaudeEmphasizedEasing)) { direction * it / 5 })
                                    .togetherWith(
                                        fadeOut(tween(140, delayMillis = 20, easing = ClaudeEmphasizedEasing)) +
                                            slideOutVertically(tween(160, easing = ClaudeEmphasizedEasing)) { -direction * it / 5 },
                                    )
                            } else {
                                (fadeIn(tween(180, easing = ClaudeEmphasizedEasing)) +
                                    slideInVertically(tween(190, easing = ClaudeEmphasizedEasing)) { it / 7 })
                                    .togetherWith(
                                        fadeOut(tween(140, delayMillis = 20, easing = ClaudeEmphasizedEasing)),
                                    )
                            }.using(SizeTransform(clip = false))
                        }
                    },
                    label = "home_title",
                ) { state ->
                    Text(
                        text = stringResource(state.titleRes),
                        style = MaterialTheme.typography.headlineSmallEmphasized.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.25).sp,
                        ),
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                }

                AnimatedVisibility(
                    visible = liveStatusText != null,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = tween(180)),
                    exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.88f, animationSpec = tween(130)),
                ) {
                    if (liveStatusText != null) {
                        LiveStatusChip(text = liveStatusText, palette = palette)
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            val actionModeKey = when {
                tab == HomeTab.Conversations && assistants -> 2
                tab == HomeTab.Conversations -> 1
                else -> 0
            }

            AnimatedContent(
                targetState = actions,
                contentKey = { actionModeKey },
                transitionSpec = {
                    if (!animateTransitions) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(tween(160, easing = ClaudeEmphasizedEasing)) +
                            scaleIn(initialScale = 0.96f, animationSpec = tween(160, easing = ClaudeEmphasizedEasing)))
                            .togetherWith(fadeOut(tween(130, delayMillis = 20, easing = ClaudeEmphasizedEasing)))
                            .using(SizeTransform(clip = false))
                    }
                },
                label = "home_top_bar_actions",
            ) { items ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        TopBarPillButton(
                            item = item,
                            shape = segmentedPillShape(index, items.size),
                            palette = palette,
                            elevated = scrolled,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBarPillButton(
    item: TopBarActionItem,
    shape: Shape,
    palette: HomePalette,
    elevated: Boolean,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = HomeMotion.pressSpring,
        label = "topbar_btn_scale",
    )

    Surface(
        onClick = item.onClick,
        interactionSource = interactionSource,
        shape = shape,
        color = palette.topBarControl,
        contentColor = if (item.highlighted) palette.statusDot else palette.inkPrimary,
        shadowElevation = if (elevated) 1.dp else 0.dp,
        modifier = Modifier
            .size(width = 44.dp, height = 40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.contentDescription,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ProfileAvatarButton(
    nickname: String,
    settings: Settings,
    palette: HomePalette,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = HomeMotion.pressSpring,
        label = "profile_avatar_scale",
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = palette.topBarControl,
        modifier = Modifier
            .size(40.dp)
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
                onClick = onClick,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

internal fun segmentedPillShape(index: Int, count: Int): Shape {
    if (count <= 1) return CircleShape
    val outer = 20.dp
    val inner = 6.dp
    return when (index) {
        0 -> RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
        count - 1 -> RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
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
        color = palette.topBarControl,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .background(palette.statusDot, CircleShape),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = palette.inkPrimary,
                maxLines = 1,
            )
        }
    }
}

internal val HomeFabShadowPadding = 18.dp

/**
 * Claude-aligned charcoal ink extended pill FAB (`+ 新对话` / `+ 新建任务`).
 * Uses a two-layer diffused Gaussian dropShadow inside generous unclipped padding so the glow
 * never gets cut off by AnimatedVisibility or size animations.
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
    val dark = LocalDarkMode.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = HomeMotion.pressSpring,
        label = "home_fab_press",
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) +
            scaleIn(initialScale = 0.90f, animationSpec = HomeMotion.pressSpring) +
            slideInVertically(tween(220)) { it / 4 },
        exit = fadeOut(tween(130)) +
            scaleOut(targetScale = 0.92f, animationSpec = tween(130)) +
            slideOutVertically(tween(160)) { it / 4 },
        modifier = modifier,
    ) {
        val isChat = tab == HomeTab.Conversations
        Box(
            modifier = Modifier
                .padding(HomeFabShadowPadding)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    clip = false
                },
        ) {
            Box(
                modifier = Modifier
                    .dropShadow(
                        shape = CircleShape,
                        shadow = Shadow(
                            radius = 16.dp,
                            spread = 0.dp,
                            color = Color.Black,
                            offset = DpOffset(0.dp, 6.dp),
                            alpha = if (dark) 0.42f else 0.22f,
                        ),
                    )
                    .dropShadow(
                        shape = CircleShape,
                        shadow = Shadow(
                            radius = 4.dp,
                            spread = 0.dp,
                            color = Color.Black,
                            offset = DpOffset(0.dp, 2.dp),
                            alpha = if (dark) 0.24f else 0.12f,
                        ),
                    ),
            ) {
                Surface(
                    onClick = { if (isChat) onNewChat() else onNewAgent() },
                    interactionSource = interactionSource,
                    shape = CircleShape,
                    color = palette.fabContainer,
                    contentColor = palette.fabContent,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.height(50.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .animateContentSize(
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 500f),
                            ),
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
                                    .togetherWith(fadeOut(tween(100)) + slideOutVertically(tween(120)) { -it / 3 })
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
    }
}

/**
 * Claude Android v2 bottom navigation bar (`d48.bb8` + `d48.b94` + `d48.j0.J`, REPORT-v2 §2.5–2.9):
 *
 * - Full-width rectangular surface strip (no floating capsule, no blur).
 * - Plain height **48dp** (`3dp` container top/bottom + `9dp` row top/bottom + `24dp` icons).
 * - **4dp** item spacing and **9dp** active cell indicator & press corner radius.
 * - Full-cell "lit tab" sliding indicator (`Spring(1.0, 1500)`) + "lit tab alpha" (`Spring(1.0, 400)`).
 * - Per-tab "tab ink" (`Spring(1.0, 800)`) + "tab flourish" (`tween(460ms, Linear)` / `Snap` on deselect).
 * - Automatically hides when visible tabs `<= 1` (`d48.bb3.B`).
 */
@Composable
internal fun HomeBottomBar(
    selectedTab: HomeTab?,
    indicatorPositionProvider: () -> Float,
    showTopDivider: Boolean,
    generatingCount: Int,
    activeCount: Int,
    palette: HomePalette,
    onSelect: (HomeTab) -> Unit,
    modifier: Modifier = Modifier,
    visibleTabs: List<HomeTab> = HomeTab.entries,
    canGoToFirstPage: Boolean = true,
) {
    // Claude `d48.bb3.B`: hide entire bottom bar when <= 1 tab is visible.
    if (visibleTabs.size <= 1) return

    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val selectedIndex = selectedTab?.let { visibleTabs.indexOf(it) } ?: -1

    // `d48.b94.C`: "lit tab alpha" (`Spring(1.0, 400)`).
    val litTabAlpha by animateFloatAsState(
        targetValue = if (selectedIndex >= 0) 1f else 0f,
        animationSpec = HomeMotion.litTabAlphaSpring,
        label = "lit tab alpha",
    )

    val dividerAlpha by animateFloatAsState(
        targetValue = if (showTopDivider) 1f else 0f,
        animationSpec = tween(180),
        label = "bottom_bar_divider_alpha",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        if (dividerAlpha > 0.01f) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = palette.divider.copy(alpha = palette.divider.alpha * dividerAlpha),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.bottomBar)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeBottomBarHeight)
                    .padding(horizontal = HomeBottomBarHorizontalPadding)
                    .selectableGroup()
                    .drawBehind {
                        if (litTabAlpha > 0.001f) {
                            val metrics = calculateLitTabMetrics(
                                totalWidthPx = size.width,
                                tabCount = visibleTabs.size,
                                litTabPosition = indicatorPositionProvider(),
                                horizontalPaddingPx = 0f,
                                itemSpacingPx = HomeBottomBarItemSpacing.toPx(),
                                maxIndicatorWidthPx = HomeBottomBarIndicatorWidth.toPx(),
                                isRtl = isRtl,
                            )
                            val pillHeight = HomeBottomBarIndicatorHeight.toPx()
                                .coerceAtMost(size.height - 10.dp.toPx())
                            val pillTop = (size.height - pillHeight) * 0.5f
                            val radius = HomeBottomBarItemCornerRadius.toPx()
                            drawRoundRect(
                                color = palette.activeTabPill.copy(
                                    alpha = palette.activeTabPill.alpha * litTabAlpha,
                                ),
                                topLeft = Offset(metrics.leftPx, pillTop),
                                size = Size(metrics.widthPx, pillHeight),
                                cornerRadius = CornerRadius(radius, radius),
                            )
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(HomeBottomBarItemSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                visibleTabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val badgeCount = when (tab) {
                        HomeTab.Conversations -> generatingCount
                        HomeTab.Agent -> activeCount
                        else -> 0
                    }
                    HomeBottomTabItem(
                        tab = tab,
                        selected = isSelected,
                        canGoToFirstPage = isSelected && canGoToFirstPage,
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
                            .height(HomeBottomBarHeight),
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
    canGoToFirstPage: Boolean,
    badgeCount: Int,
    palette: HomePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(tab.labelRes)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = HomeMotion.pressSpring,
        label = "tab_press_scale_${tab.name}",
    )

    // `d48.j0.J`: "tab ink" (`Spring(1.0, 800)`).
    val tabInk by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = HomeMotion.tabInkSpring,
        label = "tab ink",
    )

    // `d48.j0.J`: "tab flourish" (`tween(460ms, Linear)` on select/re-tap; `Snap(0f)` on deselect).
    var retapCount by remember { mutableIntStateOf(0) }
    var initialized by remember { mutableStateOf(false) }
    val flourish = remember { Animatable(if (selected) 1f else 0f) }
    LaunchedEffect(selected, retapCount) {
        if (!initialized) {
            initialized = true
            flourish.snapTo(if (selected) 1f else 0f)
            return@LaunchedEffect
        }
        if (selected) {
            flourish.snapTo(0f)
            flourish.animateTo(1f, animationSpec = HomeMotion.tabFlourishSpec)
        } else {
            flourish.snapTo(0f)
        }
    }

    val itemShape = RoundedCornerShape(HomeBottomBarItemCornerRadius)

    Box(
        modifier = modifier
            .clip(itemShape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = {
                    if (selected) retapCount++
                    onClick()
                },
            )
            .semantics {
                contentDescription = label
                if (canGoToFirstPage) {
                    onClick(label = "Go to the first page", action = null)
                }
            },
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
                inkProvider = { tabInk },
                flourishProvider = { flourish.value },
                selectedColor = palette.iconSelected,
                unselectedColor = palette.iconUnselected,
                barColor = palette.bottomBar,
                pillColor = palette.activeTabPill,
            )

            AnimatedVisibility(
                visible = badgeCount > 0,
                enter = scaleIn(HomeMotion.badgePopSpring) + fadeIn(tween(150)),
                exit = scaleOut(tween(120)) + fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 8.dp, y = (-5).dp),
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                        .background(palette.statusDot, CircleShape)
                        .border(1.5.dp, if (selected) palette.activeTabPill else palette.bottomBar, CircleShape)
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
