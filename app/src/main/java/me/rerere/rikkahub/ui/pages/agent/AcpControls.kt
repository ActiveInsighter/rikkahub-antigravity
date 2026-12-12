package me.rerere.rikkahub.ui.pages.agent

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import me.rerere.rikkahub.data.agent.AcpProject
import me.rerere.rikkahub.data.agent.AcpTarget
import me.rerere.rikkahub.data.agent.acpAgentName
import me.rerere.rikkahub.data.agent.text

internal data class AcpControlsState(
    val projects: List<AcpProject> = emptyList(),
    val projectId: String? = null,
    val agent: String? = null,
    val locked: Boolean = false,
    val options: List<JsonObject> = emptyList(),
    val model: String? = null,
    val thought: String? = null,
    val notice: String? = null,
) {
    val project get() = projects.find { it.id == projectId }
    val target get() = if (projectId != null && agent != null) AcpTarget(projectId, agent) else null
}

@Composable
internal fun AcpControls(vm: AgentVM, busy: Boolean) {
    val controls by vm.acpControls.collectAsStateWithLifecycle()
    val approval by vm.approval.collectAsStateWithLifecycle()
    approval?.let { pending ->
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(pending.title.ifBlank { "Agent 请求授权" }, style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                pending.options.forEach { option ->
                    TextButton(onClick = { vm.answerApproval(pending, option.id) }) { Text(option.name) }
                }
            }
        }
    }
    val state = controls ?: return
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("ACP", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (state.notice != null) {
            TextButton(onClick = vm::refreshAcp) { Text(state.notice) }
            return@Row
        }
        if (state.locked) {
            Text("${state.project?.name ?: state.projectId} · ${acpAgentName(state.agent.orEmpty())}")
        } else {
            AcpPicker(state.project?.name ?: "选择工作区", state.projects.map { it.id to it.name }, !busy) {
                val agents = state.projects.first { p -> p.id == it }.agents
                vm.changeAcp(state.copy(projectId = it, agent = agents.singleOrNull()))
            }
            AcpPicker(state.agent?.let(::acpAgentName) ?: "选择 Agent",
                state.project?.agents.orEmpty().map { it to acpAgentName(it) }, !busy) {
                vm.changeAcp(state.copy(agent = it))
            }
        }
        for (key in listOf("model", "thought_level")) {
            val option = state.options.find { it.text("category") == key || it.text("id") == key } ?: continue
            val items = (option["options"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
                .flatMap { (it["options"] as? JsonArray)?.filterIsInstance<JsonObject>() ?: listOf(it) }
                .map { it.text("value") to it.text("name").ifBlank { it.text("value") } }
                .filter { it.first.isNotBlank() }
            if (items.isEmpty()) continue
            val current = (if (key == "model") state.model else state.thought) ?: option.text("currentValue")
            AcpPicker(items.find { it.first == current }?.second ?: option.text("name"), items, !busy) {
                vm.changeAcp(if (key == "model") state.copy(model = it, thought = null) else state.copy(thought = it))
            }
        }
    }
}

@Composable
private fun AcpPicker(label: String, choices: List<Pair<String, String>>, enabled: Boolean, select: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected = false, enabled = enabled && choices.isNotEmpty(),
            onClick = { expanded = true }, label = { Text("$label ▾") })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    expanded = false
                    select(id)
                })
            }
        }
    }
}
