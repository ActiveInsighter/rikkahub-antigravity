package me.rerere.rikkahub.data.codeeditor

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.rerere.rikkahub.utils.JsonInstant

private const val CODE_EDITOR_PREFS_NAME = "code_editor_prefs"
private const val KEY_SETTINGS = "settings"
private const val KEY_DRAFT_PREFIX = "draft_"
private const val KEY_STDIN_PREFIX = "stdin_"

class CodeEditorStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(CODE_EDITOR_PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<CodeEditorSettings> = _settings.asStateFlow()

    private fun loadSettings(): CodeEditorSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return CodeEditorSettings()
        return runCatching {
            JsonInstant.decodeFromString<CodeEditorSettings>(raw)
        }.getOrDefault(CodeEditorSettings())
    }

    fun updateSettings(transform: (CodeEditorSettings) -> CodeEditorSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit {
            putString(KEY_SETTINGS, JsonInstant.encodeToString(updated))
        }
    }

    fun loadDraft(compilerId: String): String? =
        prefs.getString("$KEY_DRAFT_PREFIX$compilerId", null)

    fun saveDraft(compilerId: String, code: String) {
        prefs.edit {
            putString("$KEY_DRAFT_PREFIX$compilerId", code)
        }
    }

    fun clearDraft(compilerId: String) {
        prefs.edit {
            remove("$KEY_DRAFT_PREFIX$compilerId")
        }
    }

    fun loadStdin(compilerId: String): String =
        prefs.getString("$KEY_STDIN_PREFIX$compilerId", null).orEmpty()

    fun saveStdin(compilerId: String, stdin: String) {
        prefs.edit {
            putString("$KEY_STDIN_PREFIX$compilerId", stdin)
        }
    }
}
