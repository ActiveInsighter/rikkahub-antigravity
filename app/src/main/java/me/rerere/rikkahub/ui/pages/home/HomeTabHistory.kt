package me.rerere.rikkahub.ui.pages.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

internal val HOME_ROOT_TAB = HomeTab.Conversations

@Immutable
internal data class HomeTabViewState(
    val tab: HomeTab,
    val assistants: Boolean = false,
)

/**
 * Claude-style section MRU tab history for the Home bottom bar.
 *
 * - Visiting non-root tabs appends the previous tab to a deduplicated MRU stack (`history`).
 * - Pressing or swiping Back walks backwards through visited tabs until returning to
 *   [HOME_ROOT_TAB] ([HomeTab.Conversations]).
 * - Returning explicitly to [HOME_ROOT_TAB] clears history so subsequent Back exits the app cleanly.
 * - Opening the Assistants subview inside [HomeTab.Conversations] sits above Conversations in back
 *   priority so Back closes Assistants first.
 */
@Stable
internal class HomeTabHistoryState(
    initialTab: HomeTab = HOME_ROOT_TAB,
    initialHistory: List<HomeTab> = emptyList(),
    initialAssistants: Boolean = false,
) {
    var currentTab: HomeTab by mutableStateOf(initialTab)
        private set

    var assistants: Boolean by mutableStateOf(initialTab == HOME_ROOT_TAB && initialAssistants)
        private set

    var history: List<HomeTab> by mutableStateOf(
        if (initialTab == HOME_ROOT_TAB) {
            emptyList()
        } else {
            initialHistory.filter { it != initialTab }.distinct()
        },
    )
        private set

    val currentView: HomeTabViewState
        get() = HomeTabViewState(
            tab = currentTab,
            assistants = currentTab == HOME_ROOT_TAB && assistants,
        )

    val canGoBack: Boolean
        get() = peekBackTarget() != null

    /**
     * Switches to [next], maintaining deduplicated MRU history.
     * Returns `true` if the active tab changed, or `false` if [next] was already selected.
     */
    fun selectTab(next: HomeTab): Boolean {
        if (next == currentTab) return false
        if (next == HOME_ROOT_TAB) {
            history = emptyList()
            currentTab = HOME_ROOT_TAB
            assistants = false
        } else {
            val previous = currentTab
            history = history.filter { it != next && it != previous } + previous
            currentTab = next
            assistants = false
        }
        return true
    }

    fun setAssistantsVisible(visible: Boolean) {
        assistants = currentTab == HOME_ROOT_TAB && visible
    }

    fun toggleAssistants() {
        if (currentTab == HOME_ROOT_TAB) {
            assistants = !assistants
        }
    }

    /**
     * Returns the view state that Back would navigate to, or `null` when already at the Home root.
     */
    fun peekBackTarget(): HomeTabViewState? = when {
        currentTab == HOME_ROOT_TAB && assistants -> HomeTabViewState(HOME_ROOT_TAB, assistants = false)
        history.isNotEmpty() -> HomeTabViewState(history.last(), assistants = false)
        currentTab != HOME_ROOT_TAB -> HomeTabViewState(HOME_ROOT_TAB, assistants = false)
        else -> null
    }

    /**
     * Walks back one step (Assistants -> Conversations, else previous MRU tab, else Home root).
     * Returns `true` if handled, `false` if already at Home root.
     */
    fun popBack(): Boolean {
        return when {
            currentTab == HOME_ROOT_TAB && assistants -> {
                assistants = false
                true
            }
            history.isNotEmpty() -> {
                val target = history.last()
                history = if (target == HOME_ROOT_TAB) {
                    emptyList()
                } else {
                    history.dropLast(1)
                }
                currentTab = target
                assistants = false
                true
            }
            currentTab != HOME_ROOT_TAB -> {
                currentTab = HOME_ROOT_TAB
                assistants = false
                true
            }
            else -> false
        }
    }

    companion object {
        val Saver: Saver<HomeTabHistoryState, List<Int>> = Saver(
            save = { state ->
                buildList {
                    add(state.currentTab.ordinal)
                    add(if (state.assistants) 1 else 0)
                    state.history.forEach { add(it.ordinal) }
                }
            },
            restore = { saved ->
                val tabs = HomeTab.entries
                val current = saved.getOrNull(0)?.let { tabs.getOrNull(it) } ?: HOME_ROOT_TAB
                val assistants = saved.getOrNull(1) == 1
                val restoredHistory = saved.drop(2).mapNotNull { tabs.getOrNull(it) }
                HomeTabHistoryState(
                    initialTab = current,
                    initialHistory = restoredHistory,
                    initialAssistants = assistants,
                )
            },
        )
    }
}

@Composable
internal fun rememberHomeTabHistoryState(): HomeTabHistoryState = rememberSaveable(
    saver = HomeTabHistoryState.Saver,
) {
    HomeTabHistoryState()
}
