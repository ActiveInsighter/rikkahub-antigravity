package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.BubbleChat
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.GridView
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.data.datastore.ConversationSortOrder
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.update.usesAntigravityUpdates
import me.rerere.rikkahub.data.workflow.WorkflowRepository
import me.rerere.rikkahub.ui.components.nav.ClaudeFloatingTabBar
import me.rerere.rikkahub.ui.components.nav.ClaudeTabItem
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.hooks.readBooleanPreference
import me.rerere.rikkahub.ui.hooks.readStringPreference
import me.rerere.rikkahub.ui.theme.CustomColors
import org.koin.compose.koinInject
import java.util.Calendar
import kotlin.uuid.Uuid

private enum class HomeTab(
    val label: String,
    val icon: ImageVector,
) {
    DOCS("文档", HugeIcons.Book02),
    AGENT("Agent", HugeIcons.Sparkles),
    CHAT("Chat", HugeIcons.BubbleChat),
    TOOL("工具", HugeIcons.GridView),
}

@Composable
fun HomePage() {
    val navController = LocalNavController.current
    val context = LocalContext.current
    val settings = LocalSettings.current
    val scope = rememberCoroutineScope()

    val agentRepository: AgentRepository = koinInject()
    val workflowRepository: WorkflowRepository = koinInject()
    val conversationRepository: ConversationRepository = koinInject()

    val currentAssistant = remember(settings) { settings.getCurrentAssistant() }
    val session by workflowRepository.session.collectAsStateWithLifecycle()
    val recentAgentConversations by remember(agentRepository) {
        agentRepository.observeConversations(ConversationSortOrder.UPDATE_TIME)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeAgentIds by remember(agentRepository) {
        agentRepository.observeActiveConversationIds()
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val agentStatusMap by remember(agentRepository) {
        agentRepository.observeConversationStatusMap()
    }.collectAsStateWithLifecycle(initialValue = emptyMap())
    val recentChatConversations by remember(conversationRepository, currentAssistant.id) {
        conversationRepository.getConversationsOfAssistant(currentAssistant.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        visible = true
        agentRepository.syncThreadsFromRemoteIfStale()
    }

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "早上好"
            in 12..13 -> "中午好"
            in 14..17 -> "下午好"
            else -> "晚上好"
        }
    }

    fun openChat() {
        val id = if (context.readBooleanPreference("create_new_conversation_on_start", true)) {
            Uuid.random().toString()
        } else {
            context.readStringPreference(
                "lastConversationId",
                Uuid.random().toString(),
            ) ?: Uuid.random().toString()
        }
        navController.navigate(Screen.Chat(id = id))
    }

    fun openAgent(targetId: Uuid = Uuid.random()) {
        navController.navigate(Screen.Agent(id = targetId.toString()))
    }

    val pagerState = rememberPagerState(
        initialPage = HomeTab.CHAT.ordinal,
        pageCount = { HomeTab.entries.size },
    )

    val tabs = remember(activeAgentIds.size) {
        HomeTab.entries.map { tab ->
            ClaudeTabItem(
                label = tab.label,
                icon = tab.icon,
                hasBadge = tab == HomeTab.AGENT && activeAgentIds.isNotEmpty(),
            )
        }
    }

    val pageBackground = CustomColors.topBarColors.containerColor

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + slideInVertically { -it / 4 },
            ) {
                HomeHeader(
                    greeting = greeting,
                    subtitle = when (HomeTab.entries[pagerState.currentPage]) {
                        HomeTab.DOCS -> "RikkaHub · 文档"
                        HomeTab.AGENT -> "RikkaHub · Agent"
                        HomeTab.CHAT -> "RikkaHub · 对话"
                        HomeTab.TOOL -> "RikkaHub · 工具"
                    },
                    isConnected = session != null,
                    onConnectionClick = { navController.navigate(Screen.Workflow) },
                    onDownloadsClick = { navController.navigate(Screen.ApkDownloads) },
                    onSettingsClick = { navController.navigate(Screen.Setting) },
                )
            }

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                when (HomeTab.entries[page]) {
                    HomeTab.DOCS -> DocsTabContent(
                        onOpenExamDocs = { navController.navigate(Screen.ExamDocs()) },
                    )

                    HomeTab.AGENT -> AgentTabContent(
                        activeAgentIds = activeAgentIds,
                        recentAgentConversations = recentAgentConversations,
                        agentStatusMap = agentStatusMap,
                        onNewAgentTask = { openAgent() },
                        onOpenAgent = { id -> openAgent(id) },
                    )

                    HomeTab.CHAT -> ChatTabContent(
                        assistantName = currentAssistant.name.ifBlank { "默认助手" },
                        recentConversations = recentChatConversations,
                        onStartChat = ::openChat,
                        onOpenConversation = { id ->
                            navController.navigate(Screen.Chat(id = id.toString()))
                        },
                    )

                    HomeTab.TOOL -> ToolTabContent(
                        isWorkflowConnected = session != null,
                    )
                }
            }
        }

        // 底部渐变遮罩，让滚动内容在悬浮胶囊下方自然隐去
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(108.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            pageBackground.copy(alpha = 0.85f),
                            pageBackground,
                        ),
                    ),
                ),
        )

        ClaudeFloatingTabBar(
            tabs = tabs,
            selectedIndex = pagerState.currentPage,
            pageOffsetFraction = pagerState.currentPageOffsetFraction,
            onSelect = { index ->
                scope.launch {
                    pagerState.animateScrollToPage(index)
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun HomeHeader(
    greeting: String,
    subtitle: String,
    isConnected: Boolean,
    onConnectionClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = greeting,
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
                onClick = onConnectionClick,
                shape = CircleShape,
                color = if (isConnected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    CustomColors.listItemColors.containerColor
                },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (isConnected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            ),
                    )
                    Text(
                        text = if (isConnected) "云端已连接" else "未连接",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        color = if (isConnected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            if (usesAntigravityUpdates) {
                IconButton(onClick = onDownloadsClick, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = HugeIcons.Download01,
                        contentDescription = stringResource(R.string.apk_updates_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Surface(
                onClick = onSettingsClick,
                shape = CircleShape,
                color = CustomColors.listItemColors.containerColor,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = HugeIcons.Settings03,
                        contentDescription = "设置",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
