package me.rerere.rikkahub.data.remotedev

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

class RemoteDevApiException(
    message: String,
    val statusCode: Int = 0,
    val code: String? = null,
) : Exception(message)

data class RemoteDevEndpoint(
    val baseUrl: String,
    val token: String,
)

data class RemoteDevSseFrame(
    val event: String,
    val id: String?,
    val data: String,
)

/** Incremental SSE frame parser; a frame is emitted when the terminating blank line arrives. */
class RemoteDevSseParser {
    private var eventName = "message"
    private var eventId: String? = null
    private val dataLines = mutableListOf<String>()

    fun feedLine(rawLine: String): RemoteDevSseFrame? {
        val line = rawLine.removeSuffix("\r")
        if (line.isEmpty()) {
            if (dataLines.isEmpty() && eventId == null && eventName == "message") return null
            val frame = RemoteDevSseFrame(
                event = eventName,
                id = eventId,
                data = dataLines.joinToString("\n"),
            )
            eventName = "message"
            eventId = null
            dataLines.clear()
            return frame
        }
        if (line.startsWith(":")) return null
        val colon = line.indexOf(':')
        val field = if (colon < 0) line else line.substring(0, colon)
        val rawValue = if (colon < 0) "" else line.substring(colon + 1)
        val value = rawValue.removePrefix(" ")
        when (field) {
            "event" -> eventName = value.ifBlank { "message" }
            "id" -> if (!value.contains('\u0000')) eventId = value
            "data" -> dataLines += value
        }
        return null
    }
}

sealed interface RemoteDevStreamItem {
    data class Event(val event: RemoteDevEvent) : RemoteDevStreamItem
    data class State(val state: String, val done: Boolean) : RemoteDevStreamItem
}

