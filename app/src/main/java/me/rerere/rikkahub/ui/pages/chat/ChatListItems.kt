package me.rerere.rikkahub.ui.pages.chat

import androidx.compose.runtime.Immutable
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessageAnnotation
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.isEmptyUIMessage
import me.rerere.bettertext.markdown.MarkdownBlock
import me.rerere.bettertext.markdown.MarkdownDocument
import me.rerere.bettertext.markdown.MarkdownStreamParser
import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.ui.components.message.MessagePartBlock
import me.rerere.rikkahub.ui.components.message.ParsedDecisionResult
import me.rerere.rikkahub.ui.components.message.ThinkingStep
import me.rerere.rikkahub.ui.components.message.groupMessageParts
import me.rerere.rikkahub.ui.components.message.parseDecisionResultMarkdown
import me.rerere.rikkahub.ui.components.message.splitMarkdownParagraphs
import me.rerere.rikkahub.ui.components.richtext.MarkdownDocumentCache
import kotlin.uuid.Uuid

internal enum class ChatEntrySpacing {
    NONE,
    MESSAGE,
    PART,
    MARKDOWN_BLOCK,
    BUBBLE_PARAGRAPH,
}

@Immutable
internal sealed interface ChatListEntry {
    val key: String
    val contentType: String
    val nodeIndex: Int
    val node: MessageNode
    val isFirstInNode: Boolean
    val isLastInNode: Boolean
    val isLastNode: Boolean
    val topSpacing: ChatEntrySpacing

    data class WholeNode(
        override val key: String,
        override val contentType: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val isFirstInNode: Boolean = true
        override val isLastInNode: Boolean = true
    }

    data class AssistantHeader(
        override val key: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val contentType: String = "assistant_header"
        override val isLastInNode: Boolean = false
    }

    data class AssistantThinking(
        override val key: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        val steps: List<ThinkingStep>,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val contentType: String = "assistant_thinking"
        override val isLastInNode: Boolean = false
    }

    data class AssistantChart(
        override val key: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        val tool: UIMessagePart.Tool,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val contentType: String = "assistant_chart"
        override val isLastInNode: Boolean = false
    }

    data class AssistantDecision(
        override val key: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        val parsed: ParsedDecisionResult,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val contentType: String = "assistant_decision"
        override val isLastInNode: Boolean = false
    }

    data class AssistantMarkdownBlock(
        override val key: String,
        override val contentType: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        val document: MarkdownDocument,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val isLastInNode: Boolean = false
    }

    data class AssistantBubbleParagraph(
        override val key: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        val content: String,
        val streaming: Boolean,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val contentType: String = "assistant_bubble"
        override val isLastInNode: Boolean = false
    }

    data class AssistantMedia(
        override val key: String,
        override val contentType: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        val part: UIMessagePart,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val isLastInNode: Boolean = false
    }

    data class AssistantAnnotations(
        override val key: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        val annotations: List<UIMessageAnnotation>,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val contentType: String = "assistant_annotations"
        override val isLastInNode: Boolean = false
    }

    data class AssistantTranslation(
        override val key: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        val translation: String,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val contentType: String = "assistant_translation"
        override val isLastInNode: Boolean = false
    }

    data class AssistantFooter(
        override val key: String,
        override val nodeIndex: Int,
        override val node: MessageNode,
        val message: UIMessage,
        override val isFirstInNode: Boolean,
        override val isLastNode: Boolean,
        override val topSpacing: ChatEntrySpacing,
    ) : ChatListEntry {
        override val contentType: String = "assistant_footer"
        override val isLastInNode: Boolean = true
    }
}

