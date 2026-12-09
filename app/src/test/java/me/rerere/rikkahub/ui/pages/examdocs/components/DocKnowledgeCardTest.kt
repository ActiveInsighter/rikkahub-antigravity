package me.rerere.rikkahub.ui.pages.examdocs.components

import me.rerere.rikkahub.data.examdocs.ExamDocsSegment
import me.rerere.rikkahub.data.examdocs.prepareExamDocsDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocKnowledgeCardTest {
    @Test
    fun parsesJsonArrayAndSupportsMultiLevelCategoryFiltering() {
        val markdown = """
            :::knowledgecards
            ~~~json
            [
              {
                "title": "TCP 三次握手",
                "subtitle": "连接建立机制",
                "summary": "客户端与服务端通过三次报文交互确认双方收发能力。",
                "label": "高频考点",
                "category": ["计算机网络", "传输层", "TCP"],
                "tags": ["握手", "SYN"],
                "keyPoints": ["SYN=1, seq=x", "SYN=1, ACK=1", "ACK=1"],
                "children": [
                  {
                    "title": "第一次握手",
                    "summary": "客户端发送 SYN 报文",
                    "children": [
                      {
                        "title": "状态变化",
                        "detail": "客户端进入 SYN_SENT 状态"
                      }
                    ]
                  }
                ]
              },
              {
                "title": "UDP 协议特点",
                "summary": "无连接、不可靠、面向报文。",
                "category": ["计算机网络", "传输层", "UDP"]
              },
              {
                "title": "红黑树性质",
                "summary": "自平衡二叉查找树。",
                "category": ["数据结构", "树"]
              }
            ]
            ~~~
            :::
        """.trimIndent()

        val doc = prepareExamDocsDocument(markdown, "https://example.com/docs/net", legacy = false)
        val block = doc.blocks.single() as ExamDocsSegment.CustomBlock
        val state = DocKnowledgeCardsState(parseKnowledgeCards(block))

        assertEquals(3, state.cards.size)
        assertEquals(2, state.cards[0].totalSubNodeCount())
        assertTrue(state.hasCategories)
        assertEquals(listOf(listOf("计算机网络", "数据结构")), state.categoryLevels)

        state.selectCategoryAtLevel(0, "计算机网络")
        assertEquals(listOf(0, 1), state.filtered)
        assertEquals(listOf(listOf("计算机网络", "数据结构"), listOf("传输层")), state.categoryLevels)

        state.selectCategoryAtLevel(1, "传输层")
        assertEquals(
            listOf(
                listOf("计算机网络", "数据结构"),
                listOf("传输层"),
                listOf("TCP", "UDP"),
            ),
            state.categoryLevels,
        )

        state.selectCategoryAtLevel(2, "TCP")
        assertEquals(listOf(0), state.filtered)

        state.selectCategoryAtLevel(0, null)
        state.query = "SYN_SENT"
        assertEquals(listOf(0), state.filtered)
    }

    @Test
    fun parsesSingleObjectAndMarkdownFallback() {
        val singleJson = """
            :::knowledge
            ~~~json
            {"title":"进程与线程","summary":"进程是资源分配基本单位，线程是调度基本单位。"}
            ~~~
            :::
        """.trimIndent()
        val singleBlock = prepareExamDocsDocument(singleJson, "https://example.com/docs/os", legacy = false)
            .blocks.single() as ExamDocsSegment.CustomBlock
        val singleCards = parseKnowledgeCards(singleBlock)
        assertEquals(1, singleCards.size)
        assertEquals("进程与线程", singleCards[0].title)

        val fallbackMarkdown = """
            :::knowledge {label="核心"} 虚拟内存
            把逻辑地址空间与物理内存解耦。

            :::solution 缺页中断
            当访问的页面不在内存时触发缺页异常。
            :::
            :::
        """.trimIndent()
        val fallbackBlock = prepareExamDocsDocument(fallbackMarkdown, "https://example.com/docs/os", legacy = false)
            .blocks.single() as ExamDocsSegment.CustomBlock
        val fallbackCards = parseKnowledgeCards(fallbackBlock)
        assertEquals(1, fallbackCards.size)
        assertEquals("虚拟内存", fallbackCards[0].title)
        assertEquals("核心", fallbackCards[0].label)
        assertEquals("把逻辑地址空间与物理内存解耦。", fallbackCards[0].summary)
        assertEquals(1, fallbackCards[0].children.size)
        assertEquals("缺页中断", fallbackCards[0].children[0].title)
    }
}
