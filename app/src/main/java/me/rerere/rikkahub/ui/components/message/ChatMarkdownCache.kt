package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessagePart
import me.rerere.bettertext.markdown.MarkdownDocument
import me.rerere.bettertext.markdown.parseMarkdown
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.ui.components.richtext.ChatCodeHighlights
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock

internal val LocalChatMarkdownCache = staticCompositionLocalOf<ChatMarkdownCache?> { null }

// The conversation owns this cache. Only immutable documents are shared, never a stream
// parser, a selection, a themed renderer or a reference to the activity.
internal class ChatMarkdownCache(
    private val maxChars: Int = 192 * 1024,
    private val maxEntries: Int = 96,
) {
    val highlights = ChatCodeHighlights()
    private val documents = LinkedHashMap<String, MarkdownDocument>(16, 0.75f, true)
    private var chars = 0

    fun document(text: String): MarkdownDocument {
        synchronized(documents) { documents[text]?.let { return it } }
        // Never make a frame wait on a background parser holding the lock.
        val parsed = parseMarkdown(text)
        if (text.length > maxChars) return parsed
        synchronized(documents) {
            documents[text]?.let { return it }
            documents[text] = parsed
            chars += text.length
            while (chars > maxChars || documents.size > maxEntries) {
                val oldest = documents.keys.iterator()
                chars -= oldest.next().length
                oldest.remove()
            }
        }
        return parsed
    }

    suspend fun prefetch(
        nodes: List<MessageNode>,
        indices: List<Int>,
        assistant: Assistant?,
        splitBubbles: Boolean,
    ) = withContext(Dispatchers.Default) {
        var budget = 96 * 1024
        var remaining = 48
        for (index in indices) {
            val node = nodes.getOrNull(index) ?: continue
            val message = node.messages.getOrNull(node.selectIndex) ?: continue
            val user = message.role == MessageRole.USER
            val scope = if (user) AssistantAffectScope.USER else AssistantAffectScope.ASSISTANT
            for (part in message.parts) {
                ensureActive()
                if (part !is UIMessagePart.Text || part.text.isEmpty() || part.text.length > budget) continue
                budget -= part.text.length
                val content = part.text.replaceRegexes(assistant, scope, visual = true)
                val chunks = if (!user && splitBubbles) splitMarkdownParagraphs(content) else listOf(content)
                for (chunk in chunks) {
                    ensureActive()
                    if (remaining-- == 0) return@withContext
                    // Speculative work on an offscreen message must not prevent opening the thread.
                    try {
                        document(chunk)
                    } catch (_: Exception) {
                        ensureActive()
                    }
                }
            }
        }
    }
}

@Composable
internal fun MessageMarkdown(
    content: String,
    onClickCitation: (String) -> Unit,
    streaming: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val cache = LocalChatMarkdownCache.current
    // If this part was streaming, let BetterText finish it incrementally in
    // the background instead of synchronously reparsing the entire final reply.
    val startedStreaming = remember { streaming }
    if (startedStreaming || streaming || cache == null) {
        MarkdownBlock(content, modifier, streaming = streaming, onClickCitation = onClickCitation)
    } else {
        // Keep real geometry on a cold miss. A placeholder above the viewport
        // would shift the scroll position when replaced by the full reply.
        val document = remember(cache, content) { cache.document(content) }
        MarkdownBlock(document, modifier, onClickCitation = onClickCitation)
    }
}

@Composable
internal fun PrefetchChatMarkdown(
    state: LazyListState,
    nodes: List<MessageNode>,
    assistant: Assistant?,
    splitBubbles: Boolean,
    loading: Boolean,
) {
    val cache = LocalChatMarkdownCache.current ?: return
    val currentNodes by rememberUpdatedState(nodes)
    val generating by rememberUpdatedState(loading)
    LaunchedEffect(cache, state, assistant?.regexes, splitBubbles) {
        // Emit only on message boundaries. Start with older history at the bottom.
        snapshotFlow {
            val visible = state.layoutInfo.visibleItemsInfo
            val first = visible.firstOrNull()?.index ?: return@snapshotFlow null
            first..visible.last().index
        }.collectLatest { range ->
            if (range == null) return@collectLatest
            val messages = currentNodes
            val last = if (generating) messages.lastIndex - 1 else messages.lastIndex
            val indices = buildList {
                for (distance in 1..4) {
                    add(range.first - distance)
                    add(range.last + distance)
                }
            }
            cache.prefetch(messages, indices.filter { it in 0..last }, assistant, splitBubbles)
        }
    }
}
