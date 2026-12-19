package me.rerere.rikkahub.ui.pages.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentTimingsTest {
    @Test
    fun readsTotalSecondsFromRealTimingsPayload() {
        val raw = """
            {"submittedAt":"2026-12-18T01:00:00Z","totalSeconds":123.45,"status":"completed",
             "steps":[{"index":1,"type":"tool","label":"bash","elapsedSeconds":2.5,"totalSeconds":1}]}
        """.trimIndent()
        assertEquals(123.45, agentTimingTotalSeconds(raw)!!, 0.0001)
        assertEquals(parseAgentTimings(raw)!!.totalSeconds!!, agentTimingTotalSeconds(raw)!!, 0.0001)
    }

    @Test
    fun supportsStringNumbersAndMissingValues() {
        assertEquals(3.25, agentTimingTotalSeconds("""{"totalSeconds":"3.25"}""")!!, 0.0001)
        assertEquals(0.0, agentTimingTotalSeconds("""{"totalSeconds":0}""")!!, 0.0001)
        assertNull(agentTimingTotalSeconds(null))
        assertNull(agentTimingTotalSeconds(""))
        assertNull(agentTimingTotalSeconds("""{"steps":[]}"""))
        assertNull(agentTimingTotalSeconds("""{"totalSeconds":null}"""))
        // 只认顶层字段，不会误读嵌套步骤里的同名字段
        assertNull(agentTimingTotalSeconds("""{"steps":[{"totalSeconds":9.5}]}"""))
        assertNull(agentTimingTotalSeconds("""{"totalSeconds":null,"steps":[{"totalSeconds":9.5}]}"""))
    }
}
