package me.rerere.rikkahub.ui.pages.home

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.BubbleChat
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.MessageAdd01
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.UserSettings01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentRepository
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.utils.navigateToChatPage
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

private enum class HomeTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    Documents(R.string.home_documents, HugeIcons.Book02),
    Agent(R.string.home_agent, HugeIcons.Sparkles),
    Conversations(R.string.chat_page_folder_default, HugeIcons.BubbleChat),
    Workflow(R.string.home_workflow, HugeIcons.GitFork),
}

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

    BackHandler(
        enabled = tab == HomeTab.Conversations && assistants && !showAssistantPicker && navController.currentChat == null,
    ) { assistants = false }

    val newChat: () -> Unit = {
        val only = settings.assistants.singleOrNull()
        if (only != null) {
            navigateToChatPage(navController, assistantId = only.id)
        } else {
            showAssistantPicker = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            HomeHeader(
                tab = tab,
                assistants = assistants,
                onSwitch = { assistants = it },
                onNewChat = newChat,
                onNewAgent = newAgent,
            )
        },
        bottomBar = {
            HomeNavigation(
                selected = tab,
                generatingCount = generatingIds.size,
                activeCount = activeIds.size,
                onSelect = {
                    if (tab == it && it == HomeTab.Conversations) assistants = false
                    tab = it
                },
            )
        },
    ) { innerPadding ->
        val contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp)
        val enterSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val exitSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
            targetState = tab to (tab == HomeTab.Conversations && assistants),
            transitionSpec = { fadeIn(enterSpec) togetherWith fadeOut(exitSpec) },
            label = "home_tab",
        ) { (current, showAssistants) ->
            tabStates.SaveableStateProvider(if (showAssistants) "assistants" else current.name) {
                when (current) {
                    HomeTab.Documents -> DocumentsTab(contentPadding)
                    HomeTab.Agent -> AgentTab(contentPadding, agents, activeIds, newAgent)
                    HomeTab.Workflow -> WorkflowTab(contentPadding)
                    HomeTab.Conversations -> if (!showAssistants) {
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
                            onNewChat = newChat,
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

@Composable
private fun HomeHeader(
    tab: HomeTab,
    assistants: Boolean,
    onSwitch: (Boolean) -> Unit,
    onNewChat: () -> Unit,
    onNewAgent: () -> Unit,
) {
    val nav = LocalNavController.current
    val display = LocalSettings.current.displaySetting
    val nickname = display.userNickname.ifBlank { stringResource(R.string.user_default_name) }
    val chat = tab == HomeTab.Conversations
    BoxWithConstraints(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // 在窄分栏或大字号下给切换器独立的一行，保留操作按钮的触摸范围。
        val wrap = chat && maxWidth < 166.dp + 168.dp * LocalDensity.current.fontScale
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                UIAvatar(
                    name = nickname,
                    value = display.userAvatar,
                    onClick = { nav.navigate(Screen.Profile) },
                    modifier = Modifier.padding(6.dp).size(36.dp).semantics { contentDescription = nickname },
                )
                Spacer(Modifier.width(8.dp))
                if (chat && !wrap) {
                    ChatSwitch(assistants, onSwitch, Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                } else {
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                }
                if (chat) {
                    if (assistants) {
                        IconButton(onClick = { nav.navigate(Screen.Assistant) }) {
                            Icon(HugeIcons.UserSettings01, stringResource(R.string.assistant_page_title))
                        }
                    } else {
                        IconButton(onClick = { nav.navigate(Screen.MessageSearch) }) {
                            Icon(HugeIcons.Search01, stringResource(R.string.chat_page_search_chats))
                        }
                    }
                } else if (tab == HomeTab.Agent || tab == HomeTab.Documents) {
                    IconButton(onClick = {
                        nav.navigate(if (tab == HomeTab.Agent) Screen.AgentSetting else Screen.ExamDocsSettings)
                    }) {
                        Icon(HugeIcons.Settings03, stringResource(R.string.settings))
                    }
                }
                if (chat || tab == HomeTab.Agent) {
                    FilledIconButton(onClick = if (chat) onNewChat else onNewAgent) {
                        if (chat) {
                            Icon(HugeIcons.MessageAdd01, stringResource(R.string.history_page_new_conversation))
                        } else {
                            Icon(HugeIcons.Add01, stringResource(R.string.home_new_task))
                        }
                    }
                }
            }
            if (wrap) {
                ChatSwitch(assistants, onSwitch, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun ChatSwitch(assistants: Boolean, onSwitch: (Boolean) -> Unit, modifier: Modifier) {
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(3.dp).selectableGroup()) {
            listOf(R.string.home_page_tab_conversations, R.string.home_page_tab_assistants).forEach { label ->
                val isAssistant = label == R.string.home_page_tab_assistants
                val selected = assistants == isAssistant
                Surface(
                    selected = selected,
                    onClick = { onSwitch(isAssistant) },
                    modifier = Modifier.weight(1f).semantics { role = Role.Tab },
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Box(Modifier.heightIn(min = 40.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(label),
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeNavigation(
    selected: HomeTab,
    generatingCount: Int,
    activeCount: Int,
    onSelect: (HomeTab) -> Unit,
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        HomeTab.entries.forEach { item ->
            val count = when (item) {
                HomeTab.Conversations -> generatingCount
                HomeTab.Agent -> activeCount
                else -> 0
            }
            NavigationBarItem(
                selected = item == selected,
                onClick = { onSelect(item) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (count > 0) {
                                Badge { Text(if (count > 99) "99+" else count.toString()) }
                            }
                        },
                    ) {
                        Icon(item.icon, contentDescription = null)
                    }
                },
                label = {
                    Text(
                        text = stringResource(item.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}
