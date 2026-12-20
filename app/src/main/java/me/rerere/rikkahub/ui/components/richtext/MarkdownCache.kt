package me.rerere.rikkahub.ui.components.richtext

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.bettertext.highlight.HighlightTextColorPalette
import me.rerere.bettertext.highlight.LocalCodeHighlighter
import me.rerere.bettertext.highlight.MAX_HIGHLIGHTED_LENGTH
import me.rerere.bettertext.latex.LatexLayout
import me.rerere.bettertext.latex.LatexSettings
import me.rerere.bettertext.markdown.MarkdownDocument
import me.rerere.bettertext.markdown.MarkdownStreamParser

private class SimpleLruCache<K, V>(private val maxEntries: Int) {
    private val map = object : LinkedHashMap<K, V>(maxEntries.coerceAtMost(64), 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxEntries
    }

    @Synchronized
    fun get(key: K): V? = map[key]

    @Synchronized
    fun put(key: K, value: V) {
        map[key] = value
    }
}

/**
 * 缓存已完成（非流式）的 Markdown 解析结果，避免滚动回看消息时在主线程重复解析。
 */
internal object MarkdownDocumentCache {
    private data class Key(val content: String, val softBreakAsLineBreak: Boolean)

    private val cache = SimpleLruCache<Key, MarkdownDocument>(256)

    fun getIfPresent(content: String, softBreakAsLineBreak: Boolean = true): MarkdownDocument? =
        cache.get(Key(content, softBreakAsLineBreak))

    fun getOrParse(content: String, softBreakAsLineBreak: Boolean = true): MarkdownDocument {
        val key = Key(content, softBreakAsLineBreak)
        cache.get(key)?.let { return it }
        val parsed = MarkdownStreamParser(softBreakAsLineBreak = softBreakAsLineBreak)
            .parse(content, streaming = false)
        cache.put(key, parsed)
        return parsed
    }

    fun put(content: String, document: MarkdownDocument, softBreakAsLineBreak: Boolean = true) {
        cache.put(Key(content, softBreakAsLineBreak), document)
    }
}

/**
 * 缓存代码高亮结果，避免代码块滚入视口时在主线程同步执行正则分词导致掉帧。
 * 未命中时首帧立即渲染同字体等宽纯文本（高度完全一致，无抖动），后台高亮完成后平滑替换着色。
 */
internal object HighlightedCodeCache {
    private data class Key(
        val code: String,
        val language: String,
        val palette: HighlightTextColorPalette,
    )

    private val cache = SimpleLruCache<Key, AnnotatedString>(512)

    fun get(code: String, language: String, palette: HighlightTextColorPalette): AnnotatedString? =
        cache.get(Key(code, language, palette))

    fun put(code: String, language: String, palette: HighlightTextColorPalette, result: AnnotatedString) {
        cache.put(Key(code, language, palette), result)
    }
}

@Composable
internal fun rememberAsyncHighlightedCode(
    code: String,
    language: String,
    colors: HighlightTextColorPalette = HighlightTextColorPalette.Default,
): AnnotatedString {
    val highlighter = LocalCodeHighlighter.current
    if (code.isEmpty() || code.length > MAX_HIGHLIGHTED_LENGTH) {
        return remember(code) { AnnotatedString(code) }
    }
    val cached = remember(code, language, colors) {
        HighlightedCodeCache.get(code, language, colors)
    }
    if (cached != null) return cached

    val plain = remember(code) { AnnotatedString(code) }
    val highlighted by produceState(initialValue = plain, code, language, colors, highlighter) {
        val result = withContext(Dispatchers.Default) {
            HighlightedCodeCache.get(code, language, colors)
                ?: highlighter.highlightToAnnotatedString(code, language, colors).also {
                    HighlightedCodeCache.put(code, language, colors, it)
                }
        }
        value = result
    }
    return highlighted
}

/**
 * 缓存块级 LaTeX 排版结果，避免滚动经过公式块时在主线程反复解析。
 */
internal object DisplayMathLayoutCache {
    private val cache = SimpleLruCache<String, LatexLayout>(256)
    private val settings = LatexSettings(displayMode = true)

    fun getOrCreate(latex: String, context: Context): LatexLayout {
        cache.get(latex)?.let { return it }
        val appContext = context.applicationContext
        val layout = LatexLayout.create(latex, settings, appContext)
        cache.put(latex, layout)
        return layout
    }
}
