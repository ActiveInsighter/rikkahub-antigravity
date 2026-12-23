package me.rerere.rikkahub.ui.context

import androidx.compose.runtime.compositionLocalOf
import androidx.navigation3.runtime.NavKey
import me.rerere.rikkahub.Screen
import kotlin.uuid.Uuid

/**
 * Reopen strategy matching Claude Android `k41.d2` (`Open` command, REPORT-v2 §1.8).
 */
enum class ReopenPolicy {
    /** Push a new entry normally (deduplicating only identical top-of-stack when requested). */
    Standard,

    /** If a matching destination already exists in the stack, move it to the top. */
    MoveToTop,

    /** If a matching destination already exists in the stack, pop back down to it. */
    GoBackDown,
}

/**
 * Route transition classification matching Claude Android `k02.k` + `f88.l` (REPORT-v2 §3.2).
 */
enum class RouteTransitionKind {
    /** Standard 300ms cross-fade (`CubicBezier(0.4, 0, 0.2, 1)`) for root/list swaps. */
    Fade,

    /** Short 150ms cross-fade (`k02.fz.B`) for container-transform entries such as MediaCreation. */
    FadeShort,

    /** Claude ±30dp shared-axis push/pop (`f88.l.Push`). */
    Push,

    /** Vertical slide-up entry (`f88.l.SlideUp`) for modal/external share sheets. */
    SlideUp,
}

/**
 * Semantic destination identity matching Claude Android `Destination.B2` / `k41.b5.B8`.
 */
fun Screen.isSameDestination(other: Screen): Boolean = when {
    this === other -> true
    this is Screen.Chat && other is Screen.Chat -> this.id == other.id
    this is Screen.Agent && other is Screen.Agent -> this.id == other.id
    this is Screen.MediaCreation && other is Screen.MediaCreation -> this.id == other.id
    this is Screen.AssistantDetail && other is Screen.AssistantDetail -> this.id == other.id
    this is Screen.AssistantBasic && other is Screen.AssistantBasic -> this.id == other.id
    this is Screen.AssistantPrompt && other is Screen.AssistantPrompt -> this.id == other.id
    this is Screen.AssistantMemory && other is Screen.AssistantMemory -> this.id == other.id
    this is Screen.AssistantRequest && other is Screen.AssistantRequest -> this.id == other.id
    this is Screen.AssistantMcp && other is Screen.AssistantMcp -> this.id == other.id
    this is Screen.AssistantLocalTool && other is Screen.AssistantLocalTool -> this.id == other.id
    this is Screen.AssistantInjections && other is Screen.AssistantInjections -> this.id == other.id
    this is Screen.SettingProviderDetail && other is Screen.SettingProviderDetail -> this.providerId == other.providerId
    this is Screen.SettingSearchDetail && other is Screen.SettingSearchDetail -> this.serviceId == other.serviceId
    this is Screen.SettingMediaProviderDetail && other is Screen.SettingMediaProviderDetail ->
        this.providerId == other.providerId
    this is Screen.SettingMcpDetail && other is Screen.SettingMcpDetail -> this.serverId == other.serverId
    this is Screen.WorkspaceDetail && other is Screen.WorkspaceDetail -> this.id == other.id
    this is Screen.WorkspaceTerminal && other is Screen.WorkspaceTerminal -> this.id == other.id
    this is Screen.WorkspaceSshEditor && other is Screen.WorkspaceSshEditor -> this.id == other.id
    this is Screen.BeszelDetail && other is Screen.BeszelDetail -> this.systemId == other.systemId
    this is Screen.PocketBaseCollection && other is Screen.PocketBaseCollection ->
        this.collectionName == other.collectionName
    this is Screen.SkillDetail && other is Screen.SkillDetail -> this.skillName == other.skillName
    else -> this == other
}

/**
 * Whether this destination is a root/list screen (`Destination.S()` in Claude Android).
 */
fun Screen.isRootDestination(isImMode: Boolean): Boolean = when (this) {
    Screen.Home -> true
    is Screen.Chat -> !isImMode
    else -> false
}

