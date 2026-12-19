package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownUtilsThinkingTitleTest {
    // 旧的逐行正则实现，用来验证倒序扫描版本行为完全一致
    private fun reference(input: String): String? {
        val lines = input.lines()
        for (i in lines.indices.reversed()) {
            val line = lines[i].trim()
            val match = Regex("^\\*\\*(.+?)\\*\\*$").find(line)
            if (match != null) {
                return match.groupValues[1].trim().takeUnless { it.isBlank() }
            }
        }
        return null
    }

    @Test
    fun matchesReferenceImplementation() {
        val cases = listOf(
            "",
            "plain text",
            "**标题**",
            "分析\n**标题**",
            "**旧标题**\n中间\n**新标题**",
            "**旧标题**\n**   **",
            "  **  留白  **  ",
            "**旧标题**\n普通结尾",
            "****",
            "*****",
            "**a**b**",
            "**标题**\r\n内容\r\n**第二个标题**\r\n",
            "行1\r**旧**\r普通",
            "\n\n**标题**\n\n",
            "**标题** trailing **",
            "*单星*",
            "**标题** with text",
            "**多行\n标题**",
            "a\n**x**\n**y**\n",
        )
        for (case in cases) {
            assertEquals("case=${case.replace("\n", "\\n").replace("\r", "\\r")}", reference(case), case.extractThinkingTitle())
        }
    }
}
