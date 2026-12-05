package me.rerere.rikkahub.ui.pages.examdocs

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
data class ExamDocsUiState(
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
    val uiState = _uiState.asStateFlow()

    private var directory: ExamDocsDirectory? = null
    private var directoryJob: Job? = null
    private var documentJob: Job? = null
    private var searchJob: Job? = null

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
        directoryJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingTree = true, treeError = null, isLoadingContent = false, document = null) }
            try {
                val index = repository.fetchSourceTree(site, refresh)
                val preferred = target?.path ?: withContext(Dispatchers.IO) { repository.getLastPageUrl(site) }
                directory = index
                val entry = preferred?.let(index.pageIndexes::get)?.let(index.entries::get)
                val page = entry?.page ?: target?.let { ExamDocNode.Page(title ?: documentTitle(it.path), it.path) }
                    ?: index.entries.firstOrNull()?.page
                _uiState.update {
                    it.copy(isLoadingTree = false, modules = index.modules)
                }
                updateSearchQuery(_uiState.value.searchQuery)
                if (page != null) openPage(page, refresh, target?.fragment)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(isLoadingTree = false, treeError = error.message ?: "无法加载文档目录") }
                if (target != null) {
                    openPage(ExamDocNode.Page(title ?: documentTitle(target.path), target.path), refresh, target.fragment)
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

    private fun openPage(page: ExamDocNode.Page, refresh: Boolean = false, anchor: String? = null) {
        val state = _uiState.value
        if (!refresh && state.currentPage?.url == page.url && state.document != null) {
            _uiState.update { it.copy(pendingAnchor = anchor) }
            return
        }

        documentJob?.cancel()
        val index = directory
        val pageIndex = index?.pageIndexes?.get(page.url) ?: -1
        val entry = index?.entries?.getOrNull(pageIndex)
        _uiState.update {
            it.copy(
                currentPage = page,
                selectedModuleIndex = entry?.moduleIndex ?: it.selectedModuleIndex,
                currentBreadcrumb = entry?.breadcrumb.orEmpty(),
                prevPage = index?.entries?.getOrNull(pageIndex - 1)?.page,
                nextPage = if (pageIndex >= 0) index?.entries?.getOrNull(pageIndex + 1)?.page else null,
                isLoadingContent = true,
                contentError = null,
                document = null,
                pendingAnchor = anchor,
            )
        }

        documentJob = viewModelScope.launch {
            try {
                val document = repository.fetchDocument(
                    state.activeSite, page.url, index?.usesAndroidMarkdown == true, refresh,
                )
                repository.saveLastPageUrl(state.activeSite, page.url)
                _uiState.update { it.copy(isLoadingContent = false, document = document) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(isLoadingContent = false, contentError = error.message ?: "无法加载文档") }
                return@launch
            }
            saveQuickEntry {
                repository.recordRecentRead(
                    url = examDocsPageUrl(state.activeSite, page.url),
                    title = page.name,
                    breadcrumb = entry?.breadcrumb?.joinToString(" / ").orEmpty(),
                )
            }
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
