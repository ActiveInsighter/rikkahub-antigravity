package me.rerere.rikkahub.ui.pages.examdocs

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowDpSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.ChartColumn
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.hugeicons.stroke.Menu03
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.examdocs.DocHeading
import me.rerere.rikkahub.data.examdocs.DocsReadingPosition
import me.rerere.rikkahub.data.examdocs.ExamDocNode
import me.rerere.rikkahub.data.examdocs.ExamDocsDocument
import me.rerere.rikkahub.data.examdocs.ExamDocsSegment
import me.rerere.rikkahub.data.examdocs.resolveExamDocsUrl
import me.rerere.rikkahub.ui.components.ai.ChatTopBarCapsule
import me.rerere.rikkahub.ui.components.nav.TopBarMenuItem
import me.rerere.rikkahub.ui.components.nav.TopBarMoreMenu
import me.rerere.rikkahub.ui.components.richtext.SelectableContent
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.bettertext.markdown.MarkdownBlock
import me.rerere.rikkahub.ui.pages.chat.AssistantBackground
import me.rerere.rikkahub.ui.pages.chat.topFadingEdge
import me.rerere.rikkahub.ui.pages.examdocs.components.DocKnowledgeCardsState
import me.rerere.rikkahub.ui.pages.examdocs.components.DocWordCardsState
import me.rerere.rikkahub.ui.pages.examdocs.components.KnowledgeCardItem
import me.rerere.rikkahub.ui.pages.examdocs.components.KnowledgeCardsDetailSheet
import me.rerere.rikkahub.ui.pages.examdocs.components.KnowledgeCardsHeader
import me.rerere.rikkahub.ui.pages.examdocs.components.WordCardItem
import me.rerere.rikkahub.ui.pages.examdocs.components.WordCardsDetailSheet
import me.rerere.rikkahub.ui.pages.examdocs.components.WordCardsHeader
import me.rerere.rikkahub.ui.pages.examdocs.components.knowledgeCardBlockTypes
import me.rerere.rikkahub.ui.pages.examdocs.components.rememberDocKnowledgeCardsState
import me.rerere.rikkahub.ui.pages.examdocs.components.rememberDocWordCardsState
import me.rerere.rikkahub.ui.pages.examdocs.components.rememberKnowledgePalettes
import me.rerere.rikkahub.ui.pages.examdocs.components.rememberWordPalettes
import me.rerere.ui.toast.ToastType
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private val externalLinkSchemes = setOf("https", "http", "mailto", "tel")

