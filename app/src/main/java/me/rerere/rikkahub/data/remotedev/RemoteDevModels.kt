package me.rerere.rikkahub.data.remotedev

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Config keys accepted by the remote-agent task API. */
val REMOTE_DEV_CONFIG_KEYS = setOf("model", "thought_level")

@Serializable
data class RemoteDevMachineProject(
    val projectId: String = "",
    val name: String = "",
    val agents: List<String> = emptyList(),
    val localRepoKey: String = "",
)

@Serializable
data class RemoteDevMachine(
    val id: String = "",
    val name: String = "",
    val enabled: Boolean = false,
    val lastSeen: Long = 0L,
    val runtimeVersion: String? = null,
    val concurrency: Int = 0,
    val agents: List<String> = emptyList(),
    val projects: List<RemoteDevMachineProject> = emptyList(),
)

@Serializable
data class RemoteDevProject(
    val id: String = "",
    val name: String = "",
    val agents: List<String> = emptyList(),
)

@Serializable
data class RemoteDevSession(
    val id: String = "",
    val projectId: String = "",
    val agent: String = "",
    val title: String = "",
    val options: JsonElement? = null,
    val updated: String = "",
    val machineId: String? = null,
    val recoveryRequired: Boolean = false,
    val runtimeVersion: String? = null,
)

@Serializable
data class RemoteDevApprovalOption(
    val optionId: String = "",
    val name: String = "",
    val kind: String = "",
)

@Serializable
data class RemoteDevPendingApproval(
    val id: String = "",
    val options: List<RemoteDevApprovalOption> = emptyList(),
)

@Serializable
data class RemoteDevVerificationSpec(
    val command: String = "",
    val args: List<String> = emptyList(),
    val timeoutSeconds: Int = 600,
)

@Serializable
data class RemoteDevVerificationCommandResult(
    val command: String = "",
    val args: List<String> = emptyList(),
    val exitCode: Int? = null,
    val signal: String? = null,
    val durationMs: Long = 0L,
    val timedOut: Boolean = false,
    val skipped: Boolean = false,
    val error: String? = null,
    val stdout: String = "",
    val stderr: String = "",
    val outputTruncated: Boolean = false,
)

@Serializable
data class RemoteDevVerificationResult(
    val state: String = "",
    val commands: List<RemoteDevVerificationCommandResult> = emptyList(),
    val error: String? = null,
)

@Serializable
data class RemoteDevDiffFile(
    val path: String = "",
    val status: String = "",
    val from: String? = null,
    val additions: Int? = null,
    val deletions: Int? = null,
)

@Serializable
data class RemoteDevDiffSummary(
    val files: List<RemoteDevDiffFile> = emptyList(),
    val additions: Int = 0,
    val deletions: Int = 0,
    val fileCount: Int = 0,
    val truncated: Boolean = false,
    val patchTruncated: Boolean = false,
)

@Serializable
data class RemoteDevTaskDiff(
    val available: Boolean = false,
    val taskId: String = "",
    val baseSha: String? = null,
    val startSnapshot: String? = null,
    val endSnapshot: String? = null,
    val summary: RemoteDevDiffSummary = RemoteDevDiffSummary(),
    val patch: String = "",
    val truncated: Boolean = false,
    val error: String? = null,
)

@Serializable
data class RemoteDevTask(
    val id: String = "",
    val sessionId: String = "",
    val machineId: String? = null,
    val prompt: String = "",
    val state: String = "",
    val runAt: Long = 0L,
    val retryOf: String? = null,
    val config: Map<String, String> = emptyMap(),
    val cursor: Long = 0L,
    val created: String = "",
    val stopReason: String? = null,
    val completionKind: String? = null,
    val verification: List<RemoteDevVerificationSpec> = emptyList(),
    val verificationState: String? = null,
    val pendingApproval: RemoteDevPendingApproval? = null,
) {
    val isActive: Boolean
        get() = state in ACTIVE_REMOTE_DEV_STATES

    val isTerminal: Boolean
        get() = state in TERMINAL_REMOTE_DEV_STATES

    val canRetry: Boolean
        get() = state in RETRYABLE_REMOTE_DEV_STATES
}

