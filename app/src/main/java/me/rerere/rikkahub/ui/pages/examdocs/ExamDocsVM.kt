package me.rerere.rikkahub.ui.pages.examdocs

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.data.examdocs.ANDROID_MARKDOWN_VERSION
import me.rerere.rikkahub.data.examdocs.DocsReadingPosition
import me.rerere.rikkahub.data.examdocs.DocsVersionCheck
import me.rerere.rikkahub.data.examdocs.ExamDocFlatEntry
import me.rerere.rikkahub.data.examdocs.ExamDocNode
import me.rerere.rikkahub.data.examdocs.ExamDocQuickEntry
import me.rerere.rikkahub.data.examdocs.ExamDocsDirectory
import me.rerere.rikkahub.data.examdocs.ExamDocsDocument
import me.rerere.rikkahub.data.examdocs.ExamDocsLink
import me.rerere.rikkahub.data.examdocs.ExamDocsRepository
import me.rerere.rikkahub.data.examdocs.ExamDocsSite
import me.rerere.rikkahub.data.examdocs.ExamDocsUiSettings
import me.rerere.rikkahub.data.examdocs.builtInDocsSites
import me.rerere.rikkahub.data.examdocs.examDocsPageUrl
import me.rerere.rikkahub.data.examdocs.prepareExamDocsDocument
import me.rerere.rikkahub.data.examdocs.resolveExamDocsDestination
import me.rerere.rikkahub.data.examdocs.resolveExamDocsUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

@Immutable
internal data class ExamDocsUiState(
    val sites: List<ExamDocsSite> = builtInDocsSites,
    val activeSite: ExamDocsSite = builtInDocsSites.first(),
    val sitesReady: Boolean = false,
    val uiSettings: ExamDocsUiSettings = ExamDocsUiSettings(),
    val isLoadingTree: Boolean = true,
    val treeError: String? = null,
    val modules: List<ExamDocNode.Folder> = emptyList(),
    val selectedModuleIndex: Int = 0,
    val currentPage: ExamDocNode.Page? = null,
    val currentBreadcrumb: List<String> = emptyList(),
    val isLoadingContent: Boolean = false,
    val contentError: String? = null,
    val document: ExamDocsDocument? = null,
    val documentRevision: String? = null,
    val readingPosition: DocsReadingPosition? = null,
    val pendingAnchor: String? = null,
    val prevPage: ExamDocNode.Page? = null,
    val nextPage: ExamDocNode.Page? = null,
    val searchQuery: String = "",
    val searchResults: List<ExamDocFlatEntry> = emptyList(),
    val bookmarks: List<ExamDocQuickEntry> = emptyList(),
    val recentReads: List<ExamDocQuickEntry> = emptyList(),
) {
    val currentPageUrl: String?
        get() = currentPage?.let { examDocsPageUrl(activeSite, it.url) }

    val isCurrentPageBookmarked: Boolean
        get() = bookmarks.any { it.url == currentPageUrl }
}

