package me.rerere.rikkahub.data.agent

import kotlinx.serialization.json.JsonPrimitive
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.ServerToolStatus
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.ui.pages.agent.AgentToolSelection
import org.junit.Assert.assertSame
import org.junit.Test

class AgentToolSelectionTest {
    private val running = UIMessagePart.ServerTool(
        toolCallId = "a", toolName = "bash", input = JsonPrimitive("pwd"), status = ServerToolStatus.IN_PROGRESS,
    )
    private val completed = running.copy(output = JsonPrimitive("/workspace"), status = ServerToolStatus.COMPLETED)
    private val message = UIMessage(role = MessageRole.ASSISTANT, parts = listOf(running))

    @Test
    fun followsTheSameCallAndKeepsCompletedOutputAcrossGaps() {
        val initial = AgentToolSelection(message, running)
        val other = running.copy(toolCallId = "b")
        val updated = initial.refreshed(message.copy(parts = listOf(other, completed)))
        assertSame(completed, updated.tool)
        assertSame(updated, updated.refreshed(null))
        assertSame(updated, updated.refreshed(message))
        assertSame(updated, updated.refreshed(message.copy(parts = listOf(other))))
        assertSame(initial, initial.refreshed(UIMessage(role = MessageRole.ASSISTANT, parts = listOf(completed))))
        assertSame(initial, initial.refreshed(message.copy(parts = listOf(running, completed))))
    }

    @Test
    fun anonymousCallsStayAtTheirOriginalPositionAndRequireMatchingInput() {
        val first = running.copy(toolCallId = "")
        val second = first.copy(input = JsonPrimitive("ls"))
        val original = message.copy(parts = listOf(first, second))
        val selected = AgentToolSelection(original, second)
        val done = second.copy(status = ServerToolStatus.COMPLETED)
        assertSame(done, selected.refreshed(original.copy(parts = listOf(first, done, first))).tool)
        assertSame(selected, selected.refreshed(original.copy(parts = listOf(second, first))))
    }
}
