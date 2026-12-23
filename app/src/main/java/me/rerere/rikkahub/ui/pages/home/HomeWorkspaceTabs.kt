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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.CloudServer
import me.rerere.hugeicons.stroke.Database02
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.SourceCode
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.rikkahub.BuildConfig
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentDemoFixtures
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.data.datastore.ConversationSortOrder
import me.rerere.rikkahub.data.examdocs.ExamDocsRepository
import me.rerere.rikkahub.data.update.ApkUpdates
import me.rerere.rikkahub.data.update.usesAntigravityUpdates
import me.rerere.rikkahub.data.workflow.WorkflowRepository
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.pages.chat.ConversationResultBadge
import me.rerere.rikkahub.utils.toLocalString
import org.koin.compose.koinInject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.uuid.Uuid

@Composable
internal fun HomeSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    palette: HomePalette? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!badge.isNullOrBlank() && palette != null) {
            Surface(
                shape = CircleShape,
                color = palette.demoBadgeBg,
                contentColor = palette.demoBadgeContent,
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
internal fun HomeEmptyPlaceholder(
    message: String,
    palette: HomePalette,
    modifier: Modifier = Modifier,
    title: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.cardMuted,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private data class HomeGroupEntry(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val pillLabel: String? = null,
    val badge: (@Composable () -> Unit)? = null,
    val onClick: () -> Unit,
)

@Composable
private fun HomeGroupedCard(
    entries: List<HomeGroupEntry>,
    palette: HomePalette,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.cardMuted,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            entries.forEachIndexed { index, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = entry.onClick)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(palette.contentSheet, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = entry.icon,
                            contentDescription = null,
                            tint = palette.inkPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (entry.pillLabel != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = palette.statusPillBg,
                                ) {
                                    Text(
                                        text = entry.pillLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = palette.statusPillContent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = entry.subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    if (entry.badge != null) {
                        entry.badge.invoke()
                    } else {
                        Icon(
                            imageVector = HugeIcons.ArrowRight01,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.60f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                if (index < entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                        thickness = 0.5.dp,
                        color = palette.divider,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeFlatListRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    palette: HomePalette,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    tagLabel: String? = null,
    iconBg: Color = palette.cardMuted,
    iconTint: Color = palette.inkPrimary,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(iconBg, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.5.sp,
                        fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!tagLabel.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = palette.demoBadgeBg,
                        contentColor = palette.demoBadgeContent,
                    ) {
                        Text(
                            text = tagLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = if (emphasized) palette.statusDot else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
internal fun DocumentsTab(
    padding: PaddingValues,
    listState: LazyListState,
    palette: HomePalette,
) {
    val nav = LocalNavController.current
    val repository = koinInject<ExamDocsRepository>()
    val sites by repository.siteSettingsFlow.collectAsStateWithLifecycle()
    val recent by remember(repository) { repository.observeRecentReads() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val activeLabel = stringResource(R.string.home_active_site)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
    ) {
        item(key = "docs_sites_header") {
            HomeSectionLabel(stringResource(R.string.home_docs_sites))
            Spacer(Modifier.height(4.dp))
        }
        item(key = "docs_sites_group") {
            HomeGroupedCard(
                entries = sites.sites.map { site ->
                    HomeGroupEntry(
                        icon = HugeIcons.Book02,
                        title = site.name,
                        subtitle = site.baseUrl.removePrefix("https://").removePrefix("http://"),
                        pillLabel = if (site.baseUrl == sites.active.baseUrl && sites.sites.size > 1) {
                            activeLabel
                        } else {
                            null
                        },
                        onClick = {
                            repository.switchSite(site)
                            nav.navigate(Screen.ExamDocs())
                        },
                    )
                },
                palette = palette,
            )
        }

        item(key = "docs_recent_header") {
            Spacer(Modifier.height(18.dp))
            HomeSectionLabel(stringResource(R.string.home_recent_reading))
            Spacer(Modifier.height(4.dp))
        }

        if (recent.isEmpty()) {
            item(key = "docs_recent_empty") {
                HomeEmptyPlaceholder(
                    message = stringResource(R.string.home_recent_reading_empty),
                    palette = palette,
                )
            }
        } else {
            items(recent, key = { "recent_${it.url}" }) { page ->
                HomeFlatListRow(
                    icon = HugeIcons.Clock01,
                    title = page.title,
                    subtitle = page.breadcrumb.ifBlank {
                        page.url.removePrefix("https://").removePrefix("http://")
                    },
                    palette = palette,
                    trailing = {
                        Icon(
                            imageVector = HugeIcons.ArrowRight01,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    onClick = { nav.navigate(Screen.ExamDocs(initialUrl = page.url)) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
internal fun AgentTab(
    padding: PaddingValues,
    listState: LazyListState,
    repository: AgentRepository,
    activeIds: Set<Uuid>,
    palette: HomePalette,
    onNewTask: () -> Unit,
) {
    val nav = LocalNavController.current
    val session by koinInject<WorkflowRepository>().session.collectAsStateWithLifecycle()
    val tasks by remember(repository) {
        repository.observeConversations(ConversationSortOrder.UPDATE_TIME)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val statuses by remember(repository) { repository.observeConversationStatusMap() }
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    LaunchedEffect(repository) { repository.syncThreadsFromRemoteIfStale() }

    val showDemo = session == null && tasks.isEmpty()
    val demoTasks = remember(showDemo) {
        if (showDemo) AgentDemoFixtures.demoConversations() else emptyList()
    }
    val untitled = stringResource(R.string.home_untitled_task)
    val running = stringResource(R.string.home_running)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
    ) {
        if (showDemo) {
            item(key = "agent_demo_header") {
                HomeSectionLabel(
                    text = stringResource(R.string.home_agent_tasks),
                    badge = "本地示例",
                    palette = palette,
                )
            }
            item(key = "agent_demo_notice") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = palette.cardMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "当前未登录云端账号，已加载本地模拟任务。点击可直接体验思考块详情弹窗、Diff 统计与智能代码块解析。",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
            items(demoTasks, key = { "demo_${it.id}" }) { demo ->
                val dateLabel = demo.updateAt.toHomeShortDate()
                HomeFlatListRow(
                    icon = HugeIcons.Sparkles,
                    title = demo.title,
                    subtitle = demo.preview,
                    palette = palette,
                    tagLabel = "示例",
                    iconBg = palette.statusPillBg,
                    iconTint = palette.statusPillContent,
                    trailing = {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            maxLines = 1,
                        )
                    },
                    onClick = { nav.navigate(Screen.Agent(demo.id.toString())) },
                    modifier = Modifier.animateItem(),
                )
            }
        } else if (tasks.isEmpty()) {
            item(key = "agent_empty") {
                Spacer(Modifier.height(12.dp))
                HomeEmptyPlaceholder(
                    title = stringResource(R.string.home_new_task),
                    message = stringResource(R.string.home_agent_empty_hint),
                    palette = palette,
                    onClick = onNewTask,
                )
            }
        } else {
            item(key = "agent_tasks_header") {
                HomeSectionLabel(stringResource(R.string.home_agent_tasks))
            }
            items(tasks, key = { it.id.toString() }) { task ->
                val active = task.id in activeIds
                val status = statuses[task.id]
                val dateLabel = task.updateAt.toHomeShortDate()
                HomeFlatListRow(
                    icon = if (active) HugeIcons.Sparkles else HugeIcons.Clock01,
                    title = task.title.ifBlank { untitled },
                    subtitle = if (active) "$running · $dateLabel" else task.preview.ifBlank { dateLabel },
                    palette = palette,
                    emphasized = active,
                    iconBg = if (active) palette.cardHighlight else palette.cardMuted,
                    iconTint = if (active) palette.statusDot else palette.inkPrimary,
                    trailing = {
                        if (!active && status?.hasUnread == true) {
                            ConversationResultBadge(failed = status.remoteStatus == "failed")
                        } else {
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                maxLines = 1,
                            )
                        }
                    },
                    onClick = { nav.navigate(Screen.Agent(task.id.toString())) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
internal fun WorkflowTab(
    padding: PaddingValues,
    listState: LazyListState,
    palette: HomePalette,
) {
    val nav = LocalNavController.current
    val session by koinInject<WorkflowRepository>().session.collectAsStateWithLifecycle()
    val workflow = stringResource(R.string.home_workflow)
    val summary = stringResource(if (session == null) R.string.home_workflow_login else R.string.home_workflow_summary)
    val servers = stringResource(R.string.home_servers)
    val metrics = stringResource(R.string.home_server_summary)
    val database = stringResource(R.string.home_database)
    val records = stringResource(R.string.home_database_summary)
    val codeEditor = stringResource(R.string.home_code_editor)
    val codeEditorSummary = stringResource(R.string.home_code_editor_summary)
    val updates = stringResource(R.string.apk_updates_title)
    val installedVersion = if (usesAntigravityUpdates) {
        stringResource(
            R.string.apk_updates_current_version,
            BuildConfig.VERSION_NAME,
            koinInject<ApkUpdates>().installedVersion,
        )
    } else {
        null
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
    ) {
        item(key = "workflow_services_header") {
            HomeSectionLabel(stringResource(R.string.home_workflow_services))
            Spacer(Modifier.height(4.dp))
        }
        item(key = "workflow_services_group") {
            HomeGroupedCard(
                entries = listOf(
                    HomeGroupEntry(
                        icon = HugeIcons.GitFork,
                        title = workflow,
                        subtitle = summary,
                        onClick = { nav.navigate(Screen.Workflow) },
                    ),
                    HomeGroupEntry(
                        icon = HugeIcons.CloudServer,
                        title = servers,
                        subtitle = metrics,
                        onClick = { nav.navigate(Screen.Beszel) },
                    ),
                    HomeGroupEntry(
                        icon = HugeIcons.Database02,
                        title = database,
                        subtitle = records,
                        onClick = { nav.navigate(Screen.PocketBase) },
                    ),
                    HomeGroupEntry(
                        icon = HugeIcons.SourceCode,
                        title = codeEditor,
                        subtitle = codeEditorSummary,
                        onClick = { nav.navigate(Screen.CodeEditor) },
                    ),
                ),
                palette = palette,
            )
        }

        if (installedVersion != null) {
            item(key = "workflow_app_header") {
                Spacer(Modifier.height(18.dp))
                HomeSectionLabel(stringResource(R.string.home_workflow_app))
                Spacer(Modifier.height(4.dp))
            }
            item(key = "workflow_app_group") {
                HomeGroupedCard(
                    entries = listOf(
                        HomeGroupEntry(
                            icon = HugeIcons.Download01,
                            title = updates,
                            subtitle = installedVersion,
                            onClick = { nav.navigate(Screen.ApkDownloads) },
                        ),
                    ),
                    palette = palette,
                )
            }
        }
    }
}

internal fun Instant.toHomeShortDate(): String {
    val dateTime = atZone(ZoneId.systemDefault())
    val date = dateTime.toLocalDate()
    val today = LocalDate.now()
    return if (date == today) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).format(dateTime)
    } else {
        date.toLocalString(includeYear = date.year != today.year)
    }
}
