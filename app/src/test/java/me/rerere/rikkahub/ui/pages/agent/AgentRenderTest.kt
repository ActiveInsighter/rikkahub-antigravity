package me.rerere.rikkahub.ui.pages.agent

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import me.rerere.rikkahub.ui.components.richtext.ChatCodeHighlights
import me.rerere.rikkahub.ui.components.richtext.HighlightKey
import me.rerere.rikkahub.ui.theme.AtomOneDarkPalette
import me.rerere.rikkahub.ui.theme.AtomOneLightPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRenderTest {
    @Test
    fun timingBadgeReadsOnlyTheTotal() {
        val raw = """{"steps":[{"index":1,"label":"step","elapsedSeconds":2.1}],"totalSeconds":12.5}"""
        assertEquals(parseAgentTimings(raw)?.totalSeconds, agentTotalSeconds(raw))
        assertEquals(12.5, agentTotalSeconds(raw))
        assertNull(agentTotalSeconds("bad"))
        assertNull(agentTotalSeconds("""{"steps":[]}"""))
    }

    @Test
    fun parallelHighlightsKeepTextAndOnlyCacheCompletedBlocks() = runBlocking {
        val cache = ChatCodeHighlights()
        val key = HighlightKey("val n = 42", "kotlin", AtomOneDarkPalette)
        cache.highlight(key, retain = false)
        assertNull(cache.get(key))
        val results = (1..12).map { n ->
            async {
                val input = key.copy(code = "val n = $n")
                val result = cache.highlight(input, retain = true)
                assertEquals(input.code, result.text)
                assertSame(result, cache.get(input))
                assertNull(cache.get(input.copy(colors = AtomOneLightPalette)))
                result
            }
        }.awaitAll()
        assertTrue(results.all { it.spanStyles.isNotEmpty() })
    }
}
