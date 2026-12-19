package me.rerere.rikkahub.ui.components.richtext

import kotlinx.coroutines.runBlocking
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.bettertext.markdown.parseMarkdown
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.ui.components.message.prefetchMarkdownAround
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class MarkdownDocumentCacheTest {
    @Test
    fun completedTextMatchesBetterTextAndSurvivesRowDisposal() {
        val cache = MarkdownDocumentCache()
        val text = "### 标题\n\n**正文**\n\n```kt\nval answer = 42\n```"
        val document = cache.getOrParse(text)
        assertSame(document, cache.peek(text))
        assertSame(document, cache.getOrParse(text))
        assertNotSame(document, cache.getOrParse("$text!"))
        assertNotSame(document, MarkdownDocumentCache().getOrParse(text))
    }

    @Test
    fun evictsLeastRecentlyUsedByBothSizeAndCount() {
        val cache = MarkdownDocumentCache(maxChars = 8, maxEntries = 2)
        val a = cache.getOrParse("a")
        val b = cache.getOrParse("b")
        assertSame(a, cache.getOrParse("a"))
        cache.getOrParse("c")
        assertSame(a, cache.getOrParse("a"))
        assertNull(cache.peek("b"))
        cache.getOrParse("12345678")
        assertNull(cache.peek("a"))
        // 超过单个上限的文档不入缓存，直接解析返回
        val huge = "123456789"
        assertNotSame(cache.getOrParse(huge), cache.getOrParse(huge))
        assertNull(cache.peek(huge))
    }

    @Test
    fun parsesSameDocumentAsBetterText() {
        val text = "# Title\n\n- a\n- b\n\n> quote\n\n`code`"
        val cache = MarkdownDocumentCache()
        assertEquals(parseMarkdown(text).blocks.size, cache.getOrParse(text).blocks.size)
        assertEquals(parseMarkdown(text), cache.getOrParse(text))
    }

    private fun node(text: String, role: MessageRole = MessageRole.ASSISTANT): MessageNode = MessageNode(
        messages = listOf(UIMessage(role = role, parts = listOf(UIMessagePart.Text(text)))),
        selectIndex = 0,
    )

    @Test
    fun prefetchesMessagesAroundVisibleRangeOnBackground() = runBlocking {
        val cache = MarkdownDocumentCache()
        val nodes = List(48) { index -> node("message **$index**") }
        prefetchMarkdownAround(
            cache = cache,
            nodes = nodes,
            assistant = null,
            splitBubbles = false,
            visible = 24..24,
        )
        // 当前可见及前后 16 条消息已预热
        for (index in 8..40) {
            assertNotNull("message $index should be prefetched", cache.peek("message **$index**"))
        }
        // 距离过远的消息不占用预算
        assertNull(cache.peek("message **7**"))
        assertNull(cache.peek("message **41**"))
    }

    @Test
    fun prefetchSplitsAssistantParagraphsButNotUserMessages() = runBlocking {
        val cache = MarkdownDocumentCache()
        val nodes = listOf(
            node("第一段\n\n第二段"),
            node("当前"),
            node("用户第一段\n\n用户第二段", role = MessageRole.USER),
            node("决策前"),
        )
        // 决策结果卡片不解析 Markdown
        val decisionNode = MessageNode(
            messages = listOf(
                UIMessage(
                    role = MessageRole.ASSISTANT,
                    parts = listOf(UIMessagePart.Text("### 结构化决策结果 `m`\n\n```json\n{\"ok\":true}\n```")),
                )
            ),
            selectIndex = 0,
        )
        prefetchMarkdownAround(
            cache = cache,
            nodes = nodes + decisionNode,
            assistant = null,
            splitBubbles = true,
            visible = 1..1,
        )
        assertNotNull(cache.peek("第一段"))
        assertNotNull(cache.peek("第二段"))
        assertNull(cache.peek("第一段\n\n第二段"))
        assertNotNull(cache.peek("用户第一段\n\n用户第二段"))
        assertNull(cache.peek("用户第一段"))
        assertNull(cache.peek("### 结构化决策结果 `m`\n\n```json\n{\"ok\":true}\n```"))
    }
}
