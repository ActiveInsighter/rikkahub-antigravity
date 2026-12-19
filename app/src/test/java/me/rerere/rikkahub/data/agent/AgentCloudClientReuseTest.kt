package me.rerere.rikkahub.data.agent

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.ServerToolStatus
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class AgentCloudClientReuseTest {
    private fun tool(id: String, output: String) = UIMessagePart.ServerTool(
        toolCallId = id,
        toolName = "bash",
        input = buildJsonObject { put("command", "echo $id") },
        output = buildJsonObject { put("stdout", output) },
        status = ServerToolStatus.COMPLETED,
    )

    private fun message(parts: List<UIMessagePart>) = UIMessage(
        role = MessageRole.ASSISTANT,
        parts = parts,
    )

    @Test
    fun identicalFreshMessageReusesPreviousInstance() {
        val previous = message(listOf(UIMessagePart.Text("thinking"), tool("t1", "a"), UIMessagePart.Text("answer")))
        // 真实同步里复用同一个 messageId，其余字段相同；只有 parts 是重新从 JSON 解出来的新实例
        val fresh = previous.copy(
            parts = listOf(UIMessagePart.Text("thinking"), tool("t1", "a"), UIMessagePart.Text("answer")),
        )
        assertNotSame(previous, fresh)
        assertSame(previous, reuseUnchangedParts(previous, fresh))
    }

    @Test
    fun changedTailReusesUnchangedPrefixInstances() {
        val oldText = UIMessagePart.Text("thinking")
        val oldTool = tool("t1", "large-output")
        val previous = message(listOf(oldText, oldTool, UIMessagePart.Text("ans")))
        val freshTool = tool("t1", "large-output")
        val fresh = previous.copy(
            parts = listOf(UIMessagePart.Text("thinking"), freshTool, UIMessagePart.Text("answer")),
        )
        val merged = reuseUnchangedParts(previous, fresh)
        assertNotSame(previous, merged)
        assertSame(oldText, merged.parts[0])
        assertSame(oldTool, merged.parts[1])
        assertEquals(UIMessagePart.Text("answer"), merged.parts[2])
    }

    @Test
    fun changedToolOutputIsNotReused() {
        val previous = message(listOf(tool("t1", "old"), UIMessagePart.Text("ans")))
        val fresh = previous.copy(parts = listOf(tool("t1", "new"), UIMessagePart.Text("ans")))
        val merged = reuseUnchangedParts(previous, fresh)
        assertNotSame(previous.parts[0], merged.parts[0])
        assertEquals("""{"stdout":"new"}""", (merged.parts[0] as UIMessagePart.ServerTool).output.toString())
        assertSame(previous.parts[1], merged.parts[1])
        assertEquals("""{"stdout":"old"}""", (previous.parts[0] as UIMessagePart.ServerTool).output.toString())
    }

    @Test
    fun nullPreviousReturnsFresh() {
        val fresh = message(listOf(UIMessagePart.Text("a")))
        assertSame(fresh, reuseUnchangedParts(null, fresh))
    }
}
