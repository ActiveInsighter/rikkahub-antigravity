package me.rerere.rikkahub.ui.components.message.tools

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import me.rerere.ai.ui.ServerToolStatus
import me.rerere.ai.ui.UIMessagePart
import me.rerere.common.http.jsonArrayOrNull
import me.rerere.common.http.jsonObjectOrNull
import me.rerere.rikkahub.utils.JsonInstant
import me.rerere.rikkahub.utils.JsonInstantPretty
import me.rerere.rikkahub.utils.generateUnifiedDiff
import me.rerere.rikkahub.utils.jsonPrimitiveOrNull
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit

enum class ServerToolCategory {
    COMMAND_EXECUTION,
    CODE_EXECUTION,
    FILE_READ,
    FILE_ADD,
    FILE_EDIT,
    FILE_DELETE,
    SEARCH_FILES,
    WEB_SEARCH,
    URL_FETCH,
    MCP_CALL,
    BUILTIN_TOOL,
    GENERIC,
}

data class CodeSnippet(
    val code: String,
    val language: String,
)

sealed interface ToolDetailSection {
    data class Metadata(val items: List<Pair<String, String>>) : ToolDetailSection
    data class Code(val label: String? = null, val code: String, val language: String) : ToolDetailSection
    data class Diff(val path: String? = null, val diff: String) : ToolDetailSection
    data class Text(val label: String? = null, val text: String, val isError: Boolean = false) : ToolDetailSection
    data class Chips(val label: String? = null, val items: List<String>) : ToolDetailSection
}

data class FormattedServerTool(
    val category: ServerToolCategory,
    val title: String,
    val subtitle: String? = null,
    val summaryCode: CodeSnippet? = null,
    val statusText: String? = null,
    val stepDurationText: String? = null,
    val isError: Boolean = false,
    val inputSections: List<ToolDetailSection> = emptyList(),
    val outputSections: List<ToolDetailSection> = emptyList(),
)

data class CompactServerToolSummary(
    val category: ServerToolCategory,
    val title: String,
    val stepDurationText: String? = null,
    val isError: Boolean = false,
    val hasDetails: Boolean = false,
)

/**
 * 紧凑模式（如 Agent 时间线列表项）只展示分类图标、简短标题、状态和耗时，
 * 无需解包长 JSON、计算 Unified Diff 或构建详情段落，避免滚动时阻塞主线程。
 */
fun formatServerToolCompact(tool: UIMessagePart.ServerTool): CompactServerToolSummary {
    val providerType = tool.metadata?.get("providerType")?.jsonPrimitiveOrNull?.contentOrNull
    val normalizedKey = normalizeToolKey(providerType?.takeIf { it.isNotBlank() } ?: tool.toolName)
    val inputObj = tool.input as? JsonObject
    val outputObj = tool.output as? JsonObject
    val isFailed = tool.status == ServerToolStatus.FAILED
    val stepDurationText = formatStepDuration(extractDurationMs(outputObj, inputObj, tool.metadata))
    val hasDetails = tool.input != null || tool.output != null

    val exitCode = outputObj?.firstString("exitCode", "exit_code", "return_code", "returncode", "status_code")
    val outcome = outputObj?.firstString("outcome", "status")
    val errorState = isFailed ||
        outputObj?.bool("is_error") == true ||
        outputObj?.bool("isError") == true ||
        (exitCode != null && exitCode != "0") ||
        outcome?.contains("FAIL", ignoreCase = true) == true ||
        outcome?.contains("ERROR", ignoreCase = true) == true

    val category = when {
        isMcpTool(tool.toolName, normalizedKey, inputObj) -> ServerToolCategory.MCP_CALL
        normalizedKey in COMMAND_TOOLS ||
            (inputObj?.firstString("command", "cmd", "command_line", "bash_command", "CommandLine") != null &&
                inputObj.firstString("code") == null) -> {
            val command = inputObj?.firstString("command", "cmd", "command_line", "bash_command", "CommandLine", "script", "input")
            val readTarget = extractReadTargetFromActions(inputObj, outputObj)
                ?: command?.let(::unwrapShellCommand)?.let(::extractReadPathFromBashCommand)
            if (!readTarget.isNullOrBlank()) ServerToolCategory.FILE_READ else ServerToolCategory.COMMAND_EXECUTION
        }
        normalizedKey in CODE_EXEC_TOOLS || inputObj?.firstString("code", "source") != null ->
            ServerToolCategory.CODE_EXECUTION
        normalizedKey in FILE_READ_TOOLS -> ServerToolCategory.FILE_READ
        normalizedKey in FILE_DELETE_TOOLS -> ServerToolCategory.FILE_DELETE
        normalizedKey in FILE_WRITE_TOOLS -> ServerToolCategory.FILE_ADD
        normalizedKey in FILE_EDIT_TOOLS ||
            outputObj?.get("changes") is JsonArray ||
            inputObj?.get("changes") is JsonArray ||
            inputObj?.get("edits") is JsonArray ||
            inputObj?.get("ReplacementChunks") is JsonArray ||
            inputObj?.firstString("diff", "patch") != null ||
            (inputObj?.firstString("old_str", "old_string", "old_text", "TargetContent") != null &&
                inputObj.firstString("new_str", "new_string", "new_text", "ReplacementContent") != null) ->
            ServerToolCategory.FILE_EDIT
        normalizedKey in SEARCH_FILES_TOOLS -> ServerToolCategory.SEARCH_FILES
        normalizedKey in WEB_SEARCH_TOOLS -> ServerToolCategory.WEB_SEARCH
        normalizedKey in URL_FETCH_TOOLS -> ServerToolCategory.URL_FETCH
        normalizedKey in BUILTIN_TOOLS -> ServerToolCategory.BUILTIN_TOOL
        else -> ServerToolCategory.GENERIC
    }

    val title = when (category) {
        ServerToolCategory.COMMAND_EXECUTION -> "执行命令"
        ServerToolCategory.CODE_EXECUTION -> "执行代码"
        ServerToolCategory.FILE_READ -> "读取文件"
        ServerToolCategory.FILE_ADD -> "新建文件"
        ServerToolCategory.FILE_EDIT -> "编辑文件"
        ServerToolCategory.FILE_DELETE -> "删除文件"
        ServerToolCategory.SEARCH_FILES -> "搜索文件"
        ServerToolCategory.WEB_SEARCH -> "网页搜索"
        ServerToolCategory.URL_FETCH -> "读取网页"
        ServerToolCategory.MCP_CALL -> {
            val serverName = inputObj?.firstString("server", "server_name", "serverName")
            val mcpToolName = inputObj?.firstString("tool", "tool_name", "toolName", "name")
                ?: tool.toolName.substringAfter("mcp__", tool.toolName)
            if (!serverName.isNullOrBlank()) "MCP: $serverName / $mcpToolName" else "MCP: $mcpToolName"
        }
        ServerToolCategory.BUILTIN_TOOL -> when (normalizedKey) {
            "agent", "task" -> "调用子代理"
            "todowrite", "todo_write", "update_plan" -> "更新任务计划"
            "todoread", "todo_read" -> "读取任务计划"
            "enterplanmode", "enter_plan_mode" -> "进入规划模式"
            "exitplanmode", "exit_plan_mode" -> "提交规划方案"
            "askuserquestion", "ask_user_question" -> "向用户提问"
            "skill" -> "加载技能"
            "slashcommand", "slash_command" -> "执行斜杠命令"
            "command_status" -> "查看命令状态"
            "send_command_input" -> "发送命令输入"
            "bashoutput", "bash_output" -> "读取后台输出"
            "killshell", "kill_shell" -> "终止后台终端"
            "view_image", "imageview" -> "查看图片"
            else -> "内置工具"
        }
        ServerToolCategory.GENERIC -> tool.toolName.ifBlank { "工具调用" }
    }

    return CompactServerToolSummary(
        category = category,
        title = title,
        stepDurationText = stepDurationText,
        isError = errorState,
        hasDetails = hasDetails,
    )
}

/**
 * 将 Claude Code CLI / Codex CLI (App-Server) / Antigravity CLI / Antigravity API (Interactions)
 * 等服务端工具的原始 JSON 入参与出参转换为结构化展示模型，避免直接向用户展示难以阅读的原始 JSON。
 */
fun formatServerTool(tool: UIMessagePart.ServerTool): FormattedServerTool {
    val providerType = tool.metadata?.get("providerType")?.jsonPrimitiveOrNull?.contentOrNull
    val normalizedTool = normalizeToolKey(providerType?.takeIf { it.isNotBlank() } ?: tool.toolName)
    val input = unwrapJsonElement(tool.input)
    val output = unwrapJsonElement(tool.output)
    val isFailed = tool.status == ServerToolStatus.FAILED
    val isLoading = tool.status == ServerToolStatus.IN_PROGRESS

    val formatted = formatToolPayload(
        rawToolName = tool.toolName,
        normalizedKey = normalizedTool,
        input = input,
        output = output,
        metadata = tool.metadata,
        isFailed = isFailed,
        isLoading = isLoading,
    )
    return formatted.copy(
        inputSections = formatted.inputSections.ifEmpty { input?.let { extractGenericSections(it) }.orEmpty() },
        outputSections = formatted.outputSections.ifEmpty { output?.let { extractGenericSections(it) }.orEmpty() },
    )
}

/**
 * 将 [ToolUIContext]（可用于未注册的普通工具或由 ServerTool 转换而来的上下文）转换为结构化展示模型。
 */
fun formatToolUIContext(context: ToolUIContext): FormattedServerTool {
    val providerType = context.tool.metadata?.get("providerType")?.jsonPrimitiveOrNull?.contentOrNull
    val normalizedKey = normalizeToolKey(providerType?.takeIf { it.isNotBlank() } ?: context.tool.toolName)
    val input = unwrapJsonElement(context.arguments)
    val rawOutputText = context.tool.output
        .filterIsInstance<UIMessagePart.Text>()
        .joinToString("\n") { it.text }
    val output = unwrapJsonElement(
        context.content?.takeUnless { it is JsonObject && it.isEmpty() && rawOutputText.isNotBlank() }
            ?: rawOutputText.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) }
    )
    val agentStatus = context.tool.metadata?.get("agentStatus")?.jsonPrimitiveOrNull?.contentOrNull
    val isFailed = agentStatus in setOf("failed", "canceled") ||
        (output as? JsonObject)?.bool("is_error") == true

    return formatToolPayload(
        rawToolName = context.tool.toolName,
        normalizedKey = normalizedKey,
        input = input,
        output = output,
        metadata = context.tool.metadata,
        isFailed = isFailed,
        isLoading = context.loading,
    )
}

