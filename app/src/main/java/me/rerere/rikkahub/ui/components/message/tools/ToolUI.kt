package me.rerere.rikkahub.ui.components.message.tools

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import me.rerere.ai.ui.UIMessagePart
import me.rerere.common.http.jsonObjectOrNull
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AlertCircle
import me.rerere.hugeicons.stroke.Code
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.FileEdit
import me.rerere.hugeicons.stroke.Tools
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.ui.components.richtext.CodeBlockShape
import me.rerere.rikkahub.ui.components.richtext.HighlightCodeBlock
import me.rerere.rikkahub.ui.components.richtext.ZoomableAsyncImage
import me.rerere.rikkahub.ui.theme.extendColors
import me.rerere.rikkahub.utils.jsonPrimitiveOrNull

/**
 * 工具调用的渲染上下文, 预解析好工具入参与输出, 避免各渲染器重复解析
 */
data class ToolUIContext(
    val tool: UIMessagePart.Tool,
    /** 工具入参 ([UIMessagePart.Tool.input] 的 JSON 解析结果) */
    val arguments: JsonElement,
    /** 输出文本部件解析出的 JSON, 工具未执行时为 null */
    val content: JsonElement?,
    /** 该工具调用是否在生成中 */
    val loading: Boolean,
    /** 发起该工具调用的助手, 拿不到时为 null */
    val assistant: Assistant? = null,
)

/**
 * 单个工具的 UI 渲染器
 *
 * 在 [ToolUIRegistry] 注册后, 聊天消息中对应的工具调用将使用该渲染器展示;
 * 未注册的工具 fallback 到接口的默认实现 (通用标题/图标 + 结构化详情)
 */
interface ToolUIRenderer {
    /** 渲染器对应的工具名 */
    val toolName: String

    /** 折叠步骤的图标 */
    fun icon(context: ToolUIContext): ImageVector = HugeIcons.Tools

    /** 折叠步骤的标题 */
    @Composable
    fun title(context: ToolUIContext): String =
        stringResource(R.string.chat_message_tool_call_generic, context.tool.toolName)

    /** 步骤展开时是否显示内联摘要 */
    fun hasSummary(context: ToolUIContext): Boolean = false

    /** 步骤展开时的内联摘要 */
    @Composable
    fun Summary(context: ToolUIContext) {
    }

    /** 点击步骤后的详情, 渲染在 BottomSheet 内 */
    @Composable
    fun Preview(context: ToolUIContext, onDismissRequest: () -> Unit) {
        DefaultToolPreview(context = context)
    }
}

/** 未注册工具使用的默认渲染器, 全部行为来自 [ToolUIRenderer] 的默认实现 */
private object DefaultToolUIRenderer : ToolUIRenderer {
    override val toolName: String get() = ""
}

/**
 * 工具 UI 渲染器注册表, 为新工具定制渲染时在 [renderers] 中注册即可
 */
object ToolUIRegistry {
    private val renderers: Map<String, ToolUIRenderer> = listOf(
        SearchWebToolUI,
        ScrapeWebToolUI,
        GetTimeInfoToolUI,
        ClipboardToolUI,
        TextToSpeechToolUI,
        GetScreenTimeToolUI,
        CalendarQueryToolUI,
        CalendarCreateToolUI,
        ChartDisplayToolUI,
        UseSkillToolUI,
        RecentChatsToolUI,
        ConversationSearchToolUI,
        EditFileToolUI,
        ReadFileToolUI,
        WriteFileToolUI,
        ShellToolUI,
        PhoneUseToolUI,
    ).plus(MemoryFileToolUI.all).associateBy { it.toolName }

    /** 查找工具对应的渲染器, 未注册时返回默认渲染器 */
    fun resolve(toolName: String): ToolUIRenderer = renderers[toolName] ?: DefaultToolUIRenderer
}

internal fun JsonElement?.getStringContent(key: String): String? =
    this?.jsonObjectOrNull?.get(key)?.jsonPrimitiveOrNull?.contentOrNull

/**
 * 默认工具详情: 通过格式转换层将 Antigravity / Codex / 通用工具的 JSON 入参与出参
 * 渲染为代码块、Diff、元信息与执行状态，而非直接展示原始 JSON。
 *
 * @param headerActions 标题栏右侧的附加操作区
 */
@Composable
fun DefaultToolPreview(
    context: ToolUIContext,
    headerActions: (@Composable () -> Unit)? = null,
) {
    val formatted = remember(context) { formatToolUIContext(context) }
    val images = remember(context.tool.output) {
        context.tool.output.filterIsInstance<UIMessagePart.Image>()
    }
    FormattedToolPreview(
        toolName = context.tool.toolName,
        formatted = formatted,
        truncated = (context.tool.metadata?.get("truncated") as? JsonPrimitive)?.booleanOrNull == true,
        images = images,
        headerActions = headerActions,
    )
}

