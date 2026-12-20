package me.rerere.rikkahub.ui.pages.chat

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getAssistantById
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.withConversation
import me.rerere.rikkahub.service.ChatError
import me.rerere.rikkahub.ui.components.message.ChatMessage
import me.rerere.rikkahub.ui.components.message.ChatMessageAssistantAvatar
import me.rerere.rikkahub.ui.components.message.ChatMessageBubble
import me.rerere.rikkahub.ui.components.message.ChatMessageCitations
import me.rerere.rikkahub.ui.components.message.ChatMessageFooter
import me.rerere.rikkahub.ui.components.message.ChatMessageMediaPart
import me.rerere.rikkahub.ui.components.message.ChatMessageThinkingBlock
import me.rerere.rikkahub.ui.components.message.CollapsibleTranslationText
import me.rerere.rikkahub.ui.components.message.DecisionResultCard
import me.rerere.rikkahub.ui.components.message.openMessageCitation
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.richtext.RichMarkdownRenderer
import me.rerere.rikkahub.ui.components.richtext.SelectableContent
import me.rerere.rikkahub.ui.components.richtext.rememberRichMarkdownRenderer
import me.rerere.rikkahub.ui.components.ui.ErrorCardsDisplay
import me.rerere.rikkahub.ui.context.LocalWorkspaceId
import me.rerere.rikkahub.ui.hooks.ImeLazyListAutoScroller
import me.rerere.rikkahub.ui.theme.ChatFontProvider
import me.rerere.rikkahub.ui.theme.LocalChatFontFamily
import me.rerere.rikkahub.ui.theme.rememberChatFontFamily
import me.rerere.rikkahub.utils.plus
import me.rerere.ui.charts.ChartCard
import me.rerere.ui.charts.ChartSpec
import me.rerere.ui.components.ListSelectableItem
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

private const val TAG = "ChatList"
private const val LoadingIndicatorKey = "LoadingIndicator"
private const val ScrollBottomKey = "ScrollBottomKey"