class ExamDocsVM(
    private val initialUrl: String?,
    private val repository: ExamDocsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ExamDocsUiState())
    internal val uiState = _uiState.asStateFlow()

    private var directory: ExamDocsDirectory? = null
    private var directoryJob: Job? = null
    private var documentJob: Job? = null
    private var searchJob: Job? = null
    private var prefetchJob: Job? = null
    private var hasResumed = false
    private var readerVisible = true

    init {
        viewModelScope.launch {
            val (settings, uiSettings) = withContext(Dispatchers.IO) {
                repository.siteSettingsFlow.value to repository.uiSettingsFlow.value
            }
            val target = initialUrl?.let {
                resolveExamDocsDestination(settings.sites, resolveExamDocsUrl(settings.active.baseUrl, "/docs", it))
            }
            val active = target?.first ?: settings.active
            repository.switchSite(active)
            _uiState.value = ExamDocsUiState(
                sites = settings.sites,
                activeSite = active,
                sitesReady = true,
                uiSettings = uiSettings,
            )
            loadTree(target = target?.second)

            launch {
                repository.uiSettingsFlow.collectLatest { updatedUi ->
                    _uiState.update { it.copy(uiSettings = updatedUi) }
                }
            }
            launch {
                repository.siteSettingsFlow.collectLatest { updatedSites ->
                    applySiteSettings(updatedSites.sites, updatedSites.active)
                }
            }
            launch {
                repository.observeBookmarks().collectLatest { bookmarks ->
                    _uiState.update { it.copy(bookmarks = bookmarks) }
                }
            }
            launch {
                repository.observeRecentReads().collectLatest { recentReads ->
                    _uiState.update { it.copy(recentReads = recentReads) }
                }
            }
        }
    }

    fun reload() {
        val current = _uiState.value.currentPage
        val target = current?.let { ExamDocsLink(it.url, _uiState.value.pendingAnchor) }
        loadTree(refresh = true, target = target, title = current?.name)
    }

    private fun loadTree(refresh: Boolean = false, target: ExamDocsLink? = null, title: String? = null) {
        val site = _uiState.value.activeSite
        directoryJob?.cancel()
        documentJob?.cancel()
        prefetchJob?.cancel()
        directoryJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingTree = true, treeError = null, isLoadingContent = false) }
            val versions = repository.checkVersions(site, force = refresh)
            try {
                val index = repository.fetchSourceTree(site, versions, refresh)
                val preferred = target?.path ?: withContext(Dispatchers.IO) { repository.getLastPageUrl(site) }
                directory = index
                val entry = preferred?.let(index.pageIndexes::get)?.let(index.entries::get)
                val page = entry?.page ?: target?.let { ExamDocNode.Page(title ?: documentTitle(it.path), it.path) }
                    ?: index.entries.firstOrNull()?.page
                _uiState.update {
                    it.copy(isLoadingTree = false, modules = index.modules)
                }
                updateSearchQuery(_uiState.value.searchQuery)
                if (page != null) {
                    openPage(page, refresh, target?.fragment, versions)
                } else {
                    _uiState.update { it.copy(currentPage = null, document = null, documentRevision = null, readingPosition = null) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(isLoadingTree = false, treeError = error.message ?: "无法加载文档目录") }
                if (target != null) {
                    openPage(ExamDocNode.Page(title ?: documentTitle(target.path), target.path), refresh, target.fragment, versions)
                }
            }
        }
    }

    fun switchSite(site: ExamDocsSite) {
        applySiteSettings(repository.siteSettingsFlow.value.sites, site)
        repository.switchSite(site)
    }

    fun saveSite(original: ExamDocsSite?, name: String, rawUrl: String): String? =
        repository.saveSite(original, name, rawUrl)

    fun removeSite(site: ExamDocsSite) {
        repository.removeSite(site)
    }

    fun restoreDefaultSites() {
        repository.restoreDefaultSites()
    }

    private fun applySiteSettings(
        sites: List<ExamDocsSite>,
        active: ExamDocsSite,
        target: ExamDocsLink? = null,
        title: String? = null,
    ) {
        val state = _uiState.value
        if (state.activeSite.baseUrl == active.baseUrl) {
            _uiState.update { it.copy(sites = sites, activeSite = active) }
            if (target != null) {
                if (state.isLoadingTree) {
                    loadTree(target = target, title = title)
                } else {
                    val entry = directory?.let { index -> index.pageIndexes[target.path]?.let(index.entries::get) }
                    openPage(
                        entry?.page ?: ExamDocNode.Page(title ?: documentTitle(target.path), target.path),
                        anchor = target.fragment,
                    )
                }
            }
            return
        }
        searchJob?.cancel()
        directory = null
        _uiState.value = ExamDocsUiState(
            sites = sites,
            activeSite = active,
            sitesReady = true,
            uiSettings = state.uiSettings,
            searchQuery = state.searchQuery,
            bookmarks = state.bookmarks,
            recentReads = state.recentReads,
        )
        loadTree(target = target, title = title)
    }

    fun selectModule(index: Int) {
        _uiState.update { if (index in it.modules.indices) it.copy(selectedModuleIndex = index) else it }
    }

    fun updateSearchQuery(query: String) {
        searchJob?.cancel()
        _uiState.update { it.copy(searchQuery = query, searchResults = emptyList()) }
        val trimmed = query.trim()
        val entries = directory?.entries ?: return
        if (trimmed.isEmpty()) return
        searchJob = viewModelScope.launch {
            val matches = withContext(Dispatchers.Default) {
                entries.asSequence().filter { entry ->
                    entry.page.name.contains(trimmed, ignoreCase = true) ||
                        entry.breadcrumb.any { it.contains(trimmed, ignoreCase = true) } ||
                        documentTitle(entry.page.url).contains(trimmed, ignoreCase = true) ||
                        entry.page.url.contains(trimmed, ignoreCase = true)
                }.take(60).toList()
            }
            _uiState.update { it.copy(searchResults = matches) }
        }
    }

    fun openLink(url: String): Boolean = openDestination(url)

    fun openQuickEntry(entry: ExamDocQuickEntry): Boolean = openDestination(entry.url, entry.title)

    private fun openDestination(url: String, title: String? = null): Boolean {
        val sites = repository.siteSettingsFlow.value.sites
        val (site, target) = resolveExamDocsDestination(sites, url) ?: return false
        applySiteSettings(sites, site, target, title)
        repository.switchSite(site)
        return true
    }

    fun openPage(page: ExamDocNode.Page) = openPage(page, refresh = false)

    private fun openPage(
        page: ExamDocNode.Page,
        refresh: Boolean = false,
        anchor: String? = null,
        checkedVersions: DocsVersionCheck? = null,
        recordRead: Boolean = true,
    ) {
        val state = _uiState.value
        val site = state.activeSite
        val samePage = state.currentPage?.url == page.url && state.document != null
        documentJob?.cancel()
        prefetchJob?.cancel()
        _uiState.update {
            it.copy(
                currentPage = page,
                isLoadingContent = !samePage,
                contentError = null,
                document = it.document.takeIf { samePage },
                documentRevision = it.documentRevision.takeIf { samePage },
                readingPosition = it.readingPosition.takeIf { samePage },
                pendingAnchor = null,
            ).withDirectoryPage(directory, page)
        }

        documentJob = viewModelScope.launch {
            val versions = checkedVersions ?: repository.checkVersions(site, force = refresh)
            val index = if (checkedVersions == null) updateDirectory(site, versions) else directory
            val entry = index?.pageIndexes?.get(page.url)?.let(index.entries::get)
            val resolvedPage = entry?.page ?: page
            try {
                val loaded = repository.fetchDocument(
                    site, page.url, index?.usesAndroidMarkdown == true ||
                        versions.manifest?.androidMarkdownVersion == ANDROID_MARKDOWN_VERSION, versions, refresh,
                )
                val ui = _uiState.value
                val sameRevision = samePage && ui.documentRevision == loaded.revision
                val position = when {
                    sameRevision -> ui.readingPosition
                    anchor != null || !ui.uiSettings.rememberReadingPosition || !loaded.canRestorePosition -> null
                    else -> repository.readingPosition(site, page.url, loaded.revision)
                }
                repository.saveLastPageUrl(site, page.url)
                _uiState.update {
                    it.copy(
                        isLoadingContent = false,
                        document = if (sameRevision) it.document ?: loaded.document else loaded.document,
                        documentRevision = loaded.revision,
                        readingPosition = position,
                        pendingAnchor = anchor,
                    ).withDirectoryPage(index, resolvedPage)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingContent = false, document = null, documentRevision = null, readingPosition = null,
                        contentError = error.message ?: "无法加载文档",
                    )
                }
                return@launch
            }
            if (index != null && entry != null) schedulePrefetch(site, index, entry, versions)
            if (recordRead) saveQuickEntry {
                repository.recordRecentRead(
                    url = examDocsPageUrl(site, page.url),
                    title = resolvedPage.name,
                    breadcrumb = entry?.breadcrumb?.joinToString(" / ").orEmpty(),
                )
            }
        }
    }

    private fun ExamDocsUiState.withDirectoryPage(index: ExamDocsDirectory?, page: ExamDocNode.Page): ExamDocsUiState {
        val pageIndex = index?.pageIndexes?.get(page.url) ?: -1
        val entry = index?.entries?.getOrNull(pageIndex)
        return copy(
            currentPage = page,
            selectedModuleIndex = entry?.moduleIndex ?: selectedModuleIndex,
            currentBreadcrumb = entry?.breadcrumb.orEmpty(),
            prevPage = index?.entries?.getOrNull(pageIndex - 1)?.page,
            nextPage = if (pageIndex >= 0) index?.entries?.getOrNull(pageIndex + 1)?.page else null,
        )
    }

    private suspend fun updateDirectory(site: ExamDocsSite, versions: DocsVersionCheck): ExamDocsDirectory? {
        return try {
            val updated = repository.fetchSourceTree(site, versions)
            if (directory !== updated) {
                directory = updated
                _uiState.update { it.copy(modules = updated.modules, treeError = null) }
                updateSearchQuery(_uiState.value.searchQuery)
            } else if (_uiState.value.treeError != null) {
                _uiState.update { it.copy(treeError = null) }
            }
            updated
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _uiState.update { it.copy(treeError = error.message ?: "无法加载文档目录") }
            directory
        }
    }

    private fun schedulePrefetch(
        site: ExamDocsSite,
        index: ExamDocsDirectory,
        entry: ExamDocFlatEntry,
        versions: DocsVersionCheck,
    ) {
        if (!readerVisible || !index.usesAndroidMarkdown || versions.manifest == null || !versions.online) return
        val pageIndex = index.pageIndexes.getValue(entry.page.url)
        val recent = _uiState.value.recentReads
        val repeated = recent.any { it.url == examDocsPageUrl(site, entry.page.url) }
        val candidates = listOfNotNull(index.entries.getOrNull(pageIndex + 1), index.entries.getOrNull(pageIndex - 1))
        val sameFolder = if (repeated) {
            // Reopening a recent document makes its folder a stronger signal than a cross-folder neighbor.
            (1..maxOf(pageIndex, index.entries.lastIndex - pageIndex)).asSequence()
                .flatMap { distance -> sequenceOf(pageIndex + distance, pageIndex - distance) }
                .mapNotNull(index.entries::getOrNull)
                .firstOrNull { it !in candidates && it.moduleIndex == entry.moduleIndex && it.breadcrumb == entry.breadcrumb }
        } else null
        prefetchJob = viewModelScope.launch {
            delay(850)
            (candidates + listOfNotNull(sameFolder)).forEach { candidate ->
                repository.prefetchDocument(site, candidate.page.url, versions)
            }
        }
    }

    internal fun onReaderResumed() {
        readerVisible = true
        if (hasResumed && directoryJob?.isActive != true && documentJob?.isActive != true) {
            val state = _uiState.value
            val page = state.currentPage
            if (page != null) {
                openPage(page, anchor = state.pendingAnchor, recordRead = false)
            } else if (state.sitesReady) {
                loadTree()
            }
        }
        hasResumed = true
    }

    internal fun onReaderPaused() {
        readerVisible = false
        prefetchJob?.cancel()
    }

    internal fun saveReadingPosition(position: DocsReadingPosition) {
        repository.saveReadingPosition(position)
        _uiState.update {
            if (it.activeSite.baseUrl == position.site && it.currentPage?.url == position.path &&
                it.documentRevision == position.revision && it.uiSettings.rememberReadingPosition
            ) it.copy(readingPosition = position) else it
        }
    }

    fun toggleCurrentPageBookmark() {
        val state = _uiState.value
        val url = state.currentPageUrl ?: return
        val page = state.currentPage ?: return
        if (state.document == null) return
        viewModelScope.launch {
            saveQuickEntry { repository.toggleBookmark(url, page.name, state.currentBreadcrumb.joinToString(" / ")) }
        }
    }

    private suspend fun saveQuickEntry(save: suspend () -> Unit) {
        try {
            save()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("ExamDocsVM", "Could not save document quick entry", error)
        }
    }

    fun consumeAnchor(anchor: String) {
        _uiState.update { if (it.pendingAnchor == anchor) it.copy(pendingAnchor = null) else it }
    }

    fun openKnowledgeCardDemoPage() {
        documentJob?.cancel()
        val demoPath = "/docs/knowledge-card-demo"
        val sourceUrl = examDocsPageUrl(_uiState.value.activeSite, demoPath)
        val demoDoc = prepareExamDocsDocument(KNOWLEDGE_CARD_DEMO_MARKDOWN, sourceUrl, legacy = false)
        _uiState.update {
            it.copy(
                currentPage = ExamDocNode.Page("知识点卡片示例", demoPath),
                currentBreadcrumb = listOf("本地示例", "知识点卡片"),
                isLoadingContent = false,
                contentError = null,
                document = demoDoc,
                documentRevision = "demo-knowledge-card-v1",
                readingPosition = null,
                pendingAnchor = null,
                prevPage = null,
                nextPage = null,
            )
        }
    }

    private fun documentTitle(path: String): String =
        ("https://docs.invalid$path").toHttpUrl().pathSegments.last().ifBlank { "文档" }
}

