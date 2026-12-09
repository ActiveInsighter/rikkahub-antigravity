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
# 知识点卡片组件示例

本页用于本地预览 **知识点卡片（`:::knowledgecards`）**：主界面展示概括性内容、支持多级目录筛选与概览/自测切换；点击任意卡片可展开详情面板与多级知识脉络菜单。

:::knowledgecards
~~~json
[
  {
    "title": "TCP 三次握手与连接管理",
    "subtitle": "可靠传输连接建立",
    "summary": "通过三次报文交互确认双方的发送与接收能力，并同步初始序列号 ISN，防止历史失效连接请求造成服务端资源浪费。",
    "label": "高频考点",
    "category": ["计算机网络", "传输层", "TCP"],
    "tags": ["三次握手", "SYN", "状态机"],
    "keyPoints": [
      "第一次握手：客户端发送 SYN=1, seq=x，进入 SYN_SENT",
      "第二次握手：服务端回复 SYN=1, ACK=1, seq=y, ack=x+1，进入 SYN_RCVD",
      "第三次握手：客户端发送 ACK=1, seq=x+1, ack=y+1，双方进入 ESTABLISHED"
    ],
    "detail": "TCP 是面向连接的可靠传输协议。两次握手无法阻止已失效的 SYN 报文在网络延迟后到达服务端导致误建连接；第三次握手既确认了客户端接收服务端响应的能力，也可顺带携带应用层数据。",
    "mnemonics": "一请求 SYN，二应答 SYN+ACK，三确认 ACK 建连接。",
    "pitfalls": [
      "第三次握手报文丢失时，服务端超时重传 SYN+ACK，而非直接释放连接。",
      "SYN Flood 攻击利用半连接队列（SYN_RCVD）耗尽服务端资源，可用 SYN Cookie 防御。"
    ],
    "children": [
      {
        "title": "1. 三次握手报文流程",
        "summary": "客户端与服务端的状态迁移与标志位变化",
        "tag": "核心",
        "children": [
          {
            "title": "第一次握手（Client → Server）",
            "summary": "SYN=1, seq=x，不可携带应用数据",
            "children": [
              {
                "title": "状态与序号规则",
                "detail": "客户端从 CLOSED 进入 SYN_SENT；SYN 标志位虽不携带数据，但会消耗 1 个序列号。"
              }
            ]
          },
          {
            "title": "第二次握手（Server → Client）",
            "summary": "SYN=1, ACK=1, seq=y, ack=x+1",
            "detail": "服务端分配半连接资源并进入 SYN_RCVD，同时发送自己的初始序列号 y。"
          },
          {
            "title": "第三次握手（Client → Server）",
            "summary": "ACK=1, seq=x+1, ack=y+1（可携带数据）",
            "detail": "客户端进入 ESTABLISHED，服务端收到后也进入 ESTABLISHED。"
          }
        ]
      },
      {
        "title": "2. 为什么不能是两次握手",
        "summary": "避免历史重复连接初始化导致资源泄漏",
        "detail": "若客户端早先发出的 SYN 因网络阻塞滞留，客户端超时重传并完成通信关闭后，旧 SYN 才到达服务端。两次握手下服务端会误认为新连接建立并一直等待数据，造成资源浪费。"
      }
    ]
  },
  {
    "title": "UDP 协议特点与适用场景",
    "subtitle": "无连接不可靠数据报",
    "summary": "无需建立连接、首部仅 8 字节、无拥塞控制且面向报文，适合实时音视频、DNS 查询与广播多播场景。",
    "label": "常考对比",
    "category": ["计算机网络", "传输层", "UDP"],
    "tags": ["无连接", "面向报文", "QUIC"],
    "keyPoints": [
      "首部开销小：固定 8B（源端口、目的端口、长度、校验和）",
      "不保证可靠交付，无流量控制与拥塞控制",
      "支持一对一、一对多、多对多交互通信"
    ],
    "children": [
      {
        "title": "1. 首部结构（8 字节）",
        "summary": "4 个 2 字节字段组成",
        "children": [
          {"title": "源端口 & 目的端口", "summary": "各占 16 位，源端口在无需回复时可全 0"},
          {"title": "长度 & 校验和", "summary": "长度包含首部+数据；校验和覆盖伪首部"}
        ]
      },
      {
        "title": "2. 典型应用",
        "summary": "DNS、DHCP、RTP 实时流媒体、HTTP/3 (QUIC)"
      }
    ]
  },
  {
    "title": "HTTP/1.1 vs HTTP/2 vs HTTP/3",
    "subtitle": "Web 应用层协议演进",
    "summary": "从持久连接与队头阻塞，到多路复用与二进制分帧，再到基于 QUIC 的 0-RTT 与无传输层队头阻塞。",
    "label": "核心",
    "category": ["计算机网络", "应用层", "HTTP"],
    "tags": ["多路复用", "HPACK", "QUIC"],
    "keyPoints": [
      "HTTP/1.1 默认持久连接（Keep-Alive），但存在应用层队头阻塞",
      "HTTP/2 引入二进制帧、多路复用、头部压缩（HPACK）与服务端推送",
      "HTTP/3 基于 UDP+QUIC，消除 TCP 层队头阻塞并原生集成 TLS 1.3"
    ],
    "children": [
      {
        "title": "HTTP/2 核心特性",
        "children": [
          {"title": "二进制分帧与多路复用", "detail": "同一 TCP 连接上并行交错发送多个 Stream 的帧，解决 HTTP 队头阻塞。"},
          {"title": "HPACK 头部压缩", "detail": "静态表 + 动态表 + Huffman 编码减少冗余 Header。"}
        ]
      },
      {
        "title": "HTTP/3 (QUIC) 改进",
        "detail": "单个流丢包不再阻塞同一连接上的其他流；支持连接迁移（切换 Wi-Fi/5G 不断连）。"
      }
    ]
  },
  {
    "title": "红黑树性质与平衡维护",
    "subtitle": "自平衡二叉查找树",
    "summary": "通过红黑着色规则保证从根到叶子的最长路径不超过最短路径的 2 倍，查找、插入、删除时间复杂度均为 O(log n)。",
    "label": "必背",
    "category": ["数据结构", "树与图", "红黑树"],
    "tags": ["平衡树", "左旋右旋", "O(log n)"],
    "keyPoints": [
      "根节点与外部 NULL 叶子节点均为黑色",
      "不允许两个红色节点直接相连（无红红父子）",
      "任意节点到其所有后代 NULL 叶子的路径包含相同数目的黑节点（黑高一致）"
    ],
    "mnemonics": "左根右、根叶黑、不红红、黑路同。",
    "pitfalls": [
      "红黑树新插入节点默认着红色，以尽量不破坏黑高一致规则。",
      "与 AVL 树相比，红黑树插入/删除旋转次数更少（最多 2~3 次），适合写多读多综合场景。"
    ],
    "children": [
      {
        "title": "1. 插入调整（关注叔父节点颜色）",
        "children": [
          {"title": "叔节点为红", "summary": "父、叔变黑，祖父变红，向上继续检查祖父"},
          {"title": "叔节点为黑（LL/RR/LR/RL）", "summary": "先旋转后变色（新根变黑，原祖父变红）"}
        ]
      },
      {
        "title": "2. 工程应用",
        "summary": "Java TreeMap / HashMap 链表转树、C++ std::map、Linux epoll/CFS 调度"
      }
    ]
  },
  {
    "title": "拓扑排序与 AOV 网",
    "subtitle": "有向无环图 (DAG) 线性序列",
    "summary": "将有向无环图中所有顶点排成线性序列，使得对任意有向边 <u, v>，u 均出现在 v 之前；可用于判环。",
    "label": "常考",
    "category": ["数据结构", "树与图", "图算法"],
    "tags": ["DAG", "Kahn算法", "判环"],
    "keyPoints": [
      "Kahn 算法：不断选择入度为 0 的顶点输出并删去其出边",
      "若最终输出顶点数小于总顶点数，则图中必存在环",
      "拓扑序列不一定唯一；邻接表实现时间复杂度为 O(V + E)"
    ],
    "children": [
      {
        "title": "Kahn 算法步骤",
        "children": [
          {"title": "1. 统计入度", "detail": "遍历邻接表计算每个顶点的 inDegree"},
          {"title": "2. 入队与出队", "detail": "将所有 inDegree == 0 的点入队，依次弹出并使邻接点入度减 1"}
        ]
      }
    ]
  },
  {
    "title": "虚拟内存与页面置换算法",
    "subtitle": "请求分页存储管理",
    "summary": "基于局部性原理，只将当前所需页面调入内存，通过缺页中断按需调页，使逻辑地址空间可远大于物理内存。",
    "label": "高频考点",
    "category": ["操作系统", "内存管理", "虚拟内存"],
    "tags": ["缺页中断", "LRU", "Belady异常"],
    "keyPoints": [
      "OPT（最佳置换）：理论最优但无法预知未来，仅作衡量基准",
      "FIFO 可能出现 Belady 异常（分配物理块增多反而缺页率上升）",
      "LRU（最近最久未使用）性能接近 OPT，无 Belady 异常，需硬件支持"
    ],
    "children": [
      {
        "title": "常见置换算法对比",
        "children": [
          {"title": "OPT & FIFO", "summary": "OPT 淘汰未来最久不用页；FIFO 淘汰最先进入页"},
          {"title": "LRU & Clock", "summary": "Clock（NRU）用访问位近似 LRU，工程开销更低"}
        ]
      }
    ]
  },
  {
    "title": "死锁条件与银行家算法",
    "subtitle": "并发资源分配",
    "summary": "多进程因竞争不可剥夺资源导致永久互相等待；产生死锁必须同时满足四个必要条件，破坏其一即可预防。",
    "label": "核心",
    "category": ["操作系统", "并发控制", "死锁"],
    "tags": ["四个必要条件", "安全序列"],
    "keyPoints": [
      "四个必要条件：互斥、占有并等待、不可剥夺、循环等待",
      "安全状态一定不会死锁；不安全状态不一定立刻死锁，但有死锁风险",
      "银行家算法在分配前试探性检查是否存在安全序列"
    ],
    "mnemonics": "互斥不剥夺，请求与保持，循环等待链。",
    "children": [
      {
        "title": "死锁处理策略",
        "children": [
          {"title": "死锁预防", "summary": "破坏四个必要条件之一（如资源有序分配破坏循环等待）"},
          {"title": "死锁避免", "summary": "银行家算法动态检测安全序列"},
          {"title": "死锁检测与解除", "summary": "资源分配图化简、剥夺资源或撤销进程"}
        ]
      }
    ]
  }
]
~~~
:::
""".trimIndent()

