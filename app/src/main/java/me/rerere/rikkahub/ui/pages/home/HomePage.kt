package me.rerere.rikkahub.ui.pages.home

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.ui.components.nav.CLAUDE_TAB_FADE_DURATION_MS
import me.rerere.rikkahub.ui.components.nav.CLAUDE_WIDE_BACK_CORNER_DP
import me.rerere.rikkahub.ui.components.nav.CLAUDE_WIDE_BREAKPOINT_DP
import me.rerere.rikkahub.ui.components.nav.ClaudeEmphasizedEasing
import me.rerere.rikkahub.ui.components.nav.ClaudeFadeEasing
import me.rerere.rikkahub.ui.components.nav.ClaudeSpring1500
import me.rerere.rikkahub.ui.components.nav.calculateClaudePredictiveBackFrame
import me.rerere.rikkahub.ui.components.nav.remapPredictiveBackProgress
import me.rerere.rikkahub.ui.components.nav.rememberDeviceCornerRadiiPx
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.pages.chat.ConversationListItem
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.utils.navigateToChatPage
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

internal enum class HomeTab(@StringRes val labelRes: Int) {
    Documents(R.string.home_documents),
    Agent(R.string.home_agent),
    Conversations(R.string.home_page_tab_conversations),
    Workflow(R.string.home_workflow),
}

private val HomeSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

private fun HomeTab.hasPrimaryFab(): Boolean = this == HomeTab.Conversations || this == HomeTab.Agent

/**
 * Live predictive-back session for walking back through Home tab MRU history (and Assistants -> Chats).
 *
 * Uses a 100%-opaque foreground card over a 100%-full-bleed background with guaranteed cleanup
 * whenever gestures cancel, finish, or Home loses top-of-stack focus.
 */
@Stable
private class HomeTabPredictiveBackSession(
    val exitingView: HomeTabViewState,
    val enteringView: HomeTabViewState,
    initialEdge: Int,
    initialTouchY: Float,
) {
    val dragProgress = Animatable(0f)
    val commitProgress = Animatable(0f)
    var swipeEdge by mutableIntStateOf(initialEdge)
    var startTouchY by mutableFloatStateOf(initialTouchY)
    var currentTouchY by mutableFloatStateOf(initialTouchY)
    var isSettling by mutableStateOf(false)
    var activeJob: Job? = null
}

