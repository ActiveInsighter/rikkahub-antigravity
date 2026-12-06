package me.rerere.rikkahub.data.examdocs

import me.rerere.bettertext.markdown.MarkdownBlock
import me.rerere.bettertext.markdown.MarkdownInline
import me.rerere.bettertext.markdown.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamDocsTest {
    @Test
    fun markdownUrlsUseTheSiteAndAdvertisedProfile() {
        val base = "https://reader.example/study"
        assertEquals(
            "$base/android/docs/math/%E7%AC%AC%E4%B8%80%E8%8A%82.md",
            ExamDocsRepository.buildMarkdownUrl(base, "/docs/math/第一节/#习题", android = true),
        )
        assertEquals("$base/docs/intro.md", ExamDocsRepository.buildMarkdownUrl(base, "docs/intro.md#section"))
        assertEquals(base, ExamDocsRepository.parseBaseUrl("reader.example/study/"))
        assertNull(ExamDocsRepository.parseBaseUrl("https://user:password@reader.example"))
        assertNull(ExamDocsRepository.parseBaseUrl("file:///docs"))
    }

    @Test
    fun flattenPagesCollectsBreadcrumbsAndPreservesOrder() {
        val modules = listOf(
            ExamDocNode.Folder(
                name = "数学",
                children = listOf(
                    ExamDocNode.Page("数学", "/docs/math"),
                    ExamDocNode.Folder("高数", listOf(ExamDocNode.Page("第一节", "/docs/math/01", 10))),
                ),
            ),
        )
        val flat = ExamDocsRepository.flattenPages(modules)
        assertEquals(listOf("/docs/math", "/docs/math/01"), flat.map { it.page.url })
        assertEquals(listOf("数学", "高数"), flat[1].breadcrumb)
        assertEquals(10, flat[1].page.questions)
    }

    @Test
    fun parsedBlocksGiveHeadingsExactIndexesAndKeepCodeAndContainersSeparate() {
        val raw = """
            # 函数 (/docs/math/01)

            # 函数

            ## 题目

            :::solution 解析
            :::tip 提示
            注意奇偶性。
            :::
            :::

            ~~~~md
            ~~~
            # Code example
            :::warning Not a container
            ~~~~

            ## 题目
        """.trimIndent()
        val doc = prepareExamDocsDocument(raw, "https://reader.example/docs/math/01.md", legacy = true)
        assertEquals(listOf("函数", "题目", "题目"), doc.headings.map { it.title })
        assertEquals(listOf("函数", "题目", "题目-1"), doc.headings.map { it.anchor })
        assertEquals(listOf(0, 1, 4), doc.headings.map { it.blockIndex })
        val solution = doc.blocks[2] as ExamDocsSegment.CustomBlock
        assertEquals("solution", solution.type)
        val callout = solution.blocks.single() as ExamDocsSegment.CustomBlock
        assertEquals("tip", callout.type)
        assertEquals("提示", callout.title)
        val code = (doc.blocks[3] as ExamDocsSegment.Markdown).document.blocks.single()
        assertTrue(code is MarkdownBlock.CodeBlock)
    }

    @Test
    fun referenceLinksAreParsedAcrossVisibleMarkdownBlocks() {
        val doc = prepareExamDocsDocument(
            "# Title\n\n[Home][destination]\n\n## Second\n\n[destination]: /docs/home",
            "https://reader.example/android/docs/intro.md",
            legacy = false,
        )
        val paragraph = (doc.blocks[1] as ExamDocsSegment.Markdown).document.blocks.single() as MarkdownBlock.Paragraph
        assertTrue(paragraph.content.any { it is me.rerere.bettertext.markdown.MarkdownInline.Link })
    }

    @Test
    fun oldExportsRemoveTocFlagsFromHeadingsAndKeepLiteralExamples() {
        val raw = """
            ## 例题 [!toc] ##

            :::steps
            :::step
            ### 第一步 [!toc]

            正文里的 [!toc]

            ~~~md
            ### 代码示例 [!toc]
            ~~~
            :::
            :::
        """.trimIndent()
        val doc = prepareExamDocsDocument(raw, "https://reader.example/android/docs/intro.md", legacy = false)
        assertEquals(listOf("例题"), doc.headings.map { it.title })
        assertEquals(listOf("例题"), doc.headings.map { it.anchor })
        val group = doc.blocks[1] as ExamDocsSegment.CustomBlock
        val step = group.blocks.single() as ExamDocsSegment.CustomBlock
        val (heading, paragraph, code) = step.blocks.map { (it as ExamDocsSegment.Markdown).document.blocks.single() }
        assertEquals("第一步", (heading as MarkdownBlock.Heading).content.plainText())
        assertEquals("正文里的 [!toc]", (paragraph as MarkdownBlock.Paragraph).content.plainText())
        assertEquals("### 代码示例 [!toc]", (code as MarkdownBlock.CodeBlock).code.trimEnd())
    }

    @Test
    fun linksKeepSitePrefixAndResolveFragmentsAndUnicodePaths() {
        val base = "https://reader.example/study"
        assertEquals("$base/images/pic.png", resolveExamDocsUrl(base, "/docs/math/01", "/images/pic.png"))
        assertEquals("$base/images/my%20pic.svg", resolveExamDocsUrl("$base/", "/docs/math/01", "</images/my pic.svg>"))
        assertNull(getExamDocsLink(base, "/docs/math/01", "https://reader.example/studydocs"))
        assertEquals("$base/docs/math/fig.png", resolveExamDocsUrl(base, "/docs/math/01", "fig.png"))
        assertEquals(
            ExamDocsLink("/docs/math/01", "求解"),
            getExamDocsLink(base, "/docs/math/01", "#求解"),
        )
        assertEquals(
            ExamDocsLink("/docs/math/%E7%AC%AC%E4%B8%80%E8%8A%82", null),
            getExamDocsLink(base, "/docs/math/01", "第一节.md"),
        )
        assertNull(getExamDocsLink(base, "/docs/math/01", "https://other.example/docs/math"))
    }

    @Test
    fun parsesDirectiveAttributesAndNestedComponentContainers() {
        val raw = """
            # 测试

            :::question {id="q-1" type="single" number="1" tags="来源:408"}
            题干内容
            :::option {label="A" correct="true"}
            选项A
            :::
            :::solution 参考答案与解析
            解析内容
            :::
            :::

            :::cards
            :::card {icon="rocket" tone="info" href="/docs/intro"} 卡片标题
            卡片说明
            :::
            :::
        """.trimIndent()
        val doc = prepareExamDocsDocument(raw, "https://exam.any1.tech/android/docs/test.md", legacy = false)
        val question = doc.blocks[1] as ExamDocsSegment.CustomBlock
        assertEquals("question", question.type)
        assertEquals("q-1", question.attrs["id"])
        assertEquals("single", question.attrs["type"])
        assertEquals("1", question.attrs["number"])
        assertEquals("来源:408", question.attrs["tags"])
        val option = question.blocks[1] as ExamDocsSegment.CustomBlock
        assertEquals("option", option.type)
        assertEquals("A", option.attrs["label"])
        assertEquals("true", option.attrs["correct"])

        val cards = doc.blocks[2] as ExamDocsSegment.CustomBlock
        val card = cards.blocks.single() as ExamDocsSegment.CustomBlock
        assertEquals("card", card.type)
        assertEquals("卡片标题", card.title)
        assertEquals("rocket", card.attrs["icon"])
        assertEquals("info", card.attrs["tone"])
        assertEquals("/docs/intro", card.attrs["href"])
    }
    @Test
    fun normalizesSpacedMathAndLetsWideStandaloneFormulaScroll() {
        val raw = """
            设函数 ${'$'} f(x)${'$'} 在 ${'$'} [a,+\infty)${'$'} 上一阶可导。

            ${'$'}F(x)=\begin{cases}x^2,&x\le0,\\x+2,&x>0\end{cases}${'$'}

            ~~~
            ${'$'} x ${'$'}
            ~~~
        """.trimIndent()
        val blocks = parseExamDocsSegments(raw).filterIsInstance<ExamDocsSegment.Markdown>()
            .flatMap { it.document.blocks }
        val first = blocks[0] as MarkdownBlock.Paragraph
        assertEquals(listOf("f(x)", "[a,+\\infty)"), first.content.filterIsInstance<MarkdownInline.Math>().map { it.formula })
        val wide = (blocks[1] as MarkdownBlock.Paragraph).content.filterIsInstance<MarkdownInline.Math>().single()
        assertTrue(wide.display)
        assertEquals("${'$'} x ${'$'}", (blocks[2] as MarkdownBlock.CodeBlock).code.trim())
    }

    @Test
    fun preservesDisplayMathAndImageComponentsWithoutTransformingCodeExamples() {
        val raw = """
            求 \(x^2\)。

            > ${'$'}${'$'} TAT = CT - AT ${'$'}${'$'}

            <Image src="/images/example.svg" alt="示意图" />

            `<Image src="/literal.svg" />`

            ~~~md
            <Image src="/sample.svg" />
            ~~~
        """.trimIndent()
        val blocks = parseExamDocsSegments(raw).filterIsInstance<ExamDocsSegment.Markdown>()
            .flatMap { it.document.blocks }
        val inline = (blocks[0] as MarkdownBlock.Paragraph).content.filterIsInstance<MarkdownInline.Math>().single()
        assertEquals("x^2", inline.formula)
        val quoted = (blocks[1] as MarkdownBlock.Quote).children.single() as MarkdownBlock.Paragraph
        val display = quoted.content.filterIsInstance<MarkdownInline.Math>().single()
        assertTrue(display.display)
        assertEquals("TAT = CT - AT", display.formula)
        val image = (blocks[2] as MarkdownBlock.Paragraph).content.filterIsInstance<MarkdownInline.Image>().single()
        assertEquals("/images/example.svg", image.url)
        assertEquals("示意图", image.alt)
        val code = (blocks[3] as MarkdownBlock.Paragraph).content.filterIsInstance<MarkdownInline.Code>().single()
        assertEquals("""<Image src="/literal.svg" />""", code.code)
        assertEquals("""<Image src="/sample.svg" />""", (blocks[4] as MarkdownBlock.CodeBlock).code.trim())
    }

    @Test
    fun takesTheTypesetBlankAnswerWithoutChangingTheRestOfTheSolution() {
        val matrix = """\begin{pmatrix} O&B^{-1}\\ A^{-1}&O \end{pmatrix}"""
        val fraction = """\frac{1}{2}"""
        val solution = parseExamDocsSegments(
            """
            :::solution 参考答案与解析
            **答案：** ${'$'}$matrix${'$'}；${'$'}$fraction${'$'}（亦可：0.5）

            **参考答案：**

            下方解析原样保留。
            :::
            """.trimIndent(),
        ).single() as ExamDocsSegment.CustomBlock
        val result = requireNotNull(formattedExamDocsBlankAnswer(solution))
        val preview = (result.preview.single() as ExamDocsSegment.Markdown)
            .document.blocks.single() as MarkdownBlock.Paragraph
        assertEquals(listOf(matrix, fraction), preview.content.filterIsInstance<MarkdownInline.Math>().map { it.formula })
        assertTrue(preview.content.plainText().contains("亦可：0.5"))
        assertTrue(!preview.content.plainText().startsWith("答案"))
        assertEquals(solution.blocks.drop(1), result.remainingSolution)
    }

    @Test
    fun leavesPlainAnswersAndLegacySolutionsAlone() {
        for (line in listOf("**答案：** 传输层", """**参考答案：** ${'$'}\frac12${'$'}""")) {
            val solution = parseExamDocsSegments(":::solution\n$line\n:::").single() as ExamDocsSegment.CustomBlock
            assertNull(formattedExamDocsBlankAnswer(solution))
        }
    }

    @Test
    fun preservesMathBracesAndEscapesInStructuredAnswerKeys() {
        val raw = """
            :::question {type="blank" blanks="[{\"answer\":\"\\\\frac{1}{2}\",\"aliases\":[\"0.5\"]}]"}
            求值
            :::
        """.trimIndent()
        val question = parseExamDocsSegments(raw).single() as ExamDocsSegment.CustomBlock
        assertEquals("""[{"answer":"\\frac{1}{2}","aliases":["0.5"]}]""", question.attrs["blanks"])
    }

}