class RemoteDevClient(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    suspend fun listMachines(endpoint: RemoteDevEndpoint): List<RemoteDevMachine> =
        listPages(endpoint, "/v1/machines")

    suspend fun listProjects(endpoint: RemoteDevEndpoint): List<RemoteDevProject> =
        listPages(endpoint, "/v1/projects")

    suspend fun listSessions(endpoint: RemoteDevEndpoint): List<RemoteDevSession> =
        listPages(endpoint, "/v1/sessions")

    suspend fun listSessionTasks(endpoint: RemoteDevEndpoint, sessionId: String): List<RemoteDevTask> =
        listPages(endpoint, "/v1/sessions/$sessionId/tasks")

    suspend fun getSession(endpoint: RemoteDevEndpoint, sessionId: String): RemoteDevSession =
        decode(request(endpoint, "GET", "/v1/sessions/$sessionId"))

    suspend fun createSession(
        endpoint: RemoteDevEndpoint,
        projectId: String,
        machineId: String,
        agent: String,
        title: String,
        requestKey: String,
    ): RemoteDevSession {
        val body = buildJsonObject {
            put("projectId", projectId)
            put("machineId", machineId)
            put("agent", agent)
            put("title", title)
            put("requestKey", requestKey)
        }
        return decode(request(endpoint, "POST", "/v1/sessions", body = body, idempotencyKey = requestKey))
    }

    suspend fun submitTask(
        endpoint: RemoteDevEndpoint,
        sessionId: String,
        prompt: String,
        config: Map<String, String> = emptyMap(),
        verification: List<RemoteDevVerificationSpec> = emptyList(),
        runAt: Long? = null,
        requestKey: String,
    ): RemoteDevTask {
        val body = buildJsonObject {
            put("prompt", prompt)
            if (config.isNotEmpty()) {
                put("config", buildJsonObject { config.forEach { (key, value) -> put(key, value) } })
            }
            if (verification.isNotEmpty()) {
                put("verification", buildJsonArray {
                    verification.forEach { spec ->
                        addJsonObject {
                            put("command", spec.command)
                            put("args", buildJsonArray { spec.args.forEach { add(JsonPrimitive(it)) } })
                            put("timeoutSeconds", spec.timeoutSeconds)
                        }
                    }
                })
            }
            if (runAt != null) put("runAt", runAt)
            put("requestKey", requestKey)
        }
        return decode(request(
            endpoint, "POST", "/v1/sessions/$sessionId/tasks", body = body, idempotencyKey = requestKey,
        ))
    }

    suspend fun recoverSession(endpoint: RemoteDevEndpoint, sessionId: String): RemoteDevSession {
        val body = buildJsonObject { put("confirm", true) }
        return decode(request(endpoint, "POST", "/v1/sessions/$sessionId/recover", body = body))
    }

    suspend fun getTask(endpoint: RemoteDevEndpoint, taskId: String): RemoteDevTask =
        decode(request(endpoint, "GET", "/v1/tasks/$taskId"))

    suspend fun getTaskDiff(endpoint: RemoteDevEndpoint, taskId: String): RemoteDevTaskDiff =
        decode(request(endpoint, "GET", "/v1/tasks/$taskId/diff"))

    suspend fun downloadArtifact(endpoint: RemoteDevEndpoint, artifactId: String): ByteArray {
        if (!Regex("^[a-f0-9-]{36}$").matches(artifactId)) throw RemoteDevApiException("产物 ID 无效", 400)
        val url = (endpoint.baseUrl + "/v1/artifacts/$artifactId").toHttpUrlOrNull()
            ?: throw RemoteDevApiException("Worker 地址无效", 400)
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/octet-stream")
            .header("Authorization", "Bearer ${endpoint.token}")
            .get()
            .build()
        return suspendCancellableCoroutine { continuation ->
            val call = okHttpClient.newCall(request)
            call.timeout().timeout(60, TimeUnit.SECONDS)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isCancelled) return
                    continuation.resumeWithException(
                        RemoteDevApiException("下载产物失败，请检查网络或 Worker 地址", 0)
                    )
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use { res ->
                            if (!res.isSuccessful) throw remoteDevHttpError(res.code, res.body.string())
                            val declared = res.header("Content-Length")?.toLongOrNull()
                            val bytes = res.body.bytes()
                            if (bytes.size > 20 * 1024 * 1024) {
                                throw RemoteDevApiException("产物超过 20 MiB 限制", 413)
                            }
                            if (declared != null && declared >= 0 && declared != bytes.size.toLong()) {
                                throw RemoteDevApiException("产物下载不完整", 502)
                            }
                            bytes
                        }
                    }
                    if (continuation.isActive) continuation.resumeWith(result)
                }
            })
        }
    }

    suspend fun eventsPage(endpoint: RemoteDevEndpoint, taskId: String, after: Long): RemoteDevEventPage =
        decode(request(endpoint, "GET", "/v1/tasks/$taskId/events", query = mapOf("after" to after.toString())))

    suspend fun cancelTask(endpoint: RemoteDevEndpoint, taskId: String): RemoteDevTask =
        decode(request(endpoint, "POST", "/v1/tasks/$taskId/cancel", body = buildJsonObject {}))

    suspend fun retryTask(
        endpoint: RemoteDevEndpoint,
        taskId: String,
        requestKey: String,
        runAt: Long? = null,
    ): RemoteDevTask {
        val body = buildJsonObject {
            put("requestKey", requestKey)
            if (runAt != null) put("runAt", runAt)
        }
        return decode(request(endpoint, "POST", "/v1/tasks/$taskId/retry", body = body, idempotencyKey = requestKey))
    }

    suspend fun decideApproval(
        endpoint: RemoteDevEndpoint,
        taskId: String,
        approvalId: String,
        optionId: String,
    ): RemoteDevTask {
        val body = buildJsonObject { put("optionId", optionId) }
        return decode(request(endpoint, "POST", "/v1/tasks/$taskId/approvals/$approvalId", body = body))
    }

    fun streamTaskEvents(
        endpoint: RemoteDevEndpoint,
        taskId: String,
        after: Long,
    ) = channelFlow {
        val url = (endpoint.baseUrl + "/v1/tasks/$taskId/events").toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("after", after.toString())
            ?.build()
            ?: throw RemoteDevApiException("Worker 地址无效", 400)
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${endpoint.token}")
            .header("Accept", "text/event-stream")
            .header("Last-Event-ID", after.toString())
            .header("Cache-Control", "no-cache")
            .build()
        val call = okHttpClient.newCall(request)
        var lastSequence = after
        val worker = launch(Dispatchers.IO) {
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val raw = response.body.string()
                        throw remoteDevHttpError(response.code, raw)
                    }
                    val source = response.body.source()
                    val parser = RemoteDevSseParser()
                    while (isActive) {
                        val line = source.readUtf8Line() ?: break
                        val frame = parser.feedLine(line) ?: continue
                        val item = parseStreamFrame(frame, lastSequence) ?: continue
                        if (item is RemoteDevStreamItem.Event) lastSequence = maxOf(lastSequence, item.event.sequence)
                        send(item)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                if (isActive) throw error
            }
        }
        try {
            worker.join()
        } finally {
            call.cancel()
        }
    }

    private fun parseStreamFrame(frame: RemoteDevSseFrame, previousSequence: Long): RemoteDevStreamItem? {
        if (frame.event == "state") {
            val obj = runCatching { json.parseToJsonElement(frame.data) as? JsonObject }.getOrNull() ?: return null
            return RemoteDevStreamItem.State(
                state = obj.remotedevString("state"),
                done = (obj["done"] as? JsonPrimitive)?.contentOrNull == "true",
            )
        }
        val sequence = frame.id?.toLongOrNull()?.takeIf { it > 0 } ?: (previousSequence + 1)
        val data = frame.data.takeIf { it.isNotBlank() }?.let {
            runCatching { json.parseToJsonElement(it) }.getOrNull()
        }
        return RemoteDevStreamItem.Event(RemoteDevEvent(
            sequence = sequence,
            type = frame.event,
            data = data,
        ))
    }

    private suspend inline fun <reified T> listPages(
        endpoint: RemoteDevEndpoint,
        path: String,
    ): List<T> {
        val all = mutableListOf<T>()
        var page = 1
        while (page <= 200) {
            val payload = request(
                endpoint, "GET", path,
                query = if (page > 1) mapOf("page" to page.toString()) else emptyMap(),
            )
            val obj = payload as? JsonObject ?: break
            val items = obj["items"] as? JsonArray ?: emptyList()
            for (item in items) all += decode<T>(item)
            val next = (obj["nextPage"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: break
            if (next <= page) break
            page = next
        }
        return all
    }

    private suspend fun request(
        endpoint: RemoteDevEndpoint,
        method: String,
        path: String,
        query: Map<String, String> = emptyMap(),
        body: JsonObject? = null,
        idempotencyKey: String? = null,
    ): JsonElement {
        val urlBuilder = (endpoint.baseUrl + path).toHttpUrlOrNull()?.newBuilder()
            ?: throw RemoteDevApiException("Worker 地址无效", 400)
        for ((key, value) in query) urlBuilder.addQueryParameter(key, value)
        val requestBody = when (method) {
            "GET" -> null
            "POST" -> (body ?: JsonObject(emptyMap())).toString().toRequestBody(JSON_MEDIA_TYPE)
            else -> throw RemoteDevApiException("不支持的请求方法", 400)
        }
        val builder = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
            .header("Authorization", "Bearer ${endpoint.token}")
        if (idempotencyKey != null) builder.header("Idempotency-Key", idempotencyKey)
        if (method == "GET") builder.get() else builder.post(requestBody!!)
        return suspendCancellableCoroutine { continuation ->
            val call = okHttpClient.newCall(builder.build())
            call.timeout().timeout(30, TimeUnit.SECONDS)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isCancelled) return
                    continuation.resumeWithException(
                        RemoteDevApiException("无法连接远程开发服务，请检查网络或 Worker 地址", 0)
                    )
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use { res ->
                            val raw = res.body.string()
                            if (!res.isSuccessful) throw remoteDevHttpError(res.code, raw)
                            if (raw.isBlank()) JsonObject(emptyMap())
                            else runCatching { json.parseToJsonElement(raw) }.getOrElse {
                                throw RemoteDevApiException("服务端返回了无效 JSON", 502)
                            }
                        }
                    }
                    if (continuation.isActive) continuation.resumeWith(result)
                }
            })
        }
    }

    private fun remoteDevHttpError(status: Int, raw: String): RemoteDevApiException {
        val payload = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        val serverMessage = payload?.remotedevString("message")
            ?.takeIf { it.isNotEmpty() && it != "Something went wrong." }
        val dataMessage = (payload?.get("data") as? JsonObject)?.entries?.firstNotNullOfOrNull { (_, value) ->
            (value as? JsonObject)?.remotedevString("message")?.takeIf { it.isNotBlank() }
        }
        val code = payload?.remotedevString("code")?.takeIf { it.isNotBlank() }
        val message = when {
            status == 401 -> "登录已过期，请重新连接账号"
            status == 403 -> serverMessage ?: "当前账号或机器无权执行此操作"
            status == 404 -> serverMessage ?: "资源不存在或没有机器绑定"
            serverMessage != null -> serverMessage
            dataMessage != null -> dataMessage
            status == 409 -> "请求与当前状态冲突，请刷新后重试"
            status == 413 -> "请求内容超过大小限制"
            status == 429 -> "待处理任务或请求过于频繁，请稍后再试"
            status >= 500 -> "远程开发服务暂时不可用（$status）"
            else -> "请求失败（$status）"
        }
        return RemoteDevApiException(message, status, code)
    }

    private inline fun <reified T> decode(payload: JsonElement): T =
        try {
            json.decodeFromJsonElement<T>(payload)
        } catch (error: Exception) {
            throw RemoteDevApiException("服务端返回的数据格式不符合预期", 502)
        }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
