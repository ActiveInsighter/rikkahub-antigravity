package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.Settings03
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
import me.rerere.rikkahub.ui.components.ui.cardGroupItemShape
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.pages.chat.ConversationResultBadge
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import me.rerere.rikkahub.utils.toLocalDateTime
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

private fun CardGroupScope.destination(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconContainerColor: Color? = null,
    iconContentColor: Color? = null,
    badge: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = item(
    onClick = onClick,
    leadingContent = {
        if (iconContainerColor != null && iconContentColor != null) {
            CardGroupIcon(
                icon = icon,
                containerColor = iconContainerColor,
                contentColor = iconContentColor,
            )
        } else {
            CardGroupIcon(icon)
        }
    },
    supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    trailingContent = badge ?: { Icon(HugeIcons.ArrowRight01, contentDescription = null) },
) {
    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun FeaturedWorkspaceCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    badge: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(iconContainerColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = iconContentColor,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (badge != null) {
                badge()
            } else {
                Icon(
                    imageVector = HugeIcons.ArrowRight01,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WorkspaceEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    actionIcon: ImageVector,
    contentPadding: PaddingValues,
    onAction: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmallEmphasized,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            FilledTonalButton(onClick = onAction) {
                Icon(
                    imageVector = actionIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(actionLabel)
            }
        }
    }
}

@Composable
internal fun DocumentsTab(padding: PaddingValues) {
    val nav = LocalNavController.current
    val repository = koinInject<ExamDocsRepository>()
    val sites by repository.siteSettingsFlow.collectAsStateWithLifecycle()
    val recent by remember(repository) { repository.observeRecentReads() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    if (sites.sites.isEmpty() && recent.isEmpty()) {
        WorkspaceEmptyState(
            icon = HugeIcons.Book02,
            title = stringResource(R.string.home_documents),
            subtitle = stringResource(R.string.settings),
            actionLabel = stringResource(R.string.settings),
            actionIcon = HugeIcons.Settings03,
            contentPadding = padding,
            onAction = { nav.navigate(Screen.ExamDocsSettings) },
        )
        return
    }

    val activeSite = sites.active
    val otherSites = remember(sites) { sites.sites.filter { it != activeSite } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "active_site") {
            FeaturedWorkspaceCard(
                icon = HugeIcons.Book02,
                title = activeSite.name,
                subtitle = activeSite.baseUrl.removePrefix("https://").removePrefix("http://"),
                onClick = {
                    repository.switchSite(activeSite)
                    nav.navigate(Screen.ExamDocs())
                },
            )
        }

        if (otherSites.isNotEmpty()) {
            item(key = "other_sites") {
                CardGroup {
                    otherSites.forEach { site ->
                        destination(
                            icon = HugeIcons.Book02,
                            title = site.name,
                            subtitle = site.baseUrl.removePrefix("https://").removePrefix("http://"),
                        ) {
                            repository.switchSite(site)
                            nav.navigate(Screen.ExamDocs())
                        }
                    }
                }
            }
        }

        if (recent.isNotEmpty()) {
            item(key = "recent_reads") {
                CardGroup(title = { Text(stringResource(R.string.home_recent_reading)) }) {
                    recent.forEach { page ->
                        destination(
                            icon = HugeIcons.Clock01,
                            title = page.title,
                            subtitle = page.breadcrumb.ifBlank { page.url },
                        ) {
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

    if (tasks.isEmpty()) {
        WorkspaceEmptyState(
            icon = HugeIcons.Sparkles,
            title = stringResource(R.string.home_agent),
            subtitle = "Antigravity Agent",
            actionLabel = stringResource(R.string.home_new_task),
            actionIcon = HugeIcons.Add01,
            contentPadding = padding,
            onAction = onNewTask,
        )
        return
    }

    val (activeTasks, historyTasks) = remember(tasks, activeIds) {
        tasks.partition { it.id in activeIds }
    }
    val untitled = stringResource(R.string.home_untitled_task)
    val runningLabel = stringResource(R.string.home_running)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (activeTasks.isNotEmpty()) {
            item(key = "active_header") {
                Text(
                    text = runningLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
            itemsIndexed(activeTasks, key = { _, it -> "active_${it.id}" }) { index, task ->
                AgentTaskRow(
                    task = task,
                    active = true,
                    hasUnread = false,
                    failed = false,
                    untitled = untitled,
                    runningLabel = runningLabel,
                    index = index,
                    count = activeTasks.size,
                    onClick = { nav.navigate(Screen.Agent(task.id.toString())) },
                    modifier = Modifier.animateItem(),
                )
            }
            if (historyTasks.isNotEmpty()) {
                item(key = "section_spacer") {
                    Spacer(Modifier.height(14.dp))
                }
            }
        }

        itemsIndexed(historyTasks, key = { _, it -> it.id.toString() }) { index, task ->
            val status = statuses[task.id]
            AgentTaskRow(
                task = task,
                active = false,
                hasUnread = status?.hasUnread == true,
                failed = status?.remoteStatus == "failed",
                untitled = untitled,
                runningLabel = runningLabel,
                index = index,
                count = historyTasks.size,
                onClick = { nav.navigate(Screen.Agent(task.id.toString())) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun AgentTaskRow(
    task: Conversation,
    active: Boolean,
    hasUnread: Boolean,
    failed: Boolean,
    untitled: String,
    runningLabel: String,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        headlineContent = {
            Text(
                text = task.title.ifBlank { untitled },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                text = if (active) "$runningLabel · ${task.updateAt.toLocalDateTime()}" else task.updateAt.toLocalDateTime(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            CardGroupIcon(
                icon = if (active) HugeIcons.Sparkles else HugeIcons.Clock01,
                containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            )
        },
        trailingContent = {
            if (!active && hasUnread) {
                ConversationResultBadge(failed = failed)
            } else {
                Icon(HugeIcons.ArrowRight01, contentDescription = null)
            }
        },
        colors = CustomColors.listItemColors,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardGroupItemShape(index, count))
            .clickable(onClick = onClick),
    )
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

    val tertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
    val onTertiaryContainer = MaterialTheme.colorScheme.onTertiaryContainer
    val secondaryContainer = MaterialTheme.colorScheme.secondaryContainer
    val onSecondaryContainer = MaterialTheme.colorScheme.onSecondaryContainer

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "featured_workflow") {
            FeaturedWorkspaceCard(
                icon = HugeIcons.GitFork,
                title = workflow,
                subtitle = summary,
                onClick = { nav.navigate(Screen.Workflow) },
            )
        }
        item(key = "infra_services") {
            CardGroup {
                destination(
                    icon = HugeIcons.CloudServer,
                    title = servers,
                    subtitle = metrics,
                    iconContainerColor = tertiaryContainer,
                    iconContentColor = onTertiaryContainer,
                ) {
                    nav.navigate(Screen.Beszel)
                }
                destination(
                    icon = HugeIcons.Database02,
                    title = database,
                    subtitle = records,
                    iconContainerColor = secondaryContainer,
                    iconContentColor = onSecondaryContainer,
                ) {
                    nav.navigate(Screen.PocketBase)
                }
            }
        }
    }
}