@Immutable
internal class ChatListLayout(
    val entries: List<ChatListEntry>,
    val nodeStartIndices: IntArray,
    val nodeEndIndices: IntArray,
    val nodeIdToStartIndex: Map<Uuid, Int>,
) {
    fun itemToNodeIndex(itemIndex: Int): Int {
        if (entries.isEmpty()) return 0
        val clamped = itemIndex.coerceIn(0, entries.lastIndex)
        return entries[clamped].nodeIndex
    }

    fun startIndexOfNode(nodeIndex: Int): Int {
        if (nodeStartIndices.isEmpty()) return 0
        return nodeStartIndices[nodeIndex.coerceIn(0, nodeStartIndices.lastIndex)]
    }

    fun startIndexOfNodeId(nodeId: Uuid?): Int {
        if (nodeId == null) return -1
        return nodeIdToStartIndex[nodeId] ?: -1
    }

    fun previousMessageStartIndex(currentItemIndex: Int): Int {
        if (nodeStartIndices.isEmpty()) return 0
        val currentNode = itemToNodeIndex(currentItemIndex)
        val currentStart = nodeStartIndices[currentNode]
        return if (currentItemIndex > currentStart) {
            currentStart
        } else {
            nodeStartIndices[(currentNode - 1).coerceAtLeast(0)]
        }
    }

    fun nextMessageStartIndex(currentItemIndex: Int): Int {
        if (nodeStartIndices.isEmpty()) return 0
        val currentNode = itemToNodeIndex(currentItemIndex)
        val nextNode = (currentNode + 1).coerceAtMost(nodeStartIndices.lastIndex)
        return nodeStartIndices[nextNode]
    }
}

/**
 * 复用同一个增量解析器解析正在流式输出的末尾文本，避免每个 chunk 全量重解析。
 */
internal class ActiveStreamingMarkdownParser {
    private var messageId: Uuid? = null
    private var partIndex: Int = -1
    private var parser: MarkdownStreamParser? = null

    fun parse(msgId: Uuid, partIdx: Int, content: String): MarkdownDocument {
        val current = if (messageId == msgId && partIndex == partIdx && parser != null) {
            parser!!
        } else {
            MarkdownStreamParser(softBreakAsLineBreak = true).also {
                messageId = msgId
                partIndex = partIdx
                parser = it
            }
        }
        return current.parse(content, streaming = true)
    }

    fun clear() {
        messageId = null
        partIndex = -1
        parser = null
    }
}

/**
 * 将长助手消息拆分为块级 LazyColumn 项，使单条超长 Agent 输出能够按可见视口按需组合、测量与回收，
 * 避免滚动跨越消息边界或进入对话首次上滑时在主线程一次性组合/排版整条消息导致卡顿和抽搐。
 */