@Composable
fun ChatList(
    innerPadding: PaddingValues,
    conversation: Conversation,
    state: LazyListState,
    previewListState: LazyListState,
    selectionState: ChatSelectionState,
    scrollAnchor: ChatScrollAnchorState,
    loading: Boolean,
    compressing: Boolean = false,
    processingStatus: String? = null,
    processingStatusState: State<String?>? = null,
    previewMode: Boolean,
    onPreviewModeChange: (Boolean) -> Unit,
    settings: Settings,
    hazeState: HazeState,
    errors: List<ChatError> = emptyList(),
    onDismissError: (Uuid) -> Unit = {},
    onClearAllErrors: () -> Unit = {},
    onRegenerate: (UIMessage) -> Unit = {},
    onEdit: (UIMessage) -> Unit = {},
    onForkMessage: (UIMessage) -> Unit = {},
    onDelete: (UIMessage) -> Unit = {},
    onUpdateMessage: (MessageNode) -> Unit = {},
    onClickSuggestion: (String) -> Unit = {},
    onTranslate: ((UIMessage, java.util.Locale) -> Unit)? = null,
    onClearTranslation: (UIMessage) -> Unit = {},
    onJumpToMessage: (Int) -> Unit = {},
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
    onToggleFavorite: ((MessageNode) -> Unit)? = null,
    onConversationSystemPromptChange: ((String?) -> Unit)? = null,
    onProcessingStatusClick: (() -> Unit)? = null,
    onOpenAgentInsights: ((UIMessage) -> Unit)? = null,
    onOpenServerTool: ((UIMessage, UIMessagePart.ServerTool) -> Unit)? = null,
    initialScrollNodeId: Uuid? = null,
    isInitialScrollDone: () -> Boolean = { true },
    onInitialScrollDone: (() -> Unit)? = null,
) {
    val previewProgress = rememberPreviewSwipeProgress(previewMode)
    val scope = rememberCoroutineScope()
    val currentPreviewMode by rememberUpdatedState(previewMode)
    val currentOnPreviewModeChange by rememberUpdatedState(onPreviewModeChange)
    val currentConversation by rememberUpdatedState(conversation)
    val swipeToConversationMap by rememberUpdatedState(settings.displaySetting.swipeToConversationMap)
    val layoutDirection = LocalLayoutDirection.current
    val layoutDirectionSign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
    // 概览页只在露出来的时候组合，平时不占资源
    val showPreview by remember { derivedStateOf { previewProgress.value > 0f } }
    val showNormal by remember { derivedStateOf { previewProgress.value < 1f } }

    val assistant = remember(
        settings.assistants,
        conversation.assistantId,
        conversation.config,
        conversation.modeInjectionIds,
        conversation.lorebookIds,
    ) {
        // 工作区等配置在会话开始后以会话上固定的为准
        settings.getAssistantById(conversation.assistantId)?.withConversation(conversation)
    }

    val streamingParser = remember(conversation.id) { ActiveStreamingMarkdownParser() }
    val chatListLayout = remember(
        conversation.messageNodes,
        assistant,
        settings.displaySetting.showAssistantBubble,
        settings.displaySetting.splitAssistantBubbleByParagraph,
        settings.displaySetting.showModelIcon,
        settings.displaySetting.showModelName,
        loading,
        compressing,
        streamingParser,
    ) {
        buildChatListLayout(
            nodes = conversation.messageNodes,
            assistant = assistant,
            displaySetting = settings.displaySetting,
            loading = loading,
            compressing = compressing,
            streamingParser = streamingParser,
        )
    }

    var didInitialScroll by remember(conversation.id) { mutableStateOf(isInitialScrollDone()) }
    LaunchedEffect(conversation.id, initialScrollNodeId, chatListLayout.entries.size) {
        if (!didInitialScroll && !isInitialScrollDone() && chatListLayout.entries.isNotEmpty()) {
            if (initialScrollNodeId != null) {
                val targetIndex = chatListLayout.startIndexOfNodeId(initialScrollNodeId)
                if (targetIndex >= 0) {
                    state.scrollToItem(targetIndex)
                }
            } else {
                // 精准跳到末尾的 ScrollBottomKey，避免按节点数估算落点不准
                state.requestScrollToItem(chatListLayout.entries.size + 5)
            }
            didInitialScroll = true
            onInitialScrollDone?.invoke()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .previewSwipeGesture(
                progress = previewProgress,
                scope = scope,
                layoutDirection = layoutDirection,
                // 关掉左滑进入后，从菜单打开的对话地图仍然可以右滑返回
                canEnterPreview = { swipeToConversationMap && currentConversation.messageNodes.isNotEmpty() },
                isPreviewMode = { currentPreviewMode },
                onPreviewModeChange = { currentOnPreviewModeChange(it) },
            ),
    ) {
        // 两页像翻页一样整体平移：聊天页向左滑出，概览页从右侧跟进
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = previewProgress.value
                    translationX = -p * size.width * layoutDirectionSign
                    alpha = if (showNormal) 1f - p * 0.4f else 0f
                },
        ) {
            ChatListNormal(
                innerPadding = innerPadding,
                conversation = conversation,
                assistant = assistant,
                chatListLayout = chatListLayout,
                state = state,
                scrollAnchor = scrollAnchor,
                loading = loading,
                compressing = compressing,
                processingStatus = processingStatus,
                processingStatusState = processingStatusState,
                settings = settings,
                hazeState = hazeState,
                errors = errors,
                onDismissError = onDismissError,
                onClearAllErrors = onClearAllErrors,
                onRegenerate = onRegenerate,
                onEdit = onEdit,
                onForkMessage = onForkMessage,
                onDelete = onDelete,
                onUpdateMessage = onUpdateMessage,
                onClickSuggestion = onClickSuggestion,
                onTranslate = onTranslate,
                onClearTranslation = onClearTranslation,
                onToolApproval = onToolApproval,
                onToolAnswer = onToolAnswer,
                onToggleFavorite = onToggleFavorite,
                onConversationSystemPromptChange = onConversationSystemPromptChange,
                onProcessingStatusClick = onProcessingStatusClick,
                onOpenAgentInsights = onOpenAgentInsights,
                onOpenServerTool = onOpenServerTool,
                selectionState = selectionState,
            )
        }

        if (showPreview) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = previewProgress.value
                        translationX = (1f - p) * size.width * layoutDirectionSign
                        alpha = 0.4f + p * 0.6f
                    },
            ) {
                ChatListPreview(
                    innerPadding = innerPadding,
                    conversation = conversation,
                    currentNodeIndex = chatListLayout.itemToNodeIndex(state.firstVisibleItemIndex),
                    listState = previewListState,
                    settings = settings,
                    hazeState = hazeState,
                    onJumpToMessage = { nodeIndex ->
                        onJumpToMessage(chatListLayout.startIndexOfNode(nodeIndex))
                    },
                )
            }
        }
    }
}