@Composable
private fun FormattedToolPreview(
    toolName: String,
    formatted: FormattedServerTool,
    truncated: Boolean,
    images: List<UIMessagePart.Image>,
    headerActions: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxHeight(0.8f)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = formatted.title.ifBlank { stringResource(R.string.chat_message_tool_call_title) },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                )
                val metaParts = listOfNotNull(
                    toolName.takeIf { it.isNotBlank() },
                    formatted.statusText,
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (formatted.isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (truncated) {
                Text("部分内容已截断", style = MaterialTheme.typography.labelMedium)
            }
            headerActions?.invoke()
        }

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (formatted.inputSections.isNotEmpty()) {
                ToolSectionGroup("输入", formatted.inputSections)
            }
            if (formatted.outputSections.isNotEmpty() || images.isNotEmpty()) {
                ToolSectionGroup(if (formatted.isError) "执行异常" else "输出", formatted.outputSections)
                images.fastForEach { part ->
                    ZoomableAsyncImage(model = part.url, contentDescription = null, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
internal fun ToolSectionGroup(
    title: String,
    sections: List<ToolDetailSection>,
    isError: Boolean = false,
    onExpand: ((ToolDetailSection.Code) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val accent = if (isError) colors.error else colors.primary
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 2.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .background(accent, CircleShape),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = accent,
            )
            HorizontalDivider(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                thickness = 0.6.dp,
                color = colors.outlineVariant.copy(alpha = 0.48f),
            )
        }
        ToolDetailSections(sections, onExpand)
    }
}

@Composable
internal fun DiffStatPills(
    stats: DiffStats,
    modifier: Modifier = Modifier,
) {
    val ext = MaterialTheme.extendColors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (stats.added > 0) {
            Surface(
                shape = CircleShape,
                color = ext.green1,
                contentColor = ext.green7,
            ) {
                Text(
                    text = "+${stats.added}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        if (stats.removed > 0) {
            Surface(
                shape = CircleShape,
                color = ext.red1,
                contentColor = ext.red7,
            ) {
                Text(
                    text = "-${stats.removed}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolDetailSections(
    sections: List<ToolDetailSection>,
    onExpand: ((ToolDetailSection.Code) -> Unit)?,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sections.forEach { section ->
            when (section) {
                is ToolDetailSection.Metadata -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceContainerLow,
                        border = BorderStroke(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            section.items.forEachIndexed { idx, (key, value) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = key,
                                        modifier = Modifier.fillMaxWidth(0.28f),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    SelectionContainer(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = value,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                            ),
                                            color = colors.onSurface,
                                        )
                                    }
                                    if (value.length >= 24) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    clipboard.setClipEntry(
                                                        ClipEntry(ClipData.newPlainText(key, value))
                                                    )
                                                }
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                imageVector = HugeIcons.Copy01,
                                                contentDescription = stringResource(R.string.copy),
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                                if (idx < section.items.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        thickness = 0.5.dp,
                                        color = colors.outlineVariant.copy(alpha = 0.4f),
                                    )
                                }
                            }
                        }
                    }
                }

                is ToolDetailSection.Code -> ToolCodeBlock(section, onExpand)

                is ToolDetailSection.Diff -> ToolDiffBlock(section, onExpand)

                is ToolDetailSection.Text -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (section.isError) {
                            colors.errorContainer.copy(alpha = 0.45f)
                        } else {
                            colors.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = 0.75.dp,
                            color = if (section.isError) {
                                colors.error.copy(alpha = 0.32f)
                            } else {
                                colors.outlineVariant.copy(alpha = 0.45f)
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (section.isError || !section.label.isNullOrBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (section.isError) {
                                        Icon(
                                            imageVector = HugeIcons.AlertCircle,
                                            contentDescription = null,
                                            tint = colors.error,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                    Text(
                                        text = section.label?.takeIf { it.isNotBlank() } ?: "错误详情",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = if (section.isError) colors.error else colors.onSurfaceVariant,
                                    )
                                }
                            }
                            SelectionContainer {
                                Text(
                                    text = section.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (section.isError) {
                                        colors.onErrorContainer
                                    } else {
                                        colors.onSurface
                                    },
                                )
                            }
                        }
                    }
                }

                is ToolDetailSection.Chips -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        section.label?.takeIf { it.isNotBlank() }?.let { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 2.dp),
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            section.items.forEach { item ->
                                Surface(
                                    shape = CircleShape,
                                    color = colors.secondaryContainer.copy(alpha = 0.85f),
                                ) {
                                    Text(
                                        text = item,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolCodeBlock(
    block: ToolDetailSection.Code,
    onExpand: ((ToolDetailSection.Code) -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val lineCount = remember(block.code) { block.code.lineSequence().count() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val label = block.label?.takeIf { it.isNotBlank() }
        if (label != null || lineCount > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Code,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = label ?: block.language,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$lineCount 行",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
        Surface(
            shape = CodeBlockShape,
            border = BorderStroke(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f)),
            color = androidx.compose.ui.graphics.Color.Transparent,
        ) {
            HighlightCodeBlock(
                code = block.code,
                language = block.language,
                completeCodeBlock = false,
                onExpand = onExpand?.let { open -> { open(block) } },
            )
        }
    }
}

@Composable
private fun ToolDiffBlock(
    section: ToolDetailSection.Diff,
    onExpand: ((ToolDetailSection.Code) -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val stats = remember(section.diff) { parseDiffStats(section.diff) }
    val codeBlock = remember(section) { ToolDetailSection.Code(section.path, section.diff, "diff") }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = HugeIcons.FileEdit,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = section.path?.takeIf { it.isNotBlank() } ?: "代码变更",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (stats.added > 0 || stats.removed > 0) {
                Spacer(Modifier.width(8.dp))
                DiffStatPills(stats = stats)
            }
        }
        Surface(
            shape = CodeBlockShape,
            border = BorderStroke(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f)),
            color = androidx.compose.ui.graphics.Color.Transparent,
        ) {
            HighlightCodeBlock(
                code = codeBlock.code,
                language = codeBlock.language,
                completeCodeBlock = false,
                onExpand = onExpand?.let { open -> { open(codeBlock) } },
            )
        }
    }
}
