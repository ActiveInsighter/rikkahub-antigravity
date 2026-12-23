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

/**
 * Root back fallback policy matching Claude Android `k41.fb` (`WalksBack` / `GoesHome` / `LeavesApp`).
 */
internal enum class RootBackPolicy {
    WalksBack,
    GoesHome,
    LeavesApp,
}

/**
 * Section reset semantics matching Claude Android `k41.d8` (`SelectSection.resetMode` 1..4).
 */
internal enum class TabResetMode {
    Smart,
    PopToRoot,
    ReResolve,
    StackCopy,
}

/**
 * Back decision priority matching Claude Android `k41.b5.F`.
 */
internal sealed interface HomeBackDecision {
    data object Claimed : HomeBackDecision
    data object DismissOverlay : HomeBackDecision
    data object PopSubview : HomeBackDecision
    data class WalkToTab(val target: HomeTab) : HomeBackDecision
    data class GoHome(val target: HomeTab) : HomeBackDecision
    data object ExitApp : HomeBackDecision
}

/**
 * Side-effect summary returned by [HomeTabHistoryState.selectTab] matching `k41.f5` (`SelectSection`).
 */
@Immutable
internal data class SelectTabResult(
    val tabChanged: Boolean,
    val showList: Boolean,
    val closedOverlays: Boolean,
    val resolvedReset: TabResetMode,
)

@Immutable
internal data class HomeTabViewState(
    val tab: HomeTab,
    val assistants: Boolean = false,
)

/**
 * Claude-aligned section router state machine (`k41.ck` / `k41.d8` / `k41.b5.F`) for Home tabs.
 *
 * - Visiting non-root tabs pushes the previous tab onto a deduplicated MRU [history] stack,
 *   resets subviews (`PopToRoot`), closes dismissible overlays, and sets [rootBackPolicy] to
 *   [RootBackPolicy.WalksBack].
 * - Explicitly tapping [HOME_ROOT_TAB] ([HomeTab.Conversations]) anchors back at Home
 *   (`history = emptyList()`, `rootBackPolicy = LeavesApp`) so subsequent Back exits cleanly
 *   instead of bouncing back into auxiliary tabs.
 * - Re-tapping the active tab (`SelectSection` smart reset -> `StackCopy`) closes overlays,
 *   pops any in-tab subview (e.g. Assistants -> Conversations), and emits `showList = true`
 *   ("Go to the first page" / scroll-to-top) without altering MRU history.
 * - Back priority (`k41.b5.F`):
 *   `Claimed > DismissOverlay > PopSubview > WalkToTab > GoHome > ExitApp`.
 */
