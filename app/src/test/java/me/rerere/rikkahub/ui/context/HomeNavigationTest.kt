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

    @Test
    fun semanticDestinationIdentityAndReopenPoliciesMatchClaudeRouter() {
        assertTrue(navigator.isAtRoot)
        assertEquals(Screen.Home, navigator.currentScreen)

        // Identical rapid double-tap does not push duplicate top entry
        navigator.navigate(Screen.Profile)
        navigator.navigate(Screen.Profile)
        assertEquals(listOf(Screen.Home, Screen.Profile), stack)
        assertFalse(navigator.isAtRoot)
        navigator.popBackStack()
        assertTrue(navigator.isAtRoot)

        val chatA = Screen.Chat(id = "conv-1", text = "hello")
        val chatAUpdated = Screen.Chat(id = "conv-1", text = "world")
        val chatB = Screen.Chat(id = "conv-2")
        assertTrue(chatA.isSameDestination(chatAUpdated))
        assertFalse(chatA.isSameDestination(chatB))

        // launchSingleTop deduplicates by semantic identity
        navigator.navigate(chatA)
        navigator.navigate(chatAUpdated) { launchSingleTop = true }
        assertEquals(listOf(Screen.Home, chatAUpdated), stack)

        // MoveToTop promotes existing matching destination
        navigator.navigate(Screen.Setting)
        navigator.navigate(chatA) { reopenPolicy = ReopenPolicy.MoveToTop }
        assertEquals(listOf(Screen.Home, Screen.Setting, chatA), stack)

        // GoBackDown unwinds back to existing matching destination
        navigator.navigate(Screen.Profile)
        navigator.navigate(Screen.Setting) { reopenPolicy = ReopenPolicy.GoBackDown }
        assertEquals(listOf(Screen.Home, Screen.Setting), stack)

        // replaceCurrent swaps top entry in place
        navigator.navigate(Screen.Profile) { replaceCurrent = true }
        assertEquals(listOf(Screen.Home, Screen.Profile), stack)
    }

    @Test
    fun routeTransitionResolverMatchesClaudeK02KRules() {
        // Root swaps use 300ms Fade
        assertEquals(
            RouteTransitionKind.Fade,
            resolveRouteTransitionKind(Screen.Chat("a"), Screen.Chat("b"), isImMode = false, stackSize = 1),
        )
        // IM mode Home -> Chat uses ±30dp Push
        assertEquals(
            RouteTransitionKind.Push,
            resolveRouteTransitionKind(Screen.Home, Screen.Chat("a"), isImMode = true, stackSize = 2),
        )
        // Container-transform MediaCreation uses 150ms short Fade
        assertEquals(
            RouteTransitionKind.FadeShort,
            resolveRouteTransitionKind(Screen.MediaCreationSessions, Screen.MediaCreation("1"), isImMode = true, stackSize = 3),
        )
        // ShareHandler uses SlideUp
        assertEquals(
            RouteTransitionKind.SlideUp,
            resolveRouteTransitionKind(Screen.Home, Screen.ShareHandler("hi"), isImMode = true, stackSize = 2),
        )
    }
}
