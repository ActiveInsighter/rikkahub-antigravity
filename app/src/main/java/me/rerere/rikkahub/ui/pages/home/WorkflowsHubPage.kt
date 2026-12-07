package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.CloudServer
import me.rerere.hugeicons.stroke.ComputerTerminal01
import me.rerere.hugeicons.stroke.Database02
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.update.usesAntigravityUpdates
import me.rerere.rikkahub.data.workflow.WorkflowRepository
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalTabBarBottomPadding
import me.rerere.rikkahub.ui.theme.CustomColors
import org.koin.compose.koinInject

@Composable
fun WorkflowsHubPage() {
    val navController = LocalNavController.current
    val workflowRepository: WorkflowRepository = koinInject()
    val session by workflowRepository.session.collectAsStateWithLifecycle()
    val tabBarBottomPadding = LocalTabBarBottomPadding.current

    Scaffold(
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = innerPadding.calculateBottomPadding() + tabBarBottomPadding + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Workspace Hub",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "工作台",
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = { navController.navigate(Screen.Workflow) },
                            shape = CircleShape,
                            color = if (session != null) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                CustomColors.listItemColors.containerColor
                            },
                        ) {
                            Text(
                                text = if (session != null) "已连接" else "未连接",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (session != null) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }

                        if (usesAntigravityUpdates) {
                            Surface(
                                onClick = { navController.navigate(Screen.ApkDownloads) },
                                shape = CircleShape,
                                color = CustomColors.listItemColors.containerColor,
                            ) {
                                IconButton(
                                    onClick = { navController.navigate(Screen.ApkDownloads) },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = HugeIcons.Download01,
                                        contentDescription = "应用更新",
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = { navController.navigate(Screen.Setting) },
                            shape = CircleShape,
                            color = CustomColors.listItemColors.containerColor,
                        ) {
                            IconButton(
                                onClick = { navController.navigate(Screen.Setting) },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = HugeIcons.Settings03,
                                    contentDescription = "设置",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "core_services") {
                CardGroup(
                    title = { Text("核心服务") },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.Workflow) },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.GitFork,
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        },
                        supportingContent = {
                            Text("云端编排 · 运行记录、定时任务与资料库")
                        },
                        trailingContent = {
                            Icon(
                                imageVector = HugeIcons.ArrowRight01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    ) {
                        Text("工作流")
                    }

                    item(
                        onClick = { navController.navigate(Screen.Beszel) },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.CloudServer,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        },
                        supportingContent = {
                            Text("Beszel 监控 · 实时指标、容器与告警")
                        },
                        trailingContent = {
                            Icon(
                                imageVector = HugeIcons.ArrowRight01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    ) {
                        Text("服务器状况")
                    }

                    item(
                        onClick = { navController.navigate(Screen.PocketBase) },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.Database02,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        },
                        supportingContent = {
                            Text("PocketBase 控制台 · 表结构、记录、日志与 SQL")
                        },
                        trailingContent = {
                            Icon(
                                imageVector = HugeIcons.ArrowRight01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    ) {
                        Text("数据库")
                    }
                }
            }

            item(key = "tools_and_workspace") {
                CardGroup(
                    title = { Text("工作区与工具") },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.Workspaces) },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.ComputerTerminal01,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        },
                        supportingContent = {
                            Text("本地 PRoot 与 SSH 远程沙盒终端")
                        },
                        trailingContent = {
                            Icon(
                                imageVector = HugeIcons.ArrowRight01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    ) {
                        Text("工作区")
                    }

                    item(
                        onClick = { navController.navigate(Screen.History) },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.Clock01,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        },
                        supportingContent = {
                            Text("浏览与搜索本地 Chat 记录")
                        },
                        trailingContent = {
                            Icon(
                                imageVector = HugeIcons.ArrowRight01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    ) {
                        Text("对话历史")
                    }

                    item(
                        onClick = { navController.navigate(Screen.Setting) },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.Settings03,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        supportingContent = {
                            Text("模型、默认标签页、全屏显示与外观")
                        },
                        trailingContent = {
                            Icon(
                                imageVector = HugeIcons.ArrowRight01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    ) {
                        Text("应用设置")
                    }
                }
            }
        }
    }
}
