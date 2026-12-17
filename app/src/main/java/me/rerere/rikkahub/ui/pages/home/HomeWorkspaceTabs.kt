package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.CloudServer
import me.rerere.hugeicons.stroke.Database02
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.rikkahub.BuildConfig
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.data.datastore.ConversationSortOrder
import me.rerere.rikkahub.data.examdocs.ExamDocsRepository
import me.rerere.rikkahub.data.update.ApkUpdates
import me.rerere.rikkahub.data.update.usesAntigravityUpdates
import me.rerere.rikkahub.data.workflow.WorkflowRepository
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.CardGroupScope
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.pages.chat.ConversationResultBadge
import me.rerere.rikkahub.utils.toLocalDateTime
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

private fun CardGroupScope.destination(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = item(
    onClick = onClick,
    leadingContent = { CardGroupIcon(icon) },
    supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    trailingContent = badge ?: { Icon(HugeIcons.ArrowRight01, contentDescription = null) },
) {
    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun DocumentsTab(padding: PaddingValues) {
    val nav = LocalNavController.current
    val repository = koinInject<ExamDocsRepository>()
    val sites by repository.siteSettingsFlow.collectAsStateWithLifecycle()
    val recent by remember(repository) { repository.observeRecentReads() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            CardGroup {
                sites.sites.forEach { site ->
                    destination(HugeIcons.Book02, site.name, site.baseUrl) {
                        repository.switchSite(site)
                        nav.navigate(Screen.ExamDocs())
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item {
                CardGroup(title = { Text(stringResource(R.string.home_recent_reading)) }) {
                    recent.forEach { page ->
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
    val tasks by remember(repository) {
        repository.observeConversations(ConversationSortOrder.UPDATE_TIME)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val statuses by remember(repository) { repository.observeConversationStatusMap() }
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    LaunchedEffect(repository) { repository.syncThreadsFromRemoteIfStale() }
    val untitled = stringResource(R.string.home_untitled_task)
    val running = stringResource(R.string.home_running)
    val newTask = stringResource(R.string.home_new_task)
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (tasks.isEmpty()) {
            item {
                CardGroup {
                    destination(HugeIcons.Add01, newTask, "Antigravity Agent", onClick = onNewTask)
                }
            }
        }
        items(tasks, key = { it.id.toString() }) { task ->
            val active = task.id in activeIds
            val status = statuses[task.id]
            CardGroup {
                destination(
                    icon = if (active) HugeIcons.Sparkles else HugeIcons.Clock01,
                    title = task.title.ifBlank { untitled },
                    subtitle = (if (active) "$running · " else "") + task.updateAt.toLocalDateTime(),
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
    val updates = stringResource(R.string.apk_updates_title)
    val installedVersion = if (usesAntigravityUpdates) {
        stringResource(
            R.string.apk_updates_current_version,
            BuildConfig.VERSION_NAME,
            koinInject<ApkUpdates>().installedVersion,
        )
    } else null
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = padding,
    ) {
        item {
            CardGroup {
                destination(HugeIcons.GitFork, workflow, summary) {
                    nav.navigate(Screen.Workflow)
                }
                destination(HugeIcons.CloudServer, servers, metrics) {
                    nav.navigate(Screen.Beszel)
                }
                destination(HugeIcons.Database02, database, records) {
                    nav.navigate(Screen.PocketBase)
                }
                if (installedVersion != null) {
                    destination(HugeIcons.Download01, updates, installedVersion) {
                        nav.navigate(Screen.ApkDownloads)
                    }
                }
            }
        }
    }
}