@Composable
fun HomePage(vm: HomeVM = koinViewModel()) {
    val navController = LocalNavController.current
    val settings = LocalSettings.current
    val palette = rememberHomePalette()
    val darkMode = LocalDarkMode.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val wide600 = LocalConfiguration.current.screenWidthDp >= CLAUDE_WIDE_BREAKPOINT_DP
    val deviceCorners = rememberDeviceCornerRadiiPx()
    val maxBackScrimAlpha = if (darkMode) 0.34f else 0.18f
    val scope = rememberCoroutineScope()
    val saveableStateHolder = rememberSaveableStateHolder()

    val tabState = rememberHomeTabHistoryState()
    val currentTab = tabState.currentTab
    val currentView = tabState.currentView
    var showAssistantPicker by rememberSaveable { mutableStateOf(false) }

    var predictiveSession by remember { mutableStateOf<HomeTabPredictiveBackSession?>(null) }
    var suppressNextTabTransition by remember { mutableStateOf(false) }

    LaunchedEffect(currentView, suppressNextTabTransition) {
        if (suppressNextTabTransition) {
            suppressNextTabTransition = false
        }
    }

    val agents = koinInject<AgentRepository>()
    val activeIds by remember(agents) {
        agents.observeActiveConversationIds()
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val generatingIds by vm.generatingIds.collectAsStateWithLifecycle()
    // Hoist paging collection above tab transitions so switching or previewing tabs never flickers.
    val conversations = vm.conversations.collectAsLazyPagingItems()

    // 宽屏并排时高亮右侧正在显示的会话
    val selectedId = if (isHomeTwoPane()) navController.currentChat?.id else null

    val docsListState = rememberLazyListState()
    val agentListState = rememberLazyListState()
    val conversationListState = rememberLazyListState()
    val assistantGridState = rememberLazyGridState()
    val workflowListState = rememberLazyListState()

    fun isViewScrolled(view: HomeTabViewState): Boolean = when (view.tab) {
        HomeTab.Documents -> docsListState.canScrollBackward
        HomeTab.Agent -> agentListState.canScrollBackward
        HomeTab.Conversations -> if (view.assistants) {
            assistantGridState.canScrollBackward
        } else {
            conversationListState.canScrollBackward
        }
        HomeTab.Workflow -> workflowListState.canScrollBackward
    }

    val activeCanScrollForward by remember {
        derivedStateOf {
            when (tabState.currentTab) {
                HomeTab.Documents -> docsListState.canScrollForward
                HomeTab.Agent -> agentListState.canScrollForward
                HomeTab.Conversations -> if (tabState.assistants) {
                    assistantGridState.canScrollForward
                } else {
                    conversationListState.canScrollForward
                }
                HomeTab.Workflow -> workflowListState.canScrollForward
            }
        }
    }

    val newAgent: () -> Unit = { navController.navigate(Screen.Agent(Uuid.random().toString())) }
    val newChat: () -> Unit = {
        val only = settings.assistants.singleOrNull()
        if (only != null) {
            navigateToChatPage(navController, assistantId = only.id)
        } else {
            showAssistantPicker = true
        }
    }

    // Only intercept system back when Home itself is the active top-of-stack destination!
    // Never intercept back gestures while Profile / Setting / Agent / Chat / Search / etc. are open.
    val backTarget = tabState.peekBackTarget(hasDismissibleOverlay = showAssistantPicker)
    val predictiveBackEnabled = navController.isAtRoot && backTarget != null && !showAssistantPicker

    val backEventState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    val backTransitionState = backEventState.transitionState

    LaunchedEffect(backTransitionState, predictiveBackEnabled) {
        if (!predictiveBackEnabled) {
            predictiveSession?.activeJob?.cancel()
            predictiveSession = null
            return@LaunchedEffect
        }
        when (backTransitionState) {
            is NavigationEventTransitionState.InProgress -> {
                if (backTransitionState.direction == NavigationEventTransitionState.TRANSITIONING_BACK) {
                    val event = backTransitionState.latestEvent
                    val target = tabState.peekBackTarget(hasDismissibleOverlay = showAssistantPicker)
                        ?: return@LaunchedEffect
                    val existing = predictiveSession
                    val active = if (existing != null && !existing.isSettling) {
                        existing
                    } else {
                        HomeTabPredictiveBackSession(
                            exitingView = tabState.currentView,
                            enteringView = target,
                            initialEdge = event.swipeEdge,
                            initialTouchY = event.touchY,
                        ).also { predictiveSession = it }
                    }
                    active.swipeEdge = event.swipeEdge
                    active.currentTouchY = event.touchY
                    active.dragProgress.snapTo(remapPredictiveBackProgress(event.progress))
                }
            }
            NavigationEventTransitionState.Idle -> {
                // Guaranteed safety unwind: if the OS cancels a gesture without invoking
                // onBackCancelled (e.g. HyperOS/MIUI gesture abort), never leave a shrunk card stuck.
                val active = predictiveSession
                if (active != null && !active.isSettling) {
                    active.isSettling = true
                    active.activeJob?.cancel()
                    active.activeJob = scope.launch {
                        active.dragProgress.animateTo(0f, ClaudeSpring1500)
                        if (predictiveSession === active) {
                            predictiveSession = null
                        }
                    }
                }
            }
        }
    }

    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = predictiveBackEnabled,
        onBackCancelled = {
            val active = predictiveSession
            if (active != null && !active.isSettling) {
                active.isSettling = true
                active.activeJob?.cancel()
                active.activeJob = scope.launch {
                    active.dragProgress.animateTo(0f, ClaudeSpring1500)
                    if (predictiveSession === active) {
                        predictiveSession = null
                    }
                }
            }
        },
        onBackCompleted = {
            val active = predictiveSession
            if (active != null && !active.isSettling) {
                active.isSettling = true
                active.activeJob?.cancel()
                active.activeJob = scope.launch {
                    coroutineScope {
                        launch {
                            active.dragProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(190, easing = ClaudeEmphasizedEasing),
                            )
                        }
                        launch {
                            active.commitProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(190, easing = ClaudeEmphasizedEasing),
                            )
                        }
                    }
                    if (predictiveSession === active) {
                        suppressNextTabTransition = true
                        tabState.popBack()
                        predictiveSession = null
                    }
                }
            } else {
                // Non-gesture back press (e.g. 3-button nav): clean 300ms Fade back.
                predictiveSession?.activeJob?.cancel()
                predictiveSession = null
                suppressNextTabTransition = false
                tabState.popBack()
            }
        },
    )

    // Bottom bar always stays strictly in sync with the active tab (never stopping on an unrelated
    // intermediate tab during predictive back).
    val animatedTabPosition by animateFloatAsState(
        targetValue = currentTab.ordinal.toFloat(),
        animationSpec = HomeMotion.litTabSpring,
        label = "lit tab",
    )

    val baseBottomPadding = HomeBottomFadeHeight + 14.dp
    val fabClearance = 70.dp

    @Composable
    fun renderLiveStatus(view: HomeTabViewState): String? = when {
        view.tab == HomeTab.Agent && activeIds.isNotEmpty() ->
            stringResource(R.string.home_status_running_count, activeIds.size)
        view.tab == HomeTab.Conversations && !view.assistants && generatingIds.isNotEmpty() ->
            stringResource(R.string.home_status_replying_count, generatingIds.size)
        else -> null
    }

    @Composable
    fun renderTabBody(view: HomeTabViewState) {
        val tabPadding = PaddingValues(
            top = 14.dp,
            bottom = if (view.tab.hasPrimaryFab()) {
                baseBottomPadding + fabClearance
            } else {
                baseBottomPadding
            },
        )
        saveableStateHolder.SaveableStateProvider(key = "home_tab_${view.tab.name}_${view.assistants}") {
            HomeTabBodyContent(
                view = view,
                padding = tabPadding,
                docsListState = docsListState,
                agentListState = agentListState,
                conversationListState = conversationListState,
                assistantGridState = assistantGridState,
                workflowListState = workflowListState,
                agents = agents,
                activeIds = activeIds,
                conversations = conversations,
                generatingIds = generatingIds,
                selectedId = selectedId,
                settings = settings,
                palette = palette,
                onNewAgent = newAgent,
                onOpenChat = { navigateToChatPage(navController, chatId = it.id) },
                onOpenDemoAgent = { demoId -> navController.navigate(Screen.Agent(demoId.toString())) },
                onStartAssistantChat = { assistant ->
                    navigateToChatPage(navController, assistantId = assistant.id)
                },
                onEditAssistant = { assistant ->
                    navController.navigate(Screen.AssistantDetail(id = assistant.id.toString()))
                },
                onTogglePinned = vm::togglePinned,
                onRegenerateTitle = vm::regenerateTitle,
                onDeleteConversation = vm::deleteConversation,
            )
        }
    }

    val activeSession = predictiveSession

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.shellBackdrop),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Upper viewport sits cleanly ABOVE the docked HomeBottomBar.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
            ) {
                // 1) Background layer: 100% full-bleed behind a smoothly clearing depth scrim.
                if (activeSession != null) {
                    val bgView = activeSession.enteringView
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawContent()
                                val frame = calculateClaudePredictiveBackFrame(
                                    dragProgress = activeSession.dragProgress.value,
                                    commitProgress = activeSession.commitProgress.value,
                                    swipeEdge = activeSession.swipeEdge,
                                    widthPx = size.width,
                                    heightPx = size.height,
                                    density = density,
                                    maxScrimAlpha = maxBackScrimAlpha,
                                    isRtl = isRtl,
                                )
                                if (frame.background.scrimAlpha > 0.001f) {
                                    drawRect(Color.Black.copy(alpha = frame.background.scrimAlpha))
                                }
                            },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(palette.shellBackdrop),
                        ) {
                            HomeTopBar(
                                tab = bgView.tab,
                                assistants = bgView.assistants,
                                scrolled = isViewScrolled(bgView),
                                settings = settings,
                                palette = palette,
                                liveStatusText = renderLiveStatus(bgView),
                                animateTransitions = false,
                                onProfile = {},
                                onSearch = {},
                                onToggleAssistants = {},
                                onManageAssistants = {},
                                onDocsSettings = {},
                                onAgentSettings = {},
                                onSettings = {},
                            )
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                shape = HomeSheetShape,
                                color = palette.contentSheet,
                                contentColor = palette.inkPrimary,
                            ) {
                                renderTabBody(bgView)
                            }
                        }
                    }
                }

                // 2) Foreground layer: 100% opaque finger-tracked card during predictive back,
                // staying in a permanent composition slot so lists never remount.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val session = predictiveSession
                            if (session != null) {
                                val fallbackCornerPx = CLAUDE_WIDE_BACK_CORNER_DP * density
                                val frame = calculateClaudePredictiveBackFrame(
                                    dragProgress = session.dragProgress.value,
                                    commitProgress = session.commitProgress.value,
                                    swipeEdge = session.swipeEdge,
                                    widthPx = size.width,
                                    heightPx = size.height,
                                    density = density,
                                    deltaTouchYPx = session.currentTouchY - session.startTouchY,
                                    cornerRadiusMaxPx = fallbackCornerPx,
                                    maxScrimAlpha = maxBackScrimAlpha,
                                    isRtl = isRtl,
                                )
                                val fg = frame.foreground
                                alpha = fg.alpha
                                scaleX = fg.scale
                                scaleY = fg.scale
                                translationX = fg.translationX
                                translationY = fg.translationY
                                val cornerShape = if (wide600) {
                                    if (fg.cornerRadiusPx > 0.5f) RoundedCornerShape(fg.cornerRadiusPx) else RectangleShape
                                } else {
                                    deviceCorners.toShape(fg.cornerProgress, fallbackCornerPx)
                                }
                                shape = cornerShape
                                clip = cornerShape !== RectangleShape
                                shadowElevation = if (clip) fg.shadowElevationPx else 0f
                            } else {
                                alpha = 1f
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                translationY = 0f
                                shape = RectangleShape
                                clip = false
                                shadowElevation = 0f
                            }
                        }
                        .background(palette.shellBackdrop),
                ) {
                    HomeTopBar(
                        tab = currentTab,
                        assistants = currentView.assistants,
                        scrolled = isViewScrolled(currentView),
                        settings = settings,
                        palette = palette,
                        liveStatusText = renderLiveStatus(currentView),
                        animateTransitions = !suppressNextTabTransition,
                        onProfile = { navController.navigate(Screen.Profile) },
                        onSearch = { navController.navigate(Screen.MessageSearch) },
                        onToggleAssistants = { tabState.toggleAssistants() },
                        onManageAssistants = { navController.navigate(Screen.Assistant) },
                        onDocsSettings = { navController.navigate(Screen.ExamDocsSettings) },
                        onAgentSettings = { navController.navigate(Screen.AgentSetting) },
                        onSettings = { navController.navigate(Screen.Setting) },
                    )

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        shape = HomeSheetShape,
                        color = palette.contentSheet,
                        contentColor = palette.inkPrimary,
                    ) {
                        // Claude Android v2 verified tab transition (`f88.l.Fade`, REPORT-v2 §3.4/§3.6):
                        // 300ms pure cross-fade (`CubicBezier(0.4, 0, 0.2, 1)`), zero scale, zero shift.
                        AnimatedContent(
                            targetState = currentView,
                            transitionSpec = {
                                if (suppressNextTabTransition) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    fadeIn(
                                        tween(CLAUDE_TAB_FADE_DURATION_MS, easing = ClaudeFadeEasing),
                                    ) togetherWith fadeOut(
                                        tween(CLAUDE_TAB_FADE_DURATION_MS, easing = ClaudeFadeEasing),
                                    )
                                }
                            },
                            label = "home_tab_claude_fade",
                            modifier = Modifier.fillMaxSize(),
                        ) { view ->
                            renderTabBody(view)
                        }
                    }
                }

                // Soft bottom scroll fade at rest so scrolling lists dissolve smoothly above HomeBottomBar.
                if (activeSession == null) {
                    Spacer(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(HomeBottomFadeHeight)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, palette.bottomBar),
                                ),
                            ),
                    )
                }
            }

            // 3) Docked HomeBottomBar: always matches currentTab with zero mid-drag desync.
            HomeBottomBar(
                selectedTab = currentTab,
                indicatorPositionProvider = { animatedTabPosition },
                showTopDivider = activeCanScrollForward,
                generatingCount = generatingIds.size,
                activeCount = activeIds.size,
                palette = palette,
                onSelect = { target ->
                    predictiveSession?.activeJob?.cancel()
                    predictiveSession = null
                    suppressNextTabTransition = false
                    val result = tabState.selectTab(target)
                    if (result.closedOverlays && showAssistantPicker) {
                        showAssistantPicker = false
                    }
                    if (result.showList) {
                        scope.launch {
                            when (target) {
                                HomeTab.Documents -> docsListState.animateScrollToItem(0)
                                HomeTab.Agent -> agentListState.animateScrollToItem(0)
                                HomeTab.Conversations -> if (tabState.assistants) {
                                    assistantGridState.animateScrollToItem(0)
                                } else {
                                    conversationListState.animateScrollToItem(0)
                                }
                                HomeTab.Workflow -> workflowListState.animateScrollToItem(0)
                            }
                        }
                    }
                },
            )
        }

        // 4) Single unclipped FAB overlay floating above the bottom bar seam.
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(bottom = (HomeBottomBarHeight + 14.dp - HomeFabShadowPadding).coerceAtLeast(0.dp)),
        ) {
            HomeActionPillFab(
                tab = currentTab,
                palette = palette,
                onNewChat = newChat,
                onNewAgent = newAgent,
            )
        }
    }

    if (showAssistantPicker) {
        NewChatAssistantSheet(
            settings = settings,
            onSelect = { assistant ->
                showAssistantPicker = false
                navigateToChatPage(navController, assistantId = assistant.id)
            },
            onDismiss = { showAssistantPicker = false },
        )
    }
}

