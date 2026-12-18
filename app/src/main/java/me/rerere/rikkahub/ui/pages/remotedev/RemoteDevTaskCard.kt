package me.rerere.rikkahub.ui.pages.remotedev

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Alert01
import me.rerere.hugeicons.stroke.Alert02
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Brain02
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.Message01
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.StopCircle
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.hugeicons.stroke.Wrench01
import me.rerere.rikkahub.data.remotedev.RemoteDevApprovalOption
import me.rerere.rikkahub.data.remotedev.RemoteDevEvent
import me.rerere.rikkahub.data.remotedev.RemoteDevTask
import me.rerere.rikkahub.data.remotedev.RemoteDevTaskDiff
import me.rerere.rikkahub.data.remotedev.RemoteDevTimelineItem
import me.rerere.rikkahub.data.remotedev.RemoteDevTone
import me.rerere.rikkahub.data.remotedev.RemoteDevVerificationCommandResult
import me.rerere.rikkahub.data.remotedev.RemoteDevVerificationResult
import me.rerere.rikkahub.data.remotedev.formatRemoteDevBytes
import me.rerere.rikkahub.data.remotedev.formatRemoteDevCommand
import me.rerere.rikkahub.data.remotedev.isRemoteDevApprovalActive
import me.rerere.rikkahub.data.remotedev.projectRemoteDevTimeline
import me.rerere.rikkahub.data.remotedev.remoteDevCompletionLabel
import me.rerere.rikkahub.data.remotedev.remoteDevDiffStatusLabel
import me.rerere.rikkahub.data.remotedev.remoteDevErrorCodeLabel
import me.rerere.rikkahub.data.remotedev.remoteDevStateLabel
import me.rerere.rikkahub.data.remotedev.remoteDevVerificationStateLabel
import me.rerere.rikkahub.ui.components.richtext.MaterialMarkdown
import me.rerere.rikkahub.ui.components.ui.Tag
import me.rerere.rikkahub.ui.components.ui.TagType

