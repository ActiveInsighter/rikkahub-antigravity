package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.richtext.MarkdownDocumentCache

/**
 * 聊天消息正文的 Markdown。
 *
 * 在本次组合中经历过流式输出的回复继续交给 BetterText 在后台增量收尾，避免生成结束时
 * 在主线程上同步重解析整段最终文本。完成态的消息走解析缓存，由 [PrefetchChatMarkdown]
 * 在后台提前预热，行滑入视口时不再需要主线程解析。
 */
@Composable
internal fun MessageMarkdown(
    content: String,
    onClickCitation: (String) -> Unit,
    streaming: Boolean = false,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
) {
    // 本次组合内一旦以流式开始，就不要在结束时切换分支：切换会丢掉 BetterText 的增量解析状态，
    // 变成一次新的主线程全量解析。
    val startedStreaming = remember { streaming }
    if (startedStreaming) {
        MarkdownBlock(
            content = content,
            modifier = modifier,
            style = style,
            streaming = streaming,
            onClickCitation = onClickCitation,
        )
    } else {
        val document = remember(content) { MarkdownDocumentCache.shared.getOrParse(content) }
        MarkdownBlock(
            document = document,
            modifier = modifier,
            style = style,
            onClickCitation = onClickCitation,
        )
    }
}

private const val MARKDOWN_PREFETCH_DISTANCE = 16
private const val MARKDOWN_PREFETCH_MAX_CHARS = 192 * 1024
private const val MARKDOWN_PREFETCH_MAX_CHUNKS = 96

/**
 * 在后台预热当前可见范围前后若干条消息的 Markdown 解析结果。
 *
 * 监听的是可见条目下标区间而不是每一帧的滚动位置：只有跨过条目边界才触发，
 * 新范围会取消旧批次；已经解析过的文档留在缓存里，滚动回来直接命中。
 */
@Composable
internal fun PrefetchChatMarkdown(
    state: LazyListState,
    nodes: List<MessageNode>,
    assistant: Assistant?,
    splitBubbles: Boolean,
) {
    val currentNodes by rememberUpdatedState(nodes)
    val currentAssistant by rememberUpdatedState(assistant)
    val currentSplitBubbles by rememberUpdatedState(splitBubbles)
    LaunchedEffect(state) {
        snapshotFlow {
            val visible = state.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) null else visible.first().index..visible.last().index
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collectLatest { visible ->
                val snapshotNodes = currentNodes
                val snapshotAssistant = currentAssistant
                val snapshotSplitBubbles = currentSplitBubbles
                withContext(Dispatchers.Default) {
                    prefetchMarkdownAround(
                        cache = MarkdownDocumentCache.shared,
                        nodes = snapshotNodes,
                        assistant = snapshotAssistant,
                        splitBubbles = snapshotSplitBubbles,
                        visible = visible,
                    )
                }
            }
    }
}

internal suspend fun prefetchMarkdownAround(
    cache: MarkdownDocumentCache,
    nodes: List<MessageNode>,
    assistant: Assistant?,
    splitBubbles: Boolean,
    visible: IntRange,
) {
    val lastIndex = nodes.lastIndex
    if (lastIndex < 0) return
    val firstVisible = visible.first.coerceIn(0, lastIndex)
    val lastVisible = visible.last.coerceIn(0, lastIndex)
    var remainingChars = MARKDOWN_PREFETCH_MAX_CHARS
    var remainingChunks = MARKDOWN_PREFETCH_MAX_CHUNKS
    for (distance in 0..MARKDOWN_PREFETCH_DISTANCE) {
        for (index in intArrayOf(firstVisible - distance, lastVisible + distance)) {
            if (index !in 0..lastIndex) continue
            val message = nodes[index].currentMessage
            val user = message.role == MessageRole.USER
            val scope = if (user) AssistantAffectScope.USER else AssistantAffectScope.ASSISTANT
            for (part in message.parts) {
                if (part !is UIMessagePart.Text || part.text.isEmpty()) continue
                // 决策结果用卡片渲染，不解析 Markdown。
                if (!user && parseDecisionResultMarkdown(part.text) != null) continue
                val content = part.text.replaceRegexes(
                    assistant = assistant,
                    scope = scope,
                    visual = true,
                )
                if (content.isEmpty()) continue
                val chunks = if (!user && splitBubbles) {
                    splitMarkdownParagraphs(content).ifEmpty { listOf(content) }
                } else {
                    listOf(content)
                }
                for (chunk in chunks) {
                    if (chunk.isEmpty() || cache.peek(chunk) != null) continue
                    currentCoroutineContext().ensureActive()
                    if (remainingChunks <= 0 || chunk.length > remainingChars) return
                    remainingChars -= chunk.length
                    remainingChunks -= 1
                    cache.getOrParse(chunk)
                }
            }
        }
    }
}
