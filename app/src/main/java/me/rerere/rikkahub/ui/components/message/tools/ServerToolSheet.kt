package me.rerere.rikkahub.ui.components.message.tools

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AlertCircle
import me.rerere.hugeicons.stroke.CheckmarkCircle02
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.Code
import me.rerere.hugeicons.stroke.ComputerTerminal01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.FileAdd
import me.rerere.hugeicons.stroke.FileEdit
import me.rerere.hugeicons.stroke.FileView
import me.rerere.hugeicons.stroke.GlobalSearch
import me.rerere.hugeicons.stroke.McpServer
import me.rerere.hugeicons.stroke.Package
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Tools
import me.rerere.rikkahub.ui.components.richtext.CodeViewerActions
import me.rerere.rikkahub.ui.components.richtext.CodeViewerOptions
import me.rerere.rikkahub.ui.components.richtext.ExpandedCodeContent
import me.rerere.rikkahub.ui.components.richtext.codeBlockBackground
import me.rerere.rikkahub.ui.components.richtext.rememberCodeDownload
import me.rerere.rikkahub.ui.components.ui.RikkaMultiLevelBottomSheet
import me.rerere.rikkahub.ui.components.ui.rememberRikkaSheetNavigator
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.ui.components.DotLoading

private sealed interface ToolPage {
    data object Details : ToolPage

    // Pin the exact block being read, even as the streaming result is reformatted behind it.
    class Code(val block: ToolDetailSection.Code, autoWrap: Boolean) : ToolPage {
        val options = CodeViewerOptions(autoWrap)
        val lineCount = block.code.lineSequence().count()
    }
}

