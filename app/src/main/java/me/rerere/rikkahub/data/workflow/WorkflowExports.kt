package me.rerere.rikkahub.data.workflow

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

private const val EXPORT_PATH = "/api/collections/aw_run_exports/records"
private const val MAX_BYTES = 100L * 1024 * 1024
private val recordId = Regex("[a-z0-9]{15}")

internal enum class ExportMode(val wire: String, val label: String) {
    FULL("conversation", "完整对话"), AI("assistant", "仅 AI 回复")
}

internal enum class ExportStatus(val label: String, val active: Boolean = false) {
    QUEUED("排队中", true), COLLECTING("收集中", true), PACKAGING("打包中", true),
    SUCCEEDED("已完成"), FAILED("失败"), EXPIRED("已过期")
}

internal data class WorkflowExport(
    val id: String,
    val mode: ExportMode,
    val status: ExportStatus,
    val progress: Int,
    val messages: Int,
    val documents: Int,
    val warnings: List<String>,
    val error: String,
    val file: String,
    val size: Long,
    val expires: String,
    val created: String,
) {
    fun available(now: Instant) = status == ExportStatus.SUCCEEDED && file.isNotBlank() && size > 0 &&
        parseWorkflowInstant(expires)?.isAfter(now) == true
}

internal fun parseExport(row: JsonObject, owner: String, run: String): WorkflowExport {
    fun field(name: String) = row[name]?.jsonPrimitive?.contentOrNull.orEmpty()
    fun number(name: String) = field(name).toInt().also { require(it >= 0) }
    require(field("owner") == owner && field("run") == run) { "导出记录与当前账号或版本不符" }
    return WorkflowExport(
        id = field("id").also { require(recordId.matches(it)) },
        mode = ExportMode.entries.single { it.wire == field("contentMode") },
        status = ExportStatus.entries.single { it.name.lowercase() == field("status") },
        progress = number("progress").also { require(it <= 100) },
        messages = number("messageCount"),
        documents = number("documentCount"),
        warnings = row["warnings"]?.takeUnless { it is JsonNull }?.jsonArray.orEmpty().map { it.jsonPrimitive.content },
        error = field("error"),
        file = field("file"),
        size = field("fileSize").toLong().also { require(it in 0..MAX_BYTES) },
        expires = field("expiresAt"),
        created = field("created"),
    )
}

internal fun copyExport(input: InputStream, output: OutputStream, expected: Long, checkActive: () -> Unit) {
    require(expected in 1..MAX_BYTES)
    val buffer = ByteArray(64 * 1024)
    var count = 0L
    while (true) {
        checkActive()
        val read = input.read(buffer)
        if (read < 0) break
        count += read
        check(count <= expected) { "下载大小异常，请重试" }
        output.write(buffer, 0, read)
    }
    check(count == expected) { "下载不完整，请重试" }
}

/** Bound to the selected run version for the lifetime of its sheet. */
internal class WorkflowExports(private val repo: WorkflowRepository, private val run: WorkflowRun) {
    private val session = repo.session.value
    private val client by lazy {
        OkHttpClient.Builder().followRedirects(false).callTimeout(120, TimeUnit.SECONDS).build()
    }

    private fun checkedSession(): WorkflowSession {
        check(session != null && session === repo.session.value && session.userId == run.owner) {
            "账号已切换，请重新打开导出"
        }
        return session
    }

    private suspend fun request(path: String, body: JsonObject? = null, query: Map<String, String> = emptyMap()): JsonObject {
        val current = checkedSession()
        val result = repo.executeJsonCancellable(
            current.baseUrl, path, if (body == null) "GET" else "POST", query, body, current.token,
        )
        checkedSession()
        return result.jsonObject
    }

    suspend fun list(page: Int): WorkflowListPage<WorkflowExport> {
        val rows = request(EXPORT_PATH, query = mapOf(
            "filter" to "owner=\"${repo.quoteFilter(run.owner)}\" && run=\"${repo.quoteFilter(run.id)}\"",
            "sort" to "-created,-id", "page" to page.toString(), "perPage" to "10",
        ))
        return repo.parseListPage(rows, page, 10) { parseExport(it, run.owner, run.id) }
    }

    suspend fun create(id: String, mode: ExportMode): WorkflowExport {
        require(recordId.matches(id))
        val body = buildJsonObject {
            put("id", id)
            put("owner", run.owner)
            put("run", run.id)
            put("contentMode", mode.wire)
            put("status", "queued")
        }
        val row = try {
            request(EXPORT_PATH, body)
        } catch (e: WorkflowApiException) {
            if (e.statusCode in listOf(401, 403, 429)) throw e
            // The server may have committed a POST before the response was lost.
            try {
                request("$EXPORT_PATH/$id")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                throw e
            }
        }
        return parseExport(row, run.owner, run.id).also { check(it.id == id && it.mode == mode) }
    }

    suspend fun save(row: WorkflowExport, cache: File, open: () -> OutputStream?) = withContext(Dispatchers.IO) {
        check(row.available(Instant.now())) { "文件已过期或尚未生成，请重新导出" }
        val token = request("/api/files/token", buildJsonObject {})["token"]?.jsonPrimitive?.contentOrNull
        check(!token.isNullOrBlank()) { "未取得文件下载权限" }
        val url = checkedSession().baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("api/files/aw_run_exports").addPathSegment(row.id).addPathSegment(row.file)
            .addQueryParameter("token", token).addQueryParameter("download", "1").build()
        val temp = File.createTempFile("workflow-", ".zip", cache)
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                check(response.isSuccessful) { "下载失败，请刷新记录或重新导出" }
                temp.outputStream().use { out ->
                    copyExport(response.body.byteStream(), out, row.size) { ensureActive() }
                }
            }
            ZipFile(temp).use { check(it.size() > 0) { "导出压缩包为空" } }
            checkedSession()
            ensureActive()
            checkNotNull(open()) { "无法写入所选位置" }.use { out ->
                temp.inputStream().use { it.copyTo(out) }
            }
        } finally {
            temp.delete()
        }
    }
}
