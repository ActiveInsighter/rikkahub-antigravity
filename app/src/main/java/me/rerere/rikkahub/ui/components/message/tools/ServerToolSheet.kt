package me.rerere.rikkahub.ui.components.message.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.ui.components.richtext.CodeViewerActions
import me.rerere.rikkahub.ui.components.richtext.CodeViewerOptions
import me.rerere.rikkahub.ui.components.richtext.ExpandedCodeContent
import me.rerere.rikkahub.ui.components.richtext.codeBlockBackground
import me.rerere.rikkahub.ui.components.richtext.rememberCodeDownload
import me.rerere.rikkahub.ui.components.ui.RikkaMultiLevelBottomSheet
import me.rerere.rikkahub.ui.components.ui.rememberRikkaSheetNavigator
import me.rerere.rikkahub.ui.context.LocalSettings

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
    val summary = remember(tool) { serverToolSummary(tool) }
    // 大工具（长文件 diff、大段输出）的完整格式化放到后台线程，点开时不阻塞主线程。
    val formattedState = produceState<FormattedServerTool?>(initialValue = null, tool) {
        value = withContext(Dispatchers.Default) { formatServerTool(tool) }
    }
    val formatted = formattedState.value
    val titleText = (formatted?.title ?: summary.title).ifBlank { "步骤详情" }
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
                ToolPage.Details -> titleText
                is ToolPage.Code -> page.block.label?.takeIf { it.isNotBlank() } ?: "代码"
            }
        },
        subtitle = { page ->
            when (page) {
                ToolPage.Details -> listOfNotNull(
                    tool.toolName.takeIf { it.isNotBlank() && it != titleText },
                    formatted?.stepDurationText ?: summary.stepDurationText,
                ).joinToString(" · ")
                is ToolPage.Code -> "${page.block.language} · ${page.lineCount} 行"
            }
        },
        actions = { page ->
            when (page) {
                ToolPage.Details -> StepStatus(
                    failed = formatted?.isError ?: summary.isError,
                    running = !tool.isFinished,
                )
                is ToolPage.Code -> CodeViewerActions(
                    code = page.block.code,
                    options = page.options,
                    onDownload = rememberCodeDownload(page.block.code, page.block.language),
                )
            }
        },
    ) { page ->
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.84f)) {
            when (page) {
                ToolPage.Details -> stateHolder.SaveableStateProvider("details") {
                    if (formatted == null) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "正在整理工具详情…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            if ((tool.metadata?.get("truncated") as? JsonPrimitive)?.booleanOrNull == true) {
                                Text("部分内容已截断", style = MaterialTheme.typography.labelMedium)
                            }
                            if (formatted.inputSections.isNotEmpty()) {
                                ToolSectionGroup("输入", formatted.inputSections, onExpand = openCode)
                            }
                            if (formatted.outputSections.isNotEmpty()) {
                                ToolSectionGroup(
                                    if (formatted.isError) "执行异常" else "输出",
                                    formatted.outputSections,
                                    isError = formatted.isError,
                                    onExpand = openCode,
                                )
                            } else if (!tool.isFinished) {
                                Text("等待执行结果…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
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

@Composable
private fun StepStatus(failed: Boolean, running: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = when {
            failed -> colors.errorContainer
            running -> colors.primaryContainer
            else -> colors.secondaryContainer
        },
        modifier = Modifier.padding(end = 4.dp),
    ) {
        Text(
            text = when {
                failed -> "失败"
                running -> "执行中"
                else -> "已完成"
            },
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