// 顶部渐隐：消息滚到标题栏下面时逐渐透明，从状态栏一直淡出到标题栏下沿之外，保证标题可读。
// 让内容自己变透明而不是盖一层背景色，背景图和动态渐变背景才不会被盖住。
internal fun Modifier.topFadingEdge(height: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val fadeHeight = height.toPx()
        val brush = Brush.verticalGradient(
            0f to Color.Transparent,
            0.6f to Color.Black.copy(alpha = 0.15f),
            1f to Color.Black,
            startY = 0f,
            endY = fadeHeight,
        )
        onDrawWithContent {
            drawContent()
            drawRect(brush, size = Size(size.width, fadeHeight), blendMode = BlendMode.DstIn)
        }
    }

@OptIn(FlowPreview::class)
@Composable
private fun ChatListNormal(
    innerPadding: PaddingValues,
    conversation: Conversation,
    assistant: Assistant?,
    chatListLayout: ChatListLayout,
    state: LazyListState,
    scrollAnchor: ChatScrollAnchorState,
    loading: Boolean,
    compressing: Boolean,
    processingStatus: String? = null,
    processingStatusState: State<String?>? = null,
    settings: Settings,
    hazeState: HazeState,
    errors: List<ChatError>,
    onDismissError: (Uuid) -> Unit,
    onClearAllErrors: () -> Unit,
    onRegenerate: (UIMessage) -> Unit,
    onEdit: (UIMessage) -> Unit,
    onForkMessage: (UIMessage) -> Unit,
    onDelete: (UIMessage) -> Unit,
    onUpdateMessage: (MessageNode) -> Unit,
    onClickSuggestion: (String) -> Unit,
    onTranslate: ((UIMessage, java.util.Locale) -> Unit)?,
    onClearTranslation: (UIMessage) -> Unit,
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
    onToggleFavorite: ((MessageNode) -> Unit)? = null,
    onConversationSystemPromptChange: ((String?) -> Unit)? = null,
    onProcessingStatusClick: (() -> Unit)? = null,
    onOpenAgentInsights: ((UIMessage) -> Unit)? = null,
    onOpenServerTool: ((UIMessage, UIMessagePart.ServerTool) -> Unit)? = null,
    selectionState: ChatSelectionState,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    val loadingState by rememberUpdatedState(loading)
    val currentConversation by rememberUpdatedState(conversation)
    val currentLayout by rememberUpdatedState(chatListLayout)
    val density = LocalDensity.current
    val activity = LocalActivity.current as? me.rerere.rikkahub.RouteActivity
    // 监听器只注册一次，设置和内边距要实时读：首次组合时设置可能还是 Settings.dummy()
    val currentDisplaySetting by rememberUpdatedState(settings.displaySetting)
    val currentInnerPadding by rememberUpdatedState(innerPadding)

    DisposableEffect(Unit) {
        val listener: (Boolean) -> Boolean = { isVolumeUp ->
            val displaySetting = currentDisplaySetting
            if (displaySetting.enableVolumeKeyScroll) {
                // 列表视口包含标题栏和输入区遮住的部分，翻页时只按可见区域计算
                val padding = currentInnerPadding
                val coveredPx = with(density) {
                    (padding.calculateTopPadding() + 32.dp + padding.calculateBottomPadding()).toPx()
                }
                val scrollAmount = (state.layoutInfo.viewportSize.height - coveredPx) *
                    displaySetting.volumeKeyScrollRatio
                scope.launch { state.scrollBy(if (isVolumeUp) -scrollAmount else scrollAmount) }
                true
            } else false
        }
        activity?.volumeKeyListeners?.add(listener)
        onDispose {
            activity?.volumeKeyListeners?.remove(listener)
        }
    }

    // 生成中震动反馈：只在实际开启且正在流式输出时启动单个协程
    val hapticEnabled = loading && !compressing && settings.displaySetting.enableMessageGenerationHapticEffect
    LaunchedEffect(hapticEnabled) {
        if (!hapticEnabled) return@LaunchedEffect
        snapshotFlow { currentConversation.messageNodes.lastOrNull()?.currentMessage?.parts }
            .debounce(50.milliseconds)
            .collect { parts ->
                if (!parts.isNullOrEmpty()) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                }
            }
    }

    // 聊天选择
    val selectedItems = selectionState.selectedItems
    var showExportSheet by remember { mutableStateOf(false) }

    // 自动跟随键盘滚动
    ImeLazyListAutoScroller(lazyListState = state, canScroll = scrollAnchor::allowsImeScroll)

    // 发送后用户消息置顶，最后一条消息把下面不够一屏的部分用空白补上
    val lastNodeMinHeight = scrollAnchor.rememberLastNodeMinHeight(
        listState = state,
        nodes = conversation.messageNodes,
        bottomKey = ScrollBottomKey,
        itemIndexForNodeId = { id -> currentLayout.startIndexOfNodeId(id) },
        lastContentItemIndex = chatListLayout.entries.lastIndex,
    )

    val modelById = remember(settings.providers) {
        settings.providers
            .flatMap { it.models }
            .associateBy { it.id }
    }
    val hasCustomBackground = assistant?.useGradientBackground == true || assistant?.background != null
    val enableBlurEffect = settings.displaySetting.enableBlurEffect
    val topFadeHeight = innerPadding.calculateTopPadding() + 24.dp
    val backgroundColor = MaterialTheme.colorScheme.background

    val handleClickCitation: (String) -> Unit = remember(context) {
        { citationId ->
            val nodes = currentConversation.messageNodes
            for (i in nodes.lastIndex downTo 0) {
                openMessageCitation(context, nodes[i].currentMessage.parts, citationId)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize(),
    ) {
        // 自动滚动到底部：用用户意图闩锁（followBottom）避免与上滑手势抢控制权及自激重测
        var followBottom by remember(state) { mutableStateOf(true) }
        var isUserDragging by remember(state) { mutableStateOf(false) }

        LaunchedEffect(state) {
            state.interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is DragInteraction.Start -> {
                        isUserDragging = true
                        followBottom = false
                    }
                    is DragInteraction.Stop, is DragInteraction.Cancel -> {
                        isUserDragging = false
                        if (!state.isScrollInProgress && !state.canScrollForward) {
                            followBottom = true
                        }
                    }
                }
            }
        }

        LaunchedEffect(state) {
            snapshotFlow { state.isScrollInProgress to state.canScrollForward }
                .distinctUntilChanged()
                .collect { (scrolling, canScrollForward) ->
                    if (!scrolling && !isUserDragging && !canScrollForward) {
                        followBottom = true
                    } else if (scrolling && canScrollForward) {
                        followBottom = false
                    }
                }
        }

        LaunchedEffect(state, scrollAnchor) {
            // 观察测量后的滚动范围。同行追加文字时无需滚动，换行或 Markdown 展开时再跟随。
            // 仅在满足自动跟随条件时读取 layoutInfo，避免非流式或用户上滑阅读时的逐帧开销；
            // 同时携带末尾可见项的下沿位置，避免连续两帧增高时因 Boolean 去重而漏跟。
            snapshotFlow {
                val shouldFollow = loadingState && scrollAnchor.nodeId == null && !scrollAnchor.scrollPending &&
                    followBottom && !isUserDragging && !state.isScrollInProgress && state.canScrollForward
                if (!shouldFollow) {
                    null
                } else {
                    val info = state.layoutInfo
                    val lastVisible = info.visibleItemsInfo.lastOrNull()
                    Triple(info.totalItemsCount, lastVisible?.index ?: -1, lastVisible?.let { it.offset + it.size } ?: 0)
                }
            }.collect { target ->
                if (target != null) {
                    state.requestScrollToItem((target.first - 1).coerceAtLeast(0))
                }
            }
        }

        ChatFontProvider(displaySetting = settings.displaySetting) {
            val displaySetting = settings.displaySetting
            val chatFontFamily = LocalChatFontFamily.current ?: rememberChatFontFamily(displaySetting)
            val baseTextStyle = LocalTextStyle.current
            val chatTextStyle = remember(baseTextStyle, displaySetting.fontSizeRatio, chatFontFamily) {
                baseTextStyle.copy(
                    fontSize = baseTextStyle.fontSize * displaySetting.fontSizeRatio,
                    lineHeight = baseTextStyle.lineHeight * displaySetting.fontSizeRatio,
                    fontFamily = chatFontFamily,
                )
            }
            val markdownBlockSpacing = remember(chatTextStyle.fontSize, density) {
                if (chatTextStyle.fontSize.isSp) with(density) { chatTextStyle.fontSize.toDp() } else 12.dp
            }
            val renderMarkdown = rememberRichMarkdownRenderer(
                style = chatTextStyle,
                onClickCitation = handleClickCitation,
            )
            val entries = chatListLayout.entries
            val lastEntryIndex = entries.lastIndex

            val listModifier = Modifier
                .fillMaxSize()
                .then(if (hasCustomBackground) Modifier.topFadingEdge(topFadeHeight) else Modifier)
                .then(if (enableBlurEffect) Modifier.hazeSource(state = hazeState) else Modifier)

            LazyColumn(
                state = state,
                // 顶部留白放进 contentPadding，让消息可以滚动到透明标题栏下面
                contentPadding = PaddingValues(16.dp) + PaddingValues(
                    top = innerPadding.calculateTopPadding(),
                    bottom = 32.dp + innerPadding.calculateBottomPadding(),
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top,
                modifier = listModifier,
            ) {
                itemsIndexed(
                    items = entries,
                    key = { _, entry -> entry.key },
                    contentType = { _, entry -> entry.contentType },
                ) { index, entry ->
                    val topPad = when (entry.topSpacing) {
                        ChatEntrySpacing.NONE -> 0.dp
                        ChatEntrySpacing.MESSAGE -> 12.dp
                        ChatEntrySpacing.PART -> 4.dp
                        ChatEntrySpacing.MARKDOWN_BLOCK -> markdownBlockSpacing
                        ChatEntrySpacing.BUBBLE_PARAGRAPH -> 4.dp
                    }
                    val isLastEntry = index == lastEntryIndex
                    val itemModifier = Modifier
                        .fillMaxWidth()
                        .then(if (topPad > 0.dp) Modifier.padding(top = topPad) else Modifier)
                        .then(if (isLastEntry) Modifier.chatAnchorMinHeight(lastNodeMinHeight) else Modifier)

                    ChatListEntryRow(
                        entry = entry,
                        modifier = itemModifier,
                        scrollAnchor = scrollAnchor,
                        selectionState = selectionState,
                        selectedItems = selectedItems,
                        conversation = conversation,
                        assistant = assistant,
                        modelById = modelById,
                        chatTextStyle = chatTextStyle,
                        renderMarkdown = renderMarkdown,
                        handleClickCitation = handleClickCitation,
                        loading = loading,
                        compressing = compressing,
                        processingStatus = processingStatus,
                        processingStatusState = processingStatusState,
                        bubbleOpacity = displaySetting.bubbleOpacity,
                        onRegenerate = onRegenerate,
                        onEdit = onEdit,
                        onForkMessage = onForkMessage,
                        onDelete = onDelete,
                        onUpdateMessage = onUpdateMessage,
                        onToggleFavorite = onToggleFavorite,
                        onTranslate = onTranslate,
                        onClearTranslation = onClearTranslation,
                        onToolApproval = onToolApproval,
                        onToolAnswer = onToolAnswer,
                        onProcessingStatusClick = onProcessingStatusClick,
                        onOpenAgentInsights = onOpenAgentInsights,
                        onOpenServerTool = onOpenServerTool,
                    )
                }

                if (!loading && assistant?.allowConversationSystemPrompt == true && onConversationSystemPromptChange != null) {
                    item(key = "ConversationSystemPrompt", contentType = "system_prompt") {
                        Box(modifier = Modifier.padding(top = 12.dp)) {
                            ConversationSystemPromptButton(
                                customSystemPrompt = conversation.customSystemPrompt,
                                onSystemPromptChange = onConversationSystemPromptChange,
                            )
                        }
                    }
                }

                // 还没有消息时没有地方放加载行，单独占一项
                if (loading && conversation.messageNodes.isEmpty()) {
                    item(key = LoadingIndicatorKey, contentType = "loading") {
                        ChatLoadingIndicator(
                            processingStatus = { processingStatusState?.value ?: processingStatus },
                            onClick = onProcessingStatusClick,
                        )
                    }
                }

                // 为了能正确滚动到这
                item(key = ScrollBottomKey, contentType = "spacer") {
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                    )
                }
            }
        }

        // 纯色背景时用轻量顶部渐变遮罩替代整屏 Offscreen 图层，消除滚动时的全屏离屏 FBO 开销
        if (!hasCustomBackground) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topFadeHeight)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to backgroundColor,
                            0.6f to backgroundColor.copy(alpha = 0.85f),
                            1f to Color.Transparent,
                        )
                    )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // 错误消息卡片
            ErrorCardsDisplay(
                errors = errors,
                onDismissError = onDismissError,
                onClearAllErrors = onClearAllErrors,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(5f)
            )

            // 完成选择
            ChatSelectionToolbar(
                state = selectionState,
                allIds = conversation.messageNodes.map { it.id },
                onConfirm = {
                    selectionState.selecting = false
                    if (conversation.messageNodes.any { it.id in selectedItems }) {
                        showExportSheet = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = -(48).dp),
            )

            // 导出对话框
            ChatExportSheet(
                visible = showExportSheet,
                onDismissRequest = {
                    showExportSheet = false
                    selectedItems.clear()
                },
                conversation = conversation,
                selectedMessages = conversation.messageNodes.filter { it.id in selectedItems }
                    .map { it.currentMessage }
            )

            val captureProgress = LocalScrollCaptureInProgress.current

            // 消息快速跳转（独立观察 isScrollInProgress，避免触发整页和 LazyColumn 重组）
            if (settings.displaySetting.showMessageJumper && !captureProgress) {
                MessageJumperOverlay(
                    state = state,
                    onLeft = settings.displaySetting.messageJumperOnLeft,
                    onPreviousMessage = {
                        val target = currentLayout.previousMessageStartIndex(state.firstVisibleItemIndex)
                        scope.launch { state.animateScrollToItem(target) }
                    },
                    onNextMessage = {
                        val target = currentLayout.nextMessageStartIndex(state.firstVisibleItemIndex)
                        scope.launch { state.animateScrollToItem(target) }
                    },
                )
            }

            // Suggestion
            if (conversation.chatSuggestions.isNotEmpty() && !captureProgress) {
                ChatSuggestionsRow(
                    conversation = conversation,
                    onClickSuggestion = onClickSuggestion,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Composable
private fun ChatListEntryRow(
    entry: ChatListEntry,
    modifier: Modifier,
    scrollAnchor: ChatScrollAnchorState,
    selectionState: ChatSelectionState,
    selectedItems: MutableList<Uuid>,
    conversation: Conversation,
    assistant: Assistant?,
    modelById: Map<Uuid, Model>,
    chatTextStyle: androidx.compose.ui.text.TextStyle,
    renderMarkdown: RichMarkdownRenderer,
    handleClickCitation: (String) -> Unit,
    loading: Boolean,
    compressing: Boolean,
    processingStatus: String?,
    processingStatusState: State<String?>?,
    bubbleOpacity: Float,
    onRegenerate: (UIMessage) -> Unit,
    onEdit: (UIMessage) -> Unit,
    onForkMessage: (UIMessage) -> Unit,
    onDelete: (UIMessage) -> Unit,
    onUpdateMessage: (MessageNode) -> Unit,
    onToggleFavorite: ((MessageNode) -> Unit)?,
    onTranslate: ((UIMessage, java.util.Locale) -> Unit)?,
    onClearTranslation: (UIMessage) -> Unit,
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)?,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)?,
    onProcessingStatusClick: (() -> Unit)?,
    onOpenAgentInsights: ((UIMessage) -> Unit)?,
    onOpenServerTool: ((UIMessage, UIMessagePart.ServerTool) -> Unit)?,
) {
    val node = entry.node
    val anchorModifier = if (entry.isFirstInNode && node.id == scrollAnchor.nodeId) {
        Modifier.chatAnchorMessage(scrollAnchor)
    } else {
        Modifier
    }

    val entryContent: @Composable () -> Unit = {
        when (entry) {
            is ChatListEntry.WholeNode -> {
                val message = node.currentMessage
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ChatMessage(
                        node = node,
                        model = message.modelId?.let(modelById::get) ?: message.snapshotModel(),
                        assistant = assistant,
                        loading = loading && !compressing && entry.isLastNode,
                        onRegenerate = { onRegenerate(message) },
                        onEdit = { onEdit(message) },
                        onFork = { onForkMessage(message) },
                        onDelete = { onDelete(message) },
                        onShare = {
                            selectionState.start(
                                conversation.messageNodes.map { it.id }
                                    .subList(0, entry.nodeIndex + 1)
                            )
                        },
                        onUpdate = onUpdateMessage,
                        isFavorite = node.isFavorite,
                        onToggleFavorite = { onToggleFavorite?.invoke(node) },
                        onTranslate = onTranslate,
                        onClearTranslation = onClearTranslation,
                        onToolApproval = onToolApproval,
                        onToolAnswer = onToolAnswer,
                        onOpenAgentInsights = onOpenAgentInsights,
                        onOpenServerTool = onOpenServerTool,
                        lastMessage = entry.isLastNode,
                    )
                    if (loading && entry.isLastNode) {
                        ChatLoadingIndicator(
                            processingStatus = { processingStatusState?.value ?: processingStatus },
                            onClick = onProcessingStatusClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                }
            }

            is ChatListEntry.AssistantHeader -> {
                val message = entry.message
                val model = message.modelId?.let(modelById::get) ?: message.snapshotModel()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    ChatMessageAssistantAvatar(
                        message = message,
                        model = model,
                        assistant = assistant,
                        loading = loading && !compressing && entry.isLastNode,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            is ChatListEntry.AssistantThinking -> {
                val message = entry.message
                val model = message.modelId?.let(modelById::get) ?: message.snapshotModel()
                val openServerTool = remember(onOpenServerTool, message) {
                    onOpenServerTool?.let { open -> { tool: UIMessagePart.ServerTool -> open(message, tool) } }
                }
                CompositionLocalProvider(
                    LocalTextStyle provides chatTextStyle,
                    LocalWorkspaceId provides assistant?.workspaceId?.toString(),
                ) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        ChatMessageThinkingBlock(
                            steps = entry.steps,
                            model = model,
                            assistant = assistant,
                            loading = loading && !compressing && entry.isLastNode,
                            onToolApproval = onToolApproval,
                            onToolAnswer = onToolAnswer,
                            onOpenServerTool = openServerTool,
                        )
                    }
                }
            }

            is ChatListEntry.AssistantChart -> {
                val spec = remember(entry.tool.input) { ChartSpec.fromJson(entry.tool.inputAsJson()) }
                spec?.let { ChartCard(spec = it) }
            }

            is ChatListEntry.AssistantDecision -> {
                CompositionLocalProvider(
                    LocalTextStyle provides chatTextStyle,
                    LocalWorkspaceId provides assistant?.workspaceId?.toString(),
                ) {
                    SelectableContent {
                        DecisionResultCard(parsed = entry.parsed)
                    }
                }
            }

            is ChatListEntry.AssistantMarkdownBlock -> {
                CompositionLocalProvider(
                    LocalTextStyle provides chatTextStyle,
                    LocalWorkspaceId provides assistant?.workspaceId?.toString(),
                ) {
                    SelectableContent {
                        renderMarkdown(entry.document, Modifier.fillMaxWidth())
                    }
                }
            }

            is ChatListEntry.AssistantBubbleParagraph -> {
                CompositionLocalProvider(
                    LocalTextStyle provides chatTextStyle,
                    LocalWorkspaceId provides assistant?.workspaceId?.toString(),
                ) {
                    SelectableContent {
                        ChatMessageBubble(
                            role = MessageRole.ASSISTANT,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = bubbleOpacity),
                        ) {
                            MarkdownBlock(
                                content = entry.content,
                                streaming = entry.streaming,
                                onClickCitation = handleClickCitation,
                            )
                        }
                    }
                }
            }

            is ChatListEntry.AssistantMedia -> {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    ChatMessageMediaPart(entry.part)
                }
            }

            is ChatListEntry.AssistantAnnotations -> {
                CompositionLocalProvider(LocalTextStyle provides chatTextStyle) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        ChatMessageCitations(annotations = entry.annotations)
                    }
                }
            }

            is ChatListEntry.AssistantTranslation -> {
                CompositionLocalProvider(
                    LocalTextStyle provides chatTextStyle,
                    LocalWorkspaceId provides assistant?.workspaceId?.toString(),
                ) {
                    CollapsibleTranslationText(
                        content = entry.translation,
                        onClickCitation = {},
                    )
                }
            }

            is ChatListEntry.AssistantFooter -> {
                val message = entry.message
                val model = message.modelId?.let(modelById::get) ?: message.snapshotModel()
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ChatMessageFooter(
                        node = node,
                        message = message,
                        model = model,
                        assistant = assistant,
                        loading = loading && !compressing && entry.isLastNode,
                        lastMessage = entry.isLastNode,
                        textStyle = chatTextStyle,
                        onRegenerate = { onRegenerate(message) },
                        onEdit = { onEdit(message) },
                        onFork = { onForkMessage(message) },
                        onDelete = { onDelete(message) },
                        onShare = {
                            selectionState.start(
                                conversation.messageNodes.map { it.id }
                                    .subList(0, entry.nodeIndex + 1)
                            )
                        },
                        onUpdate = onUpdateMessage,
                        isFavorite = node.isFavorite,
                        onToggleFavorite = { onToggleFavorite?.invoke(node) },
                        onTranslate = onTranslate,
                        onClearTranslation = onClearTranslation,
                        onOpenAgentInsights = onOpenAgentInsights,
                    )
                    // 加载行放在最后一条消息的末尾 item 里，置顶补的空白才会在它下面，而不是把它挤到输入框上面
                    if (loading && entry.isLastNode) {
                        ChatLoadingIndicator(
                            processingStatus = { processingStatusState?.value ?: processingStatus },
                            onClick = onProcessingStatusClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                }
            }
        }
    }

    Box(modifier = modifier.then(anchorModifier)) {
        if (selectionState.selecting) {
            if (entry.isFirstInNode) {
                ListSelectableItem(
                    key = node.id,
                    onSelectChange = {
                        if (!selectedItems.contains(node.id)) {
                            selectedItems.add(node.id)
                        } else {
                            selectedItems.remove(node.id)
                        }
                    },
                    selectedKeys = selectedItems,
                    enabled = true,
                ) {
                    entryContent()
                }
            } else {
                Box(modifier = Modifier.fillMaxWidth().padding(start = 54.dp)) {
                    entryContent()
                }
            }
        } else {
            entryContent()
        }
    }
}