internal fun buildChatListLayout(
    nodes: List<MessageNode>,
    assistant: Assistant?,
    displaySetting: DisplaySetting,
    loading: Boolean,
    compressing: Boolean,
    streamingParser: ActiveStreamingMarkdownParser,
): ChatListLayout {
    if (nodes.isEmpty()) {
        streamingParser.clear()
        return ChatListLayout(
            entries = emptyList(),
            nodeStartIndices = IntArray(0),
            nodeEndIndices = IntArray(0),
            nodeIdToStartIndex = emptyMap(),
        )
    }

    val entries = ArrayList<ChatListEntry>(nodes.size * 4)
    val nodeStartIndices = IntArray(nodes.size)
    val nodeEndIndices = IntArray(nodes.size)
    val nodeIdToStartIndex = HashMap<Uuid, Int>(nodes.size * 2)
    val lastNodeIndex = nodes.lastIndex
    val isActiveStreaming = loading && !compressing
    var usedStreamingParser = false

    val showAssistantBubble = displaySetting.showAssistantBubble
    val splitAssistantBubble = displaySetting.splitAssistantBubbleByParagraph
    val showAssistantHeaderMeta =
        displaySetting.showModelIcon || displaySetting.showModelName || assistant?.useAssistantAvatar == true

    for (nodeIndex in nodes.indices) {
        val node = nodes[nodeIndex]
        val message = node.messages[node.selectIndex]
        val isLastNode = nodeIndex == lastNodeIndex
        val startIndex = entries.size
        nodeStartIndices[nodeIndex] = startIndex
        nodeIdToStartIndex[node.id] = startIndex

        val messageTopSpacing = if (startIndex == 0) ChatEntrySpacing.NONE else ChatEntrySpacing.MESSAGE

        if (message.isContextCheckpoint || message.role != MessageRole.ASSISTANT) {
            entries.add(
                ChatListEntry.WholeNode(
                    key = "node:${node.id}",
                    contentType = if (message.isContextCheckpoint) "checkpoint" else "user_node",
                    nodeIndex = nodeIndex,
                    node = node,
                    isLastNode = isLastNode,
                    topSpacing = messageTopSpacing,
                )
            )
            nodeEndIndices[nodeIndex] = entries.lastIndex
            continue
        }

        // Assistant message: flatten into virtualized LazyColumn items
        var firstInNode = true
        fun consumeSpacing(defaultSpacing: ChatEntrySpacing): Pair<Boolean, ChatEntrySpacing> {
            val isFirst = firstInNode
            val spacing = if (firstInNode) messageTopSpacing else defaultSpacing
            firstInNode = false
            return isFirst to spacing
        }

        val hasParts = !message.parts.isEmptyUIMessage()
        if (hasParts && showAssistantHeaderMeta) {
            val (isFirst, spacing) = consumeSpacing(ChatEntrySpacing.PART)
            entries.add(
                ChatListEntry.AssistantHeader(
                    key = "hdr:${node.id}:${message.id}",
                    nodeIndex = nodeIndex,
                    node = node,
                    message = message,
                    isFirstInNode = isFirst,
                    isLastNode = isLastNode,
                    topSpacing = spacing,
                )
            )
        }

        val groupedParts = message.parts.groupMessageParts()
        val partsLastIndex = message.parts.lastIndex
        val nodeLoading = isActiveStreaming && isLastNode

        for (blockIdx in groupedParts.indices) {
            when (val block = groupedParts[blockIdx]) {
                is MessagePartBlock.ThinkingBlock -> {
                    if (block.steps.isNotEmpty()) {
                        val (isFirst, spacing) = consumeSpacing(ChatEntrySpacing.PART)
                        entries.add(
                            ChatListEntry.AssistantThinking(
                                key = "cot:${node.id}:${message.id}:$blockIdx",
                                nodeIndex = nodeIndex,
                                node = node,
                                message = message,
                                steps = block.steps,
                                isFirstInNode = isFirst,
                                isLastNode = isLastNode,
                                topSpacing = spacing,
                            )
                        )
                    }
                }

                is MessagePartBlock.ChartBlock -> {
                    val (isFirst, spacing) = consumeSpacing(ChatEntrySpacing.PART)
                    entries.add(
                        ChatListEntry.AssistantChart(
                            key = "chart:${node.id}:${message.id}:${block.index}",
                            nodeIndex = nodeIndex,
                            node = node,
                            message = message,
                            tool = block.tool,
                            isFirstInNode = isFirst,
                            isLastNode = isLastNode,
                            topSpacing = spacing,
                        )
                    )
                }

                is MessagePartBlock.ContentBlock -> {
                    when (val part = block.part) {
                        is UIMessagePart.Text -> {
                            val streamingText = nodeLoading && block.index == partsLastIndex
                            val parsedDecision = parseDecisionResultMarkdown(part.text)
                            if (parsedDecision != null) {
                                val (isFirst, spacing) = consumeSpacing(ChatEntrySpacing.PART)
                                entries.add(
                                    ChatListEntry.AssistantDecision(
                                        key = "dec:${node.id}:${message.id}:${block.index}",
                                        nodeIndex = nodeIndex,
                                        node = node,
                                        message = message,
                                        parsed = parsedDecision,
                                        isFirstInNode = isFirst,
                                        isLastNode = isLastNode,
                                        topSpacing = spacing,
                                    )
                                )
                            } else {
                                val content = part.text.replaceRegexes(
                                    assistant = assistant,
                                    scope = AssistantAffectScope.ASSISTANT,
                                    visual = true,
                                )
                                if (showAssistantBubble) {
                                    val paragraphs = if (splitAssistantBubble) {
                                        splitMarkdownParagraphs(content).ifEmpty { listOf(content) }
                                    } else {
                                        listOf(content)
                                    }
                                    for (pIdx in paragraphs.indices) {
                                        val (isFirst, spacing) = consumeSpacing(
                                            if (pIdx == 0) ChatEntrySpacing.PART else ChatEntrySpacing.BUBBLE_PARAGRAPH
                                        )
                                        entries.add(
                                            ChatListEntry.AssistantBubbleParagraph(
                                                key = "bub:${node.id}:${message.id}:${block.index}:$pIdx",
                                                nodeIndex = nodeIndex,
                                                node = node,
                                                message = message,
                                                content = paragraphs[pIdx],
                                                streaming = streamingText && pIdx == paragraphs.lastIndex,
                                                isFirstInNode = isFirst,
                                                isLastNode = isLastNode,
                                                topSpacing = spacing,
                                            )
                                        )
                                    }
                                } else {
                                    val document = if (streamingText) {
                                        usedStreamingParser = true
                                        streamingParser.parse(message.id, block.index, content)
                                    } else {
                                        MarkdownDocumentCache.getOrParse(content)
                                    }
                                    val mdBlocks = document.blocks
                                    for (mdIdx in mdBlocks.indices) {
                                        val mdBlock = mdBlocks[mdIdx]
                                        val (isFirst, spacing) = consumeSpacing(
                                            if (mdIdx == 0) ChatEntrySpacing.PART else ChatEntrySpacing.MARKDOWN_BLOCK
                                        )
                                        entries.add(
                                            ChatListEntry.AssistantMarkdownBlock(
                                                key = "md:${node.id}:${message.id}:${block.index}:$mdIdx",
                                                contentType = "md:${mdBlock.blockTypeTag()}",
                                                nodeIndex = nodeIndex,
                                                node = node,
                                                message = message,
                                                document = MarkdownDocument("", listOf(mdBlock)),
                                                isFirstInNode = isFirst,
                                                isLastNode = isLastNode,
                                                topSpacing = spacing,
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        is UIMessagePart.Video,
                        is UIMessagePart.Audio,
                        is UIMessagePart.Image,
                        is UIMessagePart.Document -> {
                            val (isFirst, spacing) = consumeSpacing(ChatEntrySpacing.PART)
                            entries.add(
                                ChatListEntry.AssistantMedia(
                                    key = "media:${node.id}:${message.id}:${block.index}",
                                    contentType = "media:${part.javaClass.simpleName}",
                                    nodeIndex = nodeIndex,
                                    node = node,
                                    message = message,
                                    part = part,
                                    isFirstInNode = isFirst,
                                    isLastNode = isLastNode,
                                    topSpacing = spacing,
                                )
                            )
                        }

                        else -> Unit
                    }
                }
            }
        }

        if (message.annotations.isNotEmpty()) {
            val (isFirst, spacing) = consumeSpacing(ChatEntrySpacing.PART)
            entries.add(
                ChatListEntry.AssistantAnnotations(
                    key = "ann:${node.id}:${message.id}",
                    nodeIndex = nodeIndex,
                    node = node,
                    message = message,
                    annotations = message.annotations,
                    isFirstInNode = isFirst,
                    isLastNode = isLastNode,
                    topSpacing = spacing,
                )
            )
        }

        message.translation?.let { translation ->
            val (isFirst, spacing) = consumeSpacing(ChatEntrySpacing.PART)
            entries.add(
                ChatListEntry.AssistantTranslation(
                    key = "tr:${node.id}:${message.id}",
                    nodeIndex = nodeIndex,
                    node = node,
                    message = message,
                    translation = translation,
                    isFirstInNode = isFirst,
                    isLastNode = isLastNode,
                    topSpacing = spacing,
                )
            )
        }

        val (isFirst, spacing) = consumeSpacing(ChatEntrySpacing.PART)
        entries.add(
            ChatListEntry.AssistantFooter(
                key = "ftr:${node.id}:${message.id}",
                nodeIndex = nodeIndex,
                node = node,
                message = message,
                isFirstInNode = isFirst,
                isLastNode = isLastNode,
                topSpacing = spacing,
            )
        )
        nodeEndIndices[nodeIndex] = entries.lastIndex
    }

    if (!usedStreamingParser) {
        streamingParser.clear()
    }

    return ChatListLayout(
        entries = entries,
        nodeStartIndices = nodeStartIndices,
        nodeEndIndices = nodeEndIndices,
        nodeIdToStartIndex = nodeIdToStartIndex,
    )
}

private fun MarkdownBlock.blockTypeTag(): String = javaClass.simpleName ?: "Block"
