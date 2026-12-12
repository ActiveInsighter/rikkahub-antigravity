package me.rerere.rikkahub.ui.pages.agent

import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.ServerToolStatus
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.ui.components.message.ChatMessageServerToolStep
import me.rerere.rikkahub.ui.components.ui.ChainOfThought
import me.rerere.rikkahub.ui.context.LocalSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentToolSheetTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun readingCodeSurvivesNewStepsAndBackReturnsToTheUpdatedTool() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = UIMessagePart.ServerTool(
            toolCallId = "first",
            toolName = "bash",
            input = buildJsonObject { put("command", "echo ready") },
            status = ServerToolStatus.IN_PROGRESS,
        )
        val second = first.copy(toolCallId = "second", toolName = "read_file")
        val original = UIMessage(role = MessageRole.ASSISTANT, parts = listOf(first))
        var steps by mutableStateOf(listOf(first))
        compose.setContent {
            MaterialExpressiveTheme {
                CompositionLocalProvider(LocalSettings provides Settings.dummy()) {
                    var selection by remember { mutableStateOf<AgentToolSelection?>(null) }
                    val message = original.copy(parts = steps)
                    ChainOfThought(steps = steps, collapsedVisibleCount = 1) { step ->
                        ChatMessageServerToolStep(step) { selection = AgentToolSelection(message, it) }
                    }
                    selection?.let { AgentToolDetails(it, message) { selection = null } }
                }
            }
        }

        compose.onNodeWithText("执行命令").performClick()
        compose.onNodeWithText("输入").assertIsDisplayed()
        compose.runOnIdle { steps = listOf(first, second) }
        compose.onNodeWithText("等待执行结果…").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.code_block_expand)).performClick()
        compose.onNodeWithText("bash · 1 行").assertIsDisplayed()
        compose.runOnIdle {
            val done = first.copy(status = ServerToolStatus.COMPLETED, output = JsonPrimitive("ready"))
            steps = listOf(done, second, second.copy(toolCallId = "third"))
        }
        compose.onNodeWithText("bash · 1 行").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        compose.onNodeWithText("已完成").assertIsDisplayed()
        compose.onNodeWithText("输出").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.update_card_close)).performClick()
        compose.onNodeWithText("输入").assertDoesNotExist()
    }
}
