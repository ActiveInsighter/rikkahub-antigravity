package me.rerere.rikkahub.ui.pages.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import me.rerere.rikkahub.ui.components.nav.SmoothLargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Brain02
import me.rerere.hugeicons.stroke.ChartColumn
import me.rerere.hugeicons.stroke.Download04
import me.rerere.hugeicons.stroke.Upload02
import me.rerere.hugeicons.stroke.Zap
import me.rerere.rikkahub.data.agent.AgentUsageRecordEntity
import me.rerere.rikkahub.data.agent.AgentUsageTotals
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import me.rerere.rikkahub.utils.toLocalDateTime
import org.koin.androidx.compose.koinViewModel
import java.time.Instant

@Composable
fun AgentStatsPage(vm: AgentStatsVM = koinViewModel()) {
    val totals by vm.totals.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SmoothLargeTopAppBar(
                title = { Text("Agent 用量统计") },
                subtitle = { Text("累计总使用 Token 与近期记录") },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        containerColor = CustomColors.topBarColors.containerColor,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding + PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                AgentTotalTokenCard(totals = totals, modifier = Modifier.padding(horizontal = 8.dp))
            }
            item {
                AgentUsageBreakdownGrid(totals = totals, modifier = Modifier.padding(horizontal = 8.dp))
            }
            if (recent.isNotEmpty()) {
                item {
                    CardGroup(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        title = { Text("近期记录") },
                    ) {
                        recent.forEach { record ->
                            item(
                                headlineContent = {
                                    Text(
                                        text = record.modelName ?: record.modelId ?: "未知模型",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = buildString {
                                            append(Instant.ofEpochMilli(record.createdAt).toLocalDateTime())
                                            append(" · 输入 ")
                                            append(formatTokens(record.promptTokens))
                                            append(" · 输出 ")
                                            append(formatTokens(record.completionTokens))
                                            if (record.cachedTokens > 0) {
                                                append(" · 缓存 ")
                                                append(formatTokens(record.cachedTokens))
                                            }
                                            if (record.reasoningTokens > 0) {
                                                append(" · 推理 ")
                                                append(formatTokens(record.reasoningTokens))
                                            }
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                trailingContent = {
                                    Text(
                                        text = formatTokens(record.displayTotalTokens()),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                            )
                        }
                    }
                }
            } else {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        colors = CustomColors.cardColorsOnSurfaceContainer,
                    ) {
                        Text(
                            text = if (totals == null) "正在读取 Agent 用量…" else "暂无 Agent 用量记录",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentTotalTokenCard(
    totals: AgentUsageTotals?,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), colors = CustomColors.cardColorsOnSurfaceContainer) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = HugeIcons.ChartColumn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "总使用 Token",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = totals?.let { formatTokens(it.displayTotalTokens()) } ?: "—",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "累计所有 Agent 会话的输入、输出、缓存与推理 Token",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AgentUsageBreakdownGrid(
    totals: AgentUsageTotals?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatCard(
                modifier = Modifier.weight(1f),
                icon = HugeIcons.Upload02,
                label = "输入 Token",
                value = totals?.let { formatTokens(it.promptTokens) } ?: "—",
            )
            StatCard(
                modifier = Modifier.weight(1f),
                icon = HugeIcons.Download04,
                label = "输出 Token",
                value = totals?.let { formatTokens(it.completionTokens) } ?: "—",
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatCard(
                modifier = Modifier.weight(1f),
                icon = HugeIcons.Zap,
                label = "缓存 Token",
                value = totals?.let { formatTokens(it.cachedTokens) } ?: "—",
            )
            StatCard(
                modifier = Modifier.weight(1f),
                icon = HugeIcons.Brain02,
                label = "推理 Token",
                value = totals?.let { formatTokens(it.reasoningTokens) } ?: "—",
            )
        }
    }
}

private fun AgentUsageTotals.displayTotalTokens(): Long =
    totalTokens.takeIf { it > 0 }
        ?: (promptTokens + completionTokens + cachedTokens + reasoningTokens)

private fun AgentUsageRecordEntity.displayTotalTokens(): Long =
    totalTokens.takeIf { it > 0 }
        ?: (promptTokens + completionTokens + cachedTokens + reasoningTokens)
