package me.rerere.rikkahub.ui.pages.workflow

import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.workflow.*
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet
import me.rerere.rikkahub.ui.components.ui.rememberRikkaBottomSheetState
import org.koin.compose.koinInject
import java.time.Instant

@Composable
internal fun WorkflowExportSheet(run: WorkflowRun, onDismiss: () -> Unit) {
    val repo = koinInject<WorkflowRepository>()
    val api = remember(run.id) { WorkflowExports(repo, run) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scroll = rememberLazyListState()
    var mode by remember { mutableStateOf(ExportMode.FULL) }
    var page by remember { mutableIntStateOf(1) }
    var refresh by remember { mutableIntStateOf(0) }
    var history by remember(page) { mutableStateOf<WorkflowListPage<WorkflowExport>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    val attempts = remember { mutableMapOf<ExportMode, String>() }
    var saving by remember { mutableStateOf<WorkflowExport?>(null) }
    var now by remember { mutableStateOf(Instant.now()) }

    LaunchedEffect(lifecycle, page, refresh) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            loadError = null
            while (true) {
                try {
                    history = api.list(page)
                    now = Instant.now()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    loadError = (e as? WorkflowApiException)?.message ?: "无法读取导出记录，请刷新重试"
                    break
                }
                val rows = history?.items.orEmpty()
                if (rows.none { it.status.active }) {
                    val expiry = rows.filter { it.available(now) }.mapNotNull { parseWorkflowInstant(it.expires) }.minOrNull()
                    val untilExpiry = expiry?.let { it.toEpochMilli() - now.toEpochMilli() } ?: 30_000L
                    delay(untilExpiry.coerceIn(1000, 30_000))
                } else {
                    delay(3000)
                }
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val row = saving
        if (uri == null || row == null) {
            saving = null
        } else {
            scope.launch {
                try {
                    api.save(row, context.cacheDir) { context.contentResolver.openOutputStream(uri, "w") }
                    Toast.makeText(context, "已保存对话压缩包", Toast.LENGTH_SHORT).show()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    actionError = "保存失败，请检查网络、文件有效期和存储空间后重试"
                    refresh++
                } finally {
                    saving = null
                }
            }
        }
    }

    RikkaBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberRikkaBottomSheetState(
            confirmValueChange = { it != SheetValue.Hidden || (saving == null && !creating) },
        ),
        title = "导出 AI 对话",
        subtitle = "${run.versionLabel} · ${run.displayTitle}",
    ) {
        LazyColumn(
            state = scroll,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExportMode.entries.forEach { option ->
                        FilterChip(
                            selected = mode == option,
                            onClick = { mode = option },
                            label = { Text(option.label) },
                            modifier = Modifier.weight(1f),
                            enabled = !creating,
                        )
                    }
                }
                Text(
                    "云端将已记录的消息整理为 Markdown 文件，打包完成后可在此下载。关闭面板不影响生成。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!run.status.isTerminal) {
                    Text("运行尚未结束，仅导出已同步的内容。", color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(12.dp))
                val active = history?.items?.any { it.status.active } == true
                Button(
                    enabled = !creating && saving == null && history != null && loadError == null && !active,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        creating = true
                        actionError = null
                        scope.launch {
                            try {
                                api.create(attempts.getOrPut(mode) { repo.newRunId() }, mode)
                                attempts.remove(mode)
                                history = null
                                page = 1
                                refresh++
                                Toast.makeText(context, "已提交云端导出", Toast.LENGTH_SHORT).show()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                actionError = (e as? WorkflowApiException)?.message ?: "提交失败，请刷新记录后重试"
                                refresh++
                            } finally {
                                creating = false
                            }
                        }
                    },
                ) {
                    Text(when {
                        creating -> "提交中…"
                        active -> "正在生成，请稍候"
                        else -> "生成 ZIP 压缩包"
                    })
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("导出记录", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { refresh++ }) { Text("刷新") }
                }
                listOfNotNull(actionError, loadError).forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                if ((loadError == null && history == null) || saving != null) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (history?.items?.isEmpty() == true) Text("此版本还没有导出记录")
            }
            items(history?.items.orEmpty(), key = { it.id }) { row ->
                ExportRecord(row, now, saving) {
                    actionError = null
                    saving = row
                    val title = run.displayTitle.take(64).replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
                    try {
                        picker.launch("$title-${run.versionLabel}-${row.mode.label}.zip")
                    } catch (_: android.content.ActivityNotFoundException) {
                        saving = null
                        actionError = "设备没有可用的文件保存应用"
                    }
                }
            }
            val pages = history?.totalPages ?: 1
            if (pages > 1 || page > 1) item {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    TextButton(enabled = page > 1, onClick = { page--; scope.launch { scroll.scrollToItem(1) } }) { Text("上一页") }
                    Text("$page / ${history?.totalPages ?: "…"}")
                    TextButton(enabled = page < pages, onClick = { page++; scope.launch { scroll.scrollToItem(1) } }) { Text("下一页") }
                }
            }
        }
    }
}

@Composable
private fun ExportRecord(row: WorkflowExport, now: Instant, saving: WorkflowExport?, onSave: () -> Unit) {
    val available = row.available(now)
    val status = if (!available && row.status == ExportStatus.SUCCEEDED) ExportStatus.EXPIRED else row.status
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.mode.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(
                    status.label + if (status.active) " · ${row.progress}%" else "",
                    color = if (status == ExportStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text("${formatDateTime(row.created)} · ${row.messages} 条消息 · ${row.documents} 个文档",
                style = MaterialTheme.typography.bodySmall)
            if (status.active) LinearProgressIndicator({ row.progress / 100f }, Modifier.fillMaxWidth())
            if (row.error.isNotBlank()) Text(row.error, color = MaterialTheme.colorScheme.error)
            if (row.warnings.isNotEmpty()) Text(row.warnings.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
            if (available) {
                Text("${formatDateTime(row.expires)} 到期", style = MaterialTheme.typography.bodySmall)
                FilledTonalButton(onSave, Modifier.fillMaxWidth(), enabled = saving == null) {
                    Text(if (saving?.id == row.id) "正在保存…" else "保存 ZIP · ${Formatter.formatFileSize(LocalContext.current, row.size)}")
                }
            }
        }
    }
}
