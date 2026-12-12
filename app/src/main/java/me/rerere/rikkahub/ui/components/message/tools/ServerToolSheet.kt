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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.84f)) {
            when (page) {
                ToolPage.Details -> stateHolder.SaveableStateProvider("details") {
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
