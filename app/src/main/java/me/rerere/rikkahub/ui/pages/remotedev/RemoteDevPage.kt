package me.rerere.rikkahub.ui.pages.remotedev

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Alert01
import me.rerere.hugeicons.stroke.Alert02
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.ArrowUp02
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.ComputerTerminal01
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.hugeicons.stroke.Wrench01
import me.rerere.rikkahub.data.remotedev.RemoteDevConfigOption
import me.rerere.rikkahub.data.remotedev.RemoteDevSession
import me.rerere.rikkahub.data.remotedev.RemoteDevTask
import me.rerere.rikkahub.data.remotedev.parseRemoteDevConfigOptions
import me.rerere.rikkahub.data.remotedev.remoteDevStateLabel
import me.rerere.rikkahub.data.workflow.DEFAULT_POCKETBASE_URL
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.Tag
import me.rerere.rikkahub.ui.components.ui.TagType
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.pages.workflow.ConnectWorkflowView
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.ui.toast.ToastType
import org.koin.androidx.compose.koinViewModel

@Composable
fun RemoteDevPage() {
    val vm: RemoteDevVM = koinViewModel()
    val state by vm.uiState.collectAsStateWithLifecycle()
    val toaster = LocalToaster.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showWorkerDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = state.selectedSession != null) {
        vm.closeSession()
    }

    LaunchedEffect(state.notice?.id) {
        val notice = state.notice ?: return@LaunchedEffect
        toaster.show(
            message = notice.message,
            type = if (notice.isError) ToastType.Error else ToastType.Success,
        )
        vm.dismissNotice()
    }

    val selected = state.selectedSession
    val title = when {
        selected != null -> selected.title.ifBlank { "开发会话" }
        state.session != null -> "ACP 远程开发"
        else -> "ACP 远程开发"
    }
    val subtitle = when {
        selected != null -> {
            val machine = state.machines.firstOrNull { it.id == selected.machineId }
            val machineLabel = machine?.name ?: selected.machineId?.let { "机器 ${it.take(6)}" } ?: "未绑定机器"
            val streamLabel = if (state.tasks.firstOrNull { it.isActive } != null) {
                if (state.streamConnected) " · 实时同步" else " · 连接执行器"
            } else ""
            "${selected.agent} · $machineLabel$streamLabel"
        }
        state.session != null -> "已连接 · ${state.session?.email.orEmpty()} · 选择机器后后台执行"
        else -> "连接账号，选择执行机器和项目"
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                subtitle = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (selected != null) {
                        FilledTonalIconButton(
                            onClick = vm::closeSession,
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = CustomColors.listItemColors.containerColor,
                            ),
                        ) {
                            Icon(HugeIcons.ArrowLeft01, contentDescription = "返回开发会话列表")
                        }
                    } else {
                        BackButton()
                    }
                },
                actions = {
                    if (state.session != null) {
                        if (selected == null) {
                            IconButton(onClick = vm::openCreateSheet) {
                                Icon(HugeIcons.Add01, contentDescription = "新建开发会话")
                            }
                        }
                        IconButton(
                            onClick = vm::refresh,
                            enabled = !state.isLoadingSessions && !state.isLoadingSession,
                        ) {
                            if (state.isLoadingSessions || state.isLoadingSession) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(HugeIcons.Refresh03, contentDescription = "刷新")
                            }
                        }
                        IconButton(onClick = { showWorkerDialog = true }) {
                            Icon(HugeIcons.Settings03, contentDescription = "远程开发设置")
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        bottomBar = {
            if (state.session != null && state.workerBaseUrl.isNotBlank() && selected != null) {
                RemoteDevComposer(
                    state = state,
                    onDraftChange = vm::setPromptDraft,
                    onVerificationChange = vm::setVerificationDraft,
                    onConfigChange = vm::setConfigValue,
                    onSend = vm::submitPrompt,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            when {
                state.session == null -> ConnectWorkflowView(
                    modifier = Modifier.fillMaxSize(),
                    initialBaseUrl = DEFAULT_POCKETBASE_URL,
                    isLoading = state.isLoggingIn,
                    errorMessage = state.loginError,
                    onConnect = vm::login,
                )

                state.workerBaseUrl.isBlank() -> WorkerRequiredView(
                    onOpenSettings = { showWorkerDialog = true },
                )

                selected == null -> RemoteDevOverview(
                    state = state,
                    onOpenSession = vm::openSession,
                    onCreateSession = vm::openCreateSheet,
                )

                else -> RemoteDevDetail(
                    state = state,
                    onToggleTask = vm::toggleTask,
                    onCancelTask = vm::cancelTask,
                    onRetryTask = vm::retryTask,
                    onApproval = vm::decideApproval,
                    onDownloadArtifact = vm::downloadArtifact,
                    onRecover = vm::recoverSession,
                )
            }
        }
    }

    if (state.showCreateSheet && state.session != null) {
        RemoteDevCreateSheet(
            machines = state.machines,
            isLoadingMachines = state.isLoadingMachines,
            isCreating = state.isCreatingSession,
            onDismiss = vm::dismissCreateSheet,
            onRefreshMachines = vm::refreshMachines,
            onCreate = vm::createSession,
        )
    }

    if (showWorkerDialog) {
        RemoteDevWorkerDialog(
            currentBaseUrl = state.workerBaseUrl,
            email = state.session?.email.orEmpty(),
            onDismiss = { showWorkerDialog = false },
            onSave = vm::updateWorkerBaseUrl,
        )
    }
}

@Composable
private fun WorkerRequiredView(onOpenSettings: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(HugeIcons.ComputerTerminal01, contentDescription = null, modifier = Modifier.size(40.dp))
                Text("需要配置远程开发 Worker 地址", style = MaterialTheme.typography.titleMedium)
                Text(
                    "客户端通过独立的 Worker 接口连接 PocketBase 与执行机器。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(onClick = onOpenSettings) {
                    Icon(HugeIcons.Settings03, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("配置地址")
                }
            }
        }
    }
}

