package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.CloudServer
import me.rerere.hugeicons.stroke.Database02
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.data.datastore.ConversationSortOrder
import me.rerere.rikkahub.data.examdocs.ExamDocsRepository
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.workflow.WorkflowRepository
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.CardGroupScope
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.pages.chat.ConversationResultBadge
import me.rerere.rikkahub.utils.toMessageTimeString
import org.koin.compose.koinInject
import java.time.ZoneId
import kotlin.uuid.Uuid

private fun CardGroupScope.destination(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean = false,
    badge: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = item(
    onClick = onClick,
    leadingContent = {
        if (active) {
            CardGroupIcon(
                icon,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            CardGroupIcon(icon)
        }
    },
    supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    trailingContent = badge ?: { Icon(HugeIcons.ArrowRight01, contentDescription = null) },
) {
    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun FeaturedDestination(
    icon: ImageVector,
    label: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, Modifier.size(20.dp))
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLargeEmphasized)
                Icon(HugeIcons.ArrowRight01, null, Modifier.size(20.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLargeEmphasized,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun DocumentsTab(padding: PaddingValues) {
    val nav = LocalNavController.current
    val repository = koinInject<ExamDocsRepository>()
    val sites by repository.siteSettingsFlow.collectAsStateWithLifecycle()
    val reads by remember(repository) { repository.observeRecentReads() }
        .collectAsStateWithLifecycle(initialValue = null)
    val recent = reads ?: return HomeLoading()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        recent.firstOrNull()?.let { page ->
            item(key = "continue") {
                FeaturedDestination(
                    icon = HugeIcons.Book02,
                    label = stringResource(R.string.home_continue_reading),
                    title = page.title.ifBlank { page.url },
                    subtitle = page.breadcrumb.ifBlank { page.url },
                ) { nav.navigate(Screen.ExamDocs(initialUrl = page.url)) }
            }
        }
        item(key = "sites") {
            CardGroup(title = { Text(stringResource(R.string.home_sites)) }) {
                sites.sites.forEach { site ->
                    destination(HugeIcons.Book02, site.name, site.baseUrl) {
                        repository.switchSite(site)
                        nav.navigate(Screen.ExamDocs())
                    }
                }
            }
        }
        if (recent.size > 1) {
            item {
                CardGroup(title = { Text(stringResource(R.string.home_recent_reading)) }) {
                    recent.drop(1).forEach { page ->
                        destination(HugeIcons.Clock01, page.title, page.breadcrumb.ifBlank { page.url }) {
                            nav.navigate(Screen.ExamDocs(initialUrl = page.url))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AgentTab(
    padding: PaddingValues,
    repository: AgentRepository,
    activeIds: Set<Uuid>,
    onNewTask: () -> Unit,
) {
    val nav = LocalNavController.current
    val taskList by remember(repository) {
        repository.observeConversations(ConversationSortOrder.UPDATE_TIME)
    }.collectAsStateWithLifecycle(initialValue = null)
    val statuses by remember(repository) { repository.observeConversationStatusMap() }
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    LaunchedEffect(repository) { repository.syncThreadsFromRemoteIfStale() }
    val untitled = stringResource(R.string.home_untitled_task)
    val running = stringResource(R.string.home_running)
    val tasks: List<Conversation> = taskList ?: return HomeLoading()
    if (tasks.isEmpty()) {
        HomePrompt(
            HugeIcons.Sparkles,
            stringResource(R.string.home_no_tasks),
            stringResource(R.string.home_new_task),
            onNewTask,
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tasks, key = { it.id.toString() }) { task ->
            val active = task.id in activeIds
            val status = statuses[task.id]
            CardGroup {
                destination(
                    icon = if (active) HugeIcons.Sparkles else HugeIcons.Clock01,
                    title = task.title.ifBlank { untitled },
                    subtitle = (if (active) "$running · " else "") + task.updateAt
                        .atZone(ZoneId.systemDefault()).toLocalDateTime().toMessageTimeString(),
                    active = active,
                    badge = if (!active && status?.hasUnread == true) {
                        { ConversationResultBadge(failed = status.remoteStatus == "failed") }
                    } else null,
                ) { nav.navigate(Screen.Agent(task.id.toString())) }
            }
        }
    }
}

@Composable
internal fun WorkflowTab(padding: PaddingValues) {
    val nav = LocalNavController.current
    val session by koinInject<WorkflowRepository>().session.collectAsStateWithLifecycle()
    val workflow = stringResource(R.string.home_workflow)
    val summary = stringResource(if (session == null) R.string.home_workflow_login else R.string.home_workflow_summary)
    val servers = stringResource(R.string.home_servers)
    val metrics = stringResource(R.string.home_server_summary)
    val database = stringResource(R.string.home_database)
    val records = stringResource(R.string.home_database_summary)
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            FeaturedDestination(HugeIcons.GitFork, workflow, "AnyWorkflow", summary) {
                nav.navigate(Screen.Workflow)
            }
        }
        item {
            CardGroup {
                destination(HugeIcons.CloudServer, servers, metrics) {
                    nav.navigate(Screen.Beszel)
                }
                destination(HugeIcons.Database02, database, records) {
                    nav.navigate(Screen.PocketBase)
                }
            }
        }
    }
}
