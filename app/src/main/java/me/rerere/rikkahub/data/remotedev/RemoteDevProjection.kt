package me.rerere.rikkahub.data.remotedev

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import me.rerere.rikkahub.utils.JsonInstant

enum class RemoteDevTone { INFO, SUCCESS, WARNING, ERROR }

sealed interface RemoteDevTimelineItem {
    data class AssistantText(val text: String) : RemoteDevTimelineItem
    data class Thought(val text: String) : RemoteDevTimelineItem
    data class ToolCall(
        val toolCallId: String,
        val title: String,
        val kind: String,
        val status: String,
        val detail: String,
    ) : RemoteDevTimelineItem
    data class Approval(
        val id: String,
        val title: String,
        val kind: String,
        val detail: String,
        val options: List<RemoteDevApprovalOption>,
    ) : RemoteDevTimelineItem
    data class Artifact(
        val id: String,
        val path: String,
        val size: Long,
    ) : RemoteDevTimelineItem
    data class Verification(
        val result: RemoteDevVerificationResult,
    ) : RemoteDevTimelineItem
    data class Diff(
        val diff: RemoteDevTaskDiff,
    ) : RemoteDevTimelineItem
    data class Notice(
        val text: String,
        val tone: RemoteDevTone = RemoteDevTone.INFO,
        val code: String? = null,
    ) : RemoteDevTimelineItem
}

/**
 * Turns persisted ACP events into a compact, read-only timeline. Approval actions are
 * deliberately not resolved here: the UI compares an approval item with task.pendingApproval
 * so an old replayed approval card can never become actionable again.
 */
fun projectRemoteDevTimeline(
    task: RemoteDevTask,
    events: List<RemoteDevEvent>,
): List<RemoteDevTimelineItem> {
    val items = mutableListOf<RemoteDevTimelineItem>()
    for (event in events.sortedBy { it.sequence }) {
        when (event.type) {
            "update" -> applyAcpUpdate(items, event.data as? JsonObject ?: continue)
            "approval" -> projectApproval(items, event.data as? JsonObject ?: continue)
            "artifact" -> projectArtifact(items, event.data as? JsonObject ?: continue)
            "verification" -> projectVerification(items, event.data as? JsonObject ?: continue)
            "diff" -> projectDiff(items, event.data as? JsonObject ?: continue)
            "stop" -> projectStop(items, event.data as? JsonObject ?: continue)
            "error" -> {
                val code = (event.data as? JsonObject)?.remotedevString("code").orEmpty()
                items += RemoteDevTimelineItem.Notice(
                    text = remoteDevErrorCodeLabel(code),
                    tone = RemoteDevTone.ERROR,
                    code = code.ifBlank { null },
                )
            }
        }
    }
    val pending = task.pendingApproval
    if (pending != null) {
        val index = items.indexOfLast { it is RemoteDevTimelineItem.Approval && it.id == pending.id }
        if (index < 0) {
            items += RemoteDevTimelineItem.Approval(
                id = pending.id,
                title = "工具调用需要授权",
                kind = "",
                detail = "",
                options = pending.options,
            )
        } else {
            val existing = items[index] as RemoteDevTimelineItem.Approval
            if (existing.options.isEmpty() && pending.options.isNotEmpty()) {
                items[index] = existing.copy(options = pending.options)
            }
        }
    }
    return items
}

private fun applyAcpUpdate(items: MutableList<RemoteDevTimelineItem>, update: JsonObject) {
    when (update.remotedevString("sessionUpdate")) {
        "agent_message_chunk" -> {
            val chunk = update.extractAcpText()
            if (chunk.isEmpty()) return
            val last = items.lastOrNull()
            if (last is RemoteDevTimelineItem.AssistantText) {
                items[items.lastIndex] = last.copy(text = last.text + chunk)
            } else {
                items += RemoteDevTimelineItem.AssistantText(chunk)
            }
        }
        "agent_thought_chunk" -> {
            val chunk = update.extractAcpText()
            if (chunk.isEmpty()) return
            val last = items.lastOrNull()
            if (last is RemoteDevTimelineItem.Thought) {
                items[items.lastIndex] = last.copy(text = last.text + chunk)
            } else {
                items += RemoteDevTimelineItem.Thought(chunk)
            }
        }
        "tool_call", "tool_call_update" -> {
            val toolCallId = update.remotedevString("toolCallId")
            val previousIndex = items.indexOfLast {
                it is RemoteDevTimelineItem.ToolCall &&
                    (toolCallId.isEmpty() || it.toolCallId == toolCallId)
            }
            val previous = items.getOrNull(previousIndex) as? RemoteDevTimelineItem.ToolCall
            val title = update.remotedevString("title").ifBlank { previous?.title.orEmpty() }
            val kind = update.remotedevString("kind").ifBlank { previous?.kind.orEmpty() }
            val status = update.remotedevString("status").ifBlank { previous?.status.orEmpty() }
            val detail = update.extractToolDetail().ifBlank { previous?.detail.orEmpty() }
            val next = RemoteDevTimelineItem.ToolCall(
                toolCallId = toolCallId.ifBlank { previous?.toolCallId.orEmpty() },
                title = title.ifBlank { kind.ifBlank { "工具调用" } },
                kind = kind,
                status = status,
                detail = detail,
            )
            if (previousIndex >= 0) items[previousIndex] = next else items += next
        }
        else -> Unit
    }
}

