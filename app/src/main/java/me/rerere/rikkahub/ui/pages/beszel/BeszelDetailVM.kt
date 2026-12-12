package me.rerere.rikkahub.ui.pages.beszel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.beszel.BeszelChartRange
import me.rerere.rikkahub.data.beszel.BeszelClient
import me.rerere.rikkahub.data.beszel.BeszelContainer
import me.rerere.rikkahub.data.beszel.BeszelSettingsStore
import me.rerere.rikkahub.data.beszel.BeszelSmartDevice
import me.rerere.rikkahub.data.beszel.BeszelStatsPoint
import me.rerere.rikkahub.data.beszel.BeszelSystem
import me.rerere.rikkahub.data.beszel.BeszelSystemDetails
import me.rerere.rikkahub.data.beszel.BeszelSystemdService

data class BeszelInspectorSheetState(
    val title: String,
    val subtitle: String,
    val isLoading: Boolean = true,
    val content: String = "",
    val error: String? = null,
)

data class BeszelDetailUiState(
    val systemId: String,
    val system: BeszelSystem? = null,
    val details: BeszelSystemDetails? = null,
    val range: BeszelChartRange = BeszelChartRange.HOUR,
    val stats: List<BeszelStatsPoint> = emptyList(),
    val livePoint: BeszelStatsPoint? = null,
    val containers: List<BeszelContainer> = emptyList(),
    val services: List<BeszelSystemdService> = emptyList(),
    val smartDevices: List<BeszelSmartDevice> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isRefreshingSmart: Boolean = false,
    val error: String? = null,
    val chartError: String? = null,
    val loadingChart: Boolean = false,
    val containerSearch: String = "",
    val inspectorSheet: BeszelInspectorSheetState? = null,
) {
    val latestPoint: BeszelStatsPoint? get() = livePoint ?: stats.lastOrNull()
}

