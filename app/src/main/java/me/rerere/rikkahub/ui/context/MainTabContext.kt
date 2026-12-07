package me.rerere.rikkahub.ui.context

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.data.datastore.MainTab
import kotlin.uuid.Uuid

/**
 * 底部悬浮胶囊 Tab 栏激活时向内部页面提供的额外底部避让高度。
 * 当底栏隐藏或页面独立打开时为 0.dp。
 */
val LocalTabBarBottomPadding = compositionLocalOf<Dp> { 0.dp }

@Stable
interface MainTabShellController {
    fun reportDrawerOpen(tab: MainTab, open: Boolean)
    fun reportDetailActive(tab: MainTab, active: Boolean)
    fun openChatInTab(chatId: Uuid = Uuid.random())
    fun openAgentInTab(agentId: Uuid = Uuid.random())
}

val LocalMainTabShellController = compositionLocalOf<MainTabShellController?> { null }