private val KNOWLEDGE_CARD_DEMO_MARKDOWN = """
# 知识点卡片示例

主界面仅展示标题、标签与概括性内容；点击卡片进入**一级弹窗**（知识目录），点击目录项进入**二级弹窗**（详细解析与要点）。

:::knowledgecards
~~~json
[
  {
    "title": "TCP 三次握手与连接管理",
    "tag": "高频",
    "summary": "通过三次报文交互确认双方收发能力并同步初始序列号 ISN，防止历史失效连接造成资源浪费。",
    "items": [
      {
        "title": "第一次握手（Client → Server）",
        "tag": "SYN",
        "summary": "客户端发送 SYN=1, seq=x，进入 SYN_SENT 状态。",
        "content": "客户端主动发起连接请求，随机生成初始序列号 x。SYN 标志位虽不携带应用层数据，但会消耗 1 个序列号。",
        "notes": [
          "此时不能携带应用层数据",
          "客户端状态：CLOSED → SYN_SENT"
        ]
      },
      {
        "title": "第二次握手（Server → Client）",
        "tag": "SYN+ACK",
        "summary": "服务端回复 SYN=1, ACK=1, seq=y, ack=x+1，进入 SYN_RCVD。",
        "content": "服务端收到 SYN 后，为连接分配半连接队列资源，确认客户端序列号（ack=x+1），并发送自己的初始序列号 y。",
        "notes": [
          "SYN Flood 攻击利用半连接队列耗尽服务端资源",
          "可使用 SYN Cookie 防御半连接队列溢出"
        ]
      },
      {
        "title": "第三次握手（Client → Server）",
        "tag": "ACK",
        "summary": "客户端回复 ACK=1, seq=x+1, ack=y+1，双方进入 ESTABLISHED。",
        "content": "客户端确认服务端序列号后连接正式建立。第三次握手可以顺带携带应用层数据。",
        "notes": [
          "若第三次握手丢失，服务端会超时重传 SYN+ACK",
          "为什么不能两次握手：防止滞留的历史 SYN 误建连接"
        ]
      }
    ]
  },
  {
    "title": "UDP 协议特点与适用场景",
    "tag": "对比",
    "summary": "无连接、首部仅 8 字节、无拥塞控制且面向报文，适合实时音视频、DNS 查询与 QUIC。",
    "items": [
      {
        "title": "8 字节固定首部",
        "tag": "结构",
        "summary": "仅包含源端口、目的端口、长度、校验和（各 2B）。",
        "content": "相比 TCP 至少 20 字节的首部，UDP 首部开销极小，转发延迟低。",
        "notes": [
          "源端口在无需回复时可置 0",
          "校验和计算覆盖伪首部"
        ]
      },
      {
        "title": "典型应用场景",
        "tag": "应用",
        "summary": "DNS、DHCP、实时音视频通话、HTTP/3 (QUIC)。",
        "content": "对实时性要求高、能容忍少量丢包，或由应用层自行实现可靠性的场景通常选用 UDP。"
      }
    ]
  },
  {
    "title": "HTTP/1.1 vs HTTP/2 vs HTTP/3",
    "tag": "核心",
    "summary": "从持久连接与队头阻塞，演进到二进制分帧多路复用，再到基于 QUIC 消除传输层队头阻塞。",
    "items": [
      {
        "title": "HTTP/2 多路复用与 HPACK",
        "tag": "H2",
        "summary": "同一 TCP 连接上并行交错发送多个 Stream 的二进制帧。",
        "content": "解决了 HTTP/1.1 的应用层队头阻塞，并通过静态表、动态表与 Huffman 编码压缩 Header。",
        "notes": [
          "仍受限于 TCP 层的队头阻塞（单包丢失阻塞整条连接）"
        ]
      },
      {
        "title": "HTTP/3 与 QUIC 协议",
        "tag": "H3",
        "summary": "基于 UDP + QUIC，实现 0-RTT 建连与独立流控。",
        "content": "单个流丢包不影响其他流，且支持基于 Connection ID 的连接迁移（切换 Wi-Fi/5G 不断连）。"
      }
    ]
  },
  {
    "title": "红黑树性质与平衡维护",
    "tag": "必背",
    "summary": "通过红黑着色规则保证最长路径不超过最短路径 2 倍，查找、插入、删除均为 O(log n)。",
    "items": [
      {
        "title": "五大核心性质",
        "tag": "口诀",
        "summary": "左根右、根叶黑、不红红、黑路同。",
        "content": "根节点与外部 NULL 叶子节点均为黑色；不存在两个相邻红节点；任意节点到后代 NULL 叶子的路径黑高相同。",
        "notes": [
          "新插入节点默认着红色，尽量避免破坏黑高规则"
        ]
      },
      {
        "title": "插入旋转与变色",
        "tag": "调整",
        "summary": "依据叔父节点颜色决定变色上滤或旋转调整。",
        "content": "叔父为红时：父叔变黑、祖父变红并继续向上检查；叔父为黑时：按 LL/RR/LR/RL 旋转后变色。"
      },
      {
        "title": "常见工程应用",
        "tag": "应用",
        "summary": "Java TreeMap / HashMap、C++ std::map、Linux epoll。",
        "content": "相比 AVL 树，红黑树插入/删除最多只需 2~3 次旋转，综合写多读多场景性能更均衡。"
      }
    ]
  },
  {
    "title": "虚拟内存与页面置换算法",
    "tag": "高频",
    "summary": "基于局部性原理按需调页，使逻辑地址空间远大于物理内存，常见 OPT、FIFO、LRU 与 Clock 算法。",
    "items": [
      {
        "title": "OPT 与 FIFO 算法",
        "tag": "基础",
        "summary": "OPT 为理论最优基准；FIFO 可能触发 Belady 异常。",
        "content": "Belady 异常指分配的物理块数量增加时，FIFO 缺页率反而上升的现象。"
      },
      {
        "title": "LRU 与 Clock（NRU）",
        "tag": "常用",
        "summary": "LRU 性能接近 OPT 且无 Belady 异常，Clock 用访问位近似 LRU。",
        "content": "LRU 需要硬件记录页面最近使用时间，开销较高；工程上常用改进型 Clock 算法折中。"
      }
    ]
  }
]
~~~
:::
""".trimIndent()

