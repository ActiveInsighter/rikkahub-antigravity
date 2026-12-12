package me.rerere.rikkahub.ui.pages.pocketbase

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.rikkahub.data.pocketbase.PbCollection
import me.rerere.rikkahub.data.pocketbase.PbRecordsPage
import me.rerere.rikkahub.data.pocketbase.PocketBaseClient
import me.rerere.rikkahub.data.pocketbase.PocketBaseSettingsStore

enum class CollectionDetailTab(val label: String) {
    RECORDS("记录"),
    SCHEMA("字段结构"),
    RULES("规则与索引"),
}

data class PocketBaseCollectionUiState(
    val collectionName: String,
    val collection: PbCollection? = null,
    val recordsPage: PbRecordsPage? = null,
    val selectedTab: CollectionDetailTab = CollectionDetailTab.RECORDS,
    val sort: String = "-created",
    val filterQuery: String = "",
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val actionMessage: String? = null,
    val realtimeActive: Boolean = false,
    val lastRealtimeAction: String? = null,
)

class PocketBaseCollectionVM(
    private val collectionName: String,
    private val client: PocketBaseClient,
    private val settingsStore: PocketBaseSettingsStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PocketBaseCollectionUiState(
            collectionName = collectionName,
            realtimeActive = settingsStore.realtimeEnabled.value,
        ),
    )
    val uiState: StateFlow<PocketBaseCollectionUiState> = _uiState.asStateFlow()

    private var queryJob: Job? = null
    private var appliedFilter: String? = null
    private var realtimeJob: Job? = null

    init {
        loadInitial()
        if (settingsStore.realtimeEnabled.value) {
            startRealtime()
        }
    }

    fun selectTab(tab: CollectionDetailTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun setSort(sort: String) {
        _uiState.update { it.copy(sort = sort) }
        loadRecords(page = 1)
    }

    fun setFilterQuery(filter: String) {
        _uiState.update { it.copy(filterQuery = filter) }
    }

    fun applyFilter() {
        appliedFilter = _uiState.value.filterQuery.trim().ifEmpty { null }
        loadRecords(page = 1)
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, actionMessage = null) }
    }

    fun loadInitial() {
        val session = settingsStore.activeSession.value ?: return
        queryJob?.cancel()
        queryJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val collection = client.getCollection(session, collectionName)
                _uiState.update { state ->
                    val hasCreated = collection.fields.any { it.name == "created" }
                    state.copy(
                        collection = collection,
                        sort = if (!hasCreated && state.sort == "-created") "" else state.sort,
                    )
                }
                queryRecords(1)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "加载失败") }
            }
        }
    }

    fun loadRecords(page: Int = _uiState.value.recordsPage?.page ?: 1) {
        queryJob?.cancel()
        queryJob = viewModelScope.launch { queryRecords(page) }
    }

    private suspend fun queryRecords(page: Int, background: Boolean = false) {
        val session = settingsStore.activeSession.value ?: return
        if (!background) _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        try {
            val sort = _uiState.value.sort.ifBlank { null }
            val result = client.listRecords(session, collectionName, page, 30, sort, appliedFilter)
            if (result.page > result.totalPages && result.page > 1) {
                queryRecords(result.totalPages.coerceAtLeast(1), background)
                return
            }
            _uiState.update { it.copy(isLoading = false, recordsPage = result) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (err: Exception) {
            _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "查询记录失败") }
        }
    }

    fun createRecord(data: JsonObject, onSuccess: () -> Unit) {
        val session = settingsStore.activeSession.value ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching {
                client.createRecord(session, collectionName, data)
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, actionMessage = "记录已创建") }
                loadRecords(page = 1)
                onSuccess()
            }.onFailure { err ->
                _uiState.update { it.copy(isSaving = false, errorMessage = err.message ?: "创建失败") }
            }
        }
    }

    fun updateRecord(recordId: String, data: JsonObject, onSuccess: () -> Unit) {
        val session = settingsStore.activeSession.value ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching {
                client.updateRecord(session, collectionName, recordId, data)
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, actionMessage = "记录已更新") }
                loadRecords()
                onSuccess()
            }.onFailure { err ->
                _uiState.update { it.copy(isSaving = false, errorMessage = err.message ?: "更新失败") }
            }
        }
    }

    fun deleteRecord(recordId: String, onSuccess: () -> Unit) {
        val session = settingsStore.activeSession.value ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching {
                client.deleteRecord(session, collectionName, recordId)
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, actionMessage = "记录已删除") }
                loadRecords()
                onSuccess()
            }.onFailure { err ->
                _uiState.update { it.copy(isSaving = false, errorMessage = err.message ?: "删除失败") }
            }
        }
    }

    fun toggleRealtime() {
        val next = !_uiState.value.realtimeActive
        _uiState.update { it.copy(realtimeActive = next) }
        if (next) {
            startRealtime()
        } else {
            realtimeJob?.cancel()
            realtimeJob = null
        }
    }

    private fun startRealtime() {
        realtimeJob?.cancel()
        val session = settingsStore.activeSession.value ?: return
        realtimeJob = viewModelScope.launch {
            // Let PocketBase reapply filters and sorting after a burst of changes.
            client.observeCollection(session, collectionName).conflate().collect { event ->
                val id = event.record["id"]?.jsonPrimitive?.contentOrNull ?: return@collect
                _uiState.update { it.copy(lastRealtimeAction = "${event.action} · $id") }
                delay(400)
                queryJob?.join()
                if (queryJob?.isActive != true) {
                    val page = _uiState.value.recordsPage?.page ?: 1
                    queryJob = launch { queryRecords(page, background = true) }
                    queryJob?.join()
                }
            }
        }
    }
}
