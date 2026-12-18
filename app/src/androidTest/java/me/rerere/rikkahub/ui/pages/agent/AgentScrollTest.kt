package me.rerere.rikkahub.ui.pages.agent

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.chrisbanes.haze.rememberHazeState
import kotlin.uuid.Uuid
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.ui.components.message.ChatMarkdownCache
import me.rerere.rikkahub.ui.components.message.LocalChatMarkdownCache
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.context.LocalTTSState
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.context.Navigator
import me.rerere.rikkahub.ui.hooks.rememberCustomTtsState
import me.rerere.rikkahub.ui.pages.chat.ChatList
import me.rerere.rikkahub.ui.pages.chat.ChatScrollAnchorState
import me.rerere.rikkahub.ui.pages.chat.ChatSelectionState
import me.rerere.ui.toast.rememberToasterState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentScrollTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun opensAtBottomAndKeepsHistoryInPlaceWhenNewOutputArrives() {
        val history = List(40) { index ->
            val text = "## Reply $index\n\n" + "Markdown **text** with `code`.\n\n".repeat(5)
            MessageNode(messages = listOf(UIMessage(role = MessageRole.ASSISTANT, parts = listOf(UIMessagePart.Text(text)))))
        }
        var thread by mutableStateOf(Conversation(assistantId = Uuid.random(), messageNodes = emptyList()))
        lateinit var list: LazyListState
        compose.setContent {
            val settings = remember { Settings.dummy() }
            list = rememberAgentListState(thread.id, thread.messageNodes.size)
            MaterialExpressiveTheme {
                CompositionLocalProvider(
                    LocalSettings provides settings,
                    LocalToaster provides rememberToasterState(),
                    LocalTTSState provides rememberCustomTtsState(),
                    LocalNavController provides remember { Navigator(mutableListOf()) },
                    LocalChatMarkdownCache provides remember { ChatMarkdownCache() },
                ) {
                    if (thread.messageNodes.isNotEmpty()) {
                        ChatList(
                            innerPadding = PaddingValues(0.dp),
                            conversation = thread,
                            state = list,
                            previewListState = rememberLazyListState(),
                            selectionState = remember { ChatSelectionState() },
                            scrollAnchor = remember { ChatScrollAnchorState(followReply = true) },
                            loading = thread.messageNodes.size > history.size,
                            previewMode = false,
                            onPreviewModeChange = {},
                            settings = settings,
                            hazeState = rememberHazeState(),
                            onOpenAgentInsights = {},
                            onOpenServerTool = { _, _ -> },
                        )
                    }
                }
            }
        }
        compose.runOnIdle { thread = thread.copy(messageNodes = history) }
        compose.runOnIdle {
            assertTrue(list.canScrollBackward)
            assertFalse(list.canScrollForward)
        }
        repeat(3) { compose.onRoot().performTouchInput { swipeDown(durationMillis = 550) } }
        val position = compose.runOnIdle {
            assertTrue(list.canScrollForward)
            thread = thread.copy(messageNodes = history + history.last().copy(id = Uuid.random()))
            list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        }
        compose.runOnIdle { assertEquals(position, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset) }
        compose.onRoot().performTouchInput { swipeUp(durationMillis = 550) }
        compose.runOnIdle {
            assertTrue(list.firstVisibleItemIndex > position.first ||
                list.firstVisibleItemIndex == position.first && list.firstVisibleItemScrollOffset > position.second)
        }
    }
}