val ACTIVE_REMOTE_DEV_STATES = setOf("scheduled", "queued", "running", "canceling")
val TERMINAL_REMOTE_DEV_STATES = setOf("succeeded", "failed", "canceled", "interrupted")
val RETRYABLE_REMOTE_DEV_STATES = setOf("failed", "canceled", "interrupted")

@Serializable
data class RemoteDevEvent(
    val sequence: Long = 0L,
    val type: String = "",
    val data: JsonElement? = null,
)

@Serializable
data class RemoteDevEventPage(
    val items: List<RemoteDevEvent> = emptyList(),
    val cursor: Long = 0L,
    val state: String = "",
    val done: Boolean = false,
)

@Serializable
data class RemoteDevPage<T>(
    val items: List<T> = emptyList(),
    val nextPage: Int? = null,
)

data class RemoteDevConfigChoice(
    val value: String,
    val name: String,
)

data class RemoteDevConfigOption(
    val id: String,
    val name: String,
    val category: String,
    val currentValue: String,
    val choices: List<RemoteDevConfigChoice>,
) {
    /** The key accepted by the task config endpoint. */
    val configKey: String
        get() = when {
            category in REMOTE_DEV_CONFIG_KEYS -> category
            id in REMOTE_DEV_CONFIG_KEYS -> id
            else -> category.ifBlank { id }
        }

    val acceptedByTaskApi: Boolean
        get() = configKey in REMOTE_DEV_CONFIG_KEYS
}

data class RemoteDevNotice(
    val message: String,
    val isError: Boolean = false,
    val id: Long = System.nanoTime(),
)

fun JsonObject.remotedevString(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

fun JsonElement?.remotedevString(): String =
    (this as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

fun JsonElement?.remotedevLong(): Long =
    (this as? JsonPrimitive)?.longOrNull ?: 0L

fun JsonElement?.remotedevBoolean(): Boolean =
    (this as? JsonPrimitive)?.booleanOrNull ?: false

fun JsonElement?.remotedevObject(): JsonObject? = this as? JsonObject

fun JsonElement?.remotedevArray(): JsonArray? = this as? JsonArray

fun parseRemoteDevConfigOptions(raw: JsonElement?): List<RemoteDevConfigOption> {
    val array = raw as? JsonArray ?: return emptyList()
    return array.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val category = obj.remotedevString("category")
        val id = obj.remotedevString("id").ifBlank { category }
        if (id.isBlank() && category.isBlank()) return@mapNotNull null
        val name = obj.remotedevString("name").ifBlank { category.ifBlank { id } }
        val current = (obj["currentValue"] ?: obj["current_value"]).remotedevString()
        val choices = (obj["options"] as? JsonArray).orEmpty().mapNotNull { choiceElement ->
            when (choiceElement) {
                is JsonObject -> {
                    val value = choiceElement.remotedevString("value")
                    if (value.isBlank()) null else RemoteDevConfigChoice(
                        value = value,
                        name = choiceElement.remotedevString("name").ifBlank { value },
                    )
                }
                is JsonPrimitive -> choiceElement.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                    RemoteDevConfigChoice(value = it, name = it)
                }
                else -> null
            }
        }
        RemoteDevConfigOption(
            id = id,
            name = name,
            category = category.ifBlank { id },
            currentValue = current,
            choices = choices,
        )
    }
}

/** Merge event pages while keeping a single sorted, de-duplicated timeline per task. */
fun mergeRemoteDevEvents(
    existing: List<RemoteDevEvent>,
    incoming: List<RemoteDevEvent>,
): List<RemoteDevEvent> {
    if (incoming.isEmpty()) return existing
    val bySequence = LinkedHashMap<Long, RemoteDevEvent>(existing.size + incoming.size)
    for (event in existing) bySequence[event.sequence] = event
    for (event in incoming) {
        if (event.sequence > 0) bySequence[event.sequence] = event
    }
    return bySequence.values.sortedBy { it.sequence }
}