@Composable
private fun HomeTabBodyContent(
    view: HomeTabViewState,
    padding: PaddingValues,
    docsListState: LazyListState,
    agentListState: LazyListState,
    conversationListState: LazyListState,
    assistantGridState: LazyGridState,
    workflowListState: LazyListState,
    agents: AgentRepository,
    activeIds: Set<Uuid>,
    conversations: LazyPagingItems<ConversationListItem>,
    generatingIds: Set<Uuid>,
    selectedId: String?,
    settings: Settings,
    palette: HomePalette,
    onNewAgent: () -> Unit,
    onOpenChat: (me.rerere.rikkahub.data.model.Conversation) -> Unit,
    onOpenDemoAgent: (Uuid) -> Unit,
    onStartAssistantChat: (me.rerere.rikkahub.data.model.Assistant) -> Unit,
    onEditAssistant: (me.rerere.rikkahub.data.model.Assistant) -> Unit,
    onTogglePinned: (me.rerere.rikkahub.data.model.Conversation) -> Unit,
    onRegenerateTitle: (me.rerere.rikkahub.data.model.Conversation) -> Unit,
    onDeleteConversation: (me.rerere.rikkahub.data.model.Conversation) -> Unit,
) {
    when (view.tab) {
        HomeTab.Documents -> DocumentsTab(
            padding = padding,
            listState = docsListState,
            palette = palette,
        )

        HomeTab.Agent -> AgentTab(
            padding = padding,
            listState = agentListState,
            repository = agents,
            activeIds = activeIds,
            palette = palette,
            onNewTask = onNewAgent,
        )

        HomeTab.Conversations -> if (!view.assistants) {
            ConversationsTab(
                conversations = conversations,
                generatingIds = generatingIds,
                selectedId = selectedId,
                settings = settings,
                listState = conversationListState,
                contentPadding = padding,
                palette = palette,
                onClick = onOpenChat,
                onOpenDemoAgent = onOpenDemoAgent,
                onTogglePinned = onTogglePinned,
                onRegenerateTitle = onRegenerateTitle,
                onDelete = onDeleteConversation,
            )
        } else {
            AssistantsTab(
                settings = settings,
                gridState = assistantGridState,
                contentPadding = padding,
                palette = palette,
                onStartChat = onStartAssistantChat,
                onEdit = onEditAssistant,
            )
        }

        HomeTab.Workflow -> WorkflowTab(
            padding = padding,
            listState = workflowListState,
            palette = palette,
        )
    }
}