@Composable
fun ExamDocsPage(
    initialUrl: String? = null,
    vm: ExamDocsVM = koinViewModel(parameters = { parametersOf(initialUrl) }),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val settings = LocalSettings.current
    val navController = LocalNavController.current
    val toaster = LocalToaster.current
    val clipboard = LocalClipboard.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LifecycleResumeEffect(vm) {
        vm.onReaderResumed()
        onPauseOrDispose { vm.onReaderPaused() }
    }
    val canRenderDocument by produceState(false, lifecycle) {
        // Navigation 3 resumes the destination when the entrance transition settles.
        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        value = true
    }
    var showOutlineSheet by rememberSaveable { mutableStateOf(false) }
    var showQuickSwitchMenu by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    LaunchedEffect(drawerState.currentValue, drawerState.targetValue) {
        if (drawerState.targetValue == DrawerValue.Open || !drawerState.isOpen) {
            focusManager.clearFocus(force = true)
            softwareKeyboardController?.hide()
        }
    }

    val windowAdaptiveInfo = currentWindowDpSize()
    val isBigScreen =
        windowAdaptiveInfo.width > windowAdaptiveInfo.height && windowAdaptiveInfo.width >= 1100.dp

    LaunchedEffect(isBigScreen) {
        if (isBigScreen && drawerState.isOpen) {
            drawerState.close()
        }
    }

    val page = state.currentPage
    val document = state.document
    val hazeState = rememberHazeState()
    val docsDisplaySetting = remember(state.uiSettings, settings.displaySetting) {
        settings.displaySetting.copy(
            enableBlurEffect = state.uiSettings.enableBlurEffect,
            backgroundEffectType = state.uiSettings.backgroundEffectType,
            fontSizeRatio = state.uiSettings.fontSizeRatio,
        )
    }
    val docsSettings = remember(settings, docsDisplaySetting) {
        settings.copy(displaySetting = docsDisplaySetting)
    }

    val wordCardsStates = key(state.activeSite.baseUrl, page?.url, state.documentRevision) {
        if (document == null) {
            emptyMap()
        } else {
            buildMap<Int, DocWordCardsState> {
                document.blocks.forEachIndexed { index, block ->
                    if (block is ExamDocsSegment.CustomBlock && block.type == "wordcards") {
                        put(index, rememberDocWordCardsState(block))
                    }
                }
            }
        }
    }

    val knowledgeCardsStates = key(state.activeSite.baseUrl, page?.url, state.documentRevision) {
        if (document == null) {
            emptyMap()
        } else {
            buildMap<Int, DocKnowledgeCardsState> {
                document.blocks.forEachIndexed { index, block ->
                    if (block is ExamDocsSegment.CustomBlock && block.type in knowledgeCardBlockTypes) {
                        put(index, rememberDocKnowledgeCardsState(block))
                    }
                }
            }
        }
    }

    fun blockItemCount(index: Int): Int {
        wordCardsStates[index]?.let { wc ->
            return if (wc.words.isEmpty()) 0 else 1 + maxOf(1, wc.filtered.size)
        }
        knowledgeCardsStates[index]?.let { kc ->
            return if (kc.cards.isEmpty()) 0 else 1 + maxOf(1, kc.filtered.size)
        }
        return 1
    }

    fun blockToLazyIndex(blockIndex: Int): Int {
        if (wordCardsStates.isEmpty() && knowledgeCardsStates.isEmpty()) return blockIndex
        var offset = 0
        val limit = blockIndex.coerceAtMost(document?.blocks?.size ?: 0)
        for (i in 0 until limit) {
            offset += blockItemCount(i)
        }
        return offset
    }

    fun lazyToBlockIndex(lazyIndex: Int): Int {
        if (wordCardsStates.isEmpty() && knowledgeCardsStates.isEmpty()) return lazyIndex
        val count = document?.blocks?.size ?: return lazyIndex
        var remaining = lazyIndex
        for (i in 0 until count) {
            val size = blockItemCount(i)
            if (remaining < size) return i
            remaining -= size
        }
        return (count - 1).coerceAtLeast(0)
    }

    val revision = state.documentRevision
    val site = state.activeSite.baseUrl
    val rememberPosition = state.uiSettings.rememberReadingPosition
    val listState = remember(site, page?.url, revision) {
        val position = state.readingPosition.takeIf { rememberPosition && state.pendingAnchor == null }
        val lastBlock = (document?.blocks?.lastIndex ?: 0).coerceAtLeast(0)
        val savedKey = position?.itemKey.orEmpty()
        val block = when {
            savedKey == "page-navigation" -> document?.blocks?.size ?: 0
            savedKey.startsWith("wc:") || savedKey.startsWith("wc-header:") || savedKey.startsWith("wc-empty:") ||
                savedKey.startsWith("kc:") || savedKey.startsWith("kc-header:") || savedKey.startsWith("kc-empty:") ->
                savedKey.substringAfter(':').substringBefore(':').toIntOrNull()?.coerceIn(0, lastBlock) ?: 0
            else -> savedKey.toIntOrNull()?.coerceIn(0, lastBlock) ?: 0
        }
        val itemOffset = when {
            savedKey.startsWith("wc:") -> {
                val word = savedKey.substringAfterLast(':').toIntOrNull()
                word?.let { wordCardsStates[block]?.filtered?.indexOf(it) } ?: -1
            }
            savedKey.startsWith("kc:") -> {
                val card = savedKey.substringAfterLast(':').toIntOrNull()
                card?.let { knowledgeCardsStates[block]?.filtered?.indexOf(it) } ?: -1
            }
            else -> -1
        }
        val index = blockToLazyIndex(block) + if (itemOffset >= 0) itemOffset + 1 else 0
        LazyListState(index, position?.offset?.coerceAtLeast(0) ?: 0)
    }
    val listScrolledUnderTopBar by remember(listState, document) {
        derivedStateOf { document != null && listState.canScrollBackward }
    }
    if (rememberPosition && canRenderDocument && document != null && page != null && revision != null) {
        RecordDocsReadingPosition(listState, site, page.url, revision, vm::saveReadingPosition)
    }

    LaunchedEffect(canRenderDocument, document, state.pendingAnchor) {
        val anchor = state.pendingAnchor
        if (canRenderDocument && document != null && anchor != null) {
            document.headings.firstOrNull { it.anchor == anchor }?.let {
                listState.scrollToItem(blockToLazyIndex(it.blockIndex))
            }
            vm.consumeAnchor(anchor)
        }
    }

    val drawerContent: @Composable () -> Unit = {
        ExamDocsDirectoryDrawer(
            state = state,
            onSelectSite = vm::switchSite,
            onSelectModule = vm::selectModule,
            onSearchQueryChange = vm::updateSearchQuery,
            onRetry = vm::reload,
            onSelectPage = { selectedPage ->
                if (!isBigScreen) {
                    scope.launch { drawerState.close() }
                }
                vm.openPage(selectedPage)
            },
            onOpenAccount = {
                if (!isBigScreen) {
                    scope.launch { drawerState.close() }
                }
                navController.navigate(Screen.ExamDocsAccount)
            },
            isDrawerOpen = isBigScreen || drawerState.isOpen,
        )
    }

    val pageContent: @Composable () -> Unit = {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize(),
        ) {
            AssistantBackground(setting = settings, modifier = Modifier.hazeSource(hazeState))
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                        navigationIcon = {
                            if (!isBigScreen) {
                                ChatTopBarCapsule(
                                    hazeState = hazeState,
                                    displaySetting = docsDisplaySetting,
                                    showBackground = listScrolledUnderTopBar,
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                                ) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        enabled = state.sitesReady,
                                    ) {
                                        Icon(HugeIcons.Menu03, "文档目录")
                                    }
                                }
                            }
                        },
                        title = {
                            Box {
                                Surface(
                                    onClick = {
                                        if (state.sitesReady) {
                                            showQuickSwitchMenu = true
                                        }
                                    },
                                    color = Color.Transparent,
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            if (state.isCurrentPageBookmarked) {
                                                Icon(
                                                    imageVector = HugeIcons.Favourite,
                                                    contentDescription = "已收藏",
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                            Text(
                                                page?.name ?: state.activeSite.name,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            Icon(
                                                imageVector = HugeIcons.ArrowDown01,
                                                contentDescription = "收藏与最近阅读",
                                                modifier = Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                            )
                                        }
                                        if (page != null) {
                                            val subtitle = remember(state.activeSite.name, state.currentBreadcrumb) {
                                                (listOf(state.activeSite.name) + state.currentBreadcrumb).joinToString(" / ")
                                            }
                                            Text(
                                                subtitle,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                            )
                                        }
                                    }
                                }
                                ExamDocsQuickSwitchMenu(
                                    expanded = showQuickSwitchMenu,
                                    onDismissRequest = { showQuickSwitchMenu = false },
                                    currentPageUrl = state.currentPageUrl,
                                    sites = state.sites,
                                    bookmarks = state.bookmarks,
                                    recentReads = state.recentReads,
                                    onSelectEntry = { entry ->
                                        if (!vm.openQuickEntry(entry)) {
                                            runCatching { uriHandler.openUri(entry.url) }
                                        }
                                    },
                                )
                            }
                        },
                        actions = {
                            ChatTopBarCapsule(
                                hazeState = hazeState,
                                displaySetting = docsDisplaySetting,
                                showBackground = listScrolledUnderTopBar,
                                modifier = Modifier.padding(start = 4.dp, end = 8.dp),
                            ) {
                                IconButton(
                                    onClick = { showOutlineSheet = true },
                                    enabled = !document?.headings.isNullOrEmpty(),
                                ) {
                                    Icon(HugeIcons.Book02, "本页大纲")
                                }
                                TopBarMoreMenu(
                                    listOf(
                                        TopBarMenuItem(
                                            if (state.isCurrentPageBookmarked) "取消收藏" else "收藏本页",
                                            HugeIcons.Favourite,
                                            onClick = vm::toggleCurrentPageBookmark,
                                            enabled = document != null,
                                        ),
                                        TopBarMenuItem(
                                            "重新加载",
                                            HugeIcons.Refresh03,
                                            vm::reload,
                                            state.sitesReady && !state.isLoadingTree,
                                        ),
                                        TopBarMenuItem(
                                            "复制链接",
                                            HugeIcons.Copy01,
                                            onClick = {
                                                document?.sourceUrl?.let { url ->
                                                    scope.launch {
                                                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Link", url)))
                                                        toaster.show("已复制链接", type = ToastType.Success)
                                                    }
                                                }
                                            },
                                            enabled = document != null,
                                        ),
                                        TopBarMenuItem(
                                            "答题统计",
                                            HugeIcons.ChartColumn,
                                            { navController.navigate(Screen.ExamDocsStats) },
                                            state.sitesReady,
                                        ),
                                        TopBarMenuItem(
                                            "知识点卡片示例",
                                            HugeIcons.Book02,
                                            vm::openKnowledgeCardDemoPage,
                                            state.sitesReady,
                                        ),
                                    ),
                                    listOf(
                                        TopBarMenuItem(
                                            "设置",
                                            HugeIcons.Settings03,
                                            { navController.navigate(Screen.ExamDocsSettings) },
                                            state.sitesReady,
                                        ),
                                    ),
                                )
                            }
                        },
                    )
                },
            ) { innerPadding ->
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    val treeError = state.treeError
                    val contentError = state.contentError
                    when {
                        state.isLoadingTree && (page == null || document == null) ->
                            Box(Modifier.padding(innerPadding)) { ReaderLoading("正在获取文档目录…") }
                        treeError != null && page == null -> Box(Modifier.padding(innerPadding)) {
                            ErrorStateView(
                                title = "无法获取文档目录",
                                message = treeError,
                                onRetry = vm::reload,
                                onSecondaryAction = { navController.navigate(Screen.ExamDocsSettings) },
                                secondaryLabel = "设置",
                            )
                        }
                        state.isLoadingContent || (document != null && !canRenderDocument) ->
                            Box(Modifier.padding(innerPadding)) { ReaderLoading("正在加载文档…") }
                        contentError != null -> Box(Modifier.padding(innerPadding)) {
                            ErrorStateView(
                                title = "文档加载失败",
                                message = contentError,
                                onRetry = vm::reload,
                                onSecondaryAction = { scope.launch { drawerState.open() } },
                                secondaryLabel = "打开目录",
                            )
                        }
                        document != null && page != null -> CompositionLocalProvider(LocalSettings provides docsSettings) {
                            ExamDocsProgressProvider(state.activeSite, page.url, document) {
                                Box(Modifier.fillMaxSize()) {
                                    ExamDocsArticle(
                                        document = document,
                                        listState = listState,
                                        baseUrl = state.activeSite.baseUrl,
                                        pageUrl = page.url,
                                        hazeState = hazeState,
                                        topPadding = innerPadding.calculateTopPadding(),
                                        bottomPadding = innerPadding.calculateBottomPadding(),
                                        fontSizeRatio = state.uiSettings.fontSizeRatio,
                                        latexEnabled = settings.displaySetting.enableLatexRendering,
                                        wordCardsStates = wordCardsStates,
                                        knowledgeCardsStates = knowledgeCardsStates,
                                        lazyToBlockIndex = ::lazyToBlockIndex,
                                        previous = state.prevPage,
                                        next = state.nextPage,
                                        onPage = vm::openPage,
                                        onLink = vm::openLink,
                                    )
                                    ExamDocsQuestionDock(
                                        document = document,
                                        listState = listState,
                                        hazeState = hazeState,
                                        displaySetting = docsDisplaySetting,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(
                                                end = 16.dp,
                                                bottom = innerPadding.calculateBottomPadding() + 16.dp,
                                            ),
                                        firstVisibleBlockIndex = { lazyToBlockIndex(listState.firstVisibleItemIndex) },
                                        blockToLazyIndex = ::blockToLazyIndex,
                                    )
                                }
                            }
                        }
                        else -> Box(Modifier.padding(innerPadding)) {
                            Button(onClick = { scope.launch { drawerState.open() } }) { Text("浏览文档目录") }
                        }
                    }
                }
            }
        }
    }

    if (isBigScreen) {
        PermanentNavigationDrawer(
            drawerContent = drawerContent,
            content = pageContent,
        )
    } else {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = drawerContent,
            content = pageContent,
        )
    }

    if (showOutlineSheet) {
        val headings = document?.headings.orEmpty()
        RikkaBottomSheet(
            onDismissRequest = { showOutlineSheet = false },
            allowPartialExpand = true,
            title = "本页大纲",
            subtitle = if (headings.isNotEmpty()) "${headings.size} 节" else null,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            val activeBlockIndex = lazyToBlockIndex(listState.firstVisibleItemIndex)
            val activeHeadingIndex = remember(headings, activeBlockIndex) {
                headings.indexOfLast { it.blockIndex <= activeBlockIndex }.coerceAtLeast(0)
            }
            ExamDocsOutlineSheet(
                headings = headings,
                activeIndex = activeHeadingIndex,
            ) { heading ->
                showOutlineSheet = false
                scope.launch { listState.scrollToItem(blockToLazyIndex(heading.blockIndex)) }
            }
        }
    }
}

