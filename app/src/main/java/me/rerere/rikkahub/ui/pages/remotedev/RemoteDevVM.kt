package me.rerere.rikkahub.ui.pages.remotedev

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.remotedev.RemoteDevArtifactStore
import me.rerere.rikkahub.data.remotedev.RemoteDevEvent
import me.rerere.rikkahub.data.remotedev.RemoteDevMachine
import me.rerere.rikkahub.data.remotedev.RemoteDevNotice
import me.rerere.rikkahub.data.remotedev.RemoteDevRepository
import me.rerere.rikkahub.data.remotedev.RemoteDevSession
import me.rerere.rikkahub.data.remotedev.RemoteDevStreamItem
import me.rerere.rikkahub.data.remotedev.RemoteDevTask
import me.rerere.rikkahub.data.remotedev.RemoteDevVerificationSpec
import me.rerere.rikkahub.data.remotedev.TERMINAL_REMOTE_DEV_STATES
import me.rerere.rikkahub.data.remotedev.mergeRemoteDevEvents
import me.rerere.rikkahub.data.remotedev.parseRemoteDevConfigOptions
import me.rerere.rikkahub.data.remotedev.remoteDevErrorCodeLabel
import me.rerere.rikkahub.data.workflow.WorkflowSession

data class RemoteDevUiState(
    val session: WorkflowSession? = null,
    val workerBaseUrl: String = "",
    val isLoggingIn: Boolean = false,
    val loginError: String? = null,
    val machines: List<RemoteDevMachine> = emptyList(),
    val sessions: List<RemoteDevSession> = emptyList(),
    val selectedSession: RemoteDevSession? = null,
    /** Newest first, matching the server order. */
    val tasks: List<RemoteDevTask> = emptyList(),
    val eventsByTask: Map<String, List<RemoteDevEvent>> = emptyMap(),
    val loadingTaskIds: Set<String> = emptySet(),
    val expandedTaskIds: Set<String> = emptySet(),
    val configSelection: Map<String, String> = emptyMap(),
    val promptDraft: String = "",
    val verificationDraft: String = "",
    val isLoadingMachines: Boolean = false,
    val isLoadingSessions: Boolean = false,
    val isLoadingSession: Boolean = false,
    val isSubmitting: Boolean = false,
    val isCreatingSession: Boolean = false,
    val isRecovering: Boolean = false,
    val actionKeys: Set<String> = emptySet(),
    val streamConnected: Boolean = false,
    val showCreateSheet: Boolean = false,
    val notice: RemoteDevNotice? = null,
)