@Composable
internal fun RemoteDevTaskCard(
    task: RemoteDevTask,
    events: List<RemoteDevEvent>,
    expanded: Boolean,
    loadingEvents: Boolean,
    recoveryRequired: Boolean,
    actionKeys: Set<String>,
    onToggle: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onApproval: (taskId: String, approvalId: String, optionId: String) -> Unit,
    onDownloadArtifact: (taskId: String, artifactId: String, path: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeline = remember(task, events) { projectRemoteDevTimeline(task, events) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(HugeIcons.Message01, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = task.prompt,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = if (expanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val stateType = when (task.state) {
                                "succeeded" -> TagType.SUCCESS
                                "failed" -> TagType.ERROR
                                "interrupted" -> TagType.WARNING
                                "running", "queued", "scheduled" -> TagType.INFO
                                "canceling" -> TagType.WARNING
                                else -> TagType.DEFAULT
                            }
                            Tag(type = stateType) { Text(remoteDevStateLabel(task.state)) }
                            val completionLabel = remoteDevCompletionLabel(task)
                            if (completionLabel != null && task.completionKind != "complete" && task.completionKind != "canceled") {
                                val completionType = when (task.completionKind) {
                                    "incomplete" -> TagType.WARNING
                                    "refused", "error", "interrupted", "failed" -> TagType.ERROR
                                    else -> TagType.DEFAULT
                                }
                                Tag(type = completionType) { Text(completionLabel) }
                            }
                            if (!task.retryOf.isNullOrBlank()) {
                                Tag(type = TagType.DEFAULT) { Text("重试") }
                            }
                            val verificationLabel = remoteDevVerificationStateLabel(task.verificationState)
                            if (verificationLabel != null && (task.verification.isNotEmpty() || task.verificationState != "skipped")) {
                                val verificationType = when (task.verificationState) {
                                    "passed" -> TagType.SUCCESS
                                    "failed" -> TagType.ERROR
                                    else -> TagType.DEFAULT
                                }
                                Tag(type = verificationType) { Text(verificationLabel) }
                            }
                            if (task.isActive) {
                                val activeLabel = when (task.state) {
                                    "canceling" -> "正在停止"
                                    "running" -> "执行器运行中"
                                    "queued" -> "等待空闲执行器"
                                    "scheduled" -> "等待计划时间"
                                    else -> "进行中"
                                }
                                Text(
                                    text = activeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Icon(
                        imageVector = if (expanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                        contentDescription = if (expanded) "收起本轮" else "展开本轮",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (timeline.isEmpty()) {
                            when {
                                loadingEvents -> Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text("正在读取本轮事件…", style = MaterialTheme.typography.bodySmall)
                                }
                                task.isActive -> Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text(
                                        if (task.state == "scheduled" || task.state == "queued") "等待执行器领取任务…" else "等待 Agent 输出…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                else -> Text(
                                    "本轮没有可显示的文本事件",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        timeline.forEachIndexed { index, item ->
                            RemoteDevTimelineItemView(
                                item = item,
                                task = task,
                                streaming = task.isActive && index == timeline.lastIndex &&
                                    item is RemoteDevTimelineItem.AssistantText,
                                actionKeys = actionKeys,
                                onApproval = onApproval,
                                onDownloadArtifact = onDownloadArtifact,
                            )
                        }
                        if (task.state == "canceling") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Text(
                                    "已请求取消，正在等待执行器结束进程…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (task.isActive || task.canRetry) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (task.isActive) {
                                val cancelKey = "cancel:${task.id}"
                                OutlinedButton(
                                    onClick = onCancel,
                                    enabled = task.state != "canceling" && cancelKey !in actionKeys,
                                ) {
                                    if (cancelKey in actionKeys || task.state == "canceling") {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(HugeIcons.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (task.state == "canceling") "取消中…" else "取消任务")
                                }
                            }
                            if (task.canRetry) {
                                val retryKey = "retry:${task.id}"
                                FilledTonalButton(
                                    onClick = onRetry,
                                    enabled = !recoveryRequired && retryKey !in actionKeys,
                                ) {
                                    if (retryKey in actionKeys) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(HugeIcons.Refresh03, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text("重试本轮")
                                }
                            }
                        }
                    }
                    if (task.canRetry && recoveryRequired) {
                        Text(
                            text = "会话需要先确认恢复，重试按钮暂时不可用。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteDevTimelineItemView(
    item: RemoteDevTimelineItem,
    task: RemoteDevTask,
    streaming: Boolean,
    actionKeys: Set<String>,
    onApproval: (taskId: String, approvalId: String, optionId: String) -> Unit,
    onDownloadArtifact: (taskId: String, artifactId: String, path: String) -> Unit,
) {
    when (item) {
        is RemoteDevTimelineItem.AssistantText -> {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    MaterialMarkdown(
                        content = item.text,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        streaming = streaming,
                    )
                }
            }
        }

        is RemoteDevTimelineItem.Thought -> {
            var expanded by rememberSaveable { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            HugeIcons.Brain02,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            "思考过程",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            if (expanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                            contentDescription = if (expanded) "收起思考过程" else "展开思考过程",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    AnimatedVisibility(visible = expanded) {
                        SelectionContainer {
                            MaterialMarkdown(
                                content = item.text,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                style = MaterialTheme.typography.bodySmall,
                                streaming = streaming,
                            )
                        }
                    }
                }
            }
        }

        is RemoteDevTimelineItem.ToolCall -> {
            var expanded by rememberSaveable { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (item.detail.isNotBlank()) Modifier.clickable { expanded = !expanded }
                                else Modifier
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            HugeIcons.Wrench01,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                item.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = buildList {
                                if (item.kind.isNotBlank()) add(item.kind)
                                if (item.status.isNotBlank()) add(toolStatusLabel(item.status))
                            }.joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (item.status == "in_progress" || item.status == "pending") {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else if (item.status == "completed") {
                            Icon(
                                HugeIcons.Tick01,
                                contentDescription = "工具调用完成",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        } else if (item.status == "failed") {
                            Icon(
                                HugeIcons.Alert01,
                                contentDescription = "工具调用失败",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (item.detail.isNotBlank()) {
                            Icon(
                                if (expanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                                contentDescription = if (expanded) "收起工具详情" else "查看工具详情",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    AnimatedVisibility(visible = expanded) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = truncateRemoteDevDetail(item.detail),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        is RemoteDevTimelineItem.Approval -> {
            val active = isRemoteDevApprovalActive(task, item.id)
            val busyKey = "approval:${item.id}"
            val busy = busyKey in actionKeys
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (active) MaterialTheme.colorScheme.tertiaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = if (active) MaterialTheme.colorScheme.onTertiaryContainer
                else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(HugeIcons.Key01, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            if (active) "需要你的授权" else "授权请求已结束",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        if (active) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        }
                    }
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    val meta = listOf(item.kind, item.detail).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            truncateRemoteDevDetail(meta),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (active) MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (active) {
                        Text(
                            "只对本次工具调用生效。约 2 分钟未选择会超时并按拒绝处理。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            item.options.forEach { option ->
                                RemoteDevApprovalButton(
                                    option = option,
                                    enabled = !busy,
                                    onClick = { onApproval(task.id, item.id, option.optionId) },
                                )
                            }
                        }
                    } else {
                        Text(
                            "历史审批仅作记录，不会再次执行。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        is RemoteDevTimelineItem.Artifact -> {
            val downloadKey = "download:${item.id}"
            val busy = downloadKey in actionKeys
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        HugeIcons.Download01,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.path, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "产物 · ${formatRemoteDevBytes(item.size)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { onDownloadArtifact(task.id, item.id, item.path) },
                        enabled = !busy && item.id.isNotBlank(),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(HugeIcons.Download01, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(if (busy) "下载中" else "下载")
                    }
                }
            }
        }

        is RemoteDevTimelineItem.Verification -> {
            RemoteDevVerificationView(item.result)
        }

        is RemoteDevTimelineItem.Diff -> {
            RemoteDevDiffView(item.diff)
        }

        is RemoteDevTimelineItem.Notice -> {
            val container = when (item.tone) {
                RemoteDevTone.ERROR -> MaterialTheme.colorScheme.errorContainer
                RemoteDevTone.WARNING -> MaterialTheme.colorScheme.secondaryContainer
                RemoteDevTone.SUCCESS -> MaterialTheme.colorScheme.primaryContainer
                RemoteDevTone.INFO -> MaterialTheme.colorScheme.surfaceContainerHighest
            }
            val content = when (item.tone) {
                RemoteDevTone.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                RemoteDevTone.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer
                RemoteDevTone.SUCCESS -> MaterialTheme.colorScheme.onPrimaryContainer
                RemoteDevTone.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = container,
                contentColor = content,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        if (item.tone == RemoteDevTone.ERROR) HugeIcons.Alert01 else HugeIcons.Alert02,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(item.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    if (item.code != null) {
                        Text(
                            item.code,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = content.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteDevVerificationView(result: RemoteDevVerificationResult) {
    val failed = result.state == "failed" || result.error != null
    val passed = result.state == "passed"
    val container = when {
        failed -> MaterialTheme.colorScheme.errorContainer
        passed -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val content = when {
        failed -> MaterialTheme.colorScheme.onErrorContainer
        passed -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = container,
        contentColor = content,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    if (passed) HugeIcons.Tick01 else HugeIcons.Alert01,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = remoteDevVerificationStateLabel(result.state) ?: "验证结果",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                if (result.commands.isNotEmpty()) {
                    val passedCount = result.commands.count {
                        !it.skipped && !it.timedOut && it.error == null && it.exitCode == 0
                    }
                    Text(
                        "$passedCount/${result.commands.size} 通过",
                        style = MaterialTheme.typography.labelSmall,
                        color = content.copy(alpha = 0.78f),
                    )
                }
            }
            if (result.error != null) {
                Text(
                    remoteDevErrorCodeLabel(result.error),
                    style = MaterialTheme.typography.bodySmall,
                    color = content,
                )
            }
            result.commands.forEach { command ->
                RemoteDevVerificationCommandRow(command, content)
            }
            if (result.commands.isEmpty() && result.error == null) {
                Text(
                    "验证命令未实际执行",
                    style = MaterialTheme.typography.bodySmall,
                    color = content.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun RemoteDevVerificationCommandRow(
    command: RemoteDevVerificationCommandResult,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val ok = !command.skipped && !command.timedOut && command.error == null && command.exitCode == 0
    val hasOutput = command.stdout.isNotBlank() || command.stderr.isNotBlank()
    val statusText = when {
        command.skipped -> "未执行"
        command.timedOut -> "执行超时"
        command.error != null -> remoteDevErrorCodeLabel(command.error)
        command.exitCode != null -> "退出码 ${command.exitCode}"
        command.signal != null -> "终止信号 ${command.signal}"
        else -> "未返回退出码"
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (hasOutput) Modifier.clickable { expanded = !expanded } else Modifier)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    if (ok) HugeIcons.Tick01 else HugeIcons.Alert01,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        formatRemoteDevCommand(command.command, command.args),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = contentColor,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        buildString {
                            append(statusText)
                            if (!command.skipped) {
                                append(" · ")
                                append(formatDurationMs(command.durationMs))
                            }
                            if (command.outputTruncated) append(" · 输出已截断")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
                if (hasOutput) {
                    Icon(
                        if (expanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                        contentDescription = if (expanded) "收起验证输出" else "查看验证输出",
                        modifier = Modifier.size(16.dp),
                        tint = contentColor.copy(alpha = 0.78f),
                    )
                }
            }
            AnimatedVisibility(visible = expanded && hasOutput) {
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (command.stdout.isNotBlank()) {
                            Text(
                                "stdout",
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor.copy(alpha = 0.65f),
                            )
                            Text(
                                truncateRemoteDevDetail(command.stdout, 8000),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = contentColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState()),
                            )
                        }
                        if (command.stderr.isNotBlank()) {
                            Text(
                                "stderr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                truncateRemoteDevDetail(command.stderr, 8000),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = contentColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState()),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteDevDiffView(diff: RemoteDevTaskDiff) {
    val summary = diff.summary
    val available = diff.available && diff.error == null
    var expanded by rememberSaveable { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    HugeIcons.GitFork,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "本轮改动",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                if (available) {
                    Text(
                        "${summary.fileCount} 个文件",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (summary.additions > 0) {
                        Text(
                            "+${summary.additions}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (summary.deletions > 0) {
                        Text(
                            "-${summary.deletions}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            if (!available) {
                Text(
                    "未能采集本轮工作区差异；请先检查工作区文件后再继续。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                return@Column
            }
            if (summary.files.isEmpty()) {
                Text(
                    "本轮没有修改工作区文件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                summary.files.take(50).forEach { file ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val statusColor = when (file.status) {
                            "added" -> MaterialTheme.colorScheme.primary
                            "deleted" -> MaterialTheme.colorScheme.error
                            "modified", "renamed", "copied" -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.15f),
                            contentColor = statusColor,
                        ) {
                            Text(
                                remoteDevDiffStatusLabel(file.status),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            text = if (file.status == "renamed" && !file.from.isNullOrBlank()) {
                                "${file.from} → ${file.path}"
                            } else {
                                file.path
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (file.additions != null || file.deletions != null) {
                            Text(
                                buildString {
                                    if (file.additions != null) append("+${file.additions}")
                                    if (file.deletions != null) {
                                        if (isNotEmpty()) append(' ')
                                        append("-${file.deletions}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (summary.fileCount > 50) {
                    Text(
                        "还有 ${summary.fileCount - 50} 个文件未列出。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (summary.truncated || summary.patchTruncated) {
                Text(
                    "变更统计或补丁已截断，完整内容请在执行机器上查看。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (diff.patch.isNotBlank()) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                ) {
                    Icon(
                        if (expanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (expanded) "收起补丁" else "查看补丁")
                }
                AnimatedVisibility(visible = expanded) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SelectionContainer {
                            Text(
                                text = truncateRemoteDevDetail(diff.patch, 48_000),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(10.dp),
                            )
                        }
                    }
                }
            } else if (summary.files.isNotEmpty()) {
                Text(
                    "没有可显示的文本补丁（可能是二进制文件）。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatDurationMs(durationMs: Long): String = when {
    durationMs < 1000 -> "${durationMs} ms"
    durationMs < 60_000 -> String.format(java.util.Locale.US, "%.1f s", durationMs / 1000.0)
    else -> "${durationMs / 60_000} 分 ${(durationMs % 60_000) / 1000} 秒"
}

@Composable
private fun RemoteDevApprovalButton(
    option: RemoteDevApprovalOption,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val allow = option.kind.startsWith("allow")
    if (allow) {
        Button(onClick = onClick, enabled = enabled) {
            Text(option.name.ifBlank { "允许" })
        }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled) {
            Text(option.name.ifBlank { "拒绝" })
        }
    }
}

private fun toolStatusLabel(status: String): String = when (status.lowercase()) {
    "completed" -> "已完成"
    "failed" -> "失败"
    "in_progress", "pending" -> "执行中"
    "canceled" -> "已取消"
    else -> status
}

private fun truncateRemoteDevDetail(text: String, limit: Int = 12_000): String =
    if (text.length <= limit) text else text.take(limit) + "\n…（已截断）"