@Stable
internal class HomeTabHistoryState(
    initialTab: HomeTab = HOME_ROOT_TAB,
    initialHistory: List<HomeTab> = emptyList(),
    initialAssistants: Boolean = false,
    initialRootBackPolicy: RootBackPolicy = if (initialTab == HOME_ROOT_TAB) {
        RootBackPolicy.LeavesApp
    } else {
        RootBackPolicy.WalksBack
    },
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

    var rootBackPolicy: RootBackPolicy by mutableStateOf(
        if (initialTab == HOME_ROOT_TAB) RootBackPolicy.LeavesApp else initialRootBackPolicy,
    )
        private set

    val currentView: HomeTabViewState
        get() = HomeTabViewState(
            tab = currentTab,
            assistants = currentTab == HOME_ROOT_TAB && assistants,
        )

    val canGoBack: Boolean
        get() = peekBackTarget() != null

    fun resolveResetMode(next: HomeTab, requested: TabResetMode): TabResetMode = when (requested) {
        TabResetMode.Smart -> if (next != currentTab) TabResetMode.PopToRoot else TabResetMode.StackCopy
        else -> requested
    }

    fun selectTab(
        next: HomeTab,
        resetMode: TabResetMode = TabResetMode.Smart,
        closesOverlays: Boolean = true,
        startsOver: RootBackPolicy? = null,
    ): SelectTabResult {
        val isCurrentTab = next == currentTab
        val effectiveReset = resolveResetMode(next, resetMode)

        if (isCurrentTab) {
            if (effectiveReset == TabResetMode.PopToRoot ||
                effectiveReset == TabResetMode.StackCopy ||
                effectiveReset == TabResetMode.ReResolve
            ) {
                assistants = false
            }
            if (startsOver != null) {
                applyStartOver(startsOver)
            }
            return SelectTabResult(
                tabChanged = false,
                showList = true,
                closedOverlays = closesOverlays,
                resolvedReset = effectiveReset,
            )
        }

        if (next == HOME_ROOT_TAB) {
            history = emptyList()
            currentTab = HOME_ROOT_TAB
            assistants = false
            rootBackPolicy = RootBackPolicy.LeavesApp
        } else {
            val previous = currentTab
            history = history.filter { it != next && it != previous } + previous
            currentTab = next
            assistants = false
            rootBackPolicy = RootBackPolicy.WalksBack
        }

        if (startsOver != null) {
            applyStartOver(startsOver)
        }

        return SelectTabResult(
            tabChanged = true,
            showList = false,
            closedOverlays = closesOverlays,
            resolvedReset = effectiveReset,
        )
    }

    fun applyStartOver(policy: RootBackPolicy) {
        rootBackPolicy = policy
        history = when (policy) {
            RootBackPolicy.WalksBack -> if (currentTab == HOME_ROOT_TAB) emptyList() else listOf(HOME_ROOT_TAB)
            RootBackPolicy.GoesHome, RootBackPolicy.LeavesApp -> emptyList()
        }
    }

    fun setAssistantsVisible(visible: Boolean) {
        assistants = currentTab == HOME_ROOT_TAB && visible
    }

    fun toggleAssistants() {
        if (currentTab == HOME_ROOT_TAB) {
            assistants = !assistants
        }
    }

    fun resolveBackDecision(
        hasClaimedBack: Boolean = false,
        hasDismissibleOverlay: Boolean = false,
    ): HomeBackDecision = when {
        hasClaimedBack -> HomeBackDecision.Claimed
        hasDismissibleOverlay -> HomeBackDecision.DismissOverlay
        currentTab == HOME_ROOT_TAB && assistants -> HomeBackDecision.PopSubview
        rootBackPolicy == RootBackPolicy.WalksBack && history.isNotEmpty() ->
            HomeBackDecision.WalkToTab(history.last())
        rootBackPolicy != RootBackPolicy.LeavesApp && currentTab != HOME_ROOT_TAB ->
            HomeBackDecision.GoHome(HOME_ROOT_TAB)
        else -> HomeBackDecision.ExitApp
    }

    fun peekBackTarget(
        hasClaimedBack: Boolean = false,
        hasDismissibleOverlay: Boolean = false,
    ): HomeTabViewState? = when (val decision = resolveBackDecision(hasClaimedBack, hasDismissibleOverlay)) {
        HomeBackDecision.PopSubview -> HomeTabViewState(HOME_ROOT_TAB, assistants = false)
        is HomeBackDecision.WalkToTab -> HomeTabViewState(decision.target, assistants = false)
        is HomeBackDecision.GoHome -> HomeTabViewState(decision.target, assistants = false)
        HomeBackDecision.Claimed, HomeBackDecision.DismissOverlay, HomeBackDecision.ExitApp -> null
    }

    fun popBack(): Boolean = when (val decision = resolveBackDecision()) {
        HomeBackDecision.PopSubview -> {
            assistants = false
            true
        }
        is HomeBackDecision.WalkToTab -> {
            val target = decision.target
            if (target == HOME_ROOT_TAB) {
                history = emptyList()
                currentTab = HOME_ROOT_TAB
                assistants = false
                rootBackPolicy = RootBackPolicy.LeavesApp
            } else {
                history = history.filter { it != target }
                currentTab = target
                assistants = false
                rootBackPolicy = RootBackPolicy.WalksBack
            }
            true
        }
        is HomeBackDecision.GoHome -> {
            history = emptyList()
            currentTab = decision.target
            assistants = false
            rootBackPolicy = RootBackPolicy.LeavesApp
            true
        }
        HomeBackDecision.Claimed, HomeBackDecision.DismissOverlay, HomeBackDecision.ExitApp -> false
    }

    companion object {
        val Saver: Saver<HomeTabHistoryState, List<Int>> = Saver(
            save = { state ->
                buildList {
                    add(state.currentTab.ordinal)
                    add(if (state.assistants) 1 else 0)
                    add(state.rootBackPolicy.ordinal)
                    state.history.forEach { add(it.ordinal) }
                }
            },
            restore = { saved ->
                val tabs = HomeTab.entries
                val policies = RootBackPolicy.entries
                val current = saved.getOrNull(0)?.let { tabs.getOrNull(it) } ?: HOME_ROOT_TAB
                val assistants = saved.getOrNull(1) == 1
                val policy = saved.getOrNull(2)?.let { policies.getOrNull(it) } ?: RootBackPolicy.WalksBack
                val restoredHistory = saved.drop(3).mapNotNull { tabs.getOrNull(it) }
                HomeTabHistoryState(
                    initialTab = current,
                    initialHistory = restoredHistory,
                    initialAssistants = assistants,
                    initialRootBackPolicy = policy,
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
