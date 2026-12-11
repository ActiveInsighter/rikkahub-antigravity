package me.rerere.rikkahub.ui.pages.examdocs

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.examdocs.ExamDocQuickEntry
import me.rerere.rikkahub.data.examdocs.builtInDocsSites
import me.rerere.rikkahub.data.examdocs.examDocsPageUrl
import me.rerere.rikkahub.data.examdocs.prepareExamDocsDocument
import me.rerere.rikkahub.ui.components.richtext.MermaidPreview
import me.rerere.rikkahub.ui.components.richtext.MermaidPreviewState
import me.rerere.rikkahub.ui.components.richtext.SvgPreview
import me.rerere.rikkahub.ui.components.richtext.rememberMermaidPreviewState
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet
import me.rerere.rikkahub.ui.components.ui.RikkaMultiLevelBottomSheet
import me.rerere.rikkahub.ui.components.ui.rememberRikkaBottomSheetState
import me.rerere.rikkahub.ui.components.ui.rememberRikkaSheetNavigator
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.ui.toast.rememberToasterState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class ExamDocsReaderTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun quickSwitchMarksOnlyTheMatchingUrlAndOpensTheSelectedEntry() {
        val (exam, study) = builtInDocsSites
        val examEntry = ExamDocQuickEntry(examDocsPageUrl(exam, "/docs/same"), "真题解析", "目录 / 数据结构")
        val studyEntry = ExamDocQuickEntry(examDocsPageUrl(study, "/docs/same"), "线性表复习", "目录 / 数据结构")
        var selected: ExamDocQuickEntry? = null
        compose.setContent {
            MaterialExpressiveTheme {
                Column {
                    ExamDocsQuickSwitchMenu(
                        expanded = true,
                        onDismissRequest = {},
                        currentPageUrl = studyEntry.url,
                        sites = builtInDocsSites,
                        bookmarks = listOf(examEntry, studyEntry),
                        recentReads = emptyList(),
                        onSelectEntry = { selected = it },
                    )
                }
            }
        }

        compose.onNodeWithText("收藏的页面").assertIsDisplayed()
        compose.onNodeWithText("最近阅读").assertIsDisplayed()
        compose.onNodeWithText("线性表复习").assertIsSelected()
        compose.onNodeWithText("Exam Docs · 数据结构").assertIsDisplayed()
        compose.onNodeWithText("真题解析").performClick()
        compose.runOnIdle { assertEquals(examEntry, selected) }
    }

    @Test
    fun rendersThreeSequentialBadgesAndCleanHeadingsFromOlderStepExports() {
        render(
            """
            :::steps
            :::step
            ### 第一步：确定内层函数所在分段 [!toc]
            :::

            补充说明。

            :::step
            ### 第二步：确定外层函数所在分段 [!toc]
            :::
            :::step
            ### 第三步：链式法则 [!toc]
            :::
            :::
            """.trimIndent()
        )
        val badgePositions = (1..3).map { number ->
            compose.onNodeWithText(number.toString()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        }
        assertTrue(badgePositions.zipWithNext().all { (previous, next) -> previous < next })
        compose.onNodeWithText("第一步：确定内层函数所在分段").assertIsDisplayed()
        compose.onNodeWithText("第二步：确定外层函数所在分段").assertIsDisplayed()
        compose.onNodeWithText("第三步：链式法则").assertIsDisplayed()
    }

    @Test
    fun answersAndOpensSolutionContainingStepsCalloutAndWideMath() {
        render(
            """
            :::question {id="sample" type="single" number="1" points="2" tags="来源:模拟试卷"}
            求分段函数 ${'$'} f(x)${'$'} 的原函数。

            :::option {label="A" correct="true"}
            ${'$'}F(x)=\begin{cases}x^2,&x\le0,\\ x+2,&x>0\end{cases}${'$'}
            :::

            :::option {label="B"}
            另一个选项
            :::

            :::solution 本题解析
            :::steps
            :::step
            ### 检查连续性

            :::idea 对照参考条件
            ${'$'}${'$'}
            \lim_{x\to0}F(x)=\frac12
            ${'$'}${'$'}
            :::

            | 条件 | 结论 |
            | --- | --- |
            | 连续 | 可积 |

            ~~~kotlin
            val answer = 1
            ~~~

            :::
            :::
            :::
            :::
            """.trimIndent(),
            modifier = Modifier.height(IntrinsicSize.Min),
        )
        val kind = compose.onNodeWithText("单选题").fetchSemanticsNode().boundsInRoot
        val source = compose.onNodeWithText("模拟试卷").fetchSemanticsNode().boundsInRoot
        assertTrue("Question metadata should share one line", source.top < kind.bottom && source.bottom > kind.top)
        compose.onNodeWithText("A").performClick()
        compose.onNodeWithText("回答正确").assertIsDisplayed()
        val retry = compose.onNodeWithText("重做").fetchSemanticsNode().boundsInRoot
        val solution = compose.onNodeWithText("查看解答")
        assertTrue("Retry should sit to the left of the solution link", retry.right <= solution.fetchSemanticsNode().boundsInRoot.left)
        solution.performClick()
        compose.onNodeWithText("本题解析").assertIsDisplayed()
        compose.onNodeWithText("检查连续性").assertIsDisplayed()
        compose.onNodeWithText("对照参考条件").assertIsDisplayed()
        compose.onNodeWithText("可积").assertExists()
        compose.onNodeWithText("kotlin").assertExists()
    }

    @Test
    fun blankAnswerSheetUsesTheMathRendererInsteadOfRawGradingKey() {
        val matrix = """\begin{pmatrix} O&B^{-1}\\ A^{-1}&O \end{pmatrix}"""
        render(
            """
            :::question {id="inverse" type="blank" blanks="[{\"answer\":\"\\\\begin{pmatrix} O&B^{-1}\\\\\\\\ A^{-1}&O \\\\end{pmatrix}\",\"aliases\":[],\"kind\":\"text\"}]"}
            求逆矩阵 `____`。

            :::solution 参考答案与解析
            **答案：** ${'$'}$matrix${'$'}

            按分块乘法验证。
            :::
            :::
            """.trimIndent(),
            renderMathBlock = { formula, _ ->
                Text(if (formula == matrix) "已进入矩阵渲染路径" else "公式未匹配")
            },
        )
        compose.onNodeWithText("查看解答").performClick()
        compose.onNodeWithText("参考答案").assertIsDisplayed()
        compose.onNodeWithText("已进入矩阵渲染路径").assertIsDisplayed()
        compose.onNodeWithText(matrix).assertDoesNotExist()
    }

    @Test
    fun swipingDownFromTheTopCollapsesAndDismissesANearlyFittingSheet() {
        var open by mutableStateOf(true)
        var solutionHeight by mutableStateOf<Dp?>(null)
        lateinit var state: SheetState
        lateinit var scroll: ScrollState
        lateinit var scope: CoroutineScope
        compose.setContent {
            MaterialExpressiveTheme {
                if (open) {
                    state = rememberRikkaBottomSheetState(allowPartialExpand = true)
                    scope = rememberCoroutineScope()
                    scroll = rememberScrollState()
                    RikkaBottomSheet(
                        onDismissRequest = { open = false },
                        sheetState = state,
                        title = "Solution",
                        contentWindowInsets = { WindowInsets(top = 80.dp) },
                    ) {
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val contentHeight = solutionHeight ?: (maxHeight + 100.dp)
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .testTag("solution-body")
                                    .verticalScroll(scroll),
                            ) {
                                Spacer(Modifier.height(contentHeight))
                            }
                        }
                    }
                }
            }
        }

        compose.runOnIdle { scope.launch { state.expand() } }
        compose.runOnIdle {
            solutionHeight = with(compose.density) { scroll.viewportSize.toDp() } + 4.dp
        }
        val body = compose.onNodeWithTag("solution-body")
        val expandedViewport = compose.runOnIdle { scroll.viewportSize }

        body.performTouchInput {
            swipeUp(startY = centerY, endY = centerY - 80.dp.toPx(), durationMillis = 600)
        }
        compose.runOnIdle {
            assertEquals(SheetValue.Expanded, state.currentValue)
            assertTrue(scroll.maxValue > 0)
            assertEquals("An upward swipe should scroll the 4 dp overflow", scroll.maxValue, scroll.value)
        }
        body.performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 32.dp.toPx(), durationMillis = 400)
        }
        compose.runOnIdle {
            assertEquals(SheetValue.Expanded, state.currentValue)
            assertEquals(0, scroll.value)
        }

        repeat(2) { swipe ->
            body.performTouchInput {
                swipeWithVelocity(
                    start = center,
                    end = center + Offset(0f, 42.dp.toPx()),
                    endVelocity = 800.dp.toPx(),
                )
            }
            compose.runOnIdle {
                if (swipe == 0) {
                    assertEquals(SheetValue.PartiallyExpanded, state.currentValue)
                    assertEquals("The top inset must not resize the scroll viewport", expandedViewport, scroll.viewportSize)
                } else {
                    assertEquals(SheetValue.Hidden, state.currentValue)
                }
            }
        }
        body.assertDoesNotExist()
    }

    @Test
    fun sheetPopsInternalPageBeforePreviewingDismissalFromTheRoot() {
        var open by mutableStateOf(true)
        lateinit var dispatcher: OnBackPressedDispatcher
        compose.setContent {
            MaterialExpressiveTheme {
                if (open) {
                    val navigator = rememberRikkaSheetNavigator("Solution")
                    RikkaMultiLevelBottomSheet(
                        navigator = navigator,
                        onDismissRequest = { open = false },
                    ) { page ->
                        val owner = checkNotNull(LocalOnBackPressedDispatcherOwner.current)
                        SideEffect { dispatcher = owner.onBackPressedDispatcher }
                        Column {
                            Text(page)
                            if (page == "Solution") {
                                TextButton(onClick = { navigator.push("Details") }) {
                                    Text("Open details")
                                }
                            }
                        }
                    }
                }
            }
        }

        compose.onNodeWithText("Open details").performClick()
        compose.onNodeWithText("Details").assertIsDisplayed()
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Details").assertDoesNotExist()
        val root = compose.onNodeWithText("Solution").assertIsDisplayed()
        val restingLeft = root.fetchSemanticsNode().boundsInRoot.left

        val start = BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT)
        val progress = BackEventCompat(100f, 100f, 0.75f, BackEventCompat.EDGE_LEFT)
        compose.runOnIdle { dispatcher.dispatchOnBackStarted(start) }
        compose.runOnIdle { dispatcher.dispatchOnBackProgressed(progress) }
        assertTrue(
            "The sheet should shrink before the gesture is committed",
            root.fetchSemanticsNode().boundsInRoot.left > restingLeft,
        )

        compose.runOnIdle { dispatcher.dispatchOnBackCancelled() }
        assertEquals(restingLeft, root.fetchSemanticsNode().boundsInRoot.left, 0.5f)
        compose.runOnIdle { dispatcher.dispatchOnBackStarted(start) }
        compose.runOnIdle { dispatcher.dispatchOnBackProgressed(progress) }
        compose.runOnIdle { dispatcher.onBackPressed() }
        root.assertDoesNotExist()
    }

    @Test
    fun expandedSheetPopsOneMenuAtATimeAndDismissesFromRootWithOneBack() {
        var open by mutableStateOf(true)
        lateinit var dispatcher: OnBackPressedDispatcher
        lateinit var state: SheetState
        lateinit var scope: CoroutineScope

        compose.setContent {
            MaterialExpressiveTheme {
                if (open) {
                    state = rememberRikkaBottomSheetState(allowPartialExpand = true)
                    scope = rememberCoroutineScope()
                    val navigator = rememberRikkaSheetNavigator("Solution")
                    RikkaMultiLevelBottomSheet(
                        navigator = navigator,
                        sheetState = state,
                        onDismissRequest = { open = false },
                    ) { page ->
                        val owner = checkNotNull(LocalOnBackPressedDispatcherOwner.current)
                        SideEffect { dispatcher = owner.onBackPressedDispatcher }
                        Column(Modifier.fillMaxWidth().height(1400.dp)) {
                            Text(page, modifier = Modifier.padding(horizontal = 24.dp))
                            when (page) {
                                "Solution" -> TextButton(onClick = { navigator.push("Details") }) {
                                    Text("Open details")
                                }
                                "Details" -> TextButton(onClick = { navigator.push("Options") }) {
                                    Text("Open options")
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }

        compose.waitForIdle()
        compose.runOnIdle {
            assertTrue(state.hasPartiallyExpandedState)
            assertEquals(SheetValue.PartiallyExpanded, state.currentValue)
            scope.launch { state.expand() }
        }
        compose.onNodeWithText("Open details").performClick()
        compose.onNodeWithText("Open options").performClick()

        val start = BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT)
        val progress = BackEventCompat(100f, 100f, 0.75f, BackEventCompat.EDGE_LEFT)
        compose.runOnIdle { dispatcher.dispatchOnBackStarted(start) }
        compose.runOnIdle { dispatcher.dispatchOnBackProgressed(progress) }
        compose.runOnIdle { dispatcher.dispatchOnBackCancelled() }
        compose.onNodeWithText("Options").assertIsDisplayed()

        compose.runOnIdle { dispatcher.dispatchOnBackStarted(start) }
        compose.runOnIdle { dispatcher.dispatchOnBackProgressed(progress) }
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Options").assertDoesNotExist()
        compose.onNodeWithText("Details").assertIsDisplayed()

        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Details").assertDoesNotExist()
        val root = compose.onNodeWithText("Solution").assertIsDisplayed()
        val restingLeft = root.fetchSemanticsNode().boundsInRoot.left
        compose.runOnIdle { assertEquals(SheetValue.Expanded, state.currentValue) }

        compose.runOnIdle { dispatcher.dispatchOnBackStarted(start) }
        compose.runOnIdle { dispatcher.dispatchOnBackProgressed(progress) }
        assertTrue(
            "The sheet should shrink before the gesture is committed",
            root.fetchSemanticsNode().boundsInRoot.left > restingLeft,
        )
        compose.runOnIdle { dispatcher.dispatchOnBackCancelled() }
        assertEquals(restingLeft, root.fetchSemanticsNode().boundsInRoot.left, 0.5f)
        compose.runOnIdle { assertEquals(SheetValue.Expanded, state.currentValue) }

        compose.runOnIdle { dispatcher.dispatchOnBackStarted(start) }
        compose.runOnIdle { dispatcher.dispatchOnBackProgressed(progress) }
        compose.runOnIdle { dispatcher.onBackPressed() }
        root.assertDoesNotExist()
        compose.runOnIdle { assertEquals(SheetValue.Hidden, state.currentValue) }
    }

    @Test
    fun multipleChoiceShowsMissedAnswersAndResetsInDarkTheme() {
        render(
            """
            :::question {id="multi" type="multiple"}
            选择所有质数。

            :::option {label="A" correct="true"}
            质数 2
            :::

            :::option {label="B"}
            合数 4
            :::

            :::option {label="C" correct="true"}
            质数 5
            :::
            :::
            """.trimIndent(),
            dark = true,
        )
        val first = compose.onNodeWithText("A")
        val submit = compose.onNodeWithText("提交答案")
        submit.assertIsNotEnabled()
        first.performClick()
        first.assertIsOn()
        submit.assertIsEnabled().performClick()
        compose.onNodeWithText("漏选").assertIsDisplayed()
        compose.onNodeWithText("部分正确，有漏选").assertIsDisplayed()
        first.assertIsNotEnabled()

        compose.onNodeWithText("重做").performClick()
        first.assertIsOff().assertIsEnabled()
        submit.assertIsNotEnabled()
        compose.onNodeWithText("漏选").assertDoesNotExist()

        compose.onNodeWithText("B").performClick()
        submit.performClick()
        val wrong = compose.onNodeWithContentDescription("选错", useUnmergedTree = true)
        val optionText = compose.onNodeWithText("合数 4", useUnmergedTree = true)
        wrong.assertIsDisplayed()
        assertTrue(
            "The verdict should share the leading option marker",
            wrong.fetchSemanticsNode().boundsInRoot.right <= optionText.fetchSemanticsNode().boundsInRoot.left,
        )
        compose.onNodeWithText("回答错误").assertIsDisplayed()
    }

    @Test
    fun submitsAndResetsRoundedBlankField() {
        render(
            """
            :::question {id="blank" type="blank" blanks="[{\"answer\":\"2\"}]"}
            填写 1 + 1 的结果。
            :::
            """.trimIndent(),
        )
        val submit = compose.onNodeWithText("提交答案")
        submit.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("2")
        submit.assertIsEnabled().performClick()
        compose.onNodeWithText("与参考答案一致").assertIsDisplayed()
        compose.onNodeWithText("回答正确").assertIsDisplayed()
        compose.onNodeWithText("重做").performClick()
        submit.assertIsNotEnabled()
    }

    @Test
    fun opensWordDetailsWithExampleAndTranslation() {
        render(
            """
            :::wordcards
            ~~~json
            [{"word":"measure","phonetic":"/ˈmeʒə/","meanings":[{"text":"衡量"}],"senses":[{"gloss":"测量","count":2,"examples":[{"text":"Measure the distance.","translation":"测量距离。"}]}]},{"word":"compare","meanings":[{"text":"比较"}]}]
            ~~~
            :::
            """.trimIndent()
        )
        compose.onNodeWithContentDescription("查看 measure 的详细释义和例句").performClick()
        compose.onNodeWithText("Measure the distance.").assertIsDisplayed()
        compose.onNodeWithText("Measure the distance.").performClick()
        compose.onNodeWithText("测量距离。").assertIsDisplayed()
        compose.onNodeWithContentDescription("下一个单词").performClick()
        compose.onNodeWithText("Measure the distance.").assertDoesNotExist()
        compose.onNodeWithContentDescription("上一个单词").performClick()
        compose.onNodeWithText("Measure the distance.").assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭词卡").performClick()
        compose.onNodeWithText("Measure the distance.").assertDoesNotExist()
    }

    @Test
    fun compilesMermaidFlowchartToSvgWithNativeText() {
        lateinit var preview: MermaidPreviewState
        compose.setContent {
            MaterialExpressiveTheme(colorScheme = darkColorScheme()) {
                CompositionLocalProvider(LocalToaster provides rememberToasterState()) {
                    val state = rememberMermaidPreviewState("flowchart LR\nA[输入] --> B[输出]")
                    SideEffect { preview = state }
                    MermaidPreview(state, onExportReady = {})
                }
            }
        }
        compose.waitUntil(timeoutMillis = 20_000) { preview.diagram != null || preview.failed }
        compose.runOnIdle {
            val svg = checkNotNull(preview.diagram).svg
            assertTrue(svg.startsWith("<svg"))
            assertTrue(svg.contains("viewBox="))
            assertTrue(svg.contains("<text"))
            assertTrue(svg.contains("输出"))
            assertTrue(!svg.contains("<foreignObject", ignoreCase = true))
        }
    }

    @Test
    fun compilesCompactMermaidPacketAndDirectionalBlockArrows() {
        val packetCode = """
            packet-beta
            0-5: "000000"
            6-7: "rs"
            8-9: "rt"
            10-11: "rd"
            12-15: "op1"
        """.trimIndent()
        val blockCode = """
            block-beta
            columns 2
            a["A"] space
            b["B"] c["C"]
            a --> b
            b --> c
        """.trimIndent()
        lateinit var packet: MermaidPreviewState
        lateinit var block: MermaidPreviewState
        compose.setContent {
            MaterialExpressiveTheme(colorScheme = lightColorScheme()) {
                CompositionLocalProvider(LocalToaster provides rememberToasterState()) {
                    val packetState = rememberMermaidPreviewState(packetCode)
                    val blockState = rememberMermaidPreviewState(blockCode)
                    SideEffect {
                        packet = packetState
                        block = blockState
                    }
                    Column {
                        MermaidPreview(packetState, onExportReady = {})
                        MermaidPreview(blockState, onExportReady = {})
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 30_000) {
            (packet.diagram != null || packet.failed) && (block.diagram != null || block.failed)
        }
        compose.runOnIdle {
            val packetDiagram = checkNotNull(packet.diagram)
            assertTrue(packetDiagram.width < 350f)
            assertTrue(packetDiagram.svg.contains("op1"))
            assertTrue(packetDiagram.svg.contains("class=\"packetBlock\" rx=\"4\""))

            val blockSvg = checkNotNull(block.diagram).svg
            assertTrue(blockSvg.contains("markerWidth=\"7\" markerHeight=\"5\""))
            val paths = Regex("""<path d="([^"]+)"[^>]+marker-end="url\(#[^"]+_block-pointEnd\)"""")
                .findAll(blockSvg)
                .map { it.groupValues[1] }
                .toList()
            assertEquals(2, paths.size)
            // Each arrow ends with a short, nonzero segment along the intended axis.
            val ends = paths.map { path ->
                val points = Regex("""(-?[0-9.]+),(-?[0-9.]+)""").findAll(path).toList()
                val (x0, y0) = points[points.lastIndex - 1].destructured
                val (x1, y1) = points.last().destructured
                Offset(x1.toFloat() - x0.toFloat(), y1.toFloat() - y0.toFloat())
            }
            assertTrue(ends.any { abs(it.x) < 0.002f && it.y > 0.02f })
            assertTrue(ends.any { it.x > 0.02f && abs(it.y) < 0.002f })
        }
    }

    @Test
    fun rendersSvgBytesAsAnImage() {
        val svg = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 50">
                <rect width="100" height="50" fill="#d02030"/>
            </svg>
        """.trimIndent().toByteArray()
        compose.setContent {
            MaterialTheme {
                SvgPreview(svg, description = "SVG test image", modifier = Modifier.size(160.dp, 80.dp))
            }
        }
        val image = compose.onNodeWithContentDescription("SVG test image")
        compose.waitUntil(timeoutMillis = 10_000) {
            val pixels = image.captureToImage().toPixelMap()
            pixels[pixels.width / 2, pixels.height / 2] == Color(0xFFD02030)
        }
    }

    @Test
    fun rendersLinkedAdjacencyDiagramAtNaturalAspectRatioWithoutCaption() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File.createTempFile("exam-docs-diagram", ".svg", instrumentation.targetContext.cacheDir)
        try {
            instrumentation.context.assets.open("examdocs/adjacency-list.svg").use { asset ->
                file.outputStream().use { asset.copyTo(it) }
            }
            render("![卷三_Q07_邻接表](/img/adjacency-list.svg)", imageUrlResolver = { file.toUri().toString() })
            val picture = compose.onNodeWithContentDescription("卷三_Q07_邻接表")
            compose.waitUntil(timeoutMillis = 10_000) {
                if (picture.fetchSemanticsNode().boundsInRoot.height < 1f) {
                    false
                } else {
                    val pixels = picture.captureToImage().toPixelMap()
                    (0 until pixels.height step 2).any { y ->
                        (0 until pixels.width step 2).any { x ->
                            val color = pixels[x, y]
                            color.red < 0.2f && color.green < 0.2f && color.blue < 0.2f
                        }
                    }
                }
            }
            val bounds = picture.fetchSemanticsNode().boundsInRoot
            assertTrue("The diagram should keep its 2:1 aspect ratio", bounds.width / bounds.height in 1.94f..2.06f)
            compose.onNodeWithText("卷三_Q07_邻接表").assertDoesNotExist()
        } finally {
            file.delete()
        }
    }

    private fun render(
        markdown: String,
        modifier: Modifier = Modifier.fillMaxSize(),
        dark: Boolean = false,
        imageUrlResolver: (String) -> String = { it },
        renderMathBlock: (@Composable (String, Boolean) -> Unit)? = null,
    ) {
        val document = prepareExamDocsDocument(markdown, "https://example.test/android/docs/sample.md", legacy = false)
        val registry = ExamDocsComponentRegistry(renderMathBlock = renderMathBlock)
        compose.setContent {
            MaterialExpressiveTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                CompositionLocalProvider(LocalSettings provides Settings.dummy(), LocalDarkMode provides dark) {
                    val renderer = rememberExamDocsRenderer(document, rememberLazyListState(), {}, imageUrlResolver)
                    SharedTransitionLayout(Modifier.fillMaxSize().padding(12.dp)) {
                        Column(modifier) {
                            document.blocks.forEach { ExamDocsMarkdownBlock(it, registry, renderer) }
                        }
                    }
                }
            }
        }
    }
}
