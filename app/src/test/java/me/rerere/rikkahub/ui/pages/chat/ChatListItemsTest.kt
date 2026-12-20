package me.rerere.rikkahub.ui.pages.chat

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.ServerToolStatus
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.ui.components.message.tools.ServerToolCategory
import me.rerere.rikkahub.ui.components.message.tools.formatServerToolCompact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class ChatListItemsTest {
    @Test
    fun `flattens long assistant markdown into per-block items with accurate node mapping`() {
        val userNode = MessageNode(
            id = Uuid.random(),
            messages = listOf(
                UIMessage(
                    role = MessageRole.USER,
                    parts = listOf(UIMessagePart.Text("Explain the architecture")),
                )
            ),
        )
        val longMarkdown = """
            # Architecture

            First paragraph describing the overview.

            ```kotlin
            fun hello() = println("world")
            ```

            | Col A | Col B |
            | --- | --- |
            | 1 | 2 |

            Final conclusion paragraph.
        """.trimIndent()
        val assistantNode = MessageNode(
            id = Uuid.random(),
            messages = listOf(
                UIMessage(
                    role = MessageRole.ASSISTANT,
                    parts = listOf(
                        UIMessagePart.ServerTool(
                            toolCallId = "t1",
                            toolName = "bash",
                            input = buildJsonObject { put("command", "ls -la") },
                            output = buildJsonObject { put("exitCode", "0") },
                            status = ServerToolStatus.COMPLETED,
                        ),
                        UIMessagePart.Text(longMarkdown),
                    ),
                )
            ),
        )

        val layout = buildChatListLayout(
            nodes = listOf(userNode, assistantNode),
            assistant = null,
            displaySetting = DisplaySetting(
                showAssistantBubble = false,
                showModelIcon = true,
                showModelName = true,
            ),
            loading = false,
            compressing = false,
            streamingParser = ActiveStreamingMarkdownParser(),
        )

        // User node stays a single WholeNode at index 0
        assertEquals(0, layout.startIndexOfNode(0))
        assertEquals(0, layout.startIndexOfNodeId(userNode.id))
        assertTrue(layout.entries[0] is ChatListEntry.WholeNode)

        // Assistant node starts at index 1 and splits into header + thinking + 5 markdown blocks + footer
        val assistantStart = layout.startIndexOfNode(1)
        assertEquals(1, assistantStart)
        assertEquals(1, layout.startIndexOfNodeId(assistantNode.id))
        assertTrue(layout.entries[assistantStart] is ChatListEntry.AssistantHeader)
        assertTrue(layout.entries[assistantStart + 1] is ChatListEntry.AssistantThinking)

        val mdEntries = layout.entries.filterIsInstance<ChatListEntry.AssistantMarkdownBlock>()
        assertEquals(5, mdEntries.size)
        assertEquals(ChatEntrySpacing.PART, mdEntries.first().topSpacing)
        assertTrue(mdEntries.drop(1).all { it.topSpacing == ChatEntrySpacing.MARKDOWN_BLOCK })

        assertTrue(layout.entries.last() is ChatListEntry.AssistantFooter)
        assertEquals(1, layout.itemToNodeIndex(layout.entries.lastIndex))

        // Message jumper navigation across flattened entries
        assertEquals(1, layout.previousMessageStartIndex(layout.entries.lastIndex))
        assertEquals(0, layout.previousMessageStartIndex(1))
        assertEquals(1, layout.nextMessageStartIndex(0))
    }

    @Test
    fun `streaming parser preserves stable keys and earlier blocks across chunks`() {
        val parser = ActiveStreamingMarkdownParser()
        val msgId = Uuid.random()
        val nodeId = Uuid.random()

        fun layoutFor(text: String) = buildChatListLayout(
            nodes = listOf(
                MessageNode(
                    id = nodeId,
                    messages = listOf(
                        UIMessage(
                            id = msgId,
                            role = MessageRole.ASSISTANT,
                            parts = listOf(UIMessagePart.Text(text)),
                        )
                    ),
                )
            ),
            assistant = null,
            displaySetting = DisplaySetting(showAssistantBubble = false),
            loading = true,
            compressing = false,
            streamingParser = parser,
        )

        val first = layoutFor("Paragraph one.\n\nParagraph two start")
        val second = layoutFor("Paragraph one.\n\nParagraph two start continued...")

        val firstMd = first.entries.filterIsInstance<ChatListEntry.AssistantMarkdownBlock>()
        val secondMd = second.entries.filterIsInstance<ChatListEntry.AssistantMarkdownBlock>()
        assertEquals(2, firstMd.size)
        assertEquals(2, secondMd.size)
        assertEquals(firstMd[0].key, secondMd[0].key)
        assertEquals(firstMd[0].document, secondMd[0].document)
        assertEquals(firstMd[1].key, secondMd[1].key)
    }

    @Test
    fun `formatServerToolCompact classifies tools quickly without building detail sections`() {
        val bashRead = UIMessagePart.ServerTool(
            toolCallId = "c1",
            toolName = "bash",
            input = buildJsonObject { put("command", "cat app/build.gradle.kts") },
            output = buildJsonObject { put("exitCode", "0"); put("durationMs", "1200") },
            status = ServerToolStatus.COMPLETED,
        )
        val readSummary = formatServerToolCompact(bashRead)
        assertEquals(ServerToolCategory.FILE_READ, readSummary.category)
        assertEquals("读取文件", readSummary.title)
        assertEquals(false, readSummary.isError)
        assertEquals(true, readSummary.hasDetails)

        val failedCmd = UIMessagePart.ServerTool(
            toolCallId = "c2",
            toolName = "bash",
            input = buildJsonObject { put("command", "./gradlew test") },
            output = buildJsonObject { put("exitCode", "1") },
            status = ServerToolStatus.COMPLETED,
        )
        val failedSummary = formatServerToolCompact(failedCmd)
        assertEquals(ServerToolCategory.COMMAND_EXECUTION, failedSummary.category)
        assertEquals("执行命令", failedSummary.title)
        assertEquals(true, failedSummary.isError)

        val editTool = UIMessagePart.ServerTool(
            toolCallId = "c3",
            toolName = "edit_file",
            input = buildJsonObject {
                put("path", "Foo.kt")
                put("old_string", "a\n".repeat(500))
                put("new_string", "b\n".repeat(500))
            },
            status = ServerToolStatus.COMPLETED,
        )
        val editSummary = formatServerToolCompact(editTool)
        assertEquals(ServerToolCategory.FILE_EDIT, editSummary.category)
        assertEquals("编辑文件", editSummary.title)
    }
}
