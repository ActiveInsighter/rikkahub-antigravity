package me.rerere.rikkahub.ui.components.message

import me.rerere.bettertext.markdown.parseMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class ChatMarkdownCacheTest {
    @Test
    fun completedTextMatchesBetterTextAndSurvivesRowDisposal() {
        val cache = ChatMarkdownCache()
        val text = "### 标题\n\n**正文**\n\n```kt\nval answer = 42\n```"
        val document = cache.document(text)
        assertEquals(parseMarkdown(text), document)
        assertSame(document, cache.document(text))
        assertNotSame(document, cache.document("$text!"))
        assertNotSame(document, ChatMarkdownCache().document(text))
    }

    @Test
    fun evictsLeastRecentlyUsedByBothSizeAndCount() {
        val cache = ChatMarkdownCache(maxChars = 8, maxEntries = 2)
        val a = cache.document("a")
        val b = cache.document("b")
        assertSame(a, cache.document("a"))
        cache.document("c")
        assertSame(a, cache.document("a"))
        assertNotSame(b, cache.document("b"))
        cache.document("12345678")
        assertNotSame(a, cache.document("a"))
        assertNotSame(cache.document("123456789"), cache.document("123456789"))
    }
}
