package me.rerere.rikkahub.ui.context

import androidx.navigation3.runtime.NavKey
import me.rerere.rikkahub.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeNavigationTest {
    private val stack = mutableListOf<NavKey>(Screen.Home)
    private val navigator = Navigator(stack)

    @Test
    fun chatFromSearchReplacesDetailsAndPreservesAssistant() {
        navigator.navigateToChat(Screen.Chat("first"))
        navigator.navigate(Screen.MessageSearch)
        val next = Screen.Chat("next", assistantId = "selected")
        navigator.navigateToChat(next)
        assertEquals(listOf(Screen.Home, next), stack)
        assertEquals(next, navigator.currentChat)
        navigator.popBackStack()
        navigator.popBackStack()
        assertEquals(listOf(Screen.Home), stack)
    }

    @Test
    fun workspaceDestinationsReturnToHome() {
        val destinations = listOf(
            Screen.ExamDocs(),
            Screen.Agent("task"),
            Screen.Workflow,
            Screen.Beszel,
            Screen.PocketBase,
            Screen.ApkDownloads,
        )
        for (screen in destinations) {
            navigator.navigate(screen)
            navigator.popBackStack()
            assertEquals(listOf(Screen.Home), stack)
        }
    }

    @Test
    fun closingUpdatesReturnsToTheOpenWorkflow() {
        navigator.navigate(Screen.Workflow)
        navigator.navigate(Screen.ApkDownloads)
        navigator.popBackStack()
        assertEquals(listOf(Screen.Home, Screen.Workflow), stack)
    }

    @Test
    fun changingModeInSettingsKeepsOneRoot() {
        navigator.navigate(Screen.Profile)
        navigator.navigate(Screen.Setting)
        navigator.applyImMode(false)
        assertFalse(navigator.isImMode)
        assertTrue(stack.first() is Screen.Chat)
        assertEquals(Screen.Setting, stack.last())
        val chat = Screen.Chat("classic")
        navigator.navigateToChat(chat)
        assertEquals(listOf(chat), stack)
        navigator.applyImMode(true)
        navigator.applyImMode(true)
        assertEquals(listOf(Screen.Home, chat), stack)
    }
}