@Composable
internal fun ServerToolSheet(tool: UIMessagePart.ServerTool, onDismiss: () -> Unit) {
    val navigator = rememberRikkaSheetNavigator<ToolPage>(ToolPage.Details)
    val stateHolder = rememberSaveableStateHolder()
    val formatted = remember(tool) { formatServerTool(tool) }
    val autoWrap = LocalSettings.current.displaySetting.codeBlockAutoWrap
    val openCode: (ToolDetailSection.Code) -> Unit = { block ->
        if (!navigator.canGoBack) navigator.push(ToolPage.Code(block, autoWrap))
    }

    RikkaMultiLevelBottomSheet(
        navigator = navigator,
        onDismissRequest = onDismiss,
        sheetGesturesEnabled = !navigator.canGoBack,
        title = { page ->
            when (page) {
                ToolPage.Details -> formatted.title.ifBlank { "步骤详情" }
                is ToolPage.Code -> page.block.label?.takeIf { it.isNotBlank() } ?: "代码"
            }
        },
        subtitle = { page ->
            when (page) {
                ToolPage.Details -> listOfNotNull(
                    tool.toolName.takeIf { it.isNotBlank() && it != formatted.title },
                    formatted.stepDurationText,
                ).joinToString(" · ")
                is ToolPage.Code -> "${page.block.language} · ${page.lineCount} 行"
            }
        },
        actions = { page ->
            when (page) {
                ToolPage.Details -> StepStatus(failed = formatted.isError, running = !tool.isFinished)
                is ToolPage.Code -> CodeViewerActions(
                    code = page.block.code,
                    options = page.options,
                    onDownload = rememberCodeDownload(page.block.code, page.block.language),
                )
            }
        },
    ) { page ->
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f),
        ) {
            when (page) {
                ToolPage.Details -> stateHolder.SaveableStateProvider("details") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        ToolExecutionOverviewCard(
                            formatted = formatted,
                            running = !tool.isFinished,
                        )

                        if ((tool.metadata?.get("truncated") as? JsonPrimitive)?.booleanOrNull == true) {
                            TruncatedNoticeBanner()
                        }

                        if (formatted.inputSections.isNotEmpty()) {
                            ToolSectionGroup("输入", formatted.inputSections, onExpand = openCode)
                        }

                        if (formatted.outputSections.isNotEmpty()) {
                            ToolSectionGroup(
                                title = if (formatted.isError) "执行异常" else "输出",
                                sections = formatted.outputSections,
                                isError = formatted.isError,
                                onExpand = openCode,
                            )
                        } else if (!tool.isFinished) {
                            WaitingForResultCard()
                        }
                    }
                }

                is ToolPage.Code -> Box(Modifier.background(codeBlockBackground())) {
                    ExpandedCodeContent(page.block.code, page.block.language, page.options)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolExecutionOverviewCard(
    formatted: FormattedServerTool,
    running: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val iconContainer = when {
        formatted.isError -> colors.errorContainer
        running -> colors.primaryContainer
        else -> colors.secondaryContainer
    }
    val iconTint = when {
        formatted.isError -> colors.onErrorContainer
        running -> colors.onPrimaryContainer
        else -> colors.onSecondaryContainer
    }

    val diffTotals = remember(formatted.inputSections, formatted.outputSections) {
        val diffs = (formatted.inputSections + formatted.outputSections).filterIsInstance<ToolDetailSection.Diff>()
        if (diffs.isEmpty()) {
            null
        } else {
            diffs.fold(DiffStats(0, 0)) { acc, item ->
                val s = parseDiffStats(item.diff)
                DiffStats(acc.added + s.added, acc.removed + s.removed)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(iconContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (running) {
                        DotLoading(size = 9.dp)
                    } else {
                        Icon(
                            imageVector = sheetCategoryIcon(formatted.category),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = sheetCategoryLabel(formatted.category),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (formatted.isError) colors.error else colors.primary,
                    )
                    val summaryLine = formatted.subtitle?.takeIf { it.isNotBlank() } ?: formatted.title
                    Text(
                        text = summaryLine,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = if (formatted.summaryCode != null) FontFamily.Monospace else FontFamily.Default,
                        ),
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val hasChips = !formatted.statusText.isNullOrBlank() ||
                !formatted.stepDurationText.isNullOrBlank() ||
                (diffTotals != null && (diffTotals.added > 0 || diffTotals.removed > 0))
            if (hasChips) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    formatted.statusText?.takeIf { it.isNotBlank() }?.let { status ->
                        OverviewMetricPill(
                            text = status,
                            containerColor = if (formatted.isError) {
                                colors.errorContainer.copy(alpha = 0.72f)
                            } else {
                                colors.surfaceContainerHigh
                            },
                            contentColor = if (formatted.isError) {
                                colors.onErrorContainer
                            } else {
                                colors.onSurfaceVariant
                            },
                        )
                    }
                    formatted.stepDurationText?.takeIf {
                        it.isNotBlank() && formatted.statusText?.contains("ms") != true
                    }?.let { duration ->
                        OverviewMetricPill(
                            text = duration,
                            icon = HugeIcons.Clock01,
                            containerColor = colors.surfaceContainerHigh,
                            contentColor = colors.onSurfaceVariant,
                        )
                    }
                    if (diffTotals != null && (diffTotals.added > 0 || diffTotals.removed > 0)) {
                        DiffStatPills(stats = diffTotals)
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewMetricPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TruncatedNoticeBanner() {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.tertiaryContainer.copy(alpha = 0.55f),
        contentColor = colors.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = HugeIcons.AlertCircle,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "部分内容已截断",
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun WaitingForResultCard() {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DotLoading(size = 8.dp)
            Text(
                text = "等待执行结果…",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StepStatus(failed: Boolean, running: Boolean) {
    val colors = MaterialTheme.colorScheme
    val containerColor = when {
        failed -> colors.errorContainer
        running -> colors.primaryContainer
        else -> colors.secondaryContainer
    }
    val contentColor = when {
        failed -> colors.onErrorContainer
        running -> colors.onPrimaryContainer
        else -> colors.onSecondaryContainer
    }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier.padding(end = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (running) {
                DotLoading(size = 6.dp)
            } else {
                Icon(
                    imageVector = if (failed) HugeIcons.AlertCircle else HugeIcons.CheckmarkCircle02,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = when {
                    failed -> "失败"
                    running -> "执行中"
                    else -> "已完成"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            )
        }
    }
}

private fun sheetCategoryIcon(category: ServerToolCategory): ImageVector = when (category) {
    ServerToolCategory.COMMAND_EXECUTION -> HugeIcons.ComputerTerminal01
    ServerToolCategory.CODE_EXECUTION -> HugeIcons.Code
    ServerToolCategory.FILE_READ -> HugeIcons.FileView
    ServerToolCategory.FILE_ADD -> HugeIcons.FileAdd
    ServerToolCategory.FILE_EDIT -> HugeIcons.FileEdit
    ServerToolCategory.FILE_DELETE -> HugeIcons.Delete01
    ServerToolCategory.SEARCH_FILES -> HugeIcons.Search01
    ServerToolCategory.WEB_SEARCH,
    ServerToolCategory.URL_FETCH -> HugeIcons.GlobalSearch
    ServerToolCategory.MCP_CALL -> HugeIcons.McpServer
    ServerToolCategory.BUILTIN_TOOL -> HugeIcons.Package
    ServerToolCategory.GENERIC -> HugeIcons.Tools
}

private fun sheetCategoryLabel(category: ServerToolCategory): String = when (category) {
    ServerToolCategory.COMMAND_EXECUTION -> "终端命令"
    ServerToolCategory.CODE_EXECUTION -> "代码执行"
    ServerToolCategory.FILE_READ -> "文件读取"
    ServerToolCategory.FILE_ADD -> "新建文件"
    ServerToolCategory.FILE_EDIT -> "文件修改"
    ServerToolCategory.FILE_DELETE -> "删除文件"
    ServerToolCategory.SEARCH_FILES -> "文件检索"
    ServerToolCategory.WEB_SEARCH -> "网页搜索"
    ServerToolCategory.URL_FETCH -> "网页抓取"
    ServerToolCategory.MCP_CALL -> "MCP 工具"
    ServerToolCategory.BUILTIN_TOOL -> "内置工具"
    ServerToolCategory.GENERIC -> "工具调用"
}
