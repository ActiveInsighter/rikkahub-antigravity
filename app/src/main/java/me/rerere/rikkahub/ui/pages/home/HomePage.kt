package me.rerere.rikkahub.ui.pages.home

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.BubbleChat
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.LookTop
import me.rerere.hugeicons.stroke.MessageAdd01
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.UserSettings01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.utils.navigateToChatPage
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

private enum class HomeTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    Documents(R.string.home_documents, HugeIcons.Book02),
    Agent(R.string.home_agent, HugeIcons.Sparkles),
    Conversations(R.string.home_page_tab_conversations, HugeIcons.BubbleChat),
    Workflow(R.string.home_workflow, HugeIcons.GitFork),
}

// 内容底部给悬浮工具栏留出的高度，最后一行不会被挡住
private val ToolbarClearance = 96.dp

@Composable
fun HomePage(vm: HomeVM = koinViewModel()) {
    val navController = LocalNavController.current
    val settings = LocalSettings.current
    var tab by rememberSaveable { mutableStateOf(HomeTab.Conversations) }
    var assistants by rememberSaveable { mutableStateOf(false) }
    val tabStates = rememberSaveableStateHolder()
    val agents = koinInject<AgentRepository>()
    val activeIds by remember(agents) {
        agents.observeActiveConversationIds()
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val newAgent = { navController.navigate(Screen.Agent(Uuid.random().toString())) }
    var showAssistantPicker by rememberSaveable { mutableStateOf(false) }
    val generatingIds by vm.generatingIds.collectAsStateWithLifecycle()
    // 宽屏并排时高亮右侧正在显示的会话
    val selectedId = if (isHomeTwoPane()) navController.currentChat?.id else null

    // 每个 tab 各自记住滚动位置
    val conversationListState = rememberLazyListState()
    val assistantGridState = rememberLazyGridState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            Column(modifier = Modifier.statusBarsPadding()) {
                HomeSearchBar(
                    settings = settings,
                    onSearch = { navController.navigate(Screen.MessageSearch) },
                    onProfile = { navController.navigate(Screen.Profile) },
                )
                SectionHeader(
                    title = stringResource(if (tab == HomeTab.Conversations && assistants) R.string.home_page_tab_assistants else tab.labelRes),
                    actions = {
                        // 新建、排序、删除助手都在原来的助手管理页
                        if (tab == HomeTab.Documents || tab == HomeTab.Agent) {
                            val destination = if (tab == HomeTab.Documents) Screen.ExamDocsSettings else Screen.AgentSetting
                            IconButton(onClick = { navController.navigate(destination) }) {
                                Icon(HugeIcons.Settings03, stringResource(R.string.settings))
                            }
                        }
                        if (tab == HomeTab.Conversations) {
                            IconButton(onClick = { assistants = !assistants }) {
                                if (assistants) {
                                    Icon(HugeIcons.BubbleChat, stringResource(R.string.home_page_tab_conversations))
                                } else {
                                    Icon(HugeIcons.LookTop, stringResource(R.string.home_page_tab_assistants))
                                }
                            }
                        }
                        if (tab == HomeTab.Conversations && assistants) {
                            IconButton(onClick = { navController.navigate(Screen.Assistant) }) {
                                Icon(HugeIcons.UserSettings01, stringResource(R.string.assistant_page_title))
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val stacked = maxWidth < 304.dp && (tab == HomeTab.Agent || tab == HomeTab.Conversations)
            val contentPadding = innerPadding + PaddingValues(bottom = if (stacked) 168.dp else ToolbarClearance)
            val enterSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            val exitSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(enterSpec) togetherWith fadeOut(exitSpec) },
                label = "home_tab",
            ) { current ->
                tabStates.SaveableStateProvider(current.name) {
                    when (current) {
                        HomeTab.Documents -> DocumentsTab(contentPadding)
                        HomeTab.Agent -> AgentTab(contentPadding, agents, activeIds, newAgent)
                        HomeTab.Workflow -> WorkflowTab(contentPadding)
                        HomeTab.Conversations -> if (!assistants) {
                            ConversationsTab(
                                conversations = vm.conversations.collectAsLazyPagingItems(),
                                generatingIds = generatingIds,
                                selectedId = selectedId,
                                settings = settings,
                                listState = conversationListState,
                                contentPadding = contentPadding,
                                onClick = { navigateToChatPage(navController, chatId = it.id) },
                                onTogglePinned = vm::togglePinned,
                                onRegenerateTitle = vm::regenerateTitle,
                                onDelete = vm::deleteConversation,
                            )
                        } else {
                            AssistantsTab(
                                settings = settings,
                                gridState = assistantGridState,
                                contentPadding = contentPadding,
                                onStartChat = { assistant ->
                                    navigateToChatPage(navController, assistantId = assistant.id)
                                },
                                onEdit = { assistant ->
                                    navController.navigate(Screen.AssistantDetail(id = assistant.id.toString()))
                                },
                            )
                        }
                    }
                }
            }

            HomeToolbar(
                selected = tab,
                generatingCount = generatingIds.size,
                activeCount = activeIds.size,
                onSelect = {
                    if (tab == it && it == HomeTab.Conversations) assistants = false
                    tab = it
                },
                onNewAgent = newAgent,
                // 会话不按助手区分，新建前先选助手；只有一个助手时不用选
                onNewChat = {
                    val only = settings.assistants.singleOrNull()
                    if (only != null) {
                        navigateToChatPage(navController, assistantId = only.id)
                    } else {
                        showAssistantPicker = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = innerPadding.calculateBottomPadding() + FloatingToolbarDefaults.ScreenOffset),
            )
        }
    }

    if (showAssistantPicker) {
        NewChatAssistantSheet(
            settings = settings,
            onSelect = { assistant ->
                showAssistantPicker = false
                navigateToChatPage(navController, assistantId = assistant.id)
            },
            onDismiss = { showAssistantPicker = false },
        )
    }
}

// 顶部的搜索栏：点击进入消息搜索页，右侧头像进入个人页
@Composable
private fun HomeSearchBar(
    settings: Settings,
    onSearch: () -> Unit,
    onProfile: () -> Unit,
) {
    val nickname = settings.displaySetting.userNickname.ifBlank { stringResource(R.string.user_default_name) }
    Surface(
        onClick = onSearch,
        shape = SearchBarDefaults.inputFieldShape,
        color = SearchBarDefaults.colors().containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(SearchBarDefaults.InputFieldHeight),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = HugeIcons.Search01,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = stringResource(R.string.chat_page_search_chats),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            UIAvatar(
                name = nickname,
                value = settings.displaySetting.userAvatar,
                onClick = onProfile,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actions: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

// 悬浮工具栏：只放 tab 图标，选中的图标底下是圆形高亮；新会话 FAB 挨在右边
@Composable
private fun HomeToolbar(
    selected: HomeTab,
    generatingCount: Int,
    activeCount: Int,
    onNewAgent: () -> Unit,
    onSelect: (HomeTab) -> Unit,
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            fabContainerColor = MaterialTheme.colorScheme.primary,
            fabContentColor = MaterialTheme.colorScheme.onPrimary,
        )
        val tabs: @Composable () -> Unit = {
            TabIcons(selected, generatingCount, activeCount, onSelect)
        }
        if (selected == HomeTab.Conversations || selected == HomeTab.Agent) {
            val chat = selected == HomeTab.Conversations
            val action: @Composable () -> Unit = {
                FloatingToolbarDefaults.StandardFloatingActionButton(
                    onClick = if (chat) onNewChat else onNewAgent,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    if (chat) Icon(HugeIcons.MessageAdd01, stringResource(R.string.history_page_new_conversation))
                    else Icon(HugeIcons.Add01, stringResource(R.string.home_new_task))
                }
            }
            if (maxWidth >= 304.dp) {
                HorizontalFloatingToolbar(expanded = true, colors = colors, floatingActionButton = action) { tabs() }
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    action()
                    Spacer(Modifier.height(8.dp))
                    HorizontalFloatingToolbar(expanded = true, colors = colors) { tabs() }
                }
            }
        } else {
            HorizontalFloatingToolbar(expanded = true, colors = colors) { tabs() }
        }
    }
}

@Composable
private fun TabIcons(
    selected: HomeTab,
    generatingCount: Int,
    activeCount: Int,
    onSelect: (HomeTab) -> Unit,
) {
    HomeTab.entries.forEach { item ->
        IconToggleButton(
            checked = item == selected,
            onCheckedChange = { onSelect(item) },
            shapes = IconButtonDefaults.toggleableShapes(shape = CircleShape, checkedShape = CircleShape),
            colors = IconButtonDefaults.iconToggleButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            modifier = Modifier.size(48.dp),
        ) {
            // 有会话正在回复时，会话图标上显示个数，相当于 IM 的未读角标
            BadgedBox(
                badge = {
                    val count = when (item) {
                        HomeTab.Conversations -> generatingCount
                        HomeTab.Agent -> activeCount
                        else -> 0
                    }
                    if (count > 0) {
                        Badge { Text(count.toString()) }
                    }
                },
            ) {
                Icon(item.icon, contentDescription = stringResource(item.labelRes))
            }
        }
    }
}