class BeszelDetailVM(
    private val systemId: String,
    private val client: BeszelClient,
    private val settingsStore: BeszelSettingsStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BeszelDetailUiState(systemId = systemId))
    val uiState: StateFlow<BeszelDetailUiState> = _uiState.asStateFlow()

    private var chartJob: Job? = null
    private var metadataJob: Job? = null
    private var inspectorJob: Job? = null

    init {
        loadAll(initial = true)
    }

    fun selectRange(range: BeszelChartRange) {
        if (_uiState.value.range == range) return
        loadChart(range)
    }

    fun refresh() {
        loadAll(initial = false)
    }

    fun setContainerSearch(query: String) {
        _uiState.update { it.copy(containerSearch = query) }
    }

    fun openContainerLogs(container: BeszelContainer) {
        val session = settingsStore.session.value ?: return
        _uiState.update {
            it.copy(
                inspectorSheet = BeszelInspectorSheetState(
                    title = "${container.name} · 日志",
                    subtitle = container.image,
                    isLoading = true,
                ),
            )
        }
        inspectorJob?.cancel()
        inspectorJob = viewModelScope.launch {
            runCatching {
                client.fetchContainerLogs(session, systemId, container.id)
            }.onSuccess { logs ->
                _uiState.update { state ->
                    state.copy(
                        inspectorSheet = state.inspectorSheet?.copy(
                            isLoading = false,
                            content = logs.ifBlank { "暂无日志输出" },
                        ),
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update { state ->
                    state.copy(
                        inspectorSheet = state.inspectorSheet?.copy(
                            isLoading = false,
                            error = err.message ?: "获取日志失败",
                        ),
                    )
                }
            }
        }
    }

    fun openContainerInfo(container: BeszelContainer) {
        val session = settingsStore.session.value ?: return
        _uiState.update {
            it.copy(
                inspectorSheet = BeszelInspectorSheetState(
                    title = "${container.name} · 详情",
                    subtitle = container.image,
                    isLoading = true,
                ),
            )
        }
        inspectorJob?.cancel()
        inspectorJob = viewModelScope.launch {
            runCatching {
                client.fetchContainerInfo(session, systemId, container.id)
            }.onSuccess { info ->
                _uiState.update { state ->
                    state.copy(
                        inspectorSheet = state.inspectorSheet?.copy(
                            isLoading = false,
                            content = info.ifBlank { "暂无详细信息" },
                        ),
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update { state ->
                    state.copy(
                        inspectorSheet = state.inspectorSheet?.copy(
                            isLoading = false,
                            error = err.message ?: "获取容器详情失败",
                        ),
                    )
                }
            }
        }
    }

    fun openServiceLogs(service: BeszelSystemdService) {
        val session = settingsStore.session.value ?: return
        _uiState.update {
            it.copy(
                inspectorSheet = BeszelInspectorSheetState(
                    title = "${service.name} · 日志",
                    subtitle = "${service.stateName} (${service.subName})",
                    isLoading = true,
                ),
            )
        }
        inspectorJob?.cancel()
        inspectorJob = viewModelScope.launch {
            runCatching {
                client.fetchServiceLogs(session, systemId, service.name)
            }.onSuccess { logs ->
                _uiState.update { state ->
                    state.copy(
                        inspectorSheet = state.inspectorSheet?.copy(
                            isLoading = false,
                            content = logs.ifBlank { "暂无日志输出" },
                        ),
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update { state ->
                    state.copy(
                        inspectorSheet = state.inspectorSheet?.copy(
                            isLoading = false,
                            error = err.message ?: "获取服务日志失败",
                        ),
                    )
                }
            }
        }
    }

    fun closeInspectorSheet() {
        inspectorJob?.cancel()
        _uiState.update { it.copy(inspectorSheet = null) }
    }

    fun refreshSmartDevices() {
        val session = settingsStore.session.value ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingSmart = true) }
            runCatching {
                client.refreshSmart(session, systemId)
                client.fetchSmartDevices(session, systemId)
            }.onSuccess { devices ->
                _uiState.update {
                    it.copy(smartDevices = devices, isRefreshingSmart = false)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isRefreshingSmart = false, error = err.message ?: "SMART 刷新失败") }
            }
        }
    }

    private fun loadAll(initial: Boolean) {
        val session = settingsStore.session.value
        if (session == null) {
            _uiState.update { it.copy(isLoading = false, error = "请重新登录 Beszel") }
            return
        }
        loadChart(_uiState.value.range)
        if (metadataJob?.isActive == true) return
        metadataJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = initial, isRefreshing = !initial, error = null) }
            val system = async { runCatching { client.fetchSystem(session, systemId) } }
            val containers = async { runCatching { client.fetchContainers(session, systemId) } }
            val services = async { runCatching { client.fetchServices(session, systemId) } }
            val smart = async { runCatching { client.fetchSmartDevices(session, systemId) } }
            val host = system.await()
            _uiState.update {
                it.copy(
                    system = host.getOrDefault(it.system),
                    isLoading = false,
                    error = host.exceptionOrNull()?.message,
                )
            }
            val details = host.getOrNull()?.let { client.fetchSystemDetails(session, it) }
            val docker = containers.await()
            val units = services.await()
            val devices = smart.await()
            val missing = listOfNotNull(
                "容器".takeIf { docker.isFailure },
                "服务".takeIf { units.isFailure },
                "SMART".takeIf { devices.isFailure },
            )
            _uiState.update {
                it.copy(
                    details = details ?: it.details,
                    containers = docker.getOrDefault(it.containers),
                    services = units.getOrDefault(it.services),
                    smartDevices = devices.getOrDefault(it.smartDevices),
                    isRefreshing = false,
                    error = it.error ?: missing.takeIf { list -> list.isNotEmpty() }?.joinToString("、", postfix = "未能更新"),
                )
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun loadChart(range: BeszelChartRange) {
        val session = settingsStore.session.value ?: return
        chartJob?.cancel()
        _uiState.update {
            it.copy(
                range = range,
                stats = if (it.range == range && range != BeszelChartRange.LIVE) it.stats else emptyList(),
                livePoint = null,
                loadingChart = true,
                chartError = null,
            )
        }
        chartJob = viewModelScope.launch {
            try {
                if (range == BeszelChartRange.LIVE) {
                    client.observeLiveMetrics(session, systemId).timeout(20.seconds).collect { point ->
                        _uiState.update { state ->
                            val recent = state.stats.dropWhile { it.time.isBefore(point.time.minusSeconds(60)) }
                            state.copy(stats = (recent + point).takeLast(60), livePoint = point, loadingChart = false)
                        }
                    }
                } else {
                    val points = client.fetchStats(session, systemId, range)
                    _uiState.update { it.copy(stats = points, loadingChart = false) }
                }
            } catch (_: TimeoutCancellationException) {
                _uiState.update { it.copy(loadingChart = false, chartError = "20 秒内未收到实时数据") }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                _uiState.update { it.copy(loadingChart = false, chartError = err.message ?: "指标加载失败") }
            }
        }
    }
}
