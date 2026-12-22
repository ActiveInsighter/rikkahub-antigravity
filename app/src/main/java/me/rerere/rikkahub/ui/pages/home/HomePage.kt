package me.rerere.rikkahub.ui.pages.home

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.ui.components.nav.ClaudeEmphasizedEasing
import me.rerere.rikkahub.ui.components.nav.ClaudePredictiveBackEasing
import me.rerere.rikkahub.ui.components.nav.calculateClaudePredictiveBackFrame
import me.rerere.rikkahub.ui.components.nav.rememberDeviceCornerRadiusPx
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
}

@Composable
fun HomePage(vm: HomeVM = koinViewModel()) {
    val navController = LocalNavController.current
    val settings = LocalSettings.current
    val palette = rememberHomePalette()
    val darkMode = LocalDarkMode.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val cornerRadiusMaxPx = rememberDeviceCornerRadiusPx()
    val maxBackScrimAlpha = if (darkMode) 0.40f else 0.22f
    val scope = rememberCoroutineScope()
    val saveableStateHolder = rememberSaveableStateHolder()

    val tabState = rememberHomeTabHistoryState()
    val currentTab = tabState.currentTab
    val currentView = tabState.currentView
    var showAssistantPicker by rememberSaveable { mutableStateOf(false) }

    // Live predictive-back session for walking back through tab MRU history (and Assistants -> Chats).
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
    // 会话不按助手区分，新建前先选助手；只有一个助手时不用选
    val newChat: () -> Unit = {
        val only = settings.assistants.singleOrNull()
        if (only != null) {
            navigateToChatPage(navController, assistantId = only.id)
        } else {
            showAssistantPicker = true
        }
    }

    val backTarget = tabState.peekBackTarget()
    val predictiveBackEnabled = backTarget != null &&
        !showAssistantPicker &&
        navController.currentChat == null

    val backEventState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    val backTransitionState = backEventState.transitionState

    LaunchedEffect(backTransitionState, predictiveBackEnabled) {
        if (!predictiveBackEnabled) return@LaunchedEffect
        if (backTransitionState is NavigationEventTransitionState.InProgress &&
            backTransitionState.direction == NavigationEventTransitionState.TRANSITIONING_BACK
        ) {
            val event = backTransitionState.latestEvent
            val target = tabState.peekBackTarget() ?: return@LaunchedEffect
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
            active.dragProgress.snapTo(ClaudePredictiveBackEasing.transform(event.progress.coerceIn(0f, 1f)))
        }
    }

    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = predictiveBackEnabled,
        onBackCancelled = {
            val active = predictiveSession
            if (active != null && !active.isSettling) {
                active.isSettling = true
                scope.launch {
                    active.dragProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 480f),
                    )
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
                scope.launch {
                    coroutineScope {
                        launch {
                            active.dragProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(220, easing = ClaudeEmphasizedEasing),
                            )
                        }
                        launch {
                            active.commitProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(220, easing = ClaudeEmphasizedEasing),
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
                // Non-gesture back press (e.g. 3-button nav): clean cross-dissolve back.
                predictiveSession = null
                suppressNextTabTransition = false
                tabState.popBack()
            }
        },
    )

    val animatedTabPosition by animateFloatAsState(
        targetValue = currentTab.ordinal.toFloat(),
        animationSpec = HomeMotion.pillGlideSpring,
        label = "home_bottom_bar_pill_position",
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
            // Upper viewport sits cleanly ABOVE the docked HomeBottomBar so shrinking predictive
            // back cards round all four corners cleanly without ever slicing behind the tab bar.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
            ) {
                // 1) Background layer: mounted only during active tab predictive back, rendered
                // full-bleed behind a smoothly clearing depth scrim (no duplicate FAB).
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
                                    deltaTouchYPx = 0f,
                                    cornerRadiusMaxPx = cornerRadiusMaxPx,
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

                // 2) Foreground layer: stays permanently in the same composition slot so starting a
                // predictive-back swipe never remounts or resets the active tab's list.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val session = predictiveSession
                            if (session != null) {
                                val frame = calculateClaudePredictiveBackFrame(
                                    dragProgress = session.dragProgress.value,
                                    commitProgress = session.commitProgress.value,
                                    swipeEdge = session.swipeEdge,
                                    widthPx = size.width,
                                    heightPx = size.height,
                                    density = density,
                                    deltaTouchYPx = session.currentTouchY - session.startTouchY,
                                    cornerRadiusMaxPx = cornerRadiusMaxPx,
                                    maxScrimAlpha = maxBackScrimAlpha,
                                    isRtl = isRtl,
                                )
                                val fg = frame.foreground
                                alpha = fg.alpha
                                scaleX = fg.scale
                                scaleY = fg.scale
                                translationX = fg.translationX
                                translationY = fg.translationY
                                if (fg.cornerRadiusPx > 0.5f) {
                                    shape = RoundedCornerShape(fg.cornerRadiusPx)
                                    clip = true
                                    shadowElevation = fg.shadowElevationPx
                                } else {
                                    shape = RectangleShape
                                    clip = false
                                    shadowElevation = 0f
                                }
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
                        AnimatedContent(
                            targetState = currentView,
                            transitionSpec = {
                                if (suppressNextTabTransition) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    // Overlapping cross-dissolve prevents any blank-white flash
                                    // while the incoming tab enters smoothly.
                                    (fadeIn(tween(180, easing = ClaudeEmphasizedEasing)) +
                                        scaleIn(
                                            initialScale = 0.99f,
                                            animationSpec = tween(200, easing = ClaudeEmphasizedEasing),
                                        )) togetherWith
                                        fadeOut(tween(170, delayMillis = 30, easing = ClaudeEmphasizedEasing))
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

            // 3) Single docked bottom bar with pill indicator gliding in lockstep with taps and
            // predictive-back progress.
            val displayedTab = if (activeSession != null && activeSession.commitProgress.value > 0.5f) {
                activeSession.enteringView.tab
            } else {
                currentTab
            }

            HomeBottomBar(
                selectedTab = displayedTab,
                indicatorPositionProvider = {
                    val session = predictiveSession
                    if (session != null) {
                        val p = session.dragProgress.value
                        val t = session.commitProgress.value
                        val blend = lerp(p * 0.45f, 1f, t)
                        lerp(
                            session.exitingView.tab.ordinal.toFloat(),
                            session.enteringView.tab.ordinal.toFloat(),
                            blend,
                        )
                    } else {
                        animatedTabPosition
                    }
                },
                showTopDivider = activeCanScrollForward || activeSession != null,
                generatingCount = generatingIds.size,
                activeCount = activeIds.size,
                palette = palette,
                onSelect = { target ->
                    predictiveSession = null
                    suppressNextTabTransition = false
                    val changed = tabState.selectTab(target)
                    if (!changed) {
                        if (target == HomeTab.Conversations && tabState.assistants) {
                            tabState.setAssistantsVisible(false)
                        } else {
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
                    }
                },
            )
        }

        // 4) Single unclipped FAB overlay floating above the bottom bar seam so its diffused
        // downward dropShadow is never clipped, synchronized cleanly with predictive back.
        val fabTargetTab = when {
            activeSession == null -> currentTab
            activeSession.exitingView.tab.hasPrimaryFab() && activeSession.enteringView.tab.hasPrimaryFab() ->
                if (activeSession.commitProgress.value > 0.5f) {
                    activeSession.enteringView.tab
                } else {
                    activeSession.exitingView.tab
                }
            activeSession.exitingView.tab.hasPrimaryFab() -> activeSession.exitingView.tab
            activeSession.enteringView.tab.hasPrimaryFab() -> activeSession.enteringView.tab
            else -> currentTab
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(bottom = (HomeBottomBarHeight + 14.dp - HomeFabShadowPadding).coerceAtLeast(0.dp))
                .graphicsLayer {
                    val session = predictiveSession
                    if (session != null) {
                        val p = session.dragProgress.value
                        val t = session.commitProgress.value
                        val exitHasFab = session.exitingView.tab.hasPrimaryFab()
                        val enterHasFab = session.enteringView.tab.hasPrimaryFab()
                        when {
                            exitHasFab && enterHasFab -> {
                                alpha = 1f
                                scaleX = lerp(1f, 0.96f, p * (1f - t))
                                scaleY = scaleX
                            }
                            exitHasFab -> {
                                alpha = (1f - p * 0.35f) * (1f - t)
                                scaleX = lerp(1f, 0.90f, p.coerceAtLeast(t))
                                scaleY = scaleX
                            }
                            enterHasFab -> {
                                alpha = lerp(p * 0.45f, 1f, t)
                                scaleX = lerp(0.92f, 1f, lerp(p * 0.45f, 1f, t))
                                scaleY = scaleX
                            }
                            else -> {
                                alpha = 1f
                                scaleX = 1f
                                scaleY = 1f
                            }
                        }
                    } else {
                        alpha = 1f
                        scaleX = 1f
                        scaleY = 1f
                    }
                    clip = false
                },
        ) {
            HomeActionPillFab(
                tab = fabTargetTab,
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