@Composable
private fun RemoteDevOverview(
    state: RemoteDevUiState,
    onOpenSession: (String) -> Unit,
    onCreateSession: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "开发会话",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "每段会话绑定一台执行机器和独立 Git Worktree",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.sessions.isNotEmpty()) {
                    Text(
                        "${state.sessions.size} 个",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (state.isLoadingSessions && state.sessions.isEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("正在同步开发会话…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else if (state.sessions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(56.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(HugeIcons.ComputerTerminal01, contentDescription = null, modifier = Modifier.size(28.dp))
                            }
                        }
                        Text("还没有远程开发会话", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "先选择已授权的执行机器、仓库项目和 Agent；任务会在该机器的独立 Worktree 中后台运行。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(onClick = onCreateSession) {
                            Icon(HugeIcons.Add01, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("新建开发会话")
                        }
                    }
                }
            }
        } else {
            items(state.sessions, key = { it.id }) { session ->
                RemoteDevSessionCard(
                    session = session,
                    machineName = state.machines.firstOrNull { it.id == session.machineId }?.name,
                    projectName = projectNameFor(state, session),
                    onClick = { onOpenSession(session.id) },
                )
            }
        }
    }
}

private fun projectNameFor(state: RemoteDevUiState, session: RemoteDevSession): String {
    val machine = state.machines.firstOrNull { it.id == session.machineId }
    return machine?.projects?.firstOrNull { it.projectId == session.projectId }?.name
        ?: session.projectId.takeIf { it.isNotBlank() }?.let { "项目 ${it.take(6)}" }
        ?: "未知项目"
}

