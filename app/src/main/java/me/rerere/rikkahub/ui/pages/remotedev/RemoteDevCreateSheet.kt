package me.rerere.rikkahub.ui.pages.remotedev

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ComputerTerminal01
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.ServerStack01
import me.rerere.rikkahub.data.remotedev.RemoteDevMachine
import me.rerere.rikkahub.data.remotedev.RemoteDevMachineProject
import me.rerere.rikkahub.data.remotedev.formatRemoteDevRelativeTime
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet

@Composable
internal fun RemoteDevCreateSheet(
    machines: List<RemoteDevMachine>,
    isLoadingMachines: Boolean,
    isCreating: Boolean,
    onDismiss: () -> Unit,
    onRefreshMachines: () -> Unit,
    onCreate: (machineId: String, projectId: String, agent: String, title: String) -> Unit,
) {
    var machineId by rememberSaveable { mutableStateOf("") }
    var projectId by rememberSaveable { mutableStateOf("") }
    var agent by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }

    val availableMachines = remember(machines) {
        machines.filter { it.enabled && it.projects.isNotEmpty() }
    }
    val chosenMachine = availableMachines.firstOrNull { it.id == machineId } ?: availableMachines.firstOrNull()
    val projects = chosenMachine?.projects.orEmpty()
    val chosenProject = projects.firstOrNull { it.projectId == projectId } ?: projects.firstOrNull()
    val agents = remember(chosenMachine, chosenProject) {
        val available = chosenProject?.agents.orEmpty()
        val capable = chosenMachine?.agents.orEmpty()
        if (capable.isEmpty()) available else available.filter { it in capable }
    }
    val chosenAgent = agent.takeIf { it.isNotBlank() && it in agents } ?: agents.firstOrNull().orEmpty()
    val canCreate = chosenMachine != null && chosenProject != null && chosenAgent.isNotBlank() && !isCreating

    RikkaBottomSheet(
        onDismissRequest = { if (!isCreating) onDismiss() },
        title = "新建开发会话",
        subtitle = "先选执行机器，再选项目和 Agent",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            when {
                isLoadingMachines && availableMachines.isEmpty() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("正在加载可用执行机器…", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                availableMachines.isEmpty() -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                HugeIcons.ServerStack01,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("还没有可用的执行机器", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "请管理员在 PocketBase 中创建 aw_remote_machines 记录，并在 aw_remote_project_bindings 中绑定项目与机器。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(onClick = onRefreshMachines, enabled = !isLoadingMachines) {
                                if (isLoadingMachines) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(HugeIcons.Refresh03, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("重新加载")
                            }
                        }
                    }
                }

                else -> {
                    SectionLabel("执行机器", "任务只会由选中的机器领取")
                    Column(
                        modifier = Modifier.selectableGroup(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        availableMachines.forEach { machine ->
                            val selected = machine.id == chosenMachine?.id
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectable(
                                            selected = selected,
                                            role = Role.RadioButton,
                                            onClick = {
                                                machineId = machine.id
                                                // Reset dependent selections so stale ids cannot leak across machines.
                                                val nextProjects = machine.projects
                                                val nextProject = nextProjects.firstOrNull()
                                                projectId = nextProject?.projectId.orEmpty()
                                                agent = nextProject?.agents?.firstOrNull().orEmpty()
                                            },
                                        )
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        HugeIcons.ComputerTerminal01,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(machine.name, style = MaterialTheme.typography.titleSmall)
                                        val capability = buildList {
                                            machine.runtimeVersion?.takeIf { it.isNotBlank() }?.let { add("Gateway $it") }
                                            if (machine.concurrency > 0) add("并发 ${machine.concurrency}")
                                            if (machine.agents.isNotEmpty()) add("${machine.agents.size} 个 Agent")
                                        }.joinToString(" · ").ifBlank { "能力待机器首次领取任务后上报" }
                                        Text(
                                            text = "${machine.projects.size} 个已绑定项目 · $capability",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = formatRemoteDevRelativeTime(machine.lastSeen),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    RadioButton(selected = selected, onClick = null)
                                }
                            }
                        }
                    }

                    SectionLabel("项目与工作区", "每个项目对应机器上已授权的仓库")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        projects.forEach { project ->
                            val selected = project.projectId == chosenProject?.projectId
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    projectId = project.projectId
                                    agent = project.agents.firstOrNull().orEmpty()
                                },
                                label = { Text(project.name.ifBlank { project.projectId }) },
                            )
                        }
                    }
                    chosenProject?.let { project ->
                        Text(
                            text = "仓库键：${project.localRepoKey.ifBlank { "未设置" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    SectionLabel("Agent", "来自机器端已启用的适配器")
                    if (agents.isEmpty()) {
                        val projectAgents = chosenProject?.agents.orEmpty()
                        Text(
                            if (projectAgents.isNotEmpty() && chosenMachine?.agents?.isNotEmpty() == true) {
                                "这台机器声明的 Agent（${chosenMachine.agents.joinToString("、")}）与该项目的可用 Agent 没有交集，请更新机器能力或项目配置。"
                            } else {
                                "这个项目没有启用任何 Agent，请先在项目配置中开放适配器。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            agents.forEach { name ->
                                FilterChip(
                                    selected = name == chosenAgent,
                                    onClick = { agent = name },
                                    leadingIcon = {
                                        Icon(
                                            HugeIcons.ComputerTerminal01,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = { Text(name) },
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(120) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        label = { Text("会话标题（可选）") },
                        placeholder = {
                            Text(
                                listOfNotNull(chosenProject?.name, chosenAgent.takeIf { it.isNotBlank() })
                                    .joinToString(" · ").ifBlank { "远程开发" }
                            )
                        },
                        supportingText = { Text("之后可以在会话列表继续这段 Worktree 对话") },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onRefreshMachines,
                    enabled = !isLoadingMachines && !isCreating,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(HugeIcons.Refresh03, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("刷新机器")
                }
                TextButton(onClick = onDismiss, enabled = !isCreating) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        val machine = chosenMachine ?: return@Button
                        val project = chosenProject ?: return@Button
                        val finalTitle = title.trim().ifBlank {
                            listOf(project.name, chosenAgent).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "远程开发" }
                        }
                        onCreate(machine.id, project.projectId, chosenAgent, finalTitle)
                    },
                    enabled = canCreate,
                ) {
                    if (isCreating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("创建会话")
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
