package me.rerere.rikkahub.ui.pages.home

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.utils.navigateToChatPage
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlin.math.abs
import kotlin.uuid.Uuid

internal enum class HomeTab(@StringRes val labelRes: Int) {
    Documents(R.string.home_documents),
    Agent(R.string.home_agent),
    Conversations(R.string.home_page_tab_conversations),
    Workflow(R.string.home_workflow),
}

private val HomeSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@Composable
fun HomePage(vm: HomeVM = koinViewModel()) {
    val navController = LocalNavController.current
    val settings = LocalSettings.current
    val palette = rememberHomePalette()
    val scope = rememberCoroutineScope()

    val pagerState = rememberPagerState(
        initialPage = HomeTab.Conversations.ordinal,
        pageCount = { HomeTab.entries.size },
    )
    val currentTab by remember {
        derivedStateOf { HomeTab.entries[pagerState.targetPage] }
    }

    var assistants by rememberSaveable { mutableStateOf(false) }
    var showAssistantPicker by rememberSaveable { mutableStateOf(false) }

    // Track strictly-intermediate pages during multi-tab jumps so they whisper softly past
    // without snapping or flashing while the pill glides smoothly across slots.
    var jumpIntermediateRange by remember { mutableStateOf<IntRange?>(null) }
    var activeJumpJob by remember { mutableStateOf<Job?>(null) }

    val agents = koinInject<AgentRepository>()
    val activeIds by remember(agents) {
        agents.observeActiveConversationIds()
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val generatingIds by vm.generatingIds.collectAsStateWithLifecycle()
    // Hoist paging collection above the pager so switching tabs never re-subscribes or flickers.
    val conversations = vm.conversations.collectAsLazyPagingItems()

    // 宽屏并排时高亮右侧正在显示的会话
    val selectedId = if (isHomeTwoPane()) navController.currentChat?.id else null

    val docsListState = rememberLazyListState()
    val agentListState = rememberLazyListState()
    val conversationListState = rememberLazyListState()
    val assistantGridState = rememberLazyGridState()
    val workflowListState = rememberLazyListState()

    val activeScrolled by remember {
        derivedStateOf {
            when (currentTab) {
                HomeTab.Documents -> docsListState.canScrollBackward
                HomeTab.Agent -> agentListState.canScrollBackward
                HomeTab.Conversations -> if (assistants) {
                    assistantGridState.canScrollBackward
                } else {
                    conversationListState.canScrollBackward
                }
                HomeTab.Workflow -> workflowListState.canScrollBackward
            }
        }
    }
    val activeCanScrollForward by remember {
        derivedStateOf {
            when (currentTab) {
                HomeTab.Documents -> docsListState.canScrollForward
                HomeTab.Agent -> agentListState.canScrollForward
                HomeTab.Conversations -> if (assistants) {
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

    BackHandler(
        enabled = currentTab == HomeTab.Conversations &&
            assistants &&
            !showAssistantPicker &&
            navController.currentChat == null,
    ) {
        assistants = false
    }

    val liveStatusText = when {
        currentTab == HomeTab.Agent && activeIds.isNotEmpty() ->
            stringResource(R.string.home_status_running_count, activeIds.size)
        currentTab == HomeTab.Conversations && !assistants && generatingIds.isNotEmpty() ->
            stringResource(R.string.home_status_replying_count, generatingIds.size)
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.shellBackdrop),
    ) {
        HomeTopBar(
            tab = currentTab,
            assistants = assistants,
            scrolled = activeScrolled,
            settings = settings,
            palette = palette,
            liveStatusText = liveStatusText,
            onProfile = { navController.navigate(Screen.Profile) },
            onSearch = { navController.navigate(Screen.MessageSearch) },
            onToggleAssistants = { assistants = !assistants },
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
            Box(modifier = Modifier.fillMaxSize()) {
                val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val baseBottomPadding = navBarBottom + HomeBottomBarHeight + HomeBottomFadeHeight + 14.dp
                val fabClearance = 68.dp

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val pageTab = HomeTab.entries[page]
                    val tabPadding = PaddingValues(
                        top = 14.dp,
                        bottom = if (pageTab == HomeTab.Conversations || pageTab == HomeTab.Agent) {
                            baseBottomPadding + fabClearance
                        } else {
                            baseBottomPadding
                        },
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                val isIntermediate = jumpIntermediateRange?.contains(page) == true
                                val transform = pageTransitionValues(
                                    pageOffset = offset,
                                    attenuateAsIntermediate = isIntermediate,
                                )
                                scaleX = transform.scale
                                scaleY = transform.scale
                                alpha = transform.alpha
                                translationX = transform.parallaxFraction * 12.dp.toPx()
                            },
                    ) {
                        when (pageTab) {
                            HomeTab.Documents -> DocumentsTab(
                                padding = tabPadding,
                                listState = docsListState,
                                palette = palette,
                            )

                            HomeTab.Agent -> AgentTab(
                                padding = tabPadding,
                                listState = agentListState,
                                repository = agents,
                                activeIds = activeIds,
                                palette = palette,
                                onNewTask = newAgent,
                            )

                            HomeTab.Conversations -> AnimatedContent(
                                targetState = assistants,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.97f, animationSpec = tween(200)))
                                        .togetherWith(fadeOut(tween(130)))
                                },
                                label = "home_conversations_subview",
                            ) { showingAssistants ->
                                if (!showingAssistants) {
                                    ConversationsTab(
                                        conversations = conversations,
                                        generatingIds = generatingIds,
                                        selectedId = selectedId,
                                        settings = settings,
                                        listState = conversationListState,
                                        contentPadding = tabPadding,
                                        palette = palette,
                                        onClick = { navigateToChatPage(navController, chatId = it.id) },
                                        onOpenDemoAgent = { demoId ->
                                            navController.navigate(Screen.Agent(demoId.toString()))
                                        },
                                        onTogglePinned = vm::togglePinned,
                                        onRegenerateTitle = vm::regenerateTitle,
                                        onDelete = vm::deleteConversation,
                                    )
                                } else {
                                    AssistantsTab(
                                        settings = settings,
                                        gridState = assistantGridState,
                                        contentPadding = tabPadding,
                                        palette = palette,
                                        onStartChat = { assistant ->
                                            navigateToChatPage(navController, assistantId = assistant.id)
                                        },
                                        onEdit = { assistant ->
                                            navController.navigate(Screen.AssistantDetail(id = assistant.id.toString()))
                                        },
                                    )
                                }
                            }

                            HomeTab.Workflow -> WorkflowTab(
                                padding = tabPadding,
                                listState = workflowListState,
                                palette = palette,
                            )
                        }
                    }
                }

                HomeBottomBar(
                    selectedTab = currentTab,
                    indicatorPositionProvider = {
                        (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                            .coerceIn(0f, (HomeTab.entries.size - 1).toFloat())
                    },
                    showTopDivider = activeCanScrollForward,
                    generatingCount = generatingIds.size,
                    activeCount = activeIds.size,
                    palette = palette,
                    onSelect = { target ->
                        if (target == currentTab && activeJumpJob?.isActive != true) {
                            if (target == HomeTab.Conversations && assistants) {
                                assistants = false
                            } else {
                                scope.launch {
                                    when (target) {
                                        HomeTab.Documents -> docsListState.animateScrollToItem(0)
                                        HomeTab.Agent -> agentListState.animateScrollToItem(0)
                                        HomeTab.Conversations -> if (assistants) {
                                            assistantGridState.animateScrollToItem(0)
                                        } else {
                                            conversationListState.animateScrollToItem(0)
                                        }
                                        HomeTab.Workflow -> workflowListState.animateScrollToItem(0)
                                    }
                                }
                            }
                        } else {
                            val start = pagerState.currentPage
                            val end = target.ordinal
                            val distance = abs(end - start)
                            activeJumpJob?.cancel()
                            activeJumpJob = scope.launch {
                                jumpIntermediateRange = if (distance > 1) {
                                    (minOf(start, end) + 1) until maxOf(start, end)
                                } else {
                                    null
                                }
                                try {
                                    pagerState.animateScrollToPage(
                                        page = end,
                                        animationSpec = HomeMotion.pagerSpring(distance),
                                    )
                                } finally {
                                    jumpIntermediateRange = null
                                }
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                // Draw FAB above HomeBottomBar so its diffused downward shadow never gets masked by
                // the bottom bar's top fade gradient.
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