fun remoteDevStateLabel(state: String): String = when (state) {
    "scheduled" -> "已计划"
    "queued" -> "排队中"
    "running" -> "执行中"
    "canceling" -> "取消中"
    "succeeded" -> "已完成"
    "failed" -> "失败"
    "canceled" -> "已取消"
    "interrupted" -> "已中断"
    else -> state.ifBlank { "未知" }
}

fun remoteDevCompletionLabel(task: RemoteDevTask): String? = when (task.completionKind) {
    "complete" -> "已完成"
    "incomplete" -> when (task.stopReason) {
        "max_tokens" -> "达到输出上限"
        "max_turn_requests" -> "达到轮次上限"
        else -> "未完整结束"
    }
    "refused" -> "模型拒绝"
    "canceled" -> "已取消"
    "interrupted" -> "结果不确定"
    "error" -> "执行错误"
    "failed" -> "执行失败"
    "unknown" -> "未知结束原因"
    else -> null
}

fun remoteDevErrorCodeLabel(code: String): String = when (code) {
    "execution_interrupted" -> "执行中断，工作区可能已发生变化"
    "persistence_interrupted" -> "执行结果保存中断，工作区状态未知"
    "event_stream_limit" -> "输出事件过多，执行已停止"
    "turn_timeout" -> "本轮执行超时"
    "gateway_stopped" -> "执行机器已停止"
    "canceled" -> "任务已取消"
    "execution_failed" -> "执行失败"
    "project_access_revoked" -> "项目或 Agent 权限已撤销"
    "binding_revoked" -> "机器与项目绑定已失效"
    "workspace_not_authorized" -> "工作区未授权"
    "workspace_invalid" -> "工作区校验失败"
    "workspace_missing" -> "原工作区目录不存在"
    "resume_unsupported" -> "适配器不支持恢复原会话"
    "unsupported_model" -> "当前机器不支持所选模型"
    "unsupported_thought_level" -> "当前机器不支持所选思考强度"
    "unsupported_agent" -> "当前机器未声明支持所选 Agent"
    "verification_failed" -> "验证命令执行失败"
    "verification_command_invalid" -> "验证命令无效"
    "verification_spawn_failed" -> "无法启动验证命令"
    else -> code.ifBlank { "未知错误" }
}

fun remoteDevVerificationStateLabel(state: String?): String? = when (state) {
    "passed" -> "验证通过"
    "failed" -> "验证失败"
    "skipped" -> "验证未执行"
    else -> null
}

fun remoteDevDiffStatusLabel(status: String): String = when (status) {
    "added" -> "新增"
    "deleted" -> "删除"
    "renamed" -> "重命名"
    "copied" -> "复制"
    "modified" -> "修改"
    "type_changed" -> "类型变更"
    else -> status.ifBlank { "变更" }
}

fun formatRemoteDevCommand(command: String, args: List<String>): String =
    (listOf(command) + args).joinToString(" ") { part ->
        if (part.isEmpty() || part.any { it.isWhitespace() || it in "\"'\\$" }) {
            "\"" + part.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        } else {
            part
        }
    }

fun formatRemoteDevBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KiB", kb)
    return String.format(java.util.Locale.US, "%.1f MiB", kb / 1024.0)
}

fun formatRemoteDevRelativeTime(epochMillis: Long, now: Long = System.currentTimeMillis()): String {
    if (epochMillis <= 0L) return "暂无活动"
    val delta = (now - epochMillis).coerceAtLeast(0L)
    return when {
        delta < 60_000L -> "刚刚活跃"
        delta < 3_600_000L -> "${delta / 60_000L} 分钟前活跃"
        delta < 86_400_000L -> "${delta / 3_600_000L} 小时前活跃"
        else -> "${delta / 86_400_000L} 天前活跃"
    }
}
