package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.context.HomeTab
import me.rerere.rikkahub.ui.context.Navigator
import me.rerere.rikkahub.ui.hooks.readBooleanPreference
import me.rerere.rikkahub.ui.hooks.readStringPreference
import kotlin.uuid.Uuid

@Composable
internal fun rememberHomeNavigation(): HomeNavigation {
    val context = LocalContext.current
    val startChat = remember {
        val lastChat = if (context.readBooleanPreference("create_new_conversation_on_start", true)) {
            null
        } else {
            context.readStringPreference("lastConversationId")
        }
        val id = lastChat?.let { runCatching { Uuid.parse(it) }.getOrNull() } ?: Uuid.random()
        Screen.Chat(id.toString())
    }
    val startAgent = remember { Screen.Agent(Uuid.random().toString()) }
    val docs = rememberNavBackStack(Screen.ExamDocs())
    val agent = rememberNavBackStack(startAgent)
    val chat = rememberNavBackStack(startChat)
    val tools = rememberNavBackStack(Screen.Tools)
    val selected = rememberSaveable { mutableStateOf(HomeTab.Chat) }
    return remember(docs, agent, chat, tools, selected) {
        HomeNavigation(
            stacks = mapOf(HomeTab.Docs to docs, HomeTab.Agent to agent, HomeTab.Chat to chat, HomeTab.Tool to tools),
            selected = selected,
        )
    }
}

internal class HomeNavigation(
    private val stacks: Map<HomeTab, MutableList<NavKey>>,
    selected: MutableState<HomeTab>,
) {
    val navigator = Navigator(stacks, selected)

    @Composable
    fun entries(provider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
        // Keep each tab's ViewModels and saveable state alive while its entries are off screen.
        val entries = stacks.mapValues { (tab, stack) ->
            key(tab) {
                rememberDecoratedNavEntries(
                    backStack = stack,
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                    entryProvider = provider,
                )
            }
        }
        val chat = entries.getValue(HomeTab.Chat)
        // Keep Chat under the active tab so system Back can preview and return to it.
        return if (navigator.activeTab == HomeTab.Chat) chat else chat + entries.getValue(navigator.activeTab)
    }
}

@Composable
internal fun HomeNavigationLayout(
    navigator: Navigator,
    content: @Composable (Modifier) -> Unit,
) {
    val showDock = navigator.isAtTabRoot && !WindowInsets.isImeVisible
    val focus = LocalFocusManager.current
    val motion = MaterialTheme.motionScheme

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        val page = Modifier.weight(1f).fillMaxWidth()
        // The dock owns the bottom system inset when present. Pages handle their other insets.
        content(
            if (showDock) {
                page.consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            } else {
                page
            }
        )
        AnimatedVisibility(
            visible = showDock,
            enter = expandVertically(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            HomeTabBar(
                selected = navigator.activeTab,
                onSelect = {
                    focus.clearFocus(force = true)
                    navigator.selectTab(it)
                },
            )
        }
    }
}
