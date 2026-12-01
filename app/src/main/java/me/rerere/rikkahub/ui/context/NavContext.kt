package me.rerere.rikkahub.ui.context

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavKey
import me.rerere.rikkahub.Screen

enum class HomeTab {
    Docs, Agent, Chat, Tool,
}

class Navigator(
    private val tabStacks: Map<HomeTab, MutableList<NavKey>>,
    private val selectedTab: MutableState<HomeTab>,
) {
    constructor(backStack: MutableList<NavKey>) :
        this(mapOf(HomeTab.Chat to backStack), mutableStateOf(HomeTab.Chat))

    val activeTab: HomeTab get() = selectedTab.value
    private val backStack get() = tabStacks.getValue(activeTab)
    val currentScreen: NavKey? get() = backStack.lastOrNull()
    val isAtTabRoot: Boolean get() = backStack.size == 1

    fun selectTab(tab: HomeTab) {
        selectedTab.value = tab
    }

    fun openChat(screen: Screen.Chat) = openConversation(HomeTab.Chat, screen)

    fun openAgent(screen: Screen.Agent) = openConversation(HomeTab.Agent, screen)

    private fun openConversation(tab: HomeTab, screen: Screen) {
        val stack = tabStacks.getValue(tab)
        if (stack[0] != screen) stack[0] = screen
        while (stack.size > 1) stack.removeLastOrNull()
        selectTab(tab)
    }

    fun navigate(screen: Screen, builder: NavigateOptionsBuilder.() -> Unit = {}) {
        val options = NavigateOptionsBuilder().apply(builder)

        options.popUpToScreen?.let { target ->
            val targetIndex = backStack.indexOfLast { it == target }
            if (targetIndex != -1) {
                val removeFromIndex = if (options.popUpToInclusive) targetIndex else targetIndex + 1
                repeat(backStack.size - removeFromIndex) {
                    backStack.removeLastOrNull()
                }
            }
        }

        if (options.launchSingleTop && backStack.lastOrNull() == screen) {
            return
        }

        backStack.add(screen)
    }

    fun popBackStack() {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
        } else if (activeTab != HomeTab.Chat) {
            selectTab(HomeTab.Chat)
        }
    }
}

class NavigateOptionsBuilder {
    internal var popUpToScreen: Screen? = null
    internal var popUpToInclusive: Boolean = false
    var launchSingleTop: Boolean = false

    fun popUpTo(screen: Screen, builder: PopUpToBuilder.() -> Unit = {}) {
        val options = PopUpToBuilder().apply(builder)
        popUpToScreen = screen
        popUpToInclusive = options.inclusive
    }
}

class PopUpToBuilder {
    var inclusive: Boolean = false
}

val LocalNavController = compositionLocalOf<Navigator> {
    error("No Navigator provided")
}
