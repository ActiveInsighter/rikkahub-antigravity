package me.rerere.rikkahub.ui.pages.agent

import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import kotlin.uuid.Uuid

/** Independent of the visible tail of the thought chain and the lifetime of its lazy list item. */
internal class AgentToolSelection private constructor(
    val messageId: Uuid,
    private val partIndex: Int,
    val tool: UIMessagePart.ServerTool,
) {
    constructor(message: UIMessage, tool: UIMessagePart.ServerTool) : this(
        message.id, message.parts.indexOfFirst { it === tool }, tool,
    )

    fun refreshed(message: UIMessage?): AgentToolSelection {
        if (message == null || message.id != messageId) return this
        val latest = if (tool.toolCallId.isNotBlank()) {
            message.parts.singleOrNull { it is UIMessagePart.ServerTool && it.toolCallId == tool.toolCallId }
                as? UIMessagePart.ServerTool
        } else {
            // Older providers omit call IDs. Never follow a different invocation just because it is last.
            (message.parts.getOrNull(partIndex) as? UIMessagePart.ServerTool)?.takeIf {
                it.toolCallId.isBlank() && it.toolName == tool.toolName && it.input == tool.input
            }
        }
        if (latest == null || latest == tool || (tool.isFinished && !latest.isFinished)) return this
        return AgentToolSelection(messageId, partIndex, latest)
    }
}
