package me.rerere.rikkahub.ui.components.richtext

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import me.rerere.bettertext.highlight.CodeHighlighter
import me.rerere.bettertext.highlight.HighlightTextColorPalette
import me.rerere.bettertext.highlight.LocalCodeHighlighter
import me.rerere.bettertext.highlight.MAX_HIGHLIGHTED_LENGTH

private data class HighlightCodeKey(
    val code: String,
    val language: String,
    val colors: HighlightTextColorPalette,
)

private object HighlightedCodeCache {
    private val entries = object : LinkedHashMap<HighlightCodeKey, AnnotatedString>(32, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<HighlightCodeKey, AnnotatedString>?,
        ): Boolean = size > 96
    }

    fun get(key: HighlightCodeKey): AnnotatedString? = synchronized(entries) { entries[key] }

    fun put(key: HighlightCodeKey, value: AnnotatedString) {
        synchronized(entries) { entries[key] = value }
    }
}

// BetterText 的 CodeHighlighter 不是线程安全的：主线程用 LocalCodeHighlighter，
// 后台高亮走独立单线程调度器和单独实例，避免并发共享同一个语法解析引擎。
private val highlightDispatcher by lazy {
    Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "rikka-code-highlight").apply { isDaemon = true }
    }.asCoroutineDispatcher()
}

private val backgroundHighlighter by lazy { CodeHighlighter() }

private const val SYNC_HIGHLIGHT_MAX_LENGTH = 600

private fun highlightWith(highlighter: CodeHighlighter, key: HighlightCodeKey): AnnotatedString =
    runCatching { highlighter.highlightToAnnotatedString(key.code, key.language, key.colors) }
        .getOrElse { AnnotatedString(key.code) }

/**
 * 带缓存、超长代码后台高亮的 `rememberHighlightedCode`。
 *
 * 普通代码语法高亮是纯 CPU 计算；LazyColumn 行每次滑入视口都同步重新高亮会在滚动时卡顿。
 * 小段代码直接主线程高亮并缓存；较长代码先用无色文本立即布局（颜色不影响排版，不会有跳动），
 * 后台线程高亮完成后再替换，结果同样进入 LRU 缓存。仍在流式输出的代码块（cacheable=false）
 * 不写入缓存，避免不断增长的半截代码挤占缓存。
 */
@Composable
internal fun rememberCachedHighlightedCode(
    code: String,
    language: String,
    colors: HighlightTextColorPalette,
    cacheable: Boolean = true,
): AnnotatedString {
    if (code.isEmpty()) return remember { AnnotatedString("") }
    if (code.length > MAX_HIGHLIGHTED_LENGTH) return remember(code) { AnnotatedString(code) }
    val key = remember(code, language, colors) { HighlightCodeKey(code, language, colors) }
    val highlighter = LocalCodeHighlighter.current
    val canHighlightSynchronously = cacheable && code.length <= SYNC_HIGHLIGHT_MAX_LENGTH
    val cached = remember(key) { HighlightedCodeCache.get(key) }
    val ready = cached ?: remember(key, highlighter) {
        if (canHighlightSynchronously) {
            highlightWith(highlighter, key).also { HighlightedCodeCache.put(key, it) }
        } else {
            null
        }
    }
    if (ready != null) return ready
    val plain = remember(key) { AnnotatedString(code) }
    val highlighted by produceState<AnnotatedString?>(
        initialValue = null,
        key1 = key,
        key2 = cacheable,
    ) {
        if (value == null) {
            value = withContext(highlightDispatcher) {
                (if (cacheable) HighlightedCodeCache.get(key) else null)
                    ?: highlightWith(backgroundHighlighter, key).also {
                        if (cacheable) HighlightedCodeCache.put(key, it)
                    }
            }
        }
    }
    return highlighted ?: plain
}