@Composable
private fun BoxScope.MessageJumperOverlay(
    state: LazyListState,
    onLeft: Boolean,
    onPreviousMessage: () -> Unit,
    onNextMessage: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var showJumper by remember(state) { mutableStateOf(false) }

    LaunchedEffect(state) {
        var scrolled = false
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .collectLatest { scrolling ->
                if (scrolling) {
                    scrolled = true
                    showJumper = false
                } else if (scrolled) {
                    showJumper = true
                    delay(1500)
                    showJumper = false
                }
            }
    }

    MessageJumper(
        show = showJumper,
        onLeft = onLeft,
        scope = scope,
        state = state,
        onPreviousMessage = onPreviousMessage,
        onNextMessage = onNextMessage,
    )
}

// 压缩时也用这一行，processingStatus 显示的是压缩中
@Composable
private fun ChatLoadingIndicator(
    processingStatus: () -> String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val status = processingStatus()
    Row(
        modifier = modifier.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.graphicsLayer()) {
            ContainedLoadingIndicator(modifier = Modifier.size(28.dp))
        }
        AnimatedVisibility(visible = status != null || onClick != null) {
            val timeModifier = if (onClick != null) {
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            } else {
                Modifier
            }
            Text(
                text = status ?: "0秒",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = timeModifier,
            )
        }
    }
}
