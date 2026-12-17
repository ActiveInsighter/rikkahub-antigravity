package me.rerere.rikkahub.ui.pages.home

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

private enum class HomeTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    Documents(R.string.home_documents, HugeIcons.Book02),
    Agent(R.string.home_agent, HugeIcons.Sparkles),
    Conversations(R.string.home_page_tab_conversations, HugeIcons.BubbleChat),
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

    val newChat: () -> Unit = {
        val only = settings.assistants.singleOrNull()
        if (only != null) {
            navigateToChatPage(navController, assistantId = only.id)
        } else {
            showAssistantPicker = true
        }
    }

    BackHandler(
        enabled = tab == HomeTab.Conversations && assistants && !showAssistantPicker && navController.currentChat == null,
    ) {
        assistants = false
    }

    val hasFab = tab == HomeTab.Conversations || tab == HomeTab.Agent

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            HomeTopBar(
                tab = tab,
                assistants = assistants,
                settings = settings,
                onProfile = { navController.navigate(Screen.Profile) },
                onSearch = { navController.navigate(Screen.MessageSearch) },
                onSwitchAssistants = { assistants = it },
                onOpenSettings = {
                    when (tab) {
                        HomeTab.Documents -> navController.navigate(Screen.ExamDocsSettings)
                        HomeTab.Agent -> navController.navigate(Screen.AgentSetting)
                        HomeTab.Conversations -> if (assistants) navController.navigate(Screen.Assistant)
                        HomeTab.Workflow -> Unit
                    }
                },
            )
        },
        bottomBar = {
            HomeNavigationBar(
                selected = tab,
                generatingCount = generatingIds.size,
                activeCount = activeIds.size,
                onSelect = {
                    if (tab == it && it == HomeTab.Conversations) assistants = false
                    tab = it
                },
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = hasFab,
                enter = scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(),
                exit = scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
            ) {
                val isChat = tab == HomeTab.Conversations
                FloatingActionButton(
                    onClick = if (isChat) newChat else newAgent,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(
                        imageVector = if (isChat) HugeIcons.MessageAdd01 else HugeIcons.Add01,
                        contentDescription = stringResource(
                            if (isChat) R.string.history_page_new_conversation else R.string.home_new_task
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        val contentPadding = PaddingValues(top = 4.dp, bottom = if (hasFab) 88.dp else 20.dp)
        val enterSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val exitSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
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
                            onNewChat = newChat,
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
private fun HomeTopBar(
    tab: HomeTab,
    assistants: Boolean,
    settings: Settings,
    onProfile: () -> Unit,
    onSearch: () -> Unit,
    onSwitchAssistants: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val nickname = settings.displaySetting.userNickname.ifBlank { stringResource(R.string.user_default_name) }
    val titleRes = if (tab == HomeTab.Conversations && assistants) R.string.home_page_tab_assistants else tab.labelRes

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onProfile,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .size(48.dp)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = nickname
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    UIAvatar(
                        name = nickname,
                        value = settings.displaySetting.userAvatar,
                        onClick = onProfile,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            AnimatedContent(
                targetState = titleRes,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "home_title",
            ) { res ->
                Text(
                    text = stringResource(res),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
            }

            IconButton(onClick = onSearch) {
                Icon(
                    imageVector = HugeIcons.Search01,
                    contentDescription = stringResource(R.string.chat_page_search_chats),
                )
            }

            when (tab) {
                HomeTab.Documents, HomeTab.Agent -> {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = HugeIcons.Settings03,
                            contentDescription = stringResource(R.string.settings),
                        )
                    }
                }
                HomeTab.Conversations -> if (assistants) {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = HugeIcons.UserSettings01,
                            contentDescription = stringResource(R.string.assistant_page_title),
                        )
                    }
                }
                HomeTab.Workflow -> Unit
            }
        }

        if (tab == HomeTab.Conversations) {
            ConversationModeSwitcher(
                assistants = assistants,
                onSwitch = onSwitchAssistants,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun ConversationModeSwitcher(
    assistants: Boolean,
    onSwitch: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        ToggleButton(
            checked = !assistants,
            onCheckedChange = { if (it) onSwitch(false) },
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            colors = ToggleButtonDefaults.toggleButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = HugeIcons.BubbleChat,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.home_page_tab_conversations),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ToggleButton(
            checked = assistants,
            onCheckedChange = { if (it) onSwitch(true) },
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            colors = ToggleButtonDefaults.toggleButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = HugeIcons.LookTop,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.home_page_tab_assistants),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeNavigationBar(
    selected: HomeTab,
    generatingCount: Int,
    activeCount: Int,
    onSelect: (HomeTab) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        HomeTab.entries.forEach { item ->
            val label = stringResource(item.labelRes)
            NavigationBarItem(
                selected = item == selected,
                onClick = { onSelect(item) },
                icon = {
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
                        Icon(item.icon, contentDescription = null)
                    }
                },
                label = {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}
