package me.rerere.rikkahub.data.remotedev

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Saves downloaded remote artifacts into the shared Downloads collection on
 * Android 10+ and the app-specific Downloads directory on older devices.
 */
class RemoteDevArtifactStore(context: Context) {
    private val appContext = context.applicationContext

    suspend fun save(taskId: String, artifactPath: String, bytes: ByteArray): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = artifactFileName(taskId, artifactPath)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    saveToMediaStore(fileName, bytes)
                } else {
                    saveToAppDownloads(fileName, bytes)
                }
            }
        }

    private fun saveToMediaStore(fileName: String, bytes: ByteArray): String {
        val resolver = appContext.contentResolver
        val relativePath = Environment.DIRECTORY_DOWNLOADS + "/RikkaHub Remote Dev"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("无法在下载目录创建文件")
        try {
            resolver.openOutputStream(uri)?.use { output ->
                output.write(bytes)
                output.flush()
            } ?: error("无法写入下载文件")
            val ready = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, ready, null, null)
            return "$relativePath/$fileName"
        } catch (error: Exception) {
            try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            throw error
        }
    }

    private fun saveToAppDownloads(fileName: String, bytes: ByteArray): String {
        val base = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
        val directory = File(base, "remote-dev").apply { mkdirs() }
        var target = File(directory, fileName)
        var suffix = 1
        while (target.exists()) {
            target = File(directory, "${fileName.substringBeforeLast('.')}-$suffix.${fileName.substringAfterLast('.', "bin")}")
            suffix += 1
        }
        target.writeBytes(bytes)
        return target.absolutePath
    }

    private fun artifactFileName(taskId: String, artifactPath: String): String {
        val raw = artifactPath.substringAfterLast('/').ifBlank { "artifact.bin" }
        val safe = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.').take(100).ifBlank { "artifact.bin" }
        val prefix = taskId.filter { it.isLetterOrDigit() }.take(8).ifBlank { "artifact" }
        return "rikka-$prefix-$safe"
    }
}
