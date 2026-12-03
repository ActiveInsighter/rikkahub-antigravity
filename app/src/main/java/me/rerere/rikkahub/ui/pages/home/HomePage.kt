package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.BubbleChat
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.Tools
import me.rerere.rikkahub.ui.hooks.readBooleanPreference
import me.rerere.rikkahub.ui.hooks.readStringPreference
import me.rerere.rikkahub.ui.pages.agent.AgentPage
import me.rerere.rikkahub.ui.pages.chat.ChatPage
import me.rerere.rikkahub.ui.pages.examdocs.ExamDocsPage
import me.rerere.rikkahub.ui.theme.CustomColors
import kotlin.uuid.Uuid

private enum class HomeTab(
    val label: String,
    val icon: ImageVector,
) {
    DOCS("文档", HugeIcons.Book02),
    AGENT("Agent", HugeIcons.Sparkles),
    CHAT("Chat", HugeIcons.BubbleChat),
    TOOL("工具", HugeIcons.Tools),
}

@Composable
fun HomePage(
    onActiveAgentConversationChanged: (Uuid?) -> Unit = {},
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.DOCS) }
    val visitedTabs = remember { mutableStateListOf(HomeTab.DOCS) }
    LaunchedEffect(selectedTab) {
        if (selectedTab !in visitedTabs) {
            visitedTabs.add(selectedTab)
        }
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    var agentIdString by rememberSaveable {
        mutableStateOf(Uuid.random().toString())
    }
    var chatIdString by rememberSaveable {
        mutableStateOf(
            if (context.readBooleanPreference("create_new_conversation_on_start", true)) {
                Uuid.random().toString()
            } else {
                context.readStringPreference(
                    "lastConversationId",
                    Uuid.random().toString(),
                ) ?: Uuid.random().toString()
            }
        )
    }

    LaunchedEffect(selectedTab, agentIdString) {
        onActiveAgentConversationChanged(
            if (selectedTab == HomeTab.AGENT) Uuid.parse(agentIdString) else null
        )
    }

    Scaffold(
        containerColor = CustomColors.topBarColors.containerColor,
        bottomBar = {
            NavigationBar {
                HomeTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = {
                            if (tab !in visitedTabs) {
                                visitedTabs.add(tab)
                            }
                            selectedTab = tab
                        },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        },
    ) { innerPadding ->
        val bottomPadding = innerPadding.calculateBottomPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomPadding)
                .consumeWindowInsets(PaddingValues(bottom = bottomPadding)),
        ) {
            HomeTab.entries.forEach { tab ->
                if (tab in visitedTabs) {
                    val isSelected = selectedTab == tab
                    key(tab) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (isSelected) 1f else -1f)
                                .graphicsLayer { alpha = if (isSelected) 1f else 0f },
                        ) {
                            when (tab) {
                                HomeTab.DOCS -> ExamDocsPage(isTabActive = isSelected)
                                HomeTab.AGENT -> {
                                    val agentId = remember(agentIdString) { Uuid.parse(agentIdString) }
                                    key(agentId) {
                                        AgentPage(
                                            id = agentId,
                                            isTabActive = isSelected,
                                            onOpenConversation = { targetId ->
                                                agentIdString = targetId.toString()
                                            },
                                        )
                                    }
                                }
                                HomeTab.CHAT -> {
                                    val chatId = remember(chatIdString) { Uuid.parse(chatIdString) }
                                    key(chatId) {
                                        ChatPage(
                                            id = chatId,
                                            isTabActive = isSelected,
                                            onOpenConversation = { targetId ->
                                                chatIdString = targetId.toString()
                                            },
                                        )
                                    }
                                }
                                HomeTab.TOOL -> ToolPage()
                            }
                        }
                    }
                }
            }
        }
    }
}