private fun projectApproval(items: MutableList<RemoteDevTimelineItem>, data: JsonObject) {
    val id = data.remotedevString("id")
    if (id.isBlank()) return
    val toolCall = data["toolCall"] as? JsonObject
    val options = (data["options"] as? JsonArray).orEmpty().mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val optionId = obj.remotedevString("optionId")
        if (optionId.isBlank()) null else RemoteDevApprovalOption(
            optionId = optionId,
            name = obj.remotedevString("name").ifBlank { optionId },
            kind = obj.remotedevString("kind"),
        )
    }.take(12)
    items += RemoteDevTimelineItem.Approval(
        id = id,
        title = toolCall?.remotedevString("title").orEmpty().ifBlank { "工具调用需要授权" },
        kind = toolCall?.remotedevString("kind").orEmpty(),
        detail = toolCall?.extractToolDetail().orEmpty(),
        options = options,
    )
}

private fun projectArtifact(items: MutableList<RemoteDevTimelineItem>, data: JsonObject) {
    val id = data.remotedevString("id")
    val path = data.remotedevString("path")
    if (id.isBlank() && path.isBlank()) return
    items += RemoteDevTimelineItem.Artifact(
        id = id,
        path = path.ifBlank { id },
        size = data["size"].remotedevLong(),
    )
}

private fun projectVerification(items: MutableList<RemoteDevTimelineItem>, data: JsonObject) {
    val result = runCatching {
        JsonInstant.decodeFromJsonElement<RemoteDevVerificationResult>(data)
    }.getOrNull() ?: return
    items += RemoteDevTimelineItem.Verification(result)
}

private fun projectDiff(items: MutableList<RemoteDevTimelineItem>, data: JsonObject) {
    val diff = runCatching {
        JsonInstant.decodeFromJsonElement<RemoteDevTaskDiff>(data)
    }.getOrNull() ?: return
    items += RemoteDevTimelineItem.Diff(diff)
}

private fun projectStop(items: MutableList<RemoteDevTimelineItem>, data: JsonObject) {
    val reason = data.remotedevString("reason")
    val completionKind = data.remotedevString("completionKind")
    if (reason == "end_turn" && (completionKind.isBlank() || completionKind == "complete")) return
    val text = when {
        reason == "max_tokens" -> "本轮达到输出上限，可继续发送或重试。"
        reason == "max_turn_requests" -> "本轮达到请求轮次上限，可继续发送或重试。"
        reason == "refusal" || completionKind == "refused" -> "模型拒绝了本轮请求。"
        reason == "cancelled" -> "本轮已取消，已有改动可能仍保留在工作区。"
        completionKind == "interrupted" -> "执行中断，工作区状态需要确认。"
        completionKind == "error" -> "适配器返回执行错误。"
        reason.isNotBlank() -> "本轮结束原因：$reason"
        else -> "本轮未正常完成。"
    }
    val tone = when {
        completionKind == "interrupted" || completionKind == "error" || reason == "refusal" -> RemoteDevTone.ERROR
        else -> RemoteDevTone.WARNING
    }
    items += RemoteDevTimelineItem.Notice(text = text, tone = tone, code = reason.takeIf { it.isNotBlank() })
}

private fun JsonObject.extractAcpText(): String = extractAcpContent(this["content"])

private fun extractAcpContent(element: JsonElement?): String = when (element) {
    is JsonPrimitive -> element.contentOrNull.orEmpty()
    is JsonObject -> element.remotedevString("text").ifBlank { extractAcpContent(element["content"]) }
    is JsonArray -> element.joinToString("\n") { extractAcpContent(it) }.trim()
    else -> ""
}

private fun JsonObject.extractToolDetail(): String {
    val content = extractAcpContent(this["content"]).trim()
    if (content.isNotEmpty()) return content
    val output = this["rawOutput"] ?: this["raw_output"]
    if (output != null && output !is kotlinx.serialization.json.JsonNull) {
        return extractAcpContent(output).ifBlank { output.toString() }
    }
    val input = this["rawInput"] ?: this["raw_input"]
    if (input != null && input !is kotlinx.serialization.json.JsonNull) {
        return extractAcpContent(input).ifBlank { input.toString() }
    }
    return ""
}

fun isRemoteDevApprovalActive(task: RemoteDevTask, approvalId: String): Boolean =
    task.state == "running" && task.pendingApproval?.id == approvalId

fun remoteDevTimelineText(items: List<RemoteDevTimelineItem>): String = buildString {
    items.forEach { item ->
        when (item) {
            is RemoteDevTimelineItem.AssistantText -> appendLine(item.text)
            is RemoteDevTimelineItem.Thought -> appendLine(item.text)
            is RemoteDevTimelineItem.ToolCall -> {
                append("[").append(item.title)
                if (item.status.isNotBlank()) append(" · ").append(item.status)
                appendLine("]")
                if (item.detail.isNotBlank()) appendLine(item.detail)
            }
            is RemoteDevTimelineItem.Approval -> appendLine("授权请求：${item.title}")
            is RemoteDevTimelineItem.Artifact -> appendLine("产物：${item.path}")
            is RemoteDevTimelineItem.Diff -> {
                appendLine("本轮改动：${item.diff.summary.fileCount} 个文件")
                if (item.diff.patch.isNotBlank()) appendLine(item.diff.patch)
            }
            is RemoteDevTimelineItem.Verification -> {
                appendLine("验证：${item.result.state}")
                item.result.commands.forEach { command ->
                    appendLine("${formatRemoteDevCommand(command.command, command.args)} -> ${command.exitCode}")
                }
            }
            is RemoteDevTimelineItem.Notice -> appendLine(item.text)
        }
    }
}.trim()
