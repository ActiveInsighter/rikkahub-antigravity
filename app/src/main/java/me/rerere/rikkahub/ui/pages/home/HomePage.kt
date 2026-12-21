package me.rerere.rikkahub.ui.pages.home

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.drawWithContent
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
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
}

private fun mapBackEdge(edge: Int): Int = when (edge) {
    BackEventCompat.EDGE_LEFT -> NavigationEvent.EDGE_LEFT
    BackEventCompat.EDGE_RIGHT -> NavigationEvent.EDGE_RIGHT
    else -> NavigationEvent.EDGE_NONE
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
    val maxBackScrimAlpha = if (darkMode) 0.42f else 0.25f
    val scope = rememberCoroutineScope()
    val saveableStateHolder = rememberSaveableStateHolder()

    val tabState = rememberHomeTabHistoryState()
    val currentTab = tabState.currentTab
    val currentView = tabState.currentView
    var showAssistantPicker by rememberSaveable { mutableStateOf(false) }

    // Live predictive-back session for walking back through tab MRU history (and Assistants -> Chats).
    var predictiveSession by remember { mutableStateOf<HomeTabPredictiveBackSession?>(null) }
    var suppressNextTabFade by remember { mutableStateOf(false) }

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

    PredictiveBackHandler(enabled = predictiveBackEnabled) { backEvents ->
        var session: HomeTabPredictiveBackSession? = null
        try {
            backEvents.collect { event ->
                val edge = mapBackEdge(event.swipeEdge)
                val target = tabState.peekBackTarget() ?: return@collect
                val active = session ?: HomeTabPredictiveBackSession(
                    exitingView = tabState.currentView,
                    enteringView = target,
                    initialEdge = edge,
                    initialTouchY = event.touchY,
                ).also {
                    session = it
                    predictiveSession = it
                }
                active.swipeEdge = edge
                active.currentTouchY = event.touchY
                active.dragProgress.snapTo(ClaudePredictiveBackEasing.transform(event.progress))
            }

            val finishedSession = session
            if (finishedSession != null) {
                coroutineScope {
                    launch {
                        finishedSession.dragProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(230, easing = ClaudeEmphasizedEasing),
                        )
                    }
                    launch {
                        finishedSession.commitProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(230, easing = ClaudeEmphasizedEasing),
                        )
                    }
                }
                suppressNextTabFade = true
                tabState.popBack()
                predictiveSession = null
            } else {
                // Non-gesture back press (e.g., 3-button nav): crisp Claude fade back to previous tab.
                tabState.popBack()
            }
        } catch (cancel: CancellationException) {
            val active = session
            if (active != null) {
                withContext(NonCancellable) {
                    active.dragProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 480f),
                    )
                    if (predictiveSession === active) {
                        predictiveSession = null
                    }
                }
            }
            throw cancel
        }
    }

    val animatedTabPosition by animateFloatAsState(
        targetValue = currentTab.ordinal.toFloat(),
        animationSpec = HomeMotion.pillGlideSpring,
        label = "home_bottom_bar_pill_position",
    )

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val baseBottomPadding = navBarBottom + HomeBottomBarHeight + HomeBottomFadeHeight + 14.dp
    val fabClearance = 68.dp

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
            bottom = if (view.tab == HomeTab.Conversations || view.tab == HomeTab.Agent) {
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.shellBackdrop),
    ) {
        // 1) Background layer: mounted only during active tab predictive-back to reveal the
        // previous visited tab dimmed on the left underneath the shrinking foreground card.
        val activeSession = predictiveSession
        if (activeSession != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val frame = calculateClaudePredictiveBackFrame(
                            dragProgress = activeSession.dragProgress.value,
                            commitProgress = activeSession.commitProgress.value,
                            swipeEdge = activeSession.swipeEdge,
                            widthPx = size.width,
                            heightPx = size.height,
                            density = density,
                            deltaTouchYPx = activeSession.currentTouchY - activeSession.startTouchY,
                            cornerRadiusMaxPx = cornerRadiusMaxPx,
                            maxScrimAlpha = maxBackScrimAlpha,
                            isRtl = isRtl,
                        )
                        val bg = frame.background
                        alpha = bg.alpha
                        scaleX = bg.scale
                        scaleY = bg.scale
                        translationX = bg.translationX
                        translationY = bg.translationY
                    }
                    .drawWithContent {
                        drawContent()
                        val frame = calculateClaudePredictiveBackFrame(
                            dragProgress = activeSession.dragProgress.value,
                            commitProgress = activeSession.commitProgress.value,
                            swipeEdge = activeSession.swipeEdge,
                            widthPx = size.width,
                            heightPx = size.height,
                            density = density,
                            deltaTouchYPx = activeSession.currentTouchY - activeSession.startTouchY,
                            cornerRadiusMaxPx = cornerRadiusMaxPx,
                            maxScrimAlpha = maxBackScrimAlpha,
                            isRtl = isRtl,
                        )
                        if (frame.background.scrimAlpha > 0.001f) {
                            drawRect(Color.Black.copy(alpha = frame.background.scrimAlpha))
                        }
                    },
            ) {
                val bgView = activeSession.enteringView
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
                        Box(modifier = Modifier.fillMaxSize()) {
                            renderTabBody(bgView)
                            HomeActionPillFab(
                                tab = bgView.tab,
                                palette = palette,
                                onNewChat = newChat,
                                onNewAgent = newAgent,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .navigationBarsPadding()
                                    .padding(bottom = (HomeBottomBarHeight + 14.dp - HomeFabShadowPadding).coerceAtLeast(0.dp)),
                            )
                        }
                    }
                }
            }
        }

        // 2) Foreground layer: stays permanently in the same composition slot so starting a
        // predictive-back swipe never remounts or recomposes the active tab's list.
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
                        if (suppressNextTabFade) {
                            suppressNextTabFade = false
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (fadeIn(tween(210, easing = ClaudeEmphasizedEasing)) +
                                scaleIn(
                                    initialScale = 0.985f,
                                    animationSpec = tween(220, easing = ClaudeEmphasizedEasing),
                                )) togetherWith
                                fadeOut(tween(130, easing = ClaudeEmphasizedEasing))
                        }
                    },
                    label = "home_tab_claude_fade",
                    modifier = Modifier.fillMaxSize(),
                ) { view ->
                    renderTabBody(view)
                }
            }
        }

        // 3) Single anchored bottom bar (never duplicated during tab predictive back), with its
        // pill indicator gliding live in lockstep with both taps and predictive-back progress.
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
            showTopDivider = activeCanScrollForward && activeSession == null,
            generatingCount = generatingIds.size,
            activeCount = activeIds.size,
            palette = palette,
            onSelect = { target ->
                predictiveSession = null
                suppressNextTabFade = false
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
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // 4) FAB overlay drawn above HomeBottomBar so its diffused downward dropShadow is never
        // masked at rest, while mirroring the full-screen foreground card transform during drag.
        Box(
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
                        clip = false
                    } else {
                        alpha = 1f
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        clip = false
                    }
                },
        ) {
            HomeActionPillFab(
                tab = currentTab,
                palette = palette,
                onNewChat = newChat,
                onNewAgent = newAgent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(bottom = (HomeBottomBarHeight + 14.dp - HomeFabShadowPadding).coerceAtLeast(0.dp)),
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
