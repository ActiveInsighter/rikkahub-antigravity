package me.rerere.rikkahub.ui.pages.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.data.datastore.MainTab
import me.rerere.rikkahub.ui.components.nav.ClaudeBottomTabBar
import me.rerere.rikkahub.ui.context.LocalMainTabShellController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.context.LocalTabBarBottomPadding
import me.rerere.rikkahub.ui.context.MainTabShellController
import me.rerere.rikkahub.ui.pages.agent.AgentPage
import me.rerere.rikkahub.ui.pages.chat.ChatPage
import me.rerere.rikkahub.ui.pages.examdocs.DocsTabPage
import kotlin.uuid.Uuid

private val EmphasizedDecelerateEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val FastOutEasing = CubicBezierEasing(0f, 0f, 0f, 1f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainTabShell() {
    val settings = LocalSettings.current
    val displaySetting = settings.displaySetting
    val stateHolder = rememberSaveableStateHolder()

    var currentTab by rememberSaveable { mutableStateOf(displaySetting.defaultMainTab) }
    var tabChatIdString by rememberSaveable { mutableStateOf(Uuid.random().toString()) }
    var tabAgentIdString by rememberSaveable { mutableStateOf(Uuid.random().toString()) }

    val drawerOpenMap = remember { mutableStateMapOf<MainTab, Boolean>() }
    val detailActiveMap = remember { mutableStateMapOf<MainTab, Boolean>() }

    val controller = remember {
        object : MainTabShellController {
            override fun reportDrawerOpen(tab: MainTab, open: Boolean) {
                drawerOpenMap[tab] = open
            }

            override fun reportDetailActive(tab: MainTab, active: Boolean) {
                detailActiveMap[tab] = active
            }

            override fun openChatInTab(chatId: Uuid) {
                tabChatIdString = chatId.toString()
            }

            override fun openAgentInTab(agentId: Uuid) {
                tabAgentIdString = agentId.toString()
            }
        }
    }

    val isDrawerOpen = drawerOpenMap[currentTab] == true
    val isAgentDetailActive = detailActiveMap[MainTab.AGENT] == true
    val isChatDetailActive = detailActiveMap[MainTab.CHAT] == true

    val isFullscreenActive = when (currentTab) {
        MainTab.DOCS -> false
        MainTab.AGENT -> displaySetting.agentFullscreen && isAgentDetailActive
        MainTab.CHAT -> displaySetting.chatFullscreen && isChatDetailActive
        MainTab.WORKFLOWS -> false
    }

    val isImeVisible = WindowInsets.isImeVisible
    val showBottomBar = !isFullscreenActive && !isImeVisible && !isDrawerOpen

    val tabBarBottomPadding by animateDpAsState(
        targetValue = if (showBottomBar) 72.dp else 0.dp,
        animationSpec = tween(durationMillis = 200, easing = EmphasizedDecelerateEasing),
        label = "tabBarBottomPadding",
    )

    // 返回键分层：全屏对话内先回到空白新对话（恢复底栏），再回到默认 Tab
    BackHandler(
        enabled = !isDrawerOpen && (
            (currentTab == MainTab.AGENT && isAgentDetailActive && displaySetting.agentFullscreen) ||
                (currentTab == MainTab.CHAT && isChatDetailActive && displaySetting.chatFullscreen) ||
                currentTab != displaySetting.defaultMainTab
            ),
    ) {
        when {
            currentTab == MainTab.AGENT && isAgentDetailActive && displaySetting.agentFullscreen -> {
                tabAgentIdString = Uuid.random().toString()
            }
            currentTab == MainTab.CHAT && isChatDetailActive && displaySetting.chatFullscreen -> {
                tabChatIdString = Uuid.random().toString()
            }
            currentTab != displaySetting.defaultMainTab -> {
                currentTab = displaySetting.defaultMainTab
            }
        }
    }

    CompositionLocalProvider(
        LocalMainTabShellController provides controller,
        LocalTabBarBottomPadding provides tabBarBottomPadding,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    (
                        fadeIn(
                            animationSpec = tween(durationMillis = 250, easing = EmphasizedDecelerateEasing),
                        ) + scaleIn(
                            initialScale = 0.96f,
                            animationSpec = tween(durationMillis = 250, easing = EmphasizedDecelerateEasing),
                        )
                        ) togetherWith fadeOut(
                        animationSpec = tween(durationMillis = 150, easing = FastOutEasing),
                    ) using SizeTransform(clip = false)
                },
                modifier = Modifier.fillMaxSize(),
                label = "mainTabContent",
            ) { tab ->
                stateHolder.SaveableStateProvider(key = tab) {
                    when (tab) {
                        MainTab.DOCS -> DocsTabPage()
                        MainTab.AGENT -> key(tabAgentIdString) {
                            AgentPage(id = Uuid.parse(tabAgentIdString))
                        }
                        MainTab.CHAT -> key(tabChatIdString) {
                            ChatPage(
                                id = Uuid.parse(tabChatIdString),
                                text = null,
                                files = emptyList(),
                            )
                        }
                        MainTab.WORKFLOWS -> WorkflowsHubPage()
                    }
                }
            }

            ClaudeBottomTabBar(
                selectedTab = currentTab,
                visible = showBottomBar,
                onSelectTab = { currentTab = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
