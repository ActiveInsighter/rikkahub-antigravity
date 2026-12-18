package me.rerere.rikkahub.data.remotedev

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import me.rerere.rikkahub.data.workflow.WorkflowRepository
import me.rerere.rikkahub.data.workflow.WorkflowSession
import java.util.UUID

class RemoteDevRepository(
    private val workflowRepository: WorkflowRepository,
    private val settingsStore: RemoteDevSettingsStore,
    private val client: RemoteDevClient,
) {
    val session: Flow<WorkflowSession?> = workflowRepository.session
    val workerBaseUrl = settingsStore.workerBaseUrl
    val lastSessionId = settingsStore.lastSessionId

    suspend fun login(identity: String, password: String, baseUrl: String) =
        workflowRepository.login(identity, password, baseUrl)

    fun logout() = workflowRepository.logout()

    fun updateWorkerBaseUrl(raw: String): Result<String> = settingsStore.updateWorkerBaseUrl(raw)

    fun setLastSessionId(id: String?) = settingsStore.setLastSessionId(id)

    fun endpoint(): RemoteDevEndpoint {
        val active = workflowRepository.session.value
            ?: throw RemoteDevApiException("请先连接 AnyWorkflow 账号", 401)
        val baseUrl = settingsStore.workerBaseUrl.value.trim()
        if (baseUrl.isBlank()) throw RemoteDevApiException("请先配置远程开发 Worker 地址", 400)
        return RemoteDevEndpoint(baseUrl = baseUrl, token = active.token)
    }

    suspend fun listMachines(): Result<List<RemoteDevMachine>> = remoteCall { client.listMachines(it) }

    suspend fun listSessions(): Result<List<RemoteDevSession>> = remoteCall { client.listSessions(it) }

    suspend fun getSession(sessionId: String): Result<RemoteDevSession> =
        remoteCall { client.getSession(it, sessionId) }

    suspend fun listSessionTasks(sessionId: String): Result<List<RemoteDevTask>> =
        remoteCall { client.listSessionTasks(it, sessionId) }

    suspend fun createSession(
        projectId: String,
        machineId: String,
        agent: String,
        title: String,
    ): Result<RemoteDevSession> = remoteCall {
        client.createSession(
            endpoint = it,
            projectId = projectId,
            machineId = machineId,
            agent = agent,
            title = title,
            requestKey = newRequestKey(),
        )
    }

    suspend fun submitTask(
        sessionId: String,
        prompt: String,
        config: Map<String, String> = emptyMap(),
        verification: List<RemoteDevVerificationSpec> = emptyList(),
    ): Result<RemoteDevTask> = remoteCall {
        client.submitTask(
            endpoint = it,
            sessionId = sessionId,
            prompt = prompt,
            config = config,
            verification = verification,
            requestKey = newRequestKey(),
        )
    }

    suspend fun recoverSession(sessionId: String): Result<RemoteDevSession> =
        remoteCall { client.recoverSession(it, sessionId) }

    suspend fun getTask(taskId: String): Result<RemoteDevTask> =
        remoteCall { client.getTask(it, taskId) }

    suspend fun getTaskDiff(taskId: String): Result<RemoteDevTaskDiff> =
        remoteCall { client.getTaskDiff(it, taskId) }

    suspend fun downloadArtifact(artifactId: String): Result<ByteArray> =
        remoteCall { client.downloadArtifact(it, artifactId) }

    suspend fun eventsPage(taskId: String, after: Long): Result<RemoteDevEventPage> =
        remoteCall { client.eventsPage(it, taskId, after) }

    suspend fun cancelTask(taskId: String): Result<RemoteDevTask> =
        remoteCall { client.cancelTask(it, taskId) }

    suspend fun retryTask(taskId: String): Result<RemoteDevTask> = remoteCall {
        client.retryTask(it, taskId, newRequestKey())
    }

    suspend fun decideApproval(
        taskId: String,
        approvalId: String,
        optionId: String,
    ): Result<RemoteDevTask> = remoteCall {
        client.decideApproval(it, taskId, approvalId, optionId)
    }

    fun streamTaskEvents(taskId: String, after: Long): Flow<RemoteDevStreamItem> = flow {
        emitAll(client.streamTaskEvents(endpoint(), taskId, after))
    }

    private suspend fun <T> remoteCall(block: suspend (RemoteDevEndpoint) -> T): Result<T> = runCatching {
        val endpoint = endpoint()
        try {
            block(endpoint)
        } catch (error: RemoteDevApiException) {
            if (error.statusCode == 401) workflowRepository.logout()
            throw error
        }
    }

    private fun newRequestKey(): String = UUID.randomUUID().toString()
}
