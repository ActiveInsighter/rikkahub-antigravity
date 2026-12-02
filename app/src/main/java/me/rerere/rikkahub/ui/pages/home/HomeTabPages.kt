package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.BubbleChat
import me.rerere.hugeicons.stroke.ChartColumn
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.CloudServer
import me.rerere.hugeicons.stroke.ComputerTerminal01
import me.rerere.hugeicons.stroke.Database02
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.GlobalSearch
import me.rerere.hugeicons.stroke.Image02
import me.rerere.hugeicons.stroke.MessageAdd01
import me.rerere.hugeicons.stroke.Package
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.Translate
import me.rerere.hugeicons.stroke.UserCircle
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentConversationStatusInfo
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.toLocalDateTime
import kotlin.uuid.Uuid

private val TabContentPadding = PaddingValues(
    start = 16.dp,
    end = 16.dp,
    top = 8.dp,
    bottom = 112.dp,
)

@Composable
fun DocsTabContent(
    onOpenExamDocs: () -> Unit,
) {
    val navController = LocalNavController.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = TabContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "docs_hero") {
            SpotlightHeroCard(
                badgeText = "Exam Docs · Study Docs",
                title = "文档阅读器",
                description = "离线缓存目录与正文，支持题目作答、进度同步与多站点切换",
                buttonText = "打开阅读器",
                buttonIcon = HugeIcons.Book02,
                heroIcon = HugeIcons.Book02,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                accentColor = MaterialTheme.colorScheme.primary,
                onAccentColor = MaterialTheme.colorScheme.onPrimary,
                onClick = onOpenExamDocs,
            )
        }

        item(key = "docs_quick_grid") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WorkspaceTileCard(
                    title = "学习统计",
                    subtitle = "作答记录与正确率概览",
                    icon = HugeIcons.ChartColumn,
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { navController.navigate(Screen.ExamDocsStats) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 128.dp),
                )
                WorkspaceTileCard(
                    title = "账号与同步",
                    subtitle = "云端同步学习进度",
                    icon = HugeIcons.UserCircle,
                    iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { navController.navigate(Screen.ExamDocsAccount) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 128.dp),
                )
            }
        }

        item(key = "docs_settings_group") {
            CardGroup(
                title = { Text("站点与偏好") },
            ) {
                item(
                    onClick = { navController.navigate(Screen.ExamDocsSiteSettings) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.GlobalSearch,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    },
                    supportingContent = {
                        Text("管理 Exam Docs、Study Docs 与自定义文档站点")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("站点管理")
                }

                item(
                    onClick = { navController.navigate(Screen.ExamDocsSettings) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.Settings03,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    },
                    supportingContent = {
                        Text("缓存策略、同步选项与阅读器参数")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("文档设置")
                }

                item(
                    onClick = { navController.navigate(Screen.ExamDocsUISettings) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.Sparkles,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    },
                    supportingContent = {
                        Text("字体大小、代码高亮与排版样式")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("阅读界面样式")
                }
            }
        }
    }
}

@Composable
fun AgentTabContent(
    activeAgentIds: Set<Uuid>,
    recentAgentConversations: List<Conversation>,
    agentStatusMap: Map<Uuid, AgentConversationStatusInfo>,
    onNewAgentTask: () -> Unit,
    onOpenAgent: (Uuid) -> Unit,
) {
    val navController = LocalNavController.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = TabContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "agent_hero") {
            SpotlightHeroCard(
                badgeText = if (activeAgentIds.isNotEmpty()) {
                    "${activeAgentIds.size} 个任务运行中"
                } else {
                    "Antigravity Agent"
                },
                showPulseDot = activeAgentIds.isNotEmpty(),
                title = "云端 Agent",
                description = "异步执行任务，实时同步推理步骤、工具调用与产物",
                buttonText = "新建任务",
                buttonIcon = HugeIcons.Add01,
                heroIcon = HugeIcons.Sparkles,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                accentColor = MaterialTheme.colorScheme.primary,
                onAccentColor = MaterialTheme.colorScheme.onPrimary,
                onClick = onNewAgentTask,
            )
        }

        item(key = "agent_actions_grid") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WorkspaceTileCard(
                    title = "ACP 远程开发",
                    subtitle = "连接远端项目与多 Agent",
                    icon = HugeIcons.ComputerTerminal01,
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { navController.navigate(Screen.AgentWorkflow) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 128.dp),
                )
                WorkspaceTileCard(
                    title = "Agent 设置",
                    subtitle = "默认模型、权限与策略",
                    icon = HugeIcons.Settings03,
                    iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { navController.navigate(Screen.AgentSetting) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 128.dp),
                )
            }
        }

        item(key = "agent_recent_list") {
            val recentItems = remember(recentAgentConversations) {
                recentAgentConversations.take(6)
            }
            if (recentItems.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = CustomColors.listItemColors.containerColor,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "暂无 Agent 任务",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "点击上方「新建任务」发起你的第一个云端 Agent 会话",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                CardGroup(
                    title = { Text("最近 Agent") },
                ) {
                    recentItems.forEach { conv ->
                        val isActive = conv.id in activeAgentIds
                        val hasUnread = agentStatusMap[conv.id]?.hasUnread == true
                        val timeText = conv.updateAt.toLocalDateTime()
                        item(
                            onClick = { onOpenAgent(conv.id) },
                            leadingContent = {
                                CardGroupIcon(
                                    icon = if (isActive) HugeIcons.Sparkles else HugeIcons.Clock01,
                                    containerColor = if (isActive) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = if (isActive) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = if (isActive) "运行中 · $timeText" else timeText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (hasUnread) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary),
                                        )
                                    }
                                    NavArrowIcon()
                                }
                            },
                        ) {
                            Text(
                                text = conv.title.ifBlank { "未命名任务" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatTabContent(
    assistantName: String,
    recentConversations: List<Conversation>,
    onStartChat: () -> Unit,
    onOpenConversation: (Uuid) -> Unit,
) {
    val navController = LocalNavController.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = TabContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Claude 风格对话入口卡片
        item(key = "chat_hero") {
            val shape = RoundedCornerShape(28.dp)
            Surface(
                onClick = onStartChat,
                shape = shape,
                color = CustomColors.listItemColors.containerColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = HugeIcons.BubbleChat,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "开始对话",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "当前助手：$assistantName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // 仿 Claude 底部胶囊输入条引导按钮
                    Surface(
                        onClick = onStartChat,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "输入想法，开始与 AI 对话...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = HugeIcons.MessageAdd01,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "chat_quick_grid") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WorkspaceTileCard(
                    title = "对话历史",
                    subtitle = "浏览与搜索本地会话",
                    icon = HugeIcons.Clock01,
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { navController.navigate(Screen.History) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 124.dp),
                )
                WorkspaceTileCard(
                    title = "助手列表",
                    subtitle = "切换角色与系统提示词",
                    icon = HugeIcons.UserCircle,
                    iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    iconContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { navController.navigate(Screen.Assistant) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 124.dp),
                )
            }
        }

        if (recentConversations.isNotEmpty()) {
            item(key = "chat_recent_list") {
                val recentItems = remember(recentConversations) {
                    recentConversations.take(5)
                }
                CardGroup(
                    title = { Text("最近对话") },
                ) {
                    recentItems.forEach { conv ->
                        item(
                            onClick = { onOpenConversation(conv.id) },
                            leadingContent = {
                                CardGroupIcon(
                                    icon = HugeIcons.BubbleChat,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = conv.updateAt.toLocalDateTime(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = { NavArrowIcon() },
                        ) {
                            Text(
                                text = conv.title.ifBlank { "新对话" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item(key = "chat_more_group") {
            CardGroup(
                title = { Text("探索更多") },
            ) {
                item(
                    onClick = { navController.navigate(Screen.MessageSearch) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.Search01,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    },
                    supportingContent = { Text("全文检索历史聊天消息") },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("消息搜索")
                }

                item(
                    onClick = { navController.navigate(Screen.Favorite) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.Favourite,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    },
                    supportingContent = { Text("查看已收藏的精彩回答") },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("我的收藏")
                }
            }
        }
    }
}

@Composable
fun ToolTabContent(
    isWorkflowConnected: Boolean,
) {
    val navController = LocalNavController.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = TabContentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 核心服务：工作流、数据库、服务器
        item(key = "tool_core_infra") {
            CardGroup(
                title = { Text("核心服务") },
            ) {
                item(
                    onClick = { navController.navigate(Screen.Workflow) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.GitFork,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    },
                    supportingContent = {
                        Text(
                            if (isWorkflowConnected) {
                                "已连接 · 云端编排、计划任务与资料库"
                            } else {
                                "未连接 · 云端编排、计划任务与资料库"
                            },
                        )
                    },
                    trailingContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isWorkflowConnected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline
                                        },
                                    ),
                            )
                            NavArrowIcon()
                        }
                    },
                ) {
                    Text("工作流")
                }

                item(
                    onClick = { navController.navigate(Screen.PocketBase) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.Database02,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    },
                    supportingContent = {
                        Text("PocketBase 控制台 · 表结构、记录、日志与 SQL")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("数据库")
                }

                item(
                    onClick = { navController.navigate(Screen.Beszel) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.CloudServer,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    },
                    supportingContent = {
                        Text("Beszel 监控 · 实时指标、容器与告警")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("服务器")
                }
            }
        }

        // 效率与扩展工具
        item(key = "tool_extensions") {
            CardGroup(
                title = { Text("效率与扩展") },
            ) {
                item(
                    onClick = { navController.navigate(Screen.Workspaces) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.ComputerTerminal01,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    },
                    supportingContent = {
                        Text("本地与 SSH 沙盒终端、文件管理")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("工作区")
                }

                item(
                    onClick = { navController.navigate(Screen.MediaCreationSessions) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.Image02,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    },
                    supportingContent = {
                        Text("图像与多模态创作会话")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("媒体创作")
                }

                item(
                    onClick = { navController.navigate(Screen.Translator) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.Translate,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    },
                    supportingContent = {
                        Text("多语言 AI 翻译与历史记录")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("AI 翻译")
                }

                item(
                    onClick = { navController.navigate(Screen.Extensions) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.Package,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    supportingContent = {
                        Text("提示词、快捷消息与 Skills 技能")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("扩展与技能")
                }

                item(
                    onClick = { navController.navigate(Screen.Stats) },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.ChartColumn,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    supportingContent = {
                        Text("Token 消耗与模型使用统计")
                    },
                    trailingContent = { NavArrowIcon() },
                ) {
                    Text("用量统计")
                }
            }
        }
    }
}

@Composable
private fun NavArrowIcon() {
    Icon(
        imageVector = HugeIcons.ArrowRight01,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
    )
}

@Composable
private fun SpotlightHeroCard(
    badgeText: String,
    title: String,
    description: String,
    buttonText: String,
    buttonIcon: ImageVector,
    heroIcon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    accentColor: Color,
    onAccentColor: Color,
    onClick: () -> Unit,
    showPulseDot: Boolean = false,
) {
    val shape = RoundedCornerShape(28.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accentColor,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = heroIcon,
                            contentDescription = null,
                            tint = onAccentColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showPulseDot) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                            )
                        }
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Button(
                onClick = onClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = onAccentColor,
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = buttonIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = buttonText,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun WorkspaceTileCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconContainerColor: Color,
    iconContentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = CustomColors.listItemColors.containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.clip(shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = iconContainerColor,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconContentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Icon(
                    imageVector = HugeIcons.ArrowRight01,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
