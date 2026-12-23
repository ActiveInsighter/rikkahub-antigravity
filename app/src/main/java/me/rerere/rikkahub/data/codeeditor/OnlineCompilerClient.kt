package me.rerere.rikkahub.data.codeeditor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import me.rerere.common.http.await
import me.rerere.rikkahub.utils.JsonInstant
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class OnlineCompilerClient(
    private val http: OkHttpClient,
) {
    suspend fun fetchCompilers(): List<CompilerInfo> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$ONLINE_COMPILER_BASE_URL/api/compilers/")
            .get()
            .build()

        http.newCall(request).await().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) {
                throw IOException("获取编译器列表失败 (HTTP ${response.code})")
            }
            val root = parseJsonObjectOrNull(body) ?: throw IOException("编译器列表格式异常")
            val array = root["compilers"] as? JsonArray ?: throw IOException("未返回 compilers 字段")
            array.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj.stringOrNull("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = obj.stringOrNull("name")?.takeIf { it.isNotBlank() } ?: id
                val pkgs = (obj["packages"] as? JsonArray)?.mapNotNull { pkgEl ->
                    val pkgObj = pkgEl as? JsonObject ?: return@mapNotNull null
                    val pkgName = pkgObj.stringOrNull("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    CompilerPackage(
                        name = pkgName,
                        version = pkgObj.stringOrNull("version").orEmpty(),
                    )
                }.orEmpty()
                CompilerInfo(id = id, name = name, packages = pkgs)
            }
        }
    }

    suspend fun runCode(
        apiKey: String,
        compilerName: String,
        request: CodeRunRequest,
    ): CodeRunResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            throw IOException("请先在设置中填写 OnlineCompiler API Key")
        }

        val payload = buildJsonObject {
            put("compiler", request.compiler)
            put("code", request.code)
            if (request.input.isNotEmpty()) {
                put("input", request.input)
            }
            request.timeLimit?.let { put("time_limit", it.coerceIn(1, 30)) }
            request.memoryLimit?.let { put("memory_limit", it.coerceIn(64, 2048)) }
        }

        val httpRequest = Request.Builder()
            .url("$ONLINE_COMPILER_BASE_URL/api/run-code-sync/")
            .header("Authorization", trimmedKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        http.newCall(httpRequest).await().use { response ->
            val body = response.body.string()
            val json = parseJsonObjectOrNull(body)
            if (!response.isSuccessful) {
                val detail = json?.stringOrNull("detail")
                    ?: json?.stringOrNull("error")
                    ?: json?.stringOrNull("message")
                val friendly = when (response.code) {
                    401, 403 -> detail?.takeIf { it.isNotBlank() } ?: "API Key 无效或无权限 (HTTP ${response.code})"
                    429 -> detail?.takeIf { it.isNotBlank() } ?: "请求过于频繁，请稍后再试 (HTTP 429)"
                    400 -> detail?.takeIf { it.isNotBlank() } ?: "请求参数错误 (HTTP 400)"
                    else -> detail?.takeIf { it.isNotBlank() } ?: "云端执行失败 (HTTP ${response.code})"
                }
                throw IOException(friendly)
            }

            if (json == null) {
                throw IOException("云端返回内容无法解析")
            }

            CodeRunResult(
                output = json.stringOrNull("output").orEmpty(),
                error = json.stringOrNull("error").orEmpty(),
                status = json.stringOrNull("status").orEmpty().ifBlank { "unknown" },
                exitCode = json.intOrNull("exit_code"),
                signal = json.stringOrNull("signal"),
                truncated = json.booleanOrNull("truncated") == true,
                timeSec = json.stringOrNull("time"),
                memoryKb = json.stringOrNull("memory"),
                totalSec = json.stringOrNull("total"),
                compilerId = request.compiler,
                compilerName = compilerName,
                executedAtMs = System.currentTimeMillis(),
            )
        }
    }

    private fun parseJsonObjectOrNull(raw: String): JsonObject? {
        if (raw.isBlank()) return null
        return runCatching { JsonInstant.parseToJsonElement(raw).jsonObject }.getOrNull()
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.intOrNull(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.booleanOrNull(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    companion object {
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