/**
 * Selects the Claude-aligned transition kind for a forward route transition (`k02.k` §3.2).
 */
fun resolveRouteTransitionKind(
    from: Screen?,
    to: Screen?,
    isImMode: Boolean,
    stackSize: Int,
): RouteTransitionKind = when {
    to is Screen.MediaCreation || from is Screen.MediaCreation -> RouteTransitionKind.FadeShort
    to is Screen.ShareHandler -> RouteTransitionKind.SlideUp
    stackSize <= 1 -> RouteTransitionKind.Fade
    from != null && to != null && from.isRootDestination(isImMode) && to.isRootDestination(isImMode) ->
        RouteTransitionKind.Fade
    else -> RouteTransitionKind.Push
}

class Navigator(private val backStack: MutableList<NavKey>) {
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

        if (options.replaceCurrent && backStack.isNotEmpty()) {
            backStack[backStack.lastIndex] = screen
            return
        }

        val existingIndex = backStack.indexOfLast { entry ->
            entry is Screen && entry.isSameDestination(screen)
        }
        when (options.reopenPolicy) {
            ReopenPolicy.GoBackDown -> if (existingIndex != -1) {
                while (backStack.lastIndex > existingIndex) {
                    backStack.removeLastOrNull()
                }
                backStack[existingIndex] = screen
                return
            }
            ReopenPolicy.MoveToTop -> if (existingIndex != -1) {
                backStack.removeAt(existingIndex)
                backStack.add(screen)
                return
            }
            ReopenPolicy.Standard -> Unit
        }

        val top = backStack.lastOrNull()
        if (top is Screen && top == screen) {
            return
        }
        if (options.launchSingleTop && top is Screen && top.isSameDestination(screen)) {
            backStack[backStack.lastIndex] = screen
            return
        }

        backStack.add(screen)
    }

    fun clearAndNavigate(screen: Screen) {
        backStack.clear()
        backStack.add(screen)
    }

    fun contains(screen: Screen): Boolean = backStack.any { entry ->
        entry is Screen && entry.isSameDestination(screen)
    }

    /** IM 模式下 [Screen.Home] 固定在栈底，聊天页压在它上面；经典模式下聊天页本身就是栈底 */
    val isImMode: Boolean get() = backStack.firstOrNull() == Screen.Home

    /** 当前是否停留在根页面（栈深 <= 1），供 HomePage 判断是否可以消费系统返回手势 */
    val isAtRoot: Boolean get() = backStack.size <= 1

    /** 当前栈顶的页面 */
    val currentScreen: Screen? get() = backStack.lastOrNull() as? Screen

    /** 栈顶的聊天页；IM 模式宽屏时首页用它高亮右侧正在显示的会话 */
    val currentChat: Screen.Chat? get() = backStack.lastOrNull() as? Screen.Chat

    /** 打开聊天页：经典模式清空整个栈，IM 模式只保留栈底的 Home */
    fun navigateToChat(screen: Screen.Chat) {
        if (!isImMode) {
            clearAndNavigate(screen)
            return
        }
        // 不 clear 再加回 Home，避免 Home 的 entry 被当成出栈而丢掉状态
        while (backStack.size > 1) backStack.removeLastOrNull()
        backStack.add(screen)
    }

    /** 设置里切换 IM 模式时直接改栈底，不用重启 */
    fun applyImMode(enabled: Boolean) {
        if (enabled == isImMode) return
        if (enabled) {
            backStack.add(0, Screen.Home)
        } else {
            backStack.removeAt(0)
            if (backStack.firstOrNull() !is Screen.Chat) {
                backStack.add(0, Screen.Chat(id = Uuid.random().toString()))
            }
        }
    }

    fun popBackStack() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }
}

class NavigateOptionsBuilder {
    internal var popUpToScreen: Screen? = null
    internal var popUpToInclusive: Boolean = false
    var launchSingleTop: Boolean = false
    var replaceCurrent: Boolean = false
    var reopenPolicy: ReopenPolicy = ReopenPolicy.Standard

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
