package me.rerere.rikkahub.ui.pages.agent

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.data.agent.AgentServer

@Composable
internal fun AgentServerPicker(
    selected: AgentServer,
    onSelect: (AgentServer) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("选择服务器", style = MaterialTheme.typography.headlineSmall)
            Text(
                "后续消息将继续在这台服务器上执行",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AgentServer.entries.forEach { server ->
                    val active = selected == server
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = if (active) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().selectable(active, role = Role.RadioButton) {
                                onSelect(server)
                            }.padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(server.title, style = MaterialTheme.typography.titleMedium)
                                Text(server.description, style = MaterialTheme.typography.bodySmall)
                            }
                            RadioButton(selected = active, onClick = null)
                        }
                    }
                }
            }
            Text(
                "工作区  ·  默认工作区（暂不可切换）",
                modifier = Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
