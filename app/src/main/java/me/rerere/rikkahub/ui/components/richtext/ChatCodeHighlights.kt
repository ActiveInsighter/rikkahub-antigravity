package me.rerere.rikkahub.ui.components.richtext

import androidx.collection.LruCache
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.bettertext.highlight.CodeHighlighter
import me.rerere.bettertext.highlight.HighlightTextColorPalette

internal data class HighlightKey(
    val code: String,
    val language: String,
    val colors: HighlightTextColorPalette,
)

internal class ChatCodeHighlights {
    private val results = LruCache<HighlightKey, AnnotatedString>(32)

    fun get(key: HighlightKey): AnnotatedString? = results[key]

    suspend fun highlight(key: HighlightKey, retain: Boolean): AnnotatedString = withContext(worker) {
        results[key] ?: runCatching {
            engine.highlightToAnnotatedString(key.code, key.language, key.colors)
        }.getOrElse { AnnotatedString(key.code) }.also {
            if (retain) results.put(key, it)
        }
    }

    private companion object {
        // BetterText's compiled matchers are stateful. Never use the UI engine
        // from a worker or let two background requests run on this one at once.
        val worker = Dispatchers.Default.limitedParallelism(1)
        val engine by lazy { CodeHighlighter() }
    }
}
