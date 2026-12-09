package me.rerere.rikkahub.ui.pages.examdocs.components

import me.rerere.rikkahub.data.examdocs.ExamDocsSegment
import me.rerere.rikkahub.data.examdocs.prepareExamDocsDocument
import org.junit.Assert.assertEquals
import org.junit.Test

class DocKnowledgeCardTest {
    @Test
    fun parsesJsonArrayAndFiltersByQuery() {
        val markdown = """
            :::knowledgecards
            ~~~json
            [
              {
                "title": "TCP 三次握手",
                "tag": "高频",
                "summary": "三次报文交互确认双方收发能力。",
                "items": [
                  {
                    "title": "第一次握手",
                    "tag": "SYN",
                    "summary": "发送 SYN=1",
                    "content": "客户端进入 SYN_SENT 状态",
                    "notes": ["不可携带应用数据"]
                  }
                ]
              },
              {
                "title": "UDP 协议特点",
                "summary": "无连接、不可靠、面向报文。"
              }
            ]
            ~~~
            :::
        """.trimIndent()

        val doc = prepareExamDocsDocument(markdown, "https://example.com/docs/net", legacy = false)
        val block = doc.blocks.single() as ExamDocsSegment.CustomBlock
        val state = DocKnowledgeCardsState(parseKnowledgeCards(block))

        assertEquals(2, state.cards.size)
        assertEquals(1, state.cards[0].items.size)
        assertEquals(listOf(0, 1), state.filtered)

        state.query = "SYN_SENT"
        assertEquals(listOf(0), state.filtered)

        state.query = "面向报文"
        assertEquals(listOf(1), state.filtered)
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
            :::knowledge {tag="核心"} 虚拟内存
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
        assertEquals("核心", fallbackCards[0].tag)
        assertEquals("把逻辑地址空间与物理内存解耦。", fallbackCards[0].summary)
        assertEquals(1, fallbackCards[0].items.size)
        assertEquals("缺页中断", fallbackCards[0].items[0].title)
    }
}