class RemoteDevVM(
    private val repository: RemoteDevRepository,
    private val artifactStore: RemoteDevArtifactStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RemoteDevUiState())
    val uiState: StateFlow<RemoteDevUiState> = _uiState.asStateFlow()

    private var overviewJob: Job? = null
    private var detailJob: Job? = null
    private var streamJob: Job? = null
    private var streamingTaskId: String? = null
    private var lastLoadedKey: Pair<String?, String?>? = null
    private val eventLoadJobs = mutableMapOf<String, Job>()
    private val taskRefreshJobs = mutableMapOf<String, Job>()

    init {
        viewModelScope.launch {
            combine(repository.session, repository.workerBaseUrl) { session, url -> session to url }
                .distinctUntilChanged()
                .collectLatest { (session, url) ->
                    val previousSessionId = _uiState.value.selectedSession?.id
                    _uiState.update {
                        it.copy(
                            session = session,
                            workerBaseUrl = url,
                            isLoggingIn = false,
                            loginError = if (session == null) it.loginError else null,
                        )
                    }
                    if (session == null || url.isBlank()) {
                        cancelLiveWork()
                        _uiState.update {
                            it.copy(
                                machines = emptyList(),
                                sessions = emptyList(),
                                selectedSession = null,
                                tasks = emptyList(),
                                eventsByTask = emptyMap(),
                                loadingTaskIds = emptySet(),
                                expandedTaskIds = emptySet(),
                                showCreateSheet = false,
                                streamConnected = false,
                                notice = null,
                            )
                        }
                        lastLoadedKey = null
                        return@collectLatest
                    }
                    val key = session.userId to url
                    val preferred = previousSessionId ?: repository.lastSessionId.value
                    refreshOverview(preferredSessionId = preferred, initial = lastLoadedKey != key)
                    lastLoadedKey = key
                }
        }
    }

    fun login(identity: String, password: String, baseUrl: String) {
        if (_uiState.value.isLoggingIn) return
        _uiState.update { it.copy(isLoggingIn = true, loginError = null) }
        viewModelScope.launch {
            repository.login(identity.trim(), password, baseUrl)
                .onSuccess {
                    _uiState.update { it.copy(isLoggingIn = false, loginError = null) }
                }
                .onFailure { error ->
                    if (_uiState.value.session == null) {
                        _uiState.update {
                            it.copy(isLoggingIn = false, loginError = error.message ?: "连接失败")
                        }
                    }
                }
        }
    }

    fun updateWorkerBaseUrl(raw: String): Result<String> = repository.updateWorkerBaseUrl(raw)

    fun logout() {
        cancelLiveWork()
        repository.logout()
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun clearLoginError() {
        _uiState.update { it.copy(loginError = null) }
    }

    fun refresh() {
        if (_uiState.value.selectedSession != null) {
            val id = _uiState.value.selectedSession?.id ?: return
            loadSessionDetail(id)
        } else {
            refreshOverview(preferredSessionId = null, initial = false)
        }
    }

    private fun refreshOverview(preferredSessionId: String? = null, initial: Boolean = false) {
        if (_uiState.value.session == null || _uiState.value.workerBaseUrl.isBlank()) return
        overviewJob?.cancel()
        overviewJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSessions = true, isLoadingMachines = true) }
            val machinesDeferred = async { repository.listMachines() }
            val sessionsDeferred = async { repository.listSessions() }
            val machinesResult = machinesDeferred.await()
            val sessionsResult = sessionsDeferred.await()
            val failure = sessionsResult.exceptionOrNull() ?: machinesResult.exceptionOrNull()
            if (failure != null) {
                postNotice(failure.message ?: "同步远程开发数据失败", error = true)
            }
            val sessions = sessionsResult.getOrNull()
            val currentSelectedId = _uiState.value.selectedSession?.id
            _uiState.update { state ->
                state.copy(
                    machines = machinesResult.getOrNull() ?: state.machines,
                    sessions = sessions ?: state.sessions,
                    isLoadingSessions = false,
                    isLoadingMachines = false,
                )
            }
            if (sessions != null) {
                val targetId = preferredSessionId ?: (if (initial) null else currentSelectedId)
                if (targetId != null) {
                    val existing = sessions.firstOrNull { it.id == targetId }
                    if (existing != null) {
                        if (currentSelectedId == targetId) {
                            // Refresh metadata without collapsing the open conversation.
                            _uiState.update { it.copy(selectedSession = existing) }
                        } else {
                            openSessionInternal(existing)
                        }
                    } else {
                        repository.setLastSessionId(null)
                    }
                }
            }
        }
    }

    fun refreshMachines() {
        if (_uiState.value.isLoadingMachines) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMachines = true) }
            repository.listMachines()
                .onSuccess { machines ->
                    _uiState.update { it.copy(machines = machines, isLoadingMachines = false) }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isLoadingMachines = false) }
                    postNotice(error.message ?: "加载执行机器失败", error = true)
                }
        }
    }

    fun openCreateSheet() {
        _uiState.update { it.copy(showCreateSheet = true) }
        refreshMachines()
    }

    fun dismissCreateSheet() {
        _uiState.update { it.copy(showCreateSheet = false) }
    }

    fun openSession(id: String) {
        val current = _uiState.value.selectedSession
        if (current?.id == id && detailJob?.isActive == true) return
        val known = _uiState.value.sessions.firstOrNull { it.id == id }
        if (known != null) openSessionInternal(known) else {
            repository.setLastSessionId(id)
            _uiState.update { it.copy(isLoadingSession = true) }
            loadSessionDetail(id)
        }
    }

    private fun openSessionInternal(session: RemoteDevSession) {
        if (_uiState.value.selectedSession?.id != session.id) {
            streamJob?.cancel()
            streamingTaskId = null
            for (job in eventLoadJobs.values) job.cancel()
            eventLoadJobs.clear()
            for (job in taskRefreshJobs.values) job.cancel()
            taskRefreshJobs.clear()
        }
        repository.setLastSessionId(session.id)
        _uiState.update {
            it.copy(
                selectedSession = session,
                tasks = if (it.selectedSession?.id == session.id) it.tasks else emptyList(),
                eventsByTask = if (it.selectedSession?.id == session.id) it.eventsByTask else emptyMap(),
                loadingTaskIds = if (it.selectedSession?.id == session.id) it.loadingTaskIds else emptySet(),
                expandedTaskIds = if (it.selectedSession?.id == session.id) it.expandedTaskIds else emptySet(),
                configSelection = if (it.selectedSession?.id == session.id) it.configSelection else emptyMap(),
                promptDraft = if (it.selectedSession?.id == session.id) it.promptDraft else "",
                verificationDraft = if (it.selectedSession?.id == session.id) it.verificationDraft else "",
                isLoadingSession = true,
                streamConnected = false,
            )
        }
        loadSessionDetail(session.id)
    }

    fun closeSession() {
        val id = _uiState.value.selectedSession?.id ?: return
        streamJob?.cancel()
        streamingTaskId = null
        detailJob?.cancel()
        for (job in eventLoadJobs.values) job.cancel()
        eventLoadJobs.clear()
        for (job in taskRefreshJobs.values) job.cancel()
        taskRefreshJobs.clear()
        repository.setLastSessionId(null)
        _uiState.update {
            it.copy(
                selectedSession = null,
                tasks = emptyList(),
                eventsByTask = emptyMap(),
                loadingTaskIds = emptySet(),
                expandedTaskIds = emptySet(),
                configSelection = emptyMap(),
                promptDraft = "",
                verificationDraft = "",
                isLoadingSession = false,
                streamConnected = false,
            )
        }
        // Keep the list fresh after returning from a detail page.
        refreshOverview(preferredSessionId = null, initial = false)
    }

    private fun loadSessionDetail(sessionId: String) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val sessionDeferred = async { repository.getSession(sessionId) }
            val tasksDeferred = async { repository.listSessionTasks(sessionId) }
            val sessionResult = sessionDeferred.await()
            val tasksResult = tasksDeferred.await()
            if (_uiState.value.selectedSession?.id != sessionId) return@launch
            val failure = sessionResult.exceptionOrNull() ?: tasksResult.exceptionOrNull()
            if (failure != null) {
                _uiState.update { it.copy(isLoadingSession = false) }
                postNotice(failure.message ?: "加载会话失败", error = true)
                return@launch
            }
            val session = sessionResult.getOrThrow()
            val tasks = tasksResult.getOrThrow()
            val latestExpanded = tasks.firstOrNull()?.id?.let { setOf(it) } ?: emptySet()
            val previousConfig = _uiState.value.configSelection
            val defaults = defaultConfigSelection(session)
            _uiState.update { state ->
                val sameSession = state.selectedSession?.id == session.id
                state.copy(
                    selectedSession = session,
                    sessions = state.sessions.map { if (it.id == session.id) session else it },
                    tasks = tasks,
                    expandedTaskIds = if (sameSession && state.expandedTaskIds.isNotEmpty()) {
                        state.expandedTaskIds.intersect(tasks.mapTo(mutableSetOf()) { it.id })
                    } else latestExpanded,
                    configSelection = if (sameSession && previousConfig.isNotEmpty()) previousConfig else defaults,
                    isLoadingSession = false,
                )
            }
            val expanded = _uiState.value.expandedTaskIds
            for (task in tasks) {
                if (task.id in expanded) ensureTaskEvents(task)
            }
            syncActiveStream()
        }
    }

    /**
     * Keep one live stream on the task that can currently make progress:
     * running/canceling first, then the oldest queued or scheduled task.
     * Sending another message queues it without stealing the stream.
     */
    private fun syncActiveStream() {
        val active = pickActiveTask(_uiState.value.tasks)
        if (active == null) {
            streamJob?.cancel()
            streamingTaskId = null
            _uiState.update { it.copy(streamConnected = false) }
            return
        }
        ensureTaskEvents(active)
        startTaskStream(active.id)
    }

    fun toggleTask(taskId: String) {
        val currentlyExpanded = taskId in _uiState.value.expandedTaskIds
        _uiState.update { state ->
            state.copy(
                expandedTaskIds = if (currentlyExpanded) state.expandedTaskIds - taskId
                else state.expandedTaskIds + taskId,
            )
        }
        if (!currentlyExpanded) {
            val task = _uiState.value.tasks.firstOrNull { it.id == taskId } ?: return
            ensureTaskEvents(task)
            if (task.isActive && pickActiveTask(_uiState.value.tasks)?.id == taskId) {
                startTaskStream(taskId)
            }
        }
    }

    private fun ensureTaskEvents(task: RemoteDevTask) {
        val existing = _uiState.value.eventsByTask[task.id].orEmpty()
        val highest = existing.maxOfOrNull { it.sequence } ?: 0L
        if (!task.isActive && task.cursor > 0L && highest >= task.cursor) return
        if (eventLoadJobs[task.id]?.isActive == true) return
        eventLoadJobs[task.id] = viewModelScope.launch {
            _uiState.update { it.copy(loadingTaskIds = it.loadingTaskIds + task.id) }
            try {
                loadTaskEventsUntilCatchup(task.id)
            } finally {
                _uiState.update { it.copy(loadingTaskIds = it.loadingTaskIds - task.id) }
                eventLoadJobs.remove(task.id)
            }
        }
    }

    private suspend fun loadTaskEventsUntilCatchup(taskId: String) {
        var after = _uiState.value.eventsByTask[taskId]?.maxOfOrNull { it.sequence } ?: 0L
        repeat(200) {
            val page = repository.eventsPage(taskId, after).getOrElse { error ->
                postNotice(error.message ?: "读取任务事件失败", error = true)
                return
            }
            if (page.items.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(eventsByTask = state.eventsByTask + (
                        taskId to mergeRemoteDevEvents(state.eventsByTask[taskId].orEmpty(), page.items)
                    ))
                }
            }
            after = maxOf(after, page.cursor, page.items.maxOfOrNull { it.sequence } ?: 0L)
            if (page.done || page.items.size < 50) return
        }
    }

    private fun pickActiveTask(tasks: List<RemoteDevTask>): RemoteDevTask? {
        return tasks.firstOrNull { it.state == "running" || it.state == "canceling" }
            ?: tasks.filter { it.state == "queued" || it.state == "scheduled" }
                .minByOrNull { it.created.ifBlank { it.id } }
    }

    private fun startTaskStream(taskId: String) {
        if (streamingTaskId == taskId && streamJob?.isActive == true) return
        streamJob?.cancel()
        streamingTaskId = taskId
        streamJob = viewModelScope.launch {
            var after = _uiState.value.eventsByTask[taskId]?.maxOfOrNull { it.sequence } ?: 0L
            var failures = 0
            var terminal = false
            while (isActive && !terminal) {
                val currentSessionId = _uiState.value.selectedSession?.id ?: break
                try {
                    var sawDone = false
                    repository.streamTaskEvents(taskId, after).collect { item ->
                        when (item) {
                            is RemoteDevStreamItem.Event -> {
                                val event = item.event
                                if (event.sequence > after) {
                                    after = event.sequence
                                    _uiState.update { state ->
                                        state.copy(
                                            streamConnected = true,
                                            eventsByTask = state.eventsByTask + (
                                                taskId to mergeRemoteDevEvents(
                                                    state.eventsByTask[taskId].orEmpty(),
                                                    listOf(event),
                                                )
                                            ),
                                        )
                                    }
                                }
                                if (event.type == "approval") refreshTask(taskId)
                            }
                            is RemoteDevStreamItem.State -> {
                                sawDone = item.done
                                if (item.state.isNotBlank()) {
                                    updateTaskStateFromStream(taskId, item.state)
                                }
                                _uiState.update { it.copy(streamConnected = true) }
                                val currentTask = _uiState.value.tasks.firstOrNull { it.id == taskId }
                                if (item.done || item.state in TERMINAL_REMOTE_DEV_STATES) {
                                    refreshTask(taskId)
                                } else if (currentTask?.pendingApproval != null) {
                                    // An approval may have timed out on the Gateway without a new event.
                                    refreshTask(taskId)
                                }
                            }
                        }
                    }
                    _uiState.update { it.copy(streamConnected = false) }
                    failures = 0
                    val latest = repository.getTask(taskId).getOrNull()
                    if (latest != null) applyTaskUpdate(latest)
                    if (sawDone || latest?.isActive == false || latest == null && taskSettledInState(taskId)) {
                        loadTaskEventsUntilCatchup(taskId)
                        terminal = true
                        break
                    }
                    if (_uiState.value.selectedSession?.id != currentSessionId) break
                    delay(350)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    failures += 1
                    _uiState.update { it.copy(streamConnected = false) }
                    val latest = repository.getTask(taskId).getOrNull()
                    if (latest != null) {
                        applyTaskUpdate(latest)
                        if (!latest.isActive) {
                            loadTaskEventsUntilCatchup(taskId)
                            terminal = true
                            break
                        }
                    }
                    // A failed stream or failed status check is transient; keep the persisted
                    // cursor and reconnect with bounded backoff instead of spamming notices.
                    val backoff = minOf(8_000L, 400L * (1L shl minOf(failures, 4)))
                    delay(backoff)
                }
            }
            _uiState.update { it.copy(streamConnected = false) }
            if (streamingTaskId == taskId) {
                streamingTaskId = null
                if (terminal && _uiState.value.selectedSession?.id != null) {
                    viewModelScope.launch { settleAfterTask() }
                }
            }
        }
    }

    private fun taskSettledInState(taskId: String): Boolean =
        _uiState.value.tasks.firstOrNull { it.id == taskId }?.let { !it.isActive } == true

    private fun updateTaskStateFromStream(taskId: String, newState: String) {
        _uiState.update { state ->
            state.copy(tasks = state.tasks.map { task ->
                if (task.id != taskId) task else task.copy(
                    state = newState,
                    pendingApproval = if (newState == "running") task.pendingApproval else null,
                )
            })
        }
    }

    private fun refreshTask(taskId: String) {
        if (taskRefreshJobs[taskId]?.isActive == true) return
        taskRefreshJobs[taskId] = viewModelScope.launch {
            try {
                repository.getTask(taskId).onSuccess { applyTaskUpdate(it) }
            } finally {
                taskRefreshJobs.remove(taskId)
            }
        }
    }

    private fun applyTaskUpdate(updated: RemoteDevTask) {
        _uiState.update { state ->
            val exists = state.tasks.any { it.id == updated.id }
            state.copy(
                tasks = if (exists) state.tasks.map { if (it.id == updated.id) updated else it }
                else listOf(updated) + state.tasks,
                selectedSession = state.selectedSession?.let { session ->
                    if (updated.sessionId == session.id && updated.state == "interrupted" &&
                        updated.completionKind == "interrupted"
                    ) session.copy(recoveryRequired = true) else session
                },
            )
        }
    }

    private suspend fun settleAfterTask() {
        val sessionId = _uiState.value.selectedSession?.id ?: return
        delay(150)
        val sessionResult = repository.getSession(sessionId)
        val tasksResult = repository.listSessionTasks(sessionId)
        if (_uiState.value.selectedSession?.id != sessionId) return
        val session = sessionResult.getOrNull()
        val tasks = tasksResult.getOrNull()
        if (session != null) {
            _uiState.update { state ->
                state.copy(
                    selectedSession = session,
                    sessions = state.sessions.map { if (it.id == session.id) session else it },
                )
            }
        }
        if (tasks != null) {
            _uiState.update { state ->
                state.copy(
                    tasks = tasks,
                    expandedTaskIds = if (state.expandedTaskIds.isEmpty()) {
                        tasks.firstOrNull()?.id?.let { setOf(it) } ?: emptySet()
                    } else state.expandedTaskIds,
                )
            }
            syncActiveStream()
        }
    }

    fun setPromptDraft(value: String) {
        _uiState.update { it.copy(promptDraft = value) }
    }

    fun setVerificationDraft(value: String) {
        _uiState.update { it.copy(verificationDraft = value.take(2000)) }
    }

    fun setConfigValue(key: String, value: String) {
        _uiState.update { it.copy(configSelection = it.configSelection + (key to value)) }
    }

    fun submitPrompt() {
        val state = _uiState.value
        if (state.isSubmitting) return
        val session = state.selectedSession ?: return
        val prompt = state.promptDraft.trim()
        if (prompt.isEmpty()) {
            postNotice("请输入任务内容", error = true)
            return
        }
        if (session.recoveryRequired) {
            postNotice("会话需要先确认恢复工作区，才能继续执行", error = true)
            return
        }
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            val verificationLine = state.verificationDraft.trim()
            val verification = if (verificationLine.isEmpty()) emptyList() else listOf(
                RemoteDevVerificationSpec(
                    command = "/bin/sh",
                    args = listOf("-lc", verificationLine),
                    timeoutSeconds = 600,
                )
            )
            repository.submitTask(session.id, prompt, state.configSelection, verification)
                .onSuccess { task ->
                    _uiState.update { current ->
                        current.copy(
                            isSubmitting = false,
                            promptDraft = "",
                            tasks = listOf(task) + current.tasks.filterNot { it.id == task.id },
                            expandedTaskIds = current.expandedTaskIds + task.id,
                            notice = RemoteDevNotice("任务已提交", isError = false),
                        )
                    }
                    ensureTaskEvents(task)
                    syncActiveStream()
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isSubmitting = false) }
                    postNotice(error.message ?: "提交任务失败", error = true)
                }
        }
    }

    fun recoverSession() {
        val session = _uiState.value.selectedSession ?: return
        if (_uiState.value.isRecovering) return
        _uiState.update { it.copy(isRecovering = true) }
        viewModelScope.launch {
            repository.recoverSession(session.id)
                .onSuccess { updated ->
                    _uiState.update { state ->
                        state.copy(
                            isRecovering = false,
                            selectedSession = updated,
                            sessions = state.sessions.map { if (it.id == updated.id) updated else it },
                            notice = RemoteDevNotice("已恢复会话，可继续执行", isError = false),
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isRecovering = false) }
                    postNotice(error.message ?: "恢复会话失败", error = true)
                }
        }
    }

    fun cancelTask(taskId: String) {
        val key = "cancel:$taskId"
        if (key in _uiState.value.actionKeys) return
        _uiState.update { it.copy(actionKeys = it.actionKeys + key) }
        viewModelScope.launch {
            repository.cancelTask(taskId)
                .onSuccess { task ->
                    applyTaskUpdate(task)
                    _uiState.update { state ->
                        state.copy(
                            actionKeys = state.actionKeys - key,
                            notice = RemoteDevNotice(
                                if (task.state == "canceled") "任务已取消" else "已请求取消，正在停止执行",
                                isError = false,
                            ),
                        )
                    }
                    if (task.isActive) syncActiveStream()
                }
                .onFailure { error ->
                    _uiState.update { it.copy(actionKeys = it.actionKeys - key) }
                    postNotice(error.message ?: "取消任务失败", error = true)
                }
        }
    }

    fun retryTask(taskId: String) {
        val key = "retry:$taskId"
        if (key in _uiState.value.actionKeys) return
        val session = _uiState.value.selectedSession
        if (session?.recoveryRequired == true) {
            postNotice("会话需要先确认恢复，才能重试", error = true)
            return
        }
        _uiState.update { it.copy(actionKeys = it.actionKeys + key) }
        viewModelScope.launch {
            repository.retryTask(taskId)
                .onSuccess { task ->
                    _uiState.update { state ->
                        state.copy(
                            actionKeys = state.actionKeys - key,
                            tasks = listOf(task) + state.tasks.filterNot { it.id == task.id },
                            expandedTaskIds = state.expandedTaskIds + task.id,
                            notice = RemoteDevNotice("已创建重试任务", isError = false),
                        )
                    }
                    ensureTaskEvents(task)
                    if (task.isActive) syncActiveStream()
                }
                .onFailure { error ->
                    _uiState.update { it.copy(actionKeys = it.actionKeys - key) }
                    postNotice(error.message ?: "重试失败", error = true)
                }
        }
    }

    fun decideApproval(taskId: String, approvalId: String, optionId: String) {
        val key = "approval:$approvalId"
        if (key in _uiState.value.actionKeys) return
        _uiState.update { it.copy(actionKeys = it.actionKeys + key) }
        viewModelScope.launch {
            repository.decideApproval(taskId, approvalId, optionId)
                .onSuccess { task ->
                    applyTaskUpdate(task)
                    _uiState.update { state ->
                        state.copy(
                            actionKeys = state.actionKeys - key,
                            notice = RemoteDevNotice("已提交授权决定", isError = false),
                        )
                    }
                    // The Gateway may have already moved on; refresh once more on the stream.
                    if (task.isActive) syncActiveStream()
                }
                .onFailure { error ->
                    _uiState.update { it.copy(actionKeys = it.actionKeys - key) }
                    postNotice(error.message ?: "提交授权失败", error = true)
                    refreshTask(taskId)
                }
        }
    }

    fun downloadArtifact(taskId: String, artifactId: String, path: String) {
        val key = "download:$artifactId"
        if (key in _uiState.value.actionKeys) return
        _uiState.update { it.copy(actionKeys = it.actionKeys + key) }
        viewModelScope.launch {
            val result = repository.downloadArtifact(artifactId).fold(
                onSuccess = { bytes -> artifactStore.save(taskId, path, bytes) },
                onFailure = { Result.failure(it) },
            )
            result
                .onSuccess { location ->
                    _uiState.update { state ->
                        state.copy(
                            actionKeys = state.actionKeys - key,
                            notice = RemoteDevNotice("产物已保存到 $location", isError = false),
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(actionKeys = it.actionKeys - key) }
                    postNotice(error.message ?: "下载产物失败", error = true)
                }
        }
    }

    fun createSession(machineId: String, projectId: String, agent: String, title: String) {
        val state = _uiState.value
        if (state.isCreatingSession) return
        if (machineId.isBlank() || projectId.isBlank() || agent.isBlank()) {
            postNotice("请选择执行机器、项目和 Agent", error = true)
            return
        }
        val finalTitle = title.trim().ifBlank { "远程开发" }
        _uiState.update { it.copy(isCreatingSession = true) }
        viewModelScope.launch {
            repository.createSession(projectId, machineId, agent, finalTitle)
                .onSuccess { created ->
                    _uiState.update { current ->
                        current.copy(
                            isCreatingSession = false,
                            showCreateSheet = false,
                            sessions = listOf(created) + current.sessions.filterNot { it.id == created.id },
                            notice = RemoteDevNotice("已创建开发会话", isError = false),
                        )
                    }
                    openSessionInternal(created)
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isCreatingSession = false) }
                    postNotice(error.message ?: "创建会话失败", error = true)
                }
        }
    }

    private fun defaultConfigSelection(session: RemoteDevSession): Map<String, String> {
        return parseRemoteDevConfigOptions(session.options)
            .filter { it.acceptedByTaskApi && it.currentValue.isNotBlank() }
            .associate { it.configKey to it.currentValue }
    }

    private fun cancelLiveWork() {
        overviewJob?.cancel()
        detailJob?.cancel()
        streamJob?.cancel()
        streamingTaskId = null
        for (job in eventLoadJobs.values) job.cancel()
        eventLoadJobs.clear()
        for (job in taskRefreshJobs.values) job.cancel()
        taskRefreshJobs.clear()
    }

    private fun postNotice(message: String, error: Boolean) {
        _uiState.update { it.copy(notice = RemoteDevNotice(message, isError = error)) }
    }

    override fun onCleared() {
        cancelLiveWork()
        super.onCleared()
    }
}
