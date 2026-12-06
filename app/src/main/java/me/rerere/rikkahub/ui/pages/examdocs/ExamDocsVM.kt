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

    private fun documentTitle(path: String): String =
        ("https://docs.invalid$path").toHttpUrl().pathSegments.last().ifBlank { "文档" }
}