@Composable
private fun RecordDocsReadingPosition(
    listState: LazyListState,
    site: String,
    path: String,
    revision: String,
    save: (DocsReadingPosition) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val recorder = remember(listState) { ReadingPositionRecorder() }
    fun currentPosition(): DocsReadingPosition? {
        val index = listState.firstVisibleItemIndex
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
        return DocsReadingPosition(site, path, revision, item.key.toString(), listState.firstVisibleItemScrollOffset)
    }

    LaunchedEffect(listState) {
        snapshotFlow { currentPosition() }.collectLatest { position ->
            if (position != null && recorder.lastPosition != position) {
                // The initial layout alone should never replace the previously saved position.
                if (recorder.lastPosition != null) {
                    delay(350)
                    save(position)
                }
                recorder.lastPosition = position
            }
        }
    }

    DisposableEffect(listState, lifecycle) {
        fun flush() {
            val position = currentPosition()
            if (position != null && recorder.lastPosition != null && recorder.lastPosition != position) {
                save(position)
                recorder.lastPosition = position
            }
        }

        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) flush() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            flush()
        }
    }
}

private class ReadingPositionRecorder(var lastPosition: DocsReadingPosition? = null)

@Composable
private fun ExamDocsArticle(
    document: ExamDocsDocument,
    listState: LazyListState,
    baseUrl: String,
    pageUrl: String,
    hazeState: HazeState,
    topPadding: Dp,
    bottomPadding: Dp,
    fontSizeRatio: Float,
    latexEnabled: Boolean,
    wordCardsStates: Map<Int, DocWordCardsState>,
    knowledgeCardsStates: Map<Int, DocKnowledgeCardsState>,
    lazyToBlockIndex: (Int) -> Int,
    previous: ExamDocNode.Page?,
    next: ExamDocNode.Page?,
    onPage: (ExamDocNode.Page) -> Unit,
    onLink: (String) -> Boolean,
) {
    val uriHandler = LocalUriHandler.current
    val imageResolver: (String) -> String = remember(baseUrl, pageUrl) {
        { resolveExamDocsUrl(baseUrl, pageUrl, it) }
    }
    val handleLink: (String) -> Unit = remember(baseUrl, pageUrl, onLink, uriHandler) {
        { raw ->
            val target = resolveExamDocsUrl(baseUrl, pageUrl, raw)
            if (!onLink(target) && target.substringBefore(':').lowercase() in externalLinkSchemes) {
                runCatching { uriHandler.openUri(target) }
            }
        }
    }
    val mathCache = rememberDocMathLayouts(document)
    val renderMathBlock = rememberExamDocsMathBlockRenderer(document, mathCache)
    val registry = remember(handleLink, renderMathBlock) {
        ExamDocsComponentRegistry(onLinkClick = handleLink, renderMathBlock = renderMathBlock)
    }
    val baseStyle = LocalTextStyle.current
    val scaledStyle = remember(baseStyle, fontSizeRatio) {
        baseStyle.copy(
            fontSize = baseStyle.fontSize * fontSizeRatio,
            lineHeight = baseStyle.lineHeight * fontSizeRatio,
        )
    }
    val wordPalettes = if (wordCardsStates.isNotEmpty()) rememberWordPalettes() else emptyList()
    val knowledgePalettes = if (knowledgeCardsStates.isNotEmpty()) rememberKnowledgePalettes() else emptyList()

    CompositionLocalProvider(LocalTextStyle provides scaledStyle) {
        val renderMarkdown = rememberExamDocsRenderer(
            document = document,
            listState = listState,
            onLinkClick = handleLink,
            imageUrlResolver = imageResolver,
            cache = mathCache,
            lazyToBlockIndex = lazyToBlockIndex,
        )
        val renderContext = remember(registry, renderMarkdown, latexEnabled) {
            registry.createContext(renderMarkdown, latexEnabled)
        }
        val showTopFade by remember(listState) { derivedStateOf { listState.canScrollBackward } }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (showTopFade) Modifier.topFadingEdge(topPadding + 24.dp) else Modifier)
                .hazeSource(hazeState),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topPadding + 14.dp,
                bottom = bottomPadding + 92.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            document.blocks.forEachIndexed { blockIndex, block ->
                val wcState = if (block is ExamDocsSegment.CustomBlock && block.type == "wordcards") {
                    wordCardsStates[blockIndex]
                } else {
                    null
                }
                val kcState = if (block is ExamDocsSegment.CustomBlock && block.type in knowledgeCardBlockTypes) {
                    knowledgeCardsStates[blockIndex]
                } else {
                    null
                }
                if (wcState != null) {
                    if (wcState.words.isNotEmpty()) {
                        item(key = "wc-header:$blockIndex", contentType = "wordcards-header") {
                            Box(Modifier.fillMaxWidth().widthIn(max = 820.dp)) {
                                WordCardsHeader(wcState)
                            }
                        }
                        if (wcState.filtered.isEmpty()) {
                            item(key = "wc-empty:$blockIndex", contentType = "wordcards-empty") {
                                Box(Modifier.fillMaxWidth().widthIn(max = 820.dp)) {
                                    Text("没有匹配的词条", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            items(
                                items = wcState.filtered,
                                key = { wordIndex -> "wc:$blockIndex:$wordIndex" },
                                contentType = { "wordcards-item" },
                            ) { wordIndex ->
                                Box(Modifier.fillMaxWidth().widthIn(max = 820.dp)) {
                                    WordCardItem(
                                        word = wcState.words[wordIndex],
                                        tone = wordPalettes[wordIndex % wordPalettes.size],
                                        mode = wcState.mode,
                                        onExpand = { wcState.activeWord = wordIndex },
                                    )
                                }
                            }
                        }
                    }
                } else if (kcState != null) {
                    if (kcState.cards.isNotEmpty()) {
                        item(key = "kc-header:$blockIndex", contentType = "knowledgecards-header") {
                            Box(Modifier.fillMaxWidth().widthIn(max = 820.dp)) {
                                KnowledgeCardsHeader(kcState)
                            }
                        }
                        if (kcState.filtered.isEmpty()) {
                            item(key = "kc-empty:$blockIndex", contentType = "knowledgecards-empty") {
                                Box(Modifier.fillMaxWidth().widthIn(max = 820.dp)) {
                                    Text("没有匹配的知识点", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            items(
                                items = kcState.filtered,
                                key = { cardIndex -> "kc:$blockIndex:$cardIndex" },
                                contentType = { "knowledgecards-item" },
                            ) { cardIndex ->
                                Box(Modifier.fillMaxWidth().widthIn(max = 820.dp)) {
                                    KnowledgeCardItem(
                                        card = kcState.cards[cardIndex],
                                        tone = knowledgePalettes[cardIndex % knowledgePalettes.size],
                                        mode = kcState.mode,
                                        onExpand = { kcState.activeCard = cardIndex },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val isDivider = block is ExamDocsSegment.Markdown &&
                        block.document.blocks.singleOrNull() is MarkdownBlock.Divider
                    val contentType: Any? = when (block) {
                        is ExamDocsSegment.Markdown -> block.document.blocks.firstOrNull()?.javaClass
                        is ExamDocsSegment.CustomBlock -> block.type
                    }
                    item(key = blockIndex, contentType = contentType) {
                        Box(Modifier.fillMaxWidth().widthIn(max = 820.dp)) {
                            if (isDivider) {
                                ExamDocsMarkdownBlock(block, renderContext)
                            } else {
                                SelectableContent {
                                    ExamDocsMarkdownBlock(block, renderContext)
                                }
                            }
                        }
                    }
                }
            }
            if (previous != null || next != null) {
                item(key = "page-navigation", contentType = "page-navigation") {
                    Row(
                        Modifier.fillMaxWidth().widthIn(max = 820.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (previous != null) {
                            PageNavCard("上一节", previous.name, false, { onPage(previous) }, Modifier.weight(1f))
                        } else Spacer(Modifier.weight(1f))
                        if (next != null) {
                            PageNavCard("下一节", next.name, true, { onPage(next) }, Modifier.weight(1f))
                        } else Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (wordCardsStates.isNotEmpty()) {
        wordCardsStates.values.forEach { wcState ->
            WordCardsDetailSheet(state = wcState, palettes = wordPalettes)
        }
    }
    if (knowledgeCardsStates.isNotEmpty()) {
        knowledgeCardsStates.values.forEach { kcState ->
            KnowledgeCardsDetailSheet(state = kcState, palettes = knowledgePalettes)
        }
    }
}

@Composable
private fun ExamDocsOutlineSheet(
    headings: List<DocHeading>,
    activeIndex: Int,
    onSelect: (DocHeading) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val minLevel = remember(headings) { headings.minOfOrNull { it.level } ?: 1 }
    val outlineListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (activeIndex - 2).coerceAtLeast(0),
    )

    Column(
        Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LazyColumn(
            state = outlineListState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(headings, key = { _, heading -> heading.blockIndex }) { index, heading ->
                val isActive = index == activeIndex
                val isTopLevel = heading.level <= minLevel
                val indent = ((heading.level - minLevel).coerceAtLeast(0).coerceAtMost(4) * 16).dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isActive) {
                                colors.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                Color.Transparent
                            },
                        )
                        .clickable { onSelect(heading) }
                        .padding(
                            start = 12.dp + indent,
                            end = 14.dp,
                            top = 10.dp,
                            bottom = 10.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(18.dp)
                                .clip(CircleShape)
                                .background(colors.primary),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(if (isTopLevel) 6.dp else 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isTopLevel) {
                                        colors.primary.copy(alpha = 0.45f)
                                    } else {
                                        colors.outlineVariant.copy(alpha = 0.55f)
                                    },
                                ),
                        )
                    }
                    Text(
                        text = heading.title,
                        style = if (isTopLevel) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        fontWeight = when {
                            isActive -> FontWeight.SemiBold
                            isTopLevel -> FontWeight.SemiBold
                            else -> FontWeight.Normal
                        },
                        color = when {
                            isActive -> colors.onPrimaryContainer
                            isTopLevel -> colors.onSurface
                            else -> colors.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderLoading(message: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LoadingIndicator()
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PageNavCard(
    label: String,
    title: String,
    isNext: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = if (isNext) Alignment.End else Alignment.Start,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!isNext) {
                    Icon(
                        imageVector = HugeIcons.ArrowLeft01,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                if (isNext) {
                    Icon(
                        imageVector = HugeIcons.ArrowRight01,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ErrorStateView(
    title: String,
    message: String,
    onRetry: () -> Unit,
    onSecondaryAction: () -> Unit,
    secondaryLabel: String,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onSecondaryAction) {
                    Text(secondaryLabel)
                }
                Button(onClick = onRetry) {
                    Text("重试")
                }
            }
        }
    }
}
