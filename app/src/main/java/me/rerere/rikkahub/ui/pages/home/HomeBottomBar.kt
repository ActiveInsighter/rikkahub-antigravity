package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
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
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.rikkahub.ui.theme.LocalDarkMode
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

internal val HomeBottomBarHeight = 58.dp
internal val HomeBottomFadeHeight = 14.dp

private data class HeaderTitleState(
    val tabIndex: Int,
    val assistants: Boolean,
    val titleRes: Int,
)

private enum class HeaderActionLayout {
    SearchAndSettings,
    SearchAndAssistants,
    AssistantsExpanded,
}

/**
 * RikkaHub native Material 3 Expressive single-row top bar:
 * Bold directional animated title on the left, clean native icon actions + user avatar on the right,
 * and a scroll-reactive tonal transition + subtle hairline divider.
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
) {
    val nickname = settings.displaySetting.userNickname.ifBlank {
        stringResource(R.string.user_default_name)
    }

    val containerColor by animateColorAsState(
        targetValue = if (scrolled) palette.topBarScrolled else palette.canvas,
        animationSpec = tween(180),
        label = "home_top_bar_bg",
    )
    val dividerAlpha by animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = tween(180),
        label = "home_top_bar_divider",
    )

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
            .background(containerColor)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(start = 20.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: Bold expressive title + optional live status pill
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedContent(
                    targetState = titleState,
                    transitionSpec = {
                        val sameTab = initialState.tabIndex == targetState.tabIndex
                        if (sameTab) {
                            val direction = if (targetState.assistants) 1 else -1
                            (fadeIn(tween(180)) + slideInVertically(tween(200)) { direction * it / 4 })
                                .togetherWith(
                                    fadeOut(tween(120)) + slideOutVertically(tween(150)) { -direction * it / 4 }
                                )
                        } else {
                            val direction = if (targetState.tabIndex > initialState.tabIndex) 1 else -1
                            (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { direction * 28 })
                                .togetherWith(
                                    fadeOut(tween(120)) +
                                        slideOutHorizontally(tween(160)) { -direction * 22 }
                                )
                        }.using(SizeTransform(clip = false))
                    },
                    label = "home_title",
                ) { state ->
                    Text(
                        text = stringResource(state.titleRes),
                        style = MaterialTheme.typography.headlineSmallEmphasized.copy(
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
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

            // Right: Native RikkaHub icon actions + Profile avatar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(onClick = onSearch) {
                    Icon(
                        imageVector = HugeIcons.Search01,
                        contentDescription = stringResource(R.string.chat_page_search_chats),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }

                AnimatedContent(
                    targetState = actionLayout,
                    transitionSpec = {
                        (fadeIn(tween(160)) + scaleIn(initialScale = 0.9f, animationSpec = tween(160)))
                            .togetherWith(fadeOut(tween(110)))
                            .using(SizeTransform(clip = false))
                    },
                    label = "home_context_actions",
                ) { layout ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (layout) {
                            HeaderActionLayout.SearchAndSettings -> {
                                IconButton(onClick = onContextSettings) {
                                    Icon(
                                        imageVector = HugeIcons.Settings03,
                                        contentDescription = stringResource(R.string.settings),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }

                            HeaderActionLayout.SearchAndAssistants -> {
                                IconButton(onClick = onToggleAssistants) {
                                    Icon(
                                        imageVector = HugeIcons.LookTop,
                                        contentDescription = stringResource(R.string.home_page_tab_assistants),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }

                            HeaderActionLayout.AssistantsExpanded -> {
                                IconButton(onClick = onManageAssistants) {
                                    Icon(
                                        imageVector = HugeIcons.UserSettings01,
                                        contentDescription = stringResource(R.string.assistant_page_title),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                IconButton(onClick = onToggleAssistants) {
                                    Icon(
                                        imageVector = HugeIcons.BubbleChat,
                                        contentDescription = stringResource(R.string.home_page_tab_conversations),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.width(4.dp))

                ProfileAvatarButton(
                    nickname = nickname,
                    settings = settings,
                    onClick = onProfile,
                )
            }
        }

        if (dividerAlpha > 0.01f) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = palette.divider.copy(alpha = palette.divider.alpha * dividerAlpha),
            )
        }
    }
}

@Composable
private fun ProfileAvatarButton(
    nickname: String,
    settings: Settings,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = HomeMotion.pressSpring,
        label = "profile_avatar_scale",
    )

    Box(
        modifier = Modifier
            .padding(end = 4.dp)
            .size(36.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        UIAvatar(
            name = nickname,
            value = settings.displaySetting.userAvatar,
            shape = CircleShape,
            modifier = Modifier.size(34.dp),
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
                color = palette.statusPillContent,
                maxLines = 1,
            )
        }
    }
}

internal val HomeFabShadowPadding = 18.dp

/**
 * Expressive pill extended FAB harmonized with the active Material 3 theme (`+ 新对话` / `+ 新建任务`).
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
        // Keep generous unclipped breathing room inside AnimatedVisibility so the 16dp Gaussian blur
        // + 6dp downward offset is never clipped at the layer boundary.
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
                            alpha = if (dark) 0.36f else 0.16f,
                        ),
                    )
                    .dropShadow(
                        shape = CircleShape,
                        shadow = Shadow(
                            radius = 4.dp,
                            spread = 0.dp,
                            color = Color.Black,
                            offset = DpOffset(0.dp, 2.dp),
                            alpha = if (dark) 0.22f else 0.08f,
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
                    modifier = Modifier.height(48.dp),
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
                                    fontSize = 14.5.sp,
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
 * Refined docked icon tab bar:
 * - Compact 58dp bar height with scroll-aware hairline divider & soft top gradient fade
 * - Continuous draw-phase sliding & velocity-stretching theme-harmonized pill indicator
 * - Bespoke outline-to-solid animated Canvas icons with tactile spring bounce & haptics
 */
@Composable
internal fun HomeBottomBar(
    selectedTab: HomeTab,
    indicatorPositionProvider: () -> Float,
    showTopDivider: Boolean,
    generatingCount: Int,
    activeCount: Int,
    palette: HomePalette,
    onSelect: (HomeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = HomeTab.entries
    val haptic = LocalHapticFeedback.current
    val dividerAlpha by animateFloatAsState(
        targetValue = if (showTopDivider) 1f else 0f,
        animationSpec = tween(180),
        label = "bottom_bar_divider_alpha",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        // Subtle vertical fade dissolves scrolled content smoothly above the bar
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeBottomFadeHeight)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, palette.bottomBar),
                    )
                ),
        )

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
                    .padding(horizontal = 16.dp)
                    .selectableGroup()
                    .drawBehind {
                        val metrics = calculateSlidingPillMetrics(
                            rowWidthPx = size.width,
                            tabCount = tabs.size,
                            position = indicatorPositionProvider(),
                            maxPillWidthPx = 68.dp.toPx(),
                            minInsetPx = 6.dp.toPx(),
                        )
                        val pillHeight = 40.dp.toPx().coerceAtMost(size.height - 8.dp.toPx())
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
                        selectionProvider = { tabSelectionProgress(tab.ordinal, indicatorPositionProvider()) },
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
        targetValue = if (pressed) 0.88f else 1f,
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
                barColor = palette.bottomBar,
                pillColor = palette.activeTabPill,
            )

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