@Composable
private fun RemoteDevSessionCard(
    session: RemoteDevSession,
    machineName: String?,
    projectName: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(HugeIcons.ComputerTerminal01, contentDescription = null, modifier = Modifier.size(22.dp))
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        session.title.ifBlank { "未命名开发会话" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (session.recoveryRequired) {
                        Tag(type = TagType.WARNING) { Text("需恢复") }
                    }
                }
                Text(
                    "$projectName · ${session.agent} · ${machineName ?: "未绑定机器"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (session.updated.isNotBlank()) {
                    Text(
                        "更新于 ${shortRemoteDevTime(session.updated)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                HugeIcons.ArrowRight01,
                contentDescription = "打开会话",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun RemoteDevDetail(
    state: RemoteDevUiState,
    onToggleTask: (String) -> Unit,
    onCancelTask: (String) -> Unit,
    onRetryTask: (String) -> Unit,
    onApproval: (String, String, String) -> Unit,
    onDownloadArtifact: (String, String, String) -> Unit,
    onRecover: () -> Unit,
) {
    val session = state.selectedSession ?: return
    val orderedTasks = remember(state.tasks) { state.tasks.reversed() }
    val listState = rememberLazyListState()
    val lastTask = orderedTasks.lastOrNull()
    val lastTaskEventsSize = lastTask?.let { state.eventsByTask[it.id]?.size } ?: 0

    LaunchedEffect(lastTask?.id, lastTaskEventsSize, orderedTasks.size) {
        if (orderedTasks.isEmpty()) return@LaunchedEffect
        val lastIndex = orderedTasks.lastIndex
        val visible = listState.layoutInfo.visibleItemsInfo
        val nearBottom = visible.isEmpty() || (visible.lastOrNull()?.index ?: 0) >= lastIndex - 1
        if (nearBottom) listState.animateScrollToItem(lastIndex)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (session.recoveryRequired) {
            RecoveryBanner(isRecovering = state.isRecovering, onRecover = onRecover)
        }
        when {
            state.isLoadingSession && orderedTasks.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        Text("正在加载会话与 Worktree 记录…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            orderedTasks.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                HugeIcons.Wrench01,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("还没有提交任务", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "在下方描述需求。执行机器首次领取任务时会按基线提交创建独立 Worktree，之后的对话会复用这个目录和原生会话。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(orderedTasks.size, key = { index -> orderedTasks[index].id }) { index ->
                        val task = orderedTasks[index]
                        RemoteDevTaskCard(
                            task = task,
                            events = state.eventsByTask[task.id].orEmpty(),
                            expanded = task.id in state.expandedTaskIds,
                            loadingEvents = task.id in state.loadingTaskIds,
                            recoveryRequired = session.recoveryRequired,
                            actionKeys = state.actionKeys,
                            onToggle = { onToggleTask(task.id) },
                            onCancel = { onCancelTask(task.id) },
                            onRetry = { onRetryTask(task.id) },
                            onApproval = onApproval,
                            onDownloadArtifact = onDownloadArtifact,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecoveryBanner(
    isRecovering: Boolean,
    onRecover: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(HugeIcons.Alert02, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    "会话需要恢复确认",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                "上一轮执行中断，Agent 可能已修改工作区文件或执行过外部操作。请先检查目录、差异和执行记录，再确认恢复；恢复前不能发送新任务或重试。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FilledTonalButton(onClick = onRecover, enabled = !isRecovering) {
                    if (isRecovering) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(HugeIcons.Tick01, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isRecovering) "正在恢复…" else "我已检查，恢复会话")
                }
            }
        }
    }
}

@Composable
private fun RemoteDevComposer(
    state: RemoteDevUiState,
    onDraftChange: (String) -> Unit,
    onVerificationChange: (String) -> Unit,
    onConfigChange: (String, String) -> Unit,
    onSend: () -> Unit,
) {
    val session = state.selectedSession ?: return
    var verificationExpanded by rememberSaveable { mutableStateOf(false) }
    val options = remember(session.options) {
        parseRemoteDevConfigOptions(session.options).filter { it.acceptedByTaskApi && it.choices.isNotEmpty() }
    }
    val activeTask = state.tasks.firstOrNull { it.state == "running" || it.state == "canceling" }
        ?: state.tasks.firstOrNull { it.state == "queued" || it.state == "scheduled" }
    val recoveryBlocked = session.recoveryRequired
    val sendEnabled = !recoveryBlocked && !state.isSubmitting && state.promptDraft.isNotBlank()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (activeTask != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text(
                        text = "${remoteDevTaskProgress(activeTask)} · 新消息会排队到下一轮",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (options.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 2.dp),
                ) {
                    options.forEach { option ->
                        RemoteDevConfigChip(
                            option = option,
                            selected = state.configSelection[option.configKey] ?: option.currentValue,
                            onSelect = { value -> onConfigChange(option.configKey, value) },
                        )
                    }
                }
            }

            if (verificationExpanded || state.verificationDraft.isNotBlank()) {
                OutlinedTextField(
                    value = state.verificationDraft,
                    onValueChange = onVerificationChange,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !recoveryBlocked,
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    label = { Text("完成后验证命令（可选）") },
                    placeholder = { Text("例如 ./gradlew testDebugUnitTest") },
                    leadingIcon = {
                        Icon(HugeIcons.ComputerTerminal01, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (state.verificationDraft.isNotBlank()) onVerificationChange("")
                                else verificationExpanded = false
                            },
                        ) {
                            Icon(HugeIcons.Cancel01, contentDescription = "清除验证命令", modifier = Modifier.size(18.dp))
                        }
                    },
                    supportingText = {
                        Text("经 /bin/sh -lc 在当前 worktree 执行，退出码与输出单独记录。")
                    },
                )
            } else {
                TextButton(
                    onClick = { verificationExpanded = true },
                    enabled = !recoveryBlocked,
                    modifier = Modifier.padding(horizontal = 2.dp),
                ) {
                    Icon(HugeIcons.ComputerTerminal01, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("添加验证命令（可选）")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.promptDraft,
                    onValueChange = { onDraftChange(it.take(48_000)) },
                    modifier = Modifier.weight(1f),
                    enabled = !recoveryBlocked,
                    minLines = 1,
                    maxLines = 5,
                    shape = RoundedCornerShape(24.dp),
                    placeholder = {
                        Text(
                            when {
                                recoveryBlocked -> "确认恢复会话后才能继续发送"
                                activeTask != null -> "继续发送补充要求，将排队执行…"
                                else -> "描述要在远程工作区完成的开发任务…"
                            }
                        )
                    },
                )
                FilledIconButton(
                    onClick = onSend,
                    enabled = sendEnabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    if (state.isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(HugeIcons.ArrowUp02, contentDescription = "发送任务")
                    }
                }
            }
        }
    }
}

private fun remoteDevTaskProgress(task: RemoteDevTask): String = when (task.state) {
    "running" -> "Agent 执行中"
    "canceling" -> "正在取消当前任务"
    "queued" -> "任务排队中"
    "scheduled" -> "等待计划时间"
    else -> remoteDevStateLabel(task.state)
}

@Composable
private fun RemoteDevConfigChip(
    option: RemoteDevConfigOption,
    selected: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = option.choices.firstOrNull { it.value == selected }?.name ?: selected
    Box {
        FilterChip(
            selected = false,
            onClick = { expanded = true },
            label = { Text("${option.name}: $selectedName") },
            trailingIcon = {
                Icon(
                    HugeIcons.ArrowDown01,
                    contentDescription = "选择${option.name}",
                    modifier = Modifier.size(16.dp),
                )
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            option.choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.name) },
                    onClick = {
                        expanded = false
                        onSelect(choice.value)
                    },
                    trailingIcon = if (choice.value == selected) {
                        {
                            Icon(
                                HugeIcons.Tick01,
                                contentDescription = "已选择",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else null,
                )
            }
        }
    }
}

@Composable
private fun RemoteDevWorkerDialog(
    currentBaseUrl: String,
    email: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Result<String>,
) {
    var url by remember(currentBaseUrl) { mutableStateOf(currentBaseUrl) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("远程开发设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (email.isNotBlank()) {
                    Text(
                        "当前账号：$email",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Worker 地址") },
                    placeholder = { Text("https://remote-agent.example.com") },
                    isError = error != null,
                    supportingText = {
                        Text(error ?: "需要 HTTPS；本机调试可使用 http://127.0.0.1")
                    },
                )
                Text(
                    "Worker 提供 /v1 任务接口，账号登录仍复用当前 AnyWorkflow / PocketBase 会话。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(url)
                        .onSuccess { onDismiss() }
                        .onFailure { error = it.message ?: "地址无效" }
                },
                enabled = url.isNotBlank(),
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun shortRemoteDevTime(raw: String): String {
    if (raw.isBlank()) return ""
    return raw.replace('T', ' ').take(16)
}
