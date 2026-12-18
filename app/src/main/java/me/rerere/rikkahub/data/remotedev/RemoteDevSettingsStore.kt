package me.rerere.rikkahub.data.remotedev

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

const val DEFAULT_REMOTE_DEV_API_URL = "https://rikka-remote-agent.2212148739lbw.workers.dev"

fun normalizeRemoteDevBaseUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) throw IllegalArgumentException("请输入远程开发 Worker 地址")
    val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    val url = candidate.toHttpUrlOrNull() ?: throw IllegalArgumentException("Worker 地址格式无效")
    if (!url.username.isNullOrEmpty() || !url.password.isNullOrEmpty()) {
        throw IllegalArgumentException("Worker 地址不能包含账号或密码")
    }
    val local = url.host == "localhost" || url.host == "127.0.0.1" || url.host == "::1"
    if (url.scheme != "https" && !(url.scheme == "http" && local)) {
        throw IllegalArgumentException("Worker 地址必须使用 HTTPS，本机调试除外")
    }
    return url.newBuilder()
        .query(null)
        .fragment(null)
        .build()
        .toString()
        .trimEnd('/')
}

class RemoteDevSettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _workerBaseUrl = MutableStateFlow(loadWorkerBaseUrl())
    val workerBaseUrl: StateFlow<String> = _workerBaseUrl.asStateFlow()

    private val _lastSessionId = MutableStateFlow(prefs.getString(KEY_LAST_SESSION_ID, null)?.trim()?.ifEmpty { null })
    val lastSessionId: StateFlow<String?> = _lastSessionId.asStateFlow()

    fun updateWorkerBaseUrl(raw: String): Result<String> = runCatching {
        val normalized = normalizeRemoteDevBaseUrl(raw)
        prefs.edit { putString(KEY_WORKER_BASE_URL, normalized) }
        _workerBaseUrl.value = normalized
        normalized
    }

    fun setLastSessionId(id: String?) {
        val normalized = id?.trim()?.ifEmpty { null }
        if (_lastSessionId.value == normalized) return
        _lastSessionId.value = normalized
        prefs.edit {
            if (normalized == null) remove(KEY_LAST_SESSION_ID) else putString(KEY_LAST_SESSION_ID, normalized)
        }
    }

    private fun loadWorkerBaseUrl(): String {
        val stored = prefs.getString(KEY_WORKER_BASE_URL, null)?.trim().orEmpty()
        if (stored.isNotEmpty()) {
            return runCatching { normalizeRemoteDevBaseUrl(stored) }.getOrDefault(DEFAULT_REMOTE_DEV_API_URL)
        }
        return DEFAULT_REMOTE_DEV_API_URL
    }

    private companion object {
        const val PREFS_NAME = "remote_dev_prefs"
        const val KEY_WORKER_BASE_URL = "worker_base_url_v1"
        const val KEY_LAST_SESSION_ID = "last_session_id_v1"
    }
}