private fun formatToolPayload(
    rawToolName: String,
    normalizedKey: String,
    input: JsonElement?,
    output: JsonElement?,
    metadata: JsonObject?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val inputObj = input as? JsonObject
    val outputObj = output as? JsonObject
    val rawDurationMs = extractDurationMs(outputObj, inputObj, metadata)
    val stepDurationText = formatStepDuration(rawDurationMs)

    return when {
        isMcpTool(rawToolName, normalizedKey, inputObj) ->
            formatMcpTool(rawToolName, inputObj, input, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in COMMAND_TOOLS ||
            (inputObj?.firstString("command", "cmd", "command_line", "bash_command", "CommandLine") != null &&
                inputObj.firstString("code") == null) ->
            formatCommandTool(rawToolName, normalizedKey, inputObj, input, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in CODE_EXEC_TOOLS || inputObj?.firstString("code", "source") != null ->
            formatCodeExecutionTool(rawToolName, inputObj, input, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in FILE_READ_TOOLS ->
            formatFileReadTool(rawToolName, inputObj, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in FILE_DELETE_TOOLS ->
            formatFileDeleteTool(rawToolName, inputObj, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in FILE_WRITE_TOOLS ->
            formatFileWriteTool(rawToolName, inputObj, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in FILE_EDIT_TOOLS ||
            outputObj?.get("changes") is JsonArray ||
            inputObj?.get("changes") is JsonArray ||
            inputObj?.get("edits") is JsonArray ||
            inputObj?.get("ReplacementChunks") is JsonArray ||
            inputObj?.firstString("diff", "patch") != null ||
            (inputObj?.firstString("old_str", "old_string", "old_text", "TargetContent") != null &&
                inputObj.firstString("new_str", "new_string", "new_text", "ReplacementContent") != null) ->
            formatFileEditTool(rawToolName, inputObj, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in SEARCH_FILES_TOOLS ->
            formatSearchFilesTool(rawToolName, inputObj, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in WEB_SEARCH_TOOLS ->
            formatWebSearchTool(rawToolName, inputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in URL_FETCH_TOOLS ->
            formatUrlFetchTool(rawToolName, inputObj, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        normalizedKey in BUILTIN_TOOLS ->
            formatBuiltinTool(rawToolName, normalizedKey, inputObj, input, outputObj, output, rawDurationMs, stepDurationText, isFailed, isLoading)

        else ->
            formatGenericTool(rawToolName, input, output, rawDurationMs, stepDurationText, isFailed, isLoading)
    }
}

private fun formatCommandTool(
    rawToolName: String,
    normalizedKey: String,
    inputObj: JsonObject?,
    rawInput: JsonElement?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val command = inputObj?.firstString("command", "cmd", "command_line", "bash_command", "CommandLine", "script", "input")
    val cwd = inputObj?.firstString("cwd", "workdir", "working_directory", "directory", "Cwd")
    val description = inputObj?.firstString("description", "explanation", "purpose")
    val cmdLang = if (normalizedKey == "powershell") "powershell" else "bash"

    val exitCode = outputObj?.firstString("exitCode", "exit_code", "return_code", "returncode", "status_code")
    val outcome = outputObj?.firstString("outcome", "status")
    val stdout = outputObj?.firstString("aggregatedOutput", "aggregated_output", "stdout", "output", "result")
        ?: (rawOutput as? JsonPrimitive)?.contentOrNull
    val stderr = outputObj?.firstString("stderr", "error", "error_message")

    // 三层渐进式读文件识别：1. commandActions/locations -> 2. Bash 读命令启发式 -> 3. 输出内容启发式 + bash 兜底
    val unwrappedCommand = command?.let(::unwrapShellCommand)
    val readTargetPath = extractReadTargetFromActions(inputObj, outputObj)
        ?: extractReadPathFromBashCommand(unwrappedCommand)
    val isReadFileCommand = !readTargetPath.isNullOrBlank()

    val errorState = isFailed ||
        (exitCode != null && exitCode != "0") ||
        outcome?.contains("FAIL", ignoreCase = true) == true ||
        outcome?.contains("ERROR", ignoreCase = true) == true

    val statusText = buildStatusSummary(
        isLoading = isLoading,
        isError = errorState,
        exitCode = exitCode,
        durationMs = durationMs,
        outcome = outcome,
    )

    val inputSections = buildList {
        val meta = buildList {
            readTargetPath?.let { add("目标文件" to it) }
            cwd?.let { add("工作目录" to it) }
            description?.let { add("说明" to it) }
        }
        if (meta.isNotEmpty()) add(ToolDetailSection.Metadata(meta))
        if (!command.isNullOrBlank()) {
            add(ToolDetailSection.Code(label = "命令", code = command, language = cmdLang))
        } else if (rawInput != null && inputObj == null) {
            addAll(extractGenericSections(rawInput, defaultLanguage = cmdLang))
        }
        if (inputObj != null) {
            addAll(
                extractRemainingObject(
                    inputObj,
                    excludedKeys = setOf(
                        "command", "cmd", "command_line", "bash_command", "CommandLine", "script", "input",
                        "cwd", "workdir", "working_directory", "directory", "Cwd",
                        "description", "explanation", "purpose",
                    ),
                    defaultLanguage = cmdLang,
                )
            )
        }
    }

    val outputSections = buildList {
        val meta = buildList {
            exitCode?.let { add("退出码" to it) }
            durationMs?.let { add("耗时" to "${it} ms") }
            outcome?.takeIf { exitCode == null }?.let { add("状态" to formatOutcomeLabel(it)) }
        }
        if (meta.isNotEmpty()) add(ToolDetailSection.Metadata(meta))
        val structured = stdout?.let { unwrapJsonElement(JsonPrimitive(it)) }
        if (structured is JsonObject || structured is JsonArray) {
            addAll(nestedSections(structured, "输出"))
        } else if (!stdout.isNullOrBlank()) {
            addAll(
                splitSmartTextSections(
                    text = stdout,
                    label = readTargetPath ?: "输出",
                    path = readTargetPath,
                    explicitLang = null,
                    defaultLanguage = "bash",
                    stripNumbers = isReadFileCommand,
                )
            )
        }
        if (!stderr.isNullOrBlank()) {
            add(ToolDetailSection.Text(label = "错误输出", text = stderr, isError = true))
        }
        if (outputObj != null) {
            addAll(
                extractRemainingObject(
                    outputObj,
                    excludedKeys = setOf(
                        "exitCode", "exit_code", "return_code", "returncode", "status_code",
                        "durationMs", "duration_ms", "elapsed_ms", "execution_time_ms", "outcome", "status",
                        "aggregatedOutput", "aggregated_output", "stdout", "output", "result",
                        "stderr", "error", "error_message",
                    ),
                    defaultLanguage = "bash",
                )
            )
        } else if (rawOutput != null && stdout == null) {
            addAll(extractGenericSections(rawOutput, defaultLanguage = "bash"))
        }
    }

    val firstLine = unwrappedCommand?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()
    val readFileName = readTargetPath?.fileNameOfPath()
    val category = if (isReadFileCommand) ServerToolCategory.FILE_READ else ServerToolCategory.COMMAND_EXECUTION
    val title = when {
        readFileName != null -> "读取 $readFileName"
        description != null && description.isNotBlank() && description.length <= 48 -> description
        else -> "执行命令"
    }

    return FormattedServerTool(
        category = category,
        title = title,
        subtitle = firstLine ?: cwd ?: rawToolName,
        summaryCode = firstLine?.let { CodeSnippet(it, cmdLang) },
        statusText = statusText,
        stepDurationText = stepDurationText,
        isError = errorState,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatCodeExecutionTool(
    rawToolName: String,
    inputObj: JsonObject?,
    rawInput: JsonElement?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val code = inputObj?.firstString("code", "source", "script", "program")
    val explicitLang = inputObj?.firstString("language", "lang")
    val path = inputObj?.firstString("path", "file_path", "filename")
    val detectedLang = inferCodeLanguage(
        explicitLang = explicitLang,
        path = path,
        code = code,
        defaultLanguage = "python",
    )

    val exitCode = outputObj?.firstString("exitCode", "exit_code", "return_code")
    val outcome = outputObj?.firstString("outcome", "status")
    val stdout = outputObj?.firstString("output", "stdout", "aggregatedOutput", "result")
        ?: (rawOutput as? JsonPrimitive)?.contentOrNull
    val stderr = outputObj?.firstString("stderr", "error", "error_message")

    val errorState = isFailed ||
        (exitCode != null && exitCode != "0") ||
        outcome?.contains("FAIL", ignoreCase = true) == true ||
        outcome?.contains("ERROR", ignoreCase = true) == true

    val statusText = buildStatusSummary(
        isLoading = isLoading,
        isError = errorState,
        exitCode = exitCode,
        durationMs = durationMs,
        outcome = outcome,
    )

    val inputSections = buildList {
        val meta = buildList {
            if (detectedLang != "plaintext") add("语言" to detectedLang)
            path?.let { add("文件" to it) }
        }
        if (meta.isNotEmpty()) add(ToolDetailSection.Metadata(meta))
        if (!code.isNullOrBlank()) {
            add(ToolDetailSection.Code(label = "代码", code = code, language = detectedLang))
        } else if (rawInput != null && inputObj == null) {
            addAll(extractGenericSections(rawInput))
        }
        if (inputObj != null) {
            addAll(
                extractRemainingObject(
                    inputObj,
                    excludedKeys = setOf("code", "source", "script", "program", "language", "lang", "path", "file_path", "filename"),
                )
            )
        }
    }

    val outputSections = buildList {
        val meta = buildList {
            exitCode?.let { add("退出码" to it) }
            durationMs?.let { add("耗时" to "${it} ms") }
            outcome?.takeIf { exitCode == null }?.let { add("状态" to formatOutcomeLabel(it)) }
        }
        if (meta.isNotEmpty()) add(ToolDetailSection.Metadata(meta))
        val structured = stdout?.let { unwrapJsonElement(JsonPrimitive(it)) }
        if (structured is JsonObject || structured is JsonArray) {
            addAll(nestedSections(structured, "输出"))
        } else if (!stdout.isNullOrBlank()) {
            addAll(
                splitSmartTextSections(
                    text = stdout,
                    label = "输出",
                    path = null,
                    explicitLang = null,
                    defaultLanguage = "bash",
                )
            )
        }
        if (!stderr.isNullOrBlank()) {
            add(ToolDetailSection.Text(label = "错误输出", text = stderr, isError = true))
        }
        if (outputObj != null) {
            addAll(
                extractRemainingObject(
                    outputObj,
                    excludedKeys = setOf(
                        "exitCode", "exit_code", "return_code", "durationMs", "duration_ms", "elapsed_ms", "execution_time_ms",
                        "outcome", "status", "output", "stdout", "aggregatedOutput", "result",
                        "stderr", "error", "error_message",
                    ),
                )
            )
        } else if (rawOutput != null && stdout == null) {
            addAll(extractGenericSections(rawOutput))
        }
    }

    val previewLines = code?.lines()?.take(3)?.joinToString("\n")?.takeIf { it.isNotBlank() }

    return FormattedServerTool(
        category = ServerToolCategory.CODE_EXECUTION,
        title = "执行代码 ($detectedLang)",
        subtitle = code?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim(),
        summaryCode = previewLines?.let { CodeSnippet(it, detectedLang) },
        statusText = statusText,
        stepDurationText = stepDurationText,
        isError = errorState,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatFileReadTool(
    rawToolName: String,
    inputObj: JsonObject?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val path = inputObj?.firstString("path", "file_path", "filename", "target_file", "file", "AbsolutePath")
    val startLine = inputObj?.firstString("start_line", "startLine", "StartLine", "offset", "line_start")
    val endLine = inputObj?.firstString("end_line", "endLine", "EndLine", "limit", "line_end")

    val content = outputObj?.firstString("content", "text", "file_content", "data", "output")
        ?: (rawOutput as? JsonPrimitive)?.contentOrNull
    val explicitLang = outputObj?.firstString("language", "lang") ?: inputObj?.firstString("language", "lang")
    val errorMsg = outputObj?.firstString("error", "error_message")
    val lang = inferCodeLanguage(
        explicitLang = explicitLang,
        path = path,
        code = stripLineNumbersForDetection(content),
        defaultLanguage = "bash",
    )

    val errorState = isFailed || !errorMsg.isNullOrBlank()
    val lineRange = listOfNotNull(startLine, endLine).takeIf { it.isNotEmpty() }?.joinToString(" - ")

    val inputSections = buildList {
        val meta = buildList {
            path?.let { add("路径" to it) }
            lineRange?.let { add("行范围" to it) }
        }
        if (meta.isNotEmpty()) add(ToolDetailSection.Metadata(meta))
        if (inputObj != null) {
            addAll(
                extractRemainingObject(
                    inputObj,
                    excludedKeys = setOf(
                        "path", "file_path", "filename", "target_file", "file", "AbsolutePath",
                        "start_line", "startLine", "StartLine", "offset", "line_start",
                        "end_line", "endLine", "EndLine", "limit", "line_end", "language", "lang",
                    ),
                )
            )
        }
    }

    val outputSections = buildList {
        if (!errorMsg.isNullOrBlank()) {
            add(ToolDetailSection.Text(label = "错误", text = errorMsg, isError = true))
        }
        if (!content.isNullOrBlank()) {
            add(ToolDetailSection.Code(label = path ?: "文件内容", code = content, language = lang))
        } else if (rawOutput != null && errorMsg == null) {
            addAll(extractGenericSections(rawOutput))
        }
    }

    val fileName = path?.fileNameOfPath()
    return FormattedServerTool(
        category = ServerToolCategory.FILE_READ,
        title = if (fileName != null) "读取 $fileName" else "读取文件 ($rawToolName)",
        subtitle = path?.let { if (lineRange != null) "$it ($lineRange)" else it },
        statusText = buildStatusSummary(isLoading = isLoading, isError = errorState, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = errorState,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatFileDeleteTool(
    rawToolName: String,
    inputObj: JsonObject?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val path = inputObj?.firstString("path", "file_path", "filename", "target_file", "file", "TargetFile", "AbsolutePath")
    val errorMsg = outputObj?.firstString("error", "error_message")
    val message = outputObj?.firstString("message", "status", "result")
        ?: (rawOutput as? JsonPrimitive)?.contentOrNull
    val errorState = isFailed || !errorMsg.isNullOrBlank()

    val inputSections = buildList {
        path?.let { add(ToolDetailSection.Metadata(listOf("路径" to it))) }
        if (inputObj != null) {
            addAll(
                extractRemainingObject(
                    inputObj,
                    excludedKeys = setOf("path", "file_path", "filename", "target_file", "file", "TargetFile", "AbsolutePath"),
                )
            )
        }
    }

    val outputSections = buildList {
        if (!errorMsg.isNullOrBlank()) add(ToolDetailSection.Text(label = "错误", text = errorMsg, isError = true))
        if (!message.isNullOrBlank()) add(ToolDetailSection.Text(label = "结果", text = message))
    }

    val fileName = path?.fileNameOfPath()
    return FormattedServerTool(
        category = ServerToolCategory.FILE_DELETE,
        title = if (fileName != null) "删除 $fileName" else "删除文件 ($rawToolName)",
        subtitle = path,
        statusText = buildStatusSummary(isLoading = isLoading, isError = errorState, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = errorState,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatFileWriteTool(
    rawToolName: String,
    inputObj: JsonObject?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val path = inputObj?.firstString("path", "file_path", "filename", "target_file", "file", "TargetFile")
    val content = inputObj?.firstString("content", "text", "code", "data", "CodeContent")
    val explicitLang = inputObj?.firstString("language", "lang")
    val lang = inferCodeLanguage(explicitLang = explicitLang, path = path, code = content, defaultLanguage = "bash")

    val errorMsg = outputObj?.firstString("error", "error_message")
    val message = outputObj?.firstString("message", "status", "result")
        ?: (rawOutput as? JsonPrimitive)?.contentOrNull
    val errorState = isFailed || !errorMsg.isNullOrBlank()

    val inputSections = buildList {
        path?.let { add(ToolDetailSection.Metadata(listOf("路径" to it))) }
        if (!content.isNullOrBlank()) {
            add(ToolDetailSection.Code(label = path ?: "写入内容", code = content, language = lang))
        }
    }

    val outputSections = buildList {
        if (!errorMsg.isNullOrBlank()) add(ToolDetailSection.Text(label = "错误", text = errorMsg, isError = true))
        if (!message.isNullOrBlank()) add(ToolDetailSection.Text(label = "结果", text = message))
        if (outputObj != null) {
            addAll(extractRemainingObject(outputObj, setOf("error", "error_message", "message", "status", "result")))
        }
    }

    val fileName = path?.fileNameOfPath()
    val isCreate = normalizeToolKey(rawToolName) in setOf("create_file", "write_to_file", "write")
    return FormattedServerTool(
        category = ServerToolCategory.FILE_ADD,
        title = when {
            fileName != null && isCreate -> "新建 $fileName"
            fileName != null -> "写入 $fileName"
            else -> "写入文件 ($rawToolName)"
        },
        subtitle = path,
        summaryCode = content?.lines()?.take(3)?.joinToString("\n")?.takeIf { it.isNotBlank() }?.let { CodeSnippet(it, lang) },
        statusText = buildStatusSummary(isLoading = isLoading, isError = errorState, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = errorState,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatFileEditTool(
    rawToolName: String,
    inputObj: JsonObject?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val path = inputObj?.firstString("path", "file_path", "filename", "target_file", "file", "TargetFile", "notebook_path")
    val inputDiff = inputObj?.firstString("diff", "patch")
    val oldStr = inputObj?.firstString("old_str", "old_string", "old_text", "search", "TargetContent")
    val newStr = inputObj?.firstString("new_str", "new_string", "new_text", "replace", "ReplacementContent", "new_source")

    // 支持 Claude MultiEdit (edits) 与 Antigravity multi_replace_file_content (ReplacementChunks)
    val multiEdits = (inputObj?.get("edits") as? JsonArray ?: inputObj?.get("ReplacementChunks") as? JsonArray)
        .orEmpty()
        .mapNotNull { it as? JsonObject }
        .mapNotNull { chunk ->
            val oldChunk = chunk.firstString("old_string", "old_str", "TargetContent")
            val newChunk = chunk.firstString("new_string", "new_str", "ReplacementContent")
            if (oldChunk != null && newChunk != null) {
                generateUnifiedDiff(oldChunk, newChunk, path ?: "file")
            } else {
                null
            }
        }

    val computedDiff = inputDiff ?: if (oldStr != null && newStr != null) {
        generateUnifiedDiff(oldStr, newStr, path ?: "file")
    } else if (multiEdits.isNotEmpty()) {
        multiEdits.joinToString("\n")
    } else {
        null
    }

    val outputDiff = outputObj?.firstString("diff", "patch")
    val changes = (outputObj?.get("changes") as? JsonArray ?: inputObj?.get("changes") as? JsonArray)
        .orEmpty()
        .mapNotNull { it as? JsonObject }

    // 识别 Codex fileChange / apply_patch 的增/删/改类型
    val changeKinds = changes.mapNotNull { extractChangeKind(it["kind"]) }
    val patchKinds = detectPatchChangeKinds(computedDiff ?: outputDiff)
    val resolvedCategory = when {
        changeKinds.isNotEmpty() && changeKinds.all { it == "add" } -> ServerToolCategory.FILE_ADD
        changeKinds.isNotEmpty() && changeKinds.all { it == "delete" } -> ServerToolCategory.FILE_DELETE
        patchKinds.isNotEmpty() && patchKinds.all { it == "add" } -> ServerToolCategory.FILE_ADD
        patchKinds.isNotEmpty() && patchKinds.all { it == "delete" } -> ServerToolCategory.FILE_DELETE
        else -> ServerToolCategory.FILE_EDIT
    }

    val errorMsg = outputObj?.firstString("error", "error_message")
    val message = outputObj?.firstString("message", "status", "result")
        ?: (rawOutput as? JsonPrimitive)?.contentOrNull
    val errorState = isFailed || !errorMsg.isNullOrBlank()

    val inputSections = buildList {
        path?.let { add(ToolDetailSection.Metadata(listOf("路径" to it))) }
        if (!computedDiff.isNullOrBlank()) {
            add(ToolDetailSection.Diff(path = path, diff = computedDiff))
        } else {
            val lang = inferCodeLanguage(null, path, newStr ?: oldStr, "bash")
            if (!oldStr.isNullOrBlank()) add(ToolDetailSection.Code(label = "原内容", code = oldStr, language = lang))
            if (!newStr.isNullOrBlank()) add(ToolDetailSection.Code(label = "新内容", code = newStr, language = lang))
        }
    }

    val outputSections = buildList {
        if (!errorMsg.isNullOrBlank()) add(ToolDetailSection.Text(label = "错误", text = errorMsg, isError = true))
        if (changes.isNotEmpty()) {
            changes.forEach { file ->
                val filePath = file.firstString("path", "file_path")
                val diff = file.firstString("diff", "patch")
                if (!diff.isNullOrBlank()) {
                    add(ToolDetailSection.Diff(path = filePath, diff = diff))
                } else if (file.firstString("content", "code", "new_string", "old_string") != null) {
                    addAll(nestedSections(file, filePath))
                } else if (!filePath.isNullOrBlank()) {
                    add(ToolDetailSection.Text(text = filePath))
                }
            }
        } else if (!outputDiff.isNullOrBlank()) {
            add(ToolDetailSection.Diff(path = path, diff = outputDiff))
        }
        if (!message.isNullOrBlank() && outputDiff == null) {
            add(ToolDetailSection.Text(label = "结果", text = message))
        }
    }

    val firstChangedPath = path ?: changes.firstOrNull()?.firstString("path", "file_path")
    val fileName = firstChangedPath?.fileNameOfPath()
    val title = when (resolvedCategory) {
        ServerToolCategory.FILE_ADD -> if (fileName != null) "新建 $fileName" else "新建文件 ($rawToolName)"
        ServerToolCategory.FILE_DELETE -> if (fileName != null) "删除 $fileName" else "删除文件 ($rawToolName)"
        else -> if (fileName != null) "编辑 $fileName" else "编辑文件 ($rawToolName)"
    }
    return FormattedServerTool(
        category = resolvedCategory,
        title = title,
        subtitle = firstChangedPath,
        statusText = buildStatusSummary(isLoading = isLoading, isError = errorState, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = errorState,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatSearchFilesTool(
    rawToolName: String,
    inputObj: JsonObject?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val pattern = inputObj?.firstString("pattern", "query", "regex", "glob", "search", "Query", "Pattern")
    val path = inputObj?.firstString("path", "directory", "dir", "search_path", "DirectoryPath", "SearchPath", "SearchDirectory")
    val isListDir = normalizeToolKey(rawToolName) in setOf("list_dir", "list_directory", "ls")

    val inputSections = buildList {
        val meta = buildList {
            pattern?.let { add("关键词" to it) }
            path?.let { add("路径" to it) }
        }
        if (meta.isNotEmpty()) add(ToolDetailSection.Metadata(meta))
    }

    val outputSections = buildList {
        val textOutput = outputObj?.firstString("output", "content", "result")
            ?: (rawOutput as? JsonPrimitive)?.contentOrNull
        val items = outputObj?.get("matches")?.jsonArrayOrNull
            ?: outputObj?.get("files")?.jsonArrayOrNull
            ?: outputObj?.get("entries")?.jsonArrayOrNull
            ?: outputObj?.get("results")?.jsonArrayOrNull
            ?: (rawOutput as? JsonArray)

        if (items != null && items.isNotEmpty()) {
            val formattedList = items.joinToString("\n") { el ->
                when (el) {
                    is JsonPrimitive -> el.contentOrNull ?: el.toString()
                    is JsonObject -> {
                        val file = el.firstString("path", "file", "filename", "name")
                        val line = el.firstString("line", "line_number")
                        val text = el.firstString("text", "content", "line_content", "match")
                        listOfNotNull(
                            listOfNotNull(file, line).joinToString(":").takeIf { it.isNotBlank() },
                            text?.trim(),
                        ).joinToString("  ")
                    }
                    else -> el.toString()
                }
            }
            add(ToolDetailSection.Code(label = "匹配结果 (${items.size})", code = formattedList, language = "bash"))
        } else if (!textOutput.isNullOrBlank()) {
            add(ToolDetailSection.Code(label = "结果", code = textOutput, language = "bash"))
        } else if (rawOutput != null) {
            addAll(extractGenericSections(rawOutput))
        }
    }

    val title = when {
        isListDir && path != null -> "列出目录 ${path.substringAfterLast('/').ifBlank { path }}"
        isListDir -> "列出目录"
        pattern != null -> "搜索: $pattern"
        else -> "查找文件 ($rawToolName)"
    }

    return FormattedServerTool(
        category = ServerToolCategory.SEARCH_FILES,
        title = title,
        subtitle = path ?: pattern,
        statusText = buildStatusSummary(isLoading = isLoading, isError = isFailed, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = isFailed,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatWebSearchTool(
    rawToolName: String,
    inputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val queries = buildList {
        inputObj?.get("queries")?.jsonArrayOrNull?.forEach { el ->
            el.jsonPrimitiveOrNull?.contentOrNull?.takeIf { it.isNotBlank() }?.let(::add)
        }
        inputObj?.firstString("query", "q")?.let { if (it !in this) add(it) }
    }

    val inputSections = buildList {
        if (queries.isNotEmpty()) add(ToolDetailSection.Chips(label = "搜索关键词", items = queries))
    }

    val outputSections = buildList {
        val results = when (rawOutput) {
            is JsonArray -> rawOutput
            is JsonObject -> rawOutput["results"]?.jsonArrayOrNull ?: rawOutput["items"]?.jsonArrayOrNull
            else -> null
        }
        if (results != null) {
            val formattedItems = results.mapNotNull { el ->
                val obj = el.jsonObjectOrNull ?: return@mapNotNull el.jsonPrimitiveOrNull?.contentOrNull
                val title = obj.firstString("title", "name")
                val url = obj.firstString("url", "link")
                val snippet = obj.firstString("snippet", "text", "description")
                listOfNotNull(title, url, snippet).takeIf { it.isNotEmpty() }?.joinToString("\n")
            }
            if (formattedItems.isNotEmpty()) {
                add(ToolDetailSection.Text(label = "搜索结果", text = formattedItems.joinToString("\n\n")))
            } else {
                val filtered = results.filter { el ->
                    val obj = el.jsonObjectOrNull
                    obj == null || !obj.containsKey("search_suggestions") || obj.size > 1
                }
                if (filtered.isNotEmpty()) {
                    add(ToolDetailSection.Text(label = "搜索结果", text = filtered.joinToString("\n") { it.toString() }))
                }
            }
        } else if (rawOutput != null) {
            addAll(extractGenericSections(rawOutput))
        }
    }

    return FormattedServerTool(
        category = ServerToolCategory.WEB_SEARCH,
        title = if (queries.isNotEmpty()) "搜索: ${queries.first()}" else "网页搜索 ($rawToolName)",
        subtitle = queries.takeIf { it.size > 1 }?.joinToString(" · "),
        statusText = buildStatusSummary(isLoading = isLoading, isError = isFailed, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = isFailed,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatUrlFetchTool(
    rawToolName: String,
    inputObj: JsonObject?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val urls = buildList {
        inputObj?.get("urls")?.jsonArrayOrNull?.forEach { el ->
            el.jsonPrimitiveOrNull?.contentOrNull?.takeIf { it.isNotBlank() }?.let(::add)
        }
        inputObj?.firstString("url", "uri", "Url")?.let { if (it !in this) add(it) }
    }

    val inputSections = buildList {
        if (urls.isNotEmpty()) add(ToolDetailSection.Chips(label = "目标 URL", items = urls))
    }

    val content = outputObj?.firstString("content", "text", "markdown", "body")
        ?: (rawOutput as? JsonPrimitive)?.contentOrNull
    val title = outputObj?.firstString("title")
    val errorMsg = outputObj?.firstString("error", "error_message")
    val errorState = isFailed || !errorMsg.isNullOrBlank()

    val outputSections = buildList {
        title?.let { add(ToolDetailSection.Metadata(listOf("标题" to it))) }
        if (!errorMsg.isNullOrBlank()) add(ToolDetailSection.Text(label = "错误", text = errorMsg, isError = true))
        if (!content.isNullOrBlank()) {
            val lang = inferCodeLanguage(null, null, content, "markdown")
            add(ToolDetailSection.Code(label = "页面内容", code = content, language = lang))
        } else if (rawOutput != null && errorMsg == null) {
            addAll(extractGenericSections(rawOutput))
        }
    }

    return FormattedServerTool(
        category = ServerToolCategory.URL_FETCH,
        title = title?.take(48) ?: "读取网页 ($rawToolName)",
        subtitle = urls.firstOrNull(),
        statusText = buildStatusSummary(isLoading = isLoading, isError = errorState, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = errorState,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatMcpTool(
    rawToolName: String,
    inputObj: JsonObject?,
    rawInput: JsonElement?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val (parsedServer, parsedTool) = parseMcpNames(rawToolName)
    val serverName = inputObj?.firstString("server", "server_name", "mcp_server") ?: parsedServer
    val toolName = inputObj?.firstString("tool", "tool_name", "name") ?: parsedTool ?: rawToolName

    val argsElement = inputObj?.get("arguments")?.let(::unwrapJsonElement)
        ?: inputObj?.get("params")?.let(::unwrapJsonElement)
        ?: inputObj?.get("input")?.let(::unwrapJsonElement)

    val inputSections = buildList {
        val meta = buildList {
            serverName?.let { add("MCP 服务" to it) }
            add("工具" to toolName)
        }
        add(ToolDetailSection.Metadata(meta))
        if (argsElement != null) {
            addAll(extractGenericSections(argsElement))
        } else if (inputObj != null) {
            addAll(
                extractRemainingObject(
                    inputObj,
                    excludedKeys = setOf("server", "server_name", "mcp_server", "tool", "tool_name", "name"),
                )
            )
        } else if (rawInput != null) {
            addAll(extractGenericSections(rawInput))
        }
    }

    val errorMsg = outputObj?.firstString("error", "error_message")
    val errorState = isFailed || !errorMsg.isNullOrBlank() || outputObj?.bool("isError") == true

    val resultElement = outputObj?.get("result")?.let(::unwrapJsonElement)
        ?: outputObj?.get("content")?.let(::unwrapJsonElement)
        ?: outputObj?.get("output")?.let(::unwrapJsonElement)

    val outputSections = buildList {
        if (!errorMsg.isNullOrBlank()) {
            add(ToolDetailSection.Text(label = "错误", text = errorMsg, isError = true))
        }
        val mcpText = extractMcpContentText(resultElement ?: rawOutput)
        val structured = mcpText?.let { unwrapJsonElement(JsonPrimitive(it)) }
        if (resultElement is JsonArray && resultElement.size > 1) {
            addAll(nestedSections(resultElement, "返回结果"))
        } else if (structured is JsonObject || structured is JsonArray) {
            addAll(nestedSections(structured, "返回结果"))
        } else if (!mcpText.isNullOrBlank()) {
            addAll(
                splitSmartTextSections(
                    text = mcpText,
                    label = "返回结果",
                    path = null,
                    explicitLang = null,
                    defaultLanguage = "bash",
                )
            )
        } else if (resultElement != null) {
            addAll(extractGenericSections(resultElement))
        } else if (rawOutput != null && errorMsg == null) {
            addAll(extractGenericSections(rawOutput))
        }
    }

    val title = if (!serverName.isNullOrBlank()) "MCP: $serverName / $toolName" else "MCP: $toolName"
    val argsObj = argsElement as? JsonObject ?: inputObj
    val argSummary = argsObj?.firstString("path", "file_path", "file", "query", "url", "repo", "repository", "name", "id")
    return FormattedServerTool(
        category = ServerToolCategory.MCP_CALL,
        title = title,
        subtitle = argSummary,
        statusText = buildStatusSummary(isLoading = isLoading, isError = errorState, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = errorState,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatBuiltinTool(
    rawToolName: String,
    normalizedKey: String,
    inputObj: JsonObject?,
    rawInput: JsonElement?,
    outputObj: JsonObject?,
    rawOutput: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val description = inputObj?.firstString("description", "prompt", "skill", "command_id", "CommandId")
    val title = when (normalizedKey) {
        "agent", "task" -> description?.takeIf { it.length <= 36 }?.let { "子代理: $it" } ?: "调用子代理"
        "todowrite", "todo_write", "update_plan" -> "更新任务计划"
        "todoread", "todo_read" -> "读取任务计划"
        "enterplanmode", "enter_plan_mode" -> "进入规划模式"
        "exitplanmode", "exit_plan_mode" -> "提交规划方案"
        "askuserquestion", "ask_user_question" -> "向用户提问"
        "skill" -> description?.let { "加载技能: $it" } ?: "加载技能"
        "slashcommand", "slash_command" -> "执行斜杠命令"
        "command_status" -> "查看命令状态"
        "send_command_input" -> "发送命令输入"
        "bashoutput", "bash_output" -> "读取后台输出"
        "killshell", "kill_shell" -> "终止后台终端"
        "view_image", "imageview" -> "查看图片"
        else -> "内置工具: $rawToolName"
    }

    val inputSections = if (rawInput != null) extractGenericSections(rawInput) else emptyList()
    val outputSections = if (rawOutput != null) extractGenericSections(rawOutput) else emptyList()
    val firstMeta = inputSections.filterIsInstance<ToolDetailSection.Metadata>().firstOrNull()?.items?.firstOrNull()

    return FormattedServerTool(
        category = ServerToolCategory.BUILTIN_TOOL,
        title = title,
        subtitle = description ?: firstMeta?.let { "${it.first}: ${it.second}" },
        statusText = buildStatusSummary(isLoading = isLoading, isError = isFailed, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = isFailed,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun formatGenericTool(
    rawToolName: String,
    input: JsonElement?,
    output: JsonElement?,
    durationMs: String?,
    stepDurationText: String?,
    isFailed: Boolean,
    isLoading: Boolean,
): FormattedServerTool {
    val inputSections = if (input != null) extractGenericSections(input) else emptyList()
    val outputSections = if (output != null) extractGenericSections(output) else emptyList()
    val firstCode = inputSections.filterIsInstance<ToolDetailSection.Code>().firstOrNull()
        ?: outputSections.filterIsInstance<ToolDetailSection.Code>().firstOrNull()
    val firstMeta = inputSections.filterIsInstance<ToolDetailSection.Metadata>().firstOrNull()?.items?.firstOrNull()

    return FormattedServerTool(
        category = ServerToolCategory.GENERIC,
        title = rawToolName.ifBlank { "工具调用" },
        subtitle = firstMeta?.let { "${it.first}: ${it.second}" }
            ?: firstCode?.code?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim(),
        statusText = buildStatusSummary(isLoading = isLoading, isError = isFailed, durationMs = durationMs),
        stepDurationText = stepDurationText,
        isError = isFailed,
        inputSections = inputSections,
        outputSections = outputSections,
    )
}

private fun extractGenericSections(
    element: JsonElement,
    defaultLanguage: String = "plaintext",
): List<ToolDetailSection> = when (element) {
    is JsonNull -> emptyList()
    is JsonPrimitive -> {
        val text = element.content
        when {
            text.isBlank() -> emptyList()
            hasFencedCodeBlock(text) -> splitSmartTextSections(
                text = text,
                label = null,
                path = null,
                explicitLang = null,
                defaultLanguage = defaultLanguage,
            )
            isLikelyDiff(text) -> listOf(ToolDetailSection.Diff(path = extractPathFromDiff(text), diff = text))
            else -> {
                val lang = inferCodeLanguage(code = text, defaultLanguage = defaultLanguage)
                if (lang != "plaintext" || '\n' in text) {
                    listOf(ToolDetailSection.Code(code = text, language = lang))
                } else {
                    listOf(ToolDetailSection.Text(text = text))
                }
            }
        }
    }
    is JsonObject -> extractRemainingObject(element, emptySet(), defaultLanguage)
    is JsonArray -> nestedSections(element, null)
}

private val languageKeys = setOf(
    "python", "javascript", "typescript", "java", "kotlin", "html", "css", "sql",
    "bash", "shell", "powershell", "rust", "go", "ruby", "php", "swift", "cpp", "yaml", "xml",
)
private val fenceOpenRegex = Regex("""^\s*(`{3,}|~{3,})\s*([^\n]*)$""")
private val fenceTitleAttrRegex = Regex("""(?:title|file|path)\s*=\s*["']([^"']+)["']""")

internal data class DiffStats(val added: Int, val removed: Int)

internal fun parseDiffStats(diff: String): DiffStats {
    var added = 0
    var removed = 0
    for (line in diff.lineSequence()) {
        when {
            line.startsWith("+++") || line.startsWith("---") -> Unit
            line.startsWith("+") -> added++
            line.startsWith("-") -> removed++
        }
    }
    return DiffStats(added = added, removed = removed)
}

internal fun extractPathFromDiff(diff: String): String? {
    for (line in diff.lineSequence()) {
        when {
            line.startsWith("diff --git ") -> {
                val parts = line.split(' ')
                val bPath = parts.lastOrNull()?.removePrefix("b/")
                if (!bPath.isNullOrBlank()) return bPath
            }
            line.startsWith("+++ ") -> {
                val raw = line.removePrefix("+++ ").trim().removePrefix("b/")
                if (raw.isNotBlank() && raw != "/dev/null") return raw
            }
            line.startsWith("*** Update File: ") -> return line.removePrefix("*** Update File: ").trim().ifBlank { null }
            line.startsWith("*** Add File: ") -> return line.removePrefix("*** Add File: ").trim().ifBlank { null }
            line.startsWith("*** Delete File: ") -> return line.removePrefix("*** Delete File: ").trim().ifBlank { null }
        }
    }
    return null
}

internal fun isLikelyDiff(text: String): Boolean {
    val sample = text.trimStart()
    if (sample.startsWith("diff --git ") ||
        sample.startsWith("*** Begin Patch") ||
        sample.startsWith("*** Update File:") ||
        sample.startsWith("*** Add File:") ||
        sample.startsWith("*** Delete File:")
    ) {
        return true
    }
    val hasHeader = sample.contains("\n--- ") && sample.contains("\n+++ ") ||
        (sample.startsWith("--- ") && sample.contains("\n+++ "))
    val hasHunk = Regex("""^@@ -\d+(?:,\d+)? \+\d+(?:,\d+)? @@""", RegexOption.MULTILINE).containsMatchIn(sample)
    return hasHeader && hasHunk
}

internal fun hasFencedCodeBlock(text: String): Boolean =
    text.lineSequence().any { fenceOpenRegex.matches(it) }

/**
 * 智能拆分包含 Markdown 代码围栏（支持多段文本 + 多代码块、diff 块与未闭合流式围栏）或原生 Diff 的输出。
 */
internal fun splitSmartTextSections(
    text: String,
    label: String? = null,
    path: String? = null,
    explicitLang: String? = null,
    defaultLanguage: String = "plaintext",
    stripNumbers: Boolean = false,
): List<ToolDetailSection> {
    if (text.isBlank()) return emptyList()

    if (!hasFencedCodeBlock(text)) {
        val sample = if (stripNumbers) stripLineNumbersForDetection(text) else text
        if (explicitLang.equals("diff", ignoreCase = true) ||
            explicitLang.equals("patch", ignoreCase = true) ||
            isLikelyDiff(text)
        ) {
            return listOf(ToolDetailSection.Diff(path = path ?: extractPathFromDiff(text) ?: label, diff = text))
        }
        val lang = inferCodeLanguage(
            explicitLang = explicitLang,
            path = path,
            code = sample,
            defaultLanguage = defaultLanguage,
        )
        return listOf(ToolDetailSection.Code(label = label, code = text, language = lang))
    }

    val sections = mutableListOf<ToolDetailSection>()
    val textBuf = StringBuilder()
    val codeBuf = StringBuilder()
    var inFence = false
    var fenceChar = '`'
    var fenceLen = 3
    var fenceLang: String? = null
    var fenceLabel: String? = null

    fun flushText() {
        val prose = textBuf.toString().trim()
        textBuf.clear()
        if (prose.isNotEmpty()) {
            sections += ToolDetailSection.Text(
                label = if (sections.isEmpty()) label else null,
                text = prose,
            )
        }
    }

    fun flushCode() {
        val rawCode = codeBuf.toString().trimEnd('\r', '\n')
        codeBuf.clear()
        if (rawCode.isEmpty()) return
        val resolvedLang = inferCodeLanguage(
            explicitLang = fenceLang,
            path = fenceLabel ?: path,
            code = rawCode,
            defaultLanguage = "plaintext",
        )
        if (resolvedLang == "diff" || isLikelyDiff(rawCode)) {
            sections += ToolDetailSection.Diff(
                path = fenceLabel ?: extractPathFromDiff(rawCode) ?: path ?: label,
                diff = rawCode,
            )
        } else {
            sections += ToolDetailSection.Code(
                label = fenceLabel ?: (if (sections.isEmpty()) label else null),
                code = rawCode,
                language = resolvedLang,
            )
        }
    }

    for (line in text.lineSequence()) {
        if (!inFence) {
            val openMatch = fenceOpenRegex.matchEntire(line)
            if (openMatch != null) {
                flushText()
                val marker = openMatch.groupValues[1]
                val info = openMatch.groupValues[2].trim()
                inFence = true
                fenceChar = marker.first()
                fenceLen = marker.length
                val firstToken = info.substringBefore(' ').trim().takeIf { it.isNotEmpty() }
                val attrTitle = fenceTitleAttrRegex.find(info)?.groupValues?.getOrNull(1)?.trim()
                val colonFile = firstToken?.takeIf { ':' in it }?.substringAfter(':')?.takeIf { it.isNotBlank() }
                fenceLang = firstToken?.substringBefore(':')?.takeIf { it.isNotBlank() }
                fenceLabel = attrTitle ?: colonFile
            } else {
                if (textBuf.isNotEmpty()) textBuf.append('\n')
                textBuf.append(line)
            }
        } else {
            val trimmed = line.trim()
            val isClosing = trimmed.length >= fenceLen && trimmed.all { it == fenceChar }
            if (isClosing) {
                flushCode()
                inFence = false
                fenceLang = null
                fenceLabel = null
            } else {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(line)
            }
        }
    }
    if (inFence) {
        flushCode()
    } else {
        flushText()
    }
    return sections.ifEmpty {
        listOf(ToolDetailSection.Code(label = label, code = text, language = defaultLanguage))
    }
}

private fun extractRemainingObject(
    obj: JsonObject,
    excludedKeys: Set<String>,
    defaultLanguage: String = "plaintext",
): List<ToolDetailSection> {
    // Specialized formatters consume scalar fields, but e.g. "result" may itself be an object.
    val rest = JsonObject(obj.filterNot { (key, value) -> key in excludedKeys && value is JsonPrimitive })
    if (rest.isEmpty()) return emptyList()
    return nestedSections(rest, null, defaultLanguage, keepMetadata = true)
}

// Bound both recursion and rendered section count. Preserve unrecognized payloads as JSON.
private fun nestedSections(
    element: JsonElement,
    label: String?,
    defaultLanguage: String = "plaintext",
    keepMetadata: Boolean = false,
): List<ToolDetailSection> {
    val sections = mutableListOf<ToolDetailSection>()
    val metadata = mutableListOf<Pair<String, String>>()
    var remaining = 128

    fun visit(value: JsonElement, key: String, path: String?, lang: String?, depth: Int): Boolean {
        if (--remaining < 0 || depth > 8) return false
        val field = key.substringAfterLast('.').substringBefore('[').lowercase()
        return when (val node = unwrapJsonElement(value)) {
            null -> true
            is JsonArray -> {
                if (node.size > remaining) return false
                if (field !in CODE_LIKE_KEYS && node.all { it is JsonPrimitive && unwrapJsonElement(it) is JsonPrimitive }) {
                    remaining -= node.size
                    sections += ToolDetailSection.Chips(key, node.mapNotNull { it.jsonPrimitiveOrNull?.contentOrNull })
                    true
                } else {
                    node.withIndex().all { (i, item) -> visit(item, "$key[$i]", path, lang, depth + 1) }
                }
            }
            is JsonObject -> {
                val file = node.firstString("path", "file_path", "filePath", "file", "filename", "TargetFile") ?: path
                val language = node.firstString("language", "lang", "languageId") ?: lang
                node.entries.all { (fieldName, item) ->
                    visit(item, if (key.isEmpty()) fieldName else "$key.$fieldName", file, language, depth + 1)
                }
            }
            is JsonPrimitive -> {
                val text = node.content
                val hasFence = node.isString && hasFencedCodeBlock(text)
                val explicit = when {
                    field in languageKeys || field == "diff" || field == "patch" -> field
                    field in setOf("cmd", "command", "commandline", "command_line") -> "bash"
                    else -> lang
                }
                if (hasFence) {
                    val fallback = if (field == "script") "bash" else defaultLanguage
                    sections += splitSmartTextSections(
                        text = text,
                        label = key.ifBlank { null },
                        path = path,
                        explicitLang = explicit,
                        defaultLanguage = fallback,
                    )
                } else if (node.isString && (field in CODE_LIKE_KEYS || field in languageKeys ||
                        isLikelyDiff(text) || '\n' in text || text.length > 120 || detectLanguageFromCode(text) != null)) {
                    val fallback = if (field == "script") "bash" else defaultLanguage
                    if (field == "diff" || field == "patch" || isLikelyDiff(text)) {
                        sections += ToolDetailSection.Diff(
                            path = path ?: extractPathFromDiff(text) ?: key.ifBlank { null },
                            diff = text,
                        )
                    } else {
                        sections += ToolDetailSection.Code(
                            label = key,
                            code = text,
                            language = inferCodeLanguage(explicit, path, text, fallback),
                        )
                    }
                } else {
                    metadata += key to text
                }
                true
            }
        }
    }
    if (visit(element, label.orEmpty(), null, null, 0) && (keepMetadata || sections.any { it is ToolDetailSection.Code })) {
        if (metadata.isNotEmpty()) sections.add(0, ToolDetailSection.Metadata(metadata))
        return sections
    }
    return listOf(ToolDetailSection.Code(label, JsonInstantPretty.encodeToString(element), "json"))
}

private fun extractReadTargetFromActions(inputObj: JsonObject?, outputObj: JsonObject?): String? {
    val actions = (inputObj?.get("commandActions") as? JsonArray)
        ?: (outputObj?.get("commandActions") as? JsonArray)
        ?: (inputObj?.get("locations") as? JsonArray)
        ?: return null
    for (el in actions) {
        val obj = el as? JsonObject ?: continue
        val type = obj.firstString("type", "action", "kind")?.lowercase()
        if (type == null || type == "read" || type == "read_file") {
            val path = obj.firstString("path", "file_path", "file")
            if (!path.isNullOrBlank()) return path
        }
    }
    return null
}

private val SHELL_WRAPPER_REGEX = Regex("""^(?:(?:/usr)?/bin/)?(?:ba|z)?sh\s+-(?:l?c|c)\s+(.+)$""", RegexOption.DOT_MATCHES_ALL)

internal fun unwrapShellCommand(command: String): String {
    val trimmed = command.trim()
    val match = SHELL_WRAPPER_REGEX.matchEntire(trimmed) ?: return trimmed
    val inner = match.groupValues[1].trim()
    if (inner.length >= 2) {
        val quote = inner.first()
        if ((quote == '\'' || quote == '"') && inner.last() == quote) {
            return inner.substring(1, inner.length - 1).trim()
        }
    }
    return inner
}

/**
 * 轻量级 Bash 读文件命令启发式提取：
 * 支持 `cat src/app.ts`、`head -n 50 src/app.ts`、`sed -n '1,80p' src/app.ts`、`nl -ba src/app.ts`、
 * `cat src/app.ts | head -n 50` 等常见只读命令，避免包含重定向写入的命令。
 */
internal fun extractReadPathFromBashCommand(command: String?): String? {
    val raw = command?.let(::unwrapShellCommand)?.takeIf { it.isNotBlank() } ?: return null
    if (raw.contains('\n') || raw.contains('>') || raw.contains("<<")) return null

    // 剥离前置 cd <dir> &&
    val afterCd = raw.replace(Regex("""^cd\s+(?:"[^"]+"|'[^']+'|\S+)\s*&&\s*"""), "")
    // 对管道取第一段，若存在非只读分号/&&串联则放弃
    val firstSegment = afterCd.split('|').first().trim()
    if (firstSegment.contains("&&") || firstSegment.contains(";")) return null

    val tokens = tokenizeShellWords(firstSegment)
    if (tokens.isEmpty()) return null

    val cmd = tokens.first().substringAfterLast('/')
    if (cmd !in setOf("cat", "head", "tail", "sed", "nl", "bat", "less", "more")) return null

    var i = 1
    var sawSedQuietFlag = false
    var skippedSedScript = false
    val candidates = mutableListOf<String>()

    while (i < tokens.size) {
        val tok = tokens[i]
        when {
            tok == "--" -> {
                candidates.addAll(tokens.drop(i + 1))
                break
            }
            tok.startsWith("-") -> {
                if (cmd == "sed" && (tok == "-n" || tok.contains('n'))) {
                    sawSedQuietFlag = true
                }
                // cat 的短选项不带参数，例如 cat -n file 中的 file 是目标文件。
                if (cmd != "cat" && tok in setOf("-n", "-c", "-e", "-f", "-b", "-w", "-s") && i + 1 < tokens.size) {
                    if (tok == "-e") skippedSedScript = true
                    i += 2
                    continue
                }
            }
            cmd == "sed" && !skippedSedScript && Regex("""^['"]?\d+(?:,\d+)?p['"]?$""").matches(tok) -> {
                skippedSedScript = true
            }
            else -> candidates += tok
        }
        i++
    }

    if (cmd == "sed" && !sawSedQuietFlag && !skippedSedScript) return null
    val rawPath = candidates.singleOrNull() ?: return null
    val cleaned = rawPath.trim('"', '\'').replace(Regex(""":\d+(?:-\d+)?$"""), "")
    if (cleaned.isBlank() || cleaned.startsWith("-")) return null
    return cleaned
}

private fun tokenizeShellWords(command: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var quote: Char? = null
    for (ch in command) {
        when {
            quote != null -> {
                if (ch == quote) quote = null else current.append(ch)
            }
            ch == '"' || ch == '\'' -> quote = ch
            ch.isWhitespace() -> {
                if (current.isNotEmpty()) {
                    result += current.toString()
                    current.clear()
                }
            }
            else -> current.append(ch)
        }
    }
    if (current.isNotEmpty()) result += current.toString()
    return result
}

private fun stripLineNumbersForDetection(text: String?): String? {
    val raw = text ?: return null
    val stripped = raw.lineSequence()
        .take(30)
        .joinToString("\n") { line ->
            line.replace(Regex("""^\s*\d+[\t|:→]\s?"""), "")
        }
    return stripped.takeIf { it.isNotBlank() }
}

private fun extractMcpContentText(element: JsonElement?): String? {
    return when (element) {
        is JsonPrimitive -> element.contentOrNull
        is JsonObject -> {
            val contentArray = element["content"] as? JsonArray
            if (contentArray != null) {
                extractMcpContentText(contentArray)
            } else {
                element.firstString("text", "output", "message")
            }
        }
        is JsonArray -> {
            val texts = element.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull
                    is JsonObject -> item.firstString("text", "content")
                    else -> null
                }
            }
            texts.takeIf { it.isNotEmpty() }?.joinToString("\n")
        }
        else -> null
    }
}

private fun parseMcpNames(rawToolName: String): Pair<String?, String?> {
    val trimmed = rawToolName.trim()
    if (trimmed.startsWith("mcp__", ignoreCase = true)) {
        val rest = trimmed.substring(5)
        val sepIndex = rest.indexOf("__")
        return if (sepIndex > 0) {
            rest.substring(0, sepIndex) to rest.substring(sepIndex + 2).ifBlank { null }
        } else {
            null to rest.ifBlank { null }
        }
    }
    if (trimmed.startsWith("mcp:", ignoreCase = true) || trimmed.startsWith("mcp/", ignoreCase = true)) {
        val rest = trimmed.substring(4)
        val parts = rest.split(':', '/', limit = 2)
        return if (parts.size == 2) parts[0] to parts[1] else null to rest.ifBlank { null }
    }
    return null to null
}

private fun isMcpTool(rawToolName: String, normalizedKey: String, inputObj: JsonObject?): Boolean {
    if (normalizedKey in MCP_TOOLS) return true
    val lower = rawToolName.trim().lowercase()
    if (lower.startsWith("mcp__") || lower.startsWith("mcp:") || lower.startsWith("mcp/")) return true
    if (inputObj != null &&
        inputObj.firstString("server", "server_name", "mcp_server") != null &&
        inputObj.firstString("tool", "tool_name") != null
    ) {
        return true
    }
    return false
}

private fun extractChangeKind(kindEl: JsonElement?): String? = when (kindEl) {
    is JsonPrimitive -> kindEl.contentOrNull?.lowercase()
    is JsonObject -> kindEl.firstString("type", "kind")?.lowercase()
    else -> null
}

private fun detectPatchChangeKinds(diff: String?): List<String> {
    if (diff.isNullOrBlank()) return emptyList()
    val kinds = mutableListOf<String>()
    for (line in diff.lineSequence()) {
        when {
            line.startsWith("*** Add File:") -> kinds += "add"
            line.startsWith("*** Delete File:") -> kinds += "delete"
            line.startsWith("*** Update File:") -> kinds += "update"
        }
    }
    return kinds
}

/**
 * 若元素是包含 JSON 对象/数组的字符串原语（Antigravity 部分工具输出会序列化为 JSON 字符串），则自动解包。
 */
internal fun unwrapJsonElement(element: JsonElement?): JsonElement? {
    if (element == null || element is JsonNull) return null
    if (element is JsonPrimitive && element.isString) {
        val raw = element.content.trim()
        if ((raw.startsWith("{") && raw.endsWith("}")) || (raw.startsWith("[") && raw.endsWith("]"))) {
            runCatching { JsonInstant.parseToJsonElement(raw) }.getOrNull()?.let { return it }
        }
    }
    return element
}

/**
 * 推断代码高亮语言，支持显式语言名、文件扩展名（含 .ts / .tsx / .java / .kt / .kts）以及代码内容启发式识别。
 */
fun inferCodeLanguage(
    explicitLang: String? = null,
    path: String? = null,
    code: String? = null,
    defaultLanguage: String = "plaintext",
): String {
    normalizeLanguageName(explicitLang)?.let { return it }
    languageFromPath(path)?.let { return it }
    detectLanguageFromCode(code)?.let { return it }
    return defaultLanguage
}

private fun normalizeLanguageName(lang: String?): String? {
    val clean = lang?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
    return when (clean) {
        "kt", "kts", "kotlin" -> "kotlin"
        "java" -> "java"
        "py", "python", "python3" -> "python"
        "sh", "bash", "zsh", "shell", "fish" -> "bash"
        "js", "javascript", "mjs", "cjs", "jsx" -> "javascript"
        "ts", "typescript", "tsx", "mts", "cts" -> "typescript"
        "c", "h" -> "c"
        "cpp", "c++", "cc", "cxx", "hpp", "hxx" -> "cpp"
        "cs", "csharp", "c#" -> "csharp"
        "go", "golang" -> "go"
        "rs", "rust" -> "rust"
        "rb", "ruby" -> "ruby"
        "php" -> "php"
        "swift" -> "swift"
        "dart" -> "dart"
        "sql", "postgres", "postgresql", "mysql", "sqlite" -> "sql"
        "json", "jsonc", "jsonl", "ndjson" -> "json"
        "xml" -> "xml"
        "svg" -> "svg"
        "html", "htm", "vue", "svelte" -> "html"
        "css", "scss", "sass", "less" -> "css"
        "yaml", "yml" -> "yaml"
        "md", "markdown" -> "markdown"
        "diff", "patch" -> "diff"
        "dockerfile", "docker" -> "dockerfile"
        "powershell", "ps1", "pwsh" -> "powershell"
        "lua" -> "lua"
        "ini", "toml", "env", "dotenv", "conf", "cfg" -> "ini"
        "properties" -> "properties"
        "gradle", "groovy" -> "groovy"
        "makefile", "make" -> "makefile"
        "proto", "protobuf" -> "protobuf"
        "graphql", "gql" -> "graphql"
        "plaintext", "text", "txt", "log" -> "plaintext"
        else -> clean
    }
}

private fun languageFromPath(path: String?): String? {
    val fileName = path?.fileNameOfPath() ?: return null
    val lower = fileName.lowercase()
    when {
        lower == "dockerfile" || lower.startsWith("dockerfile.") -> return "dockerfile"
        lower == "cmakelists.txt" -> return "cmake"
        lower == "makefile" || lower == "gnumakefile" -> return "makefile"
        lower in setOf("podfile", "gemfile", "fastfile", "rakefile") -> return "ruby"
        lower == ".env" || lower.startsWith(".env.") || lower in setOf(".gitignore", ".editorconfig") -> return "ini"
        lower.endsWith(".gradle.kts") -> return "kotlin"
        lower.endsWith(".gradle") -> return "groovy"
    }
    val ext = lower.substringAfterLast('.', "")
    if (ext.isBlank() || ext == lower) return null
    return when (ext) {
        "kt", "kts" -> "kotlin"
        "java" -> "java"
        "js", "mjs", "cjs", "jsx" -> "javascript"
        "ts", "tsx", "mts", "cts" -> "typescript"
        "py", "pyi" -> "python"
        "rb" -> "ruby"
        "go" -> "go"
        "rs" -> "rust"
        "c", "h" -> "c"
        "cpp", "cc", "cxx", "hpp", "hxx" -> "cpp"
        "cs" -> "csharp"
        "swift" -> "swift"
        "dart" -> "dart"
        "php" -> "php"
        "sh", "bash", "zsh", "fish" -> "bash"
        "ps1" -> "powershell"
        "bat", "cmd" -> "batch"
        "json", "jsonc", "jsonl", "ndjson" -> "json"
        "xml", "plist", "xcconfig" -> "xml"
        "svg" -> "svg"
        "html", "htm", "vue", "svelte" -> "html"
        "css", "scss", "sass", "less" -> "css"
        "yaml", "yml" -> "yaml"
        "toml", "ini", "cfg", "conf", "env" -> "ini"
        "properties" -> "properties"
        "md", "markdown", "mdx" -> "markdown"
        "sql" -> "sql"
        "diff", "patch" -> "diff"
        "lua" -> "lua"
        "proto" -> "protobuf"
        "graphql", "gql" -> "graphql"
        "tf", "tfvars" -> "hcl"
        "zig" -> "zig"
        "ex", "exs" -> "elixir"
        "groovy" -> "groovy"
        "gradle" -> "kotlin"
        else -> null
    }
}

private fun detectLanguageFromCode(code: String?): String? {
    val raw = code?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val cleaned = stripLineNumbersForDetection(raw) ?: raw
    val lines = cleaned.lineSequence().take(48).toList()
    val firstLine = lines.firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    // 1. High-confidence structural & shebang signatures
    if (firstLine.startsWith("#!")) {
        return when {
            "python" in firstLine -> "python"
            "bash" in firstLine || "/sh" in firstLine || "zsh" in firstLine -> "bash"
            "node" in firstLine || "deno" in firstLine || "bun" in firstLine -> "javascript"
            "ruby" in firstLine -> "ruby"
            "php" in firstLine -> "php"
            else -> "bash"
        }
    }
    if (isLikelyDiff(cleaned)) return "diff"
    if ((raw.startsWith("{") && raw.endsWith("}")) || (raw.startsWith("[") && raw.endsWith("]"))) {
        if (runCatching { JsonInstant.parseToJsonElement(raw) }.isSuccess) return "json"
    }
    if (Regex("""^\s*<svg\b""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned)) return "svg"
    if (Regex("""^\s*(?:<!DOCTYPE\s+html|<html\b)""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned)) return "html"
    if (Regex("""^\s*<\?xml\b""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned)) return "xml"
    if (Regex("""^\s*FROM\s+\S+""", RegexOption.MULTILINE).containsMatchIn(cleaned) &&
        Regex("""^\s*(?:RUN|COPY|WORKDIR|CMD|ENTRYPOINT|ENV|EXPOSE)\s+""", RegexOption.MULTILINE).containsMatchIn(cleaned)
    ) {
        return "dockerfile"
    }

    // 2. Skip leading comment lines to find effective code lines
    val effectiveLines = lines.filter { line ->
        val t = line.trim()
        t.isNotEmpty() && !t.startsWith("//") && !t.startsWith("#") && !t.startsWith("--") && !t.startsWith("*") && !t.startsWith("/*")
    }
    val sample = effectiveLines.joinToString("\n").ifBlank { cleaned }
    val firstCodeLine = effectiveLines.firstOrNull()?.trim().orEmpty()

    // Direct HTML / XML tag pair check
    if (Regex("""<(?:div|span|section|article|main|header|footer|button|script|style|body)\b[^>]*>""", RegexOption.IGNORE_CASE)
            .containsMatchIn(sample) && sample.contains("</")
    ) {
        return "html"
    }
    if (Regex("""^<[A-Za-z_][\w:.-]*(?:\s+[^>]*)?>""").containsMatchIn(firstCodeLine) &&
        (sample.contains("</") || sample.contains("xmlns:") || sample.contains("/>"))
    ) {
        return "xml"
    }

    // 3. Weighted multi-signal classifier across major languages
    val scores = mutableMapOf<String, Int>()
    fun add(lang: String, weight: Int) {
        scores[lang] = (scores[lang] ?: 0) + weight
    }

    // Kotlin
    if (Regex("""\b(data\s+class|sealed\s+class|sealed\s+interface|companion\s+object|suspend\s+fun|@Composable)\b""").containsMatchIn(sample)) add("kotlin", 5)
    if (Regex("""\bfun\s+\w+\s*(?:<[^>]*>)?\s*\(""").containsMatchIn(sample)) add("kotlin", 4)
    if (sample.contains("import kotlinx.") || sample.contains("import androidx.") || sample.contains("import kotlin.")) add("kotlin", 4)
    if (Regex("""\b(?:val|var)\s+\w+\s*:\s*[A-Z]\w*""").containsMatchIn(sample)) add("kotlin", 2)
    if (Regex("""^\s*(?:plugins|dependencies|android)\s*\{""", RegexOption.MULTILINE).containsMatchIn(sample) &&
        Regex("""\b(?:implementation|testImplementation|alias)\s*\(""").containsMatchIn(sample)
    ) add("kotlin", 4)

    // Java
    if (Regex("""\b(public|private|protected)\s+(?:static\s+)?(?:final\s+)?class\s+\w+""").containsMatchIn(sample)) add("java", 5)
    if (sample.contains("public static void main") || sample.contains("System.out.print")) add("java", 5)
    if (sample.contains("import java.") || sample.contains("import javax.")) add("java", 4)
    if (Regex("""^package\s+[\w.]+;""", RegexOption.MULTILINE).containsMatchIn(sample)) add("java", 4)
    if (sample.contains("@Override")) add("java", 3)

    // Python
    if (Regex("""^(?:async\s+)?def\s+\w+\s*\([^)]*\)\s*(?:->\s*[^:]+)?:""", RegexOption.MULTILINE).containsMatchIn(sample)) add("python", 5)
    if (Regex("""^from\s+[\w.]+\s+import\s+""", RegexOption.MULTILINE).containsMatchIn(sample)) add("python", 5)
    if (Regex("""^import\s+[\w.]+(?:\s+as\s+\w+)?\s*$""", RegexOption.MULTILINE).containsMatchIn(sample)) add("python", 4)
    if (Regex("""^class\s+\w+(?:\([^)]*\))?:\s*$""", RegexOption.MULTILINE).containsMatchIn(sample)) add("python", 4)
    if (sample.contains("if __name__ ==") || sample.contains("elif ") || Regex("""\bself\.\w+""").containsMatchIn(sample)) add("python", 4)
    if (Regex("""^\s*print\s*\(""", RegexOption.MULTILINE).containsMatchIn(sample)) add("python", 3)

    // SQL
    if (Regex("""\b(?:SELECT\s+.+\s+FROM|INSERT\s+INTO|UPDATE\s+\S+\s+SET|DELETE\s+FROM|CREATE\s+(?:OR\s+REPLACE\s+)?(?:TABLE|VIEW|INDEX|FUNCTION)|ALTER\s+TABLE)\b""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).containsMatchIn(sample)) {
        add("sql", 5)
    }
    if (Regex("""^\s*WITH\s+\w+\s+AS\s*\(""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)).containsMatchIn(sample)) add("sql", 4)
    if (Regex("""\b(?:GROUP\s+BY|ORDER\s+BY|LEFT\s+JOIN|INNER\s+JOIN|WHERE\s+)\b""", RegexOption.IGNORE_CASE).containsMatchIn(sample)) add("sql", 2)

    // TypeScript & JavaScript
    val hasTsTypes = Regex("""\b(interface\s+\w+\s*\{|type\s+\w+\s*=|:\s*(?:string|number|boolean|void|unknown|never|Record<|Promise<)|as\s+const)\b""").containsMatchIn(sample)
    if (hasTsTypes) add("typescript", 5)
    if (Regex("""\bexport\s+(?:default\s+)?(?:async\s+)?(?:function|const|class|interface|type)\b""").containsMatchIn(sample)) {
        add(if (hasTsTypes) "typescript" else "javascript", 4)
    }
    if (Regex("""\bimport\s+.*\s+from\s+['"][^'"]+['"]""").containsMatchIn(sample)) {
        add(if (hasTsTypes) "typescript" else "javascript", 3)
    }
    if (Regex("""^(?:const|let|var)\s+\w+\s*=""", RegexOption.MULTILINE).containsMatchIn(sample)) {
        add(if (hasTsTypes) "typescript" else "javascript", 3)
    }
    if (sample.contains("console.log(") || Regex("""\bfunction\s+\w+\s*\(""").containsMatchIn(sample) || sample.contains("module.exports")) {
        add(if (hasTsTypes) "typescript" else "javascript", 3)
    }

    // Rust
    if (Regex("""\b(?:fn\s+\w+\s*(?:<[^>]*>)?\s*\(|let\s+mut\s+|pub\s+(?:fn|struct|enum|trait|mod)\b|impl(?:<[^>]*>)?\s+|use\s+(?:std|crate|super)::|println!\()""").containsMatchIn(sample)) {
        add("rust", 5)
    }

    // Go
    if (Regex("""^package\s+\w+\s*$""", RegexOption.MULTILINE).containsMatchIn(sample) &&
        Regex("""^func\s+(?:\([^)]+\)\s*)?\w+\s*\(""", RegexOption.MULTILINE).containsMatchIn(sample)
    ) {
        add("go", 6)
    } else if (sample.contains("fmt.Print") || sample.contains("fmt.Sprintf") || Regex("""\bfunc\s+\w+\s*\([^)]*\)\s*(?:\([^)]*\)|[\w*\[\]]+)\s*\{""").containsMatchIn(sample)) {
        add("go", 4)
    }

    // C / C++
    if (Regex("""^\s*#include\s*[<"][^>"]+[>"]""", RegexOption.MULTILINE).containsMatchIn(sample)) {
        val isCpp = sample.contains("std::") || sample.contains("nullptr") || sample.contains("template<") ||
            sample.contains("namespace ") || sample.contains("<iostream>") || sample.contains("<vector>")
        add(if (isCpp) "cpp" else "c", 5)
    }

    // CSS
    if (Regex("""@(?:media|keyframes|supports)\b|:root\s*\{""").containsMatchIn(sample)) add("css", 5)
    if (Regex("""[.#][\w-]+\s*\{[^}]*:[^}]*;""", RegexOption.DOT_MATCHES_ALL).containsMatchIn(sample)) add("css", 4)

    // YAML (key: value structure without braces/semicolons typical of C-like languages)
    val yamlKeyLines = effectiveLines.count { Regex("""^\s*[\w.-]+:\s*(?:\S.*)?$""").matches(it) }
    val yamlListLines = effectiveLines.count { Regex("""^\s+-\s+\S+""").matches(it) }
    val looksCodeBraces = sample.contains("{") && sample.contains("}") && sample.contains(";")
    if (!looksCodeBraces && yamlKeyLines >= 2 && (yamlKeyLines + yamlListLines) >= 3) {
        val hasStrongYaml = Regex("""^\s*(?:services|jobs|steps|apiVersion|kind|dependencies|on|runs-on|uses):""", RegexOption.MULTILINE)
            .containsMatchIn(sample)
        add("yaml", if (hasStrongYaml) 5 else 3)
    }

    // TOML / INI
    val hasIniSection = effectiveLines.any { Regex("""^\[[\w.-]+\]\s*$""").matches(it.trim()) }
    val iniPairs = effectiveLines.count { Regex("""^[\w.-]+\s*=\s*.+$""").matches(it.trim()) }
    if (hasIniSection && iniPairs >= 1) add("ini", 4)

    // Bash / Shell commands
    if (Regex("""^\s*(?:export\s+\w+=|set\s+-[euo]+|if\s+\[\[|for\s+\w+\s+in\b)""", RegexOption.MULTILINE).containsMatchIn(sample)) {
        add("bash", 4)
    }
    if (Regex("""^(?:git|docker|kubectl|curl|npm|pnpm|./gradlew|chmod|mkdir|grep|rg|sed|awk)\s+""", RegexOption.MULTILINE).containsMatchIn(firstCodeLine)) {
        add("bash", 3)
    }

    val best = scores.maxByOrNull { it.value } ?: return null
    return best.key.takeIf { best.value >= 3 }
}

private fun extractDurationMs(
    outputObj: JsonObject?,
    inputObj: JsonObject?,
    metadata: JsonObject?,
): String? =
    outputObj?.firstString("durationMs", "duration_ms", "elapsed_ms", "execution_time_ms")
        ?: inputObj?.firstString("durationMs", "duration_ms", "elapsed_ms")
        ?: metadata?.firstString("durationMs", "duration_ms", "elapsed_ms")

internal fun formatStepDuration(durationMsRaw: String?): String? {
    val ms = durationMsRaw?.trim()?.toDoubleOrNull()?.roundToLong() ?: return null
    if (ms <= 0L) return null
    return if (ms < 1000L) {
        "${ms}ms"
    } else {
        ms.milliseconds.toString(DurationUnit.SECONDS, 1)
    }
}

private fun buildStatusSummary(
    isLoading: Boolean,
    isError: Boolean,
    exitCode: String? = null,
    durationMs: String? = null,
    outcome: String? = null,
): String? {
    if (isLoading) return "执行中"
    val parts = buildList {
        if (exitCode != null) {
            add("退出码 $exitCode")
        } else if (outcome != null) {
            add(formatOutcomeLabel(outcome))
        } else if (isError) {
            add("失败")
        }
        durationMs?.let { add("${it} ms") }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private fun formatOutcomeLabel(outcome: String): String = when (outcome.uppercase()) {
    "OUTCOME_OK", "OK", "SUCCESS", "COMPLETED" -> "成功"
    "OUTCOME_FAILED", "FAILED", "ERROR" -> "失败"
    "OUTCOME_DEADLINE_EXCEEDED", "TIMEOUT" -> "超时"
    else -> outcome
}

private fun String.fileNameOfPath(): String =
    substringAfterLast('/').substringAfterLast('\\')

private fun normalizeToolKey(name: String): String = name.trim().lowercase()

private fun JsonObject.firstString(vararg keys: String): String? {
    for (key in keys) {
        val value = this[key]?.jsonPrimitiveOrNull?.contentOrNull
        if (!value.isNullOrBlank()) return value
    }
    return null
}

private fun JsonObject.bool(key: String): Boolean? =
    this[key]?.jsonPrimitiveOrNull?.booleanOrNull

private val COMMAND_TOOLS = setOf(
    "commandexecution", "command_execution", "bash", "powershell", "shell", "sh",
    "run_command", "execute_command", "terminal", "local_shell", "exec_command",
)

private val CODE_EXEC_TOOLS = setOf(
    "code_execution", "execute_code", "run_code", "python",
)

private val FILE_READ_TOOLS = setOf(
    "read_file", "file_read", "view_file", "view_file_outline", "view_code_item",
    "cat", "read", "get_file", "open_file",
)

private val FILE_WRITE_TOOLS = setOf(
    "write_file", "file_write", "create_file", "write", "save_file", "write_to_file",
)

private val FILE_DELETE_TOOLS = setOf(
    "delete_file", "remove_file", "file_delete", "unlink", "rm", "delete",
)

private val FILE_EDIT_TOOLS = setOf(
    "edit_file", "file_edit", "edit", "multiedit", "multi_edit",
    "replace_file_content", "multi_replace_file_content",
    "str_replace", "str_replace_editor", "notebook_edit", "notebookedit",
    "patch", "apply_patch", "file_change", "filechange", "update_file",
)

private val SEARCH_FILES_TOOLS = setOf(
    "grep", "grep_search", "search_files", "ripgrep", "rg", "find_files",
    "glob", "list_dir", "list_directory", "ls", "find_by_name", "code_search", "file_search",
)

private val WEB_SEARCH_TOOLS = setOf(
    "google_search", "web_search", "search_web", "websearch",
)

private val URL_FETCH_TOOLS = setOf(
    "url_context", "web_fetch", "webfetch", "fetch_url", "browse", "read_url", "read_url_content",
)

private val MCP_TOOLS = setOf(
    "mcptoolcall", "mcp_tool_call", "mcp_server", "mcp_tool_use", "mcp_tool_result",
)

private val BUILTIN_TOOLS = setOf(
    "agent", "task", "todowrite", "todo_write", "todoread", "todo_read",
    "update_plan", "enterplanmode", "enter_plan_mode", "exitplanmode", "exit_plan_mode",
    "askuserquestion", "ask_user_question", "skill", "slashcommand", "slash_command",
    "command_status", "send_command_input", "bashoutput", "bash_output", "killshell", "kill_shell",
    "view_image", "imageview", "collabtoolcall", "collab_tool_call",
)

private val CODE_LIKE_KEYS = setOf(
    "code", "command", "cmd", "script", "content", "output", "stdout", "stderr",
    "diff", "patch", "text", "sql", "query", "source", "program", "commandline", "command_line",
    "old_string", "new_string", "old_str", "new_str", "targetcontent", "replacementcontent", "codecontent",
)
