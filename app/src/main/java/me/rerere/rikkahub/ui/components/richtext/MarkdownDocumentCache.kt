package me.rerere.rikkahub.ui.components.richtext

import me.rerere.bettertext.markdown.MarkdownDocument
import me.rerere.bettertext.markdown.parseMarkdown

/**
 * 有上限的 LRU Markdown 解析缓存。
 *
 * [MarkdownDocument] 解析完成后不可变，可以在后台线程提前解析并通过多个组合共享复用。
 * LazyColumn 的行滑出屏幕后再滑回来时如果不走缓存，会在主线程上重新同步解析整段 Markdown，
 * 滚动时每隔一段就掉一帧。
 */
internal class MarkdownDocumentCache(
    private val maxChars: Int = 512 * 1024,
    private val maxEntries: Int = 128,
) {
    private val documents = LinkedHashMap<String, MarkdownDocument>(16, 0.75f, true)
    private var chars = 0

    fun peek(text: String): MarkdownDocument? = synchronized(documents) { documents[text] }

    fun getOrParse(text: String): MarkdownDocument {
        peek(text)?.let { return it }
        // 超大文本不占缓存，避免一次解析把其它常用消息全部挤出去。
        if (text.length > maxChars) return parseMarkdown(text)
        val parsed = parseMarkdown(text)
        synchronized(documents) {
            documents[text]?.let { return it }
            documents[text] = parsed
            chars += text.length
            while (chars > maxChars || documents.size > maxEntries) {
                val oldest = documents.keys.iterator()
                val key = oldest.next()
                chars -= key.length
                oldest.remove()
            }
        }
        return parsed
    }

    fun clear() {
        synchronized(documents) {
            documents.clear()
            chars = 0
        }
    }

    companion object {
        val shared = MarkdownDocumentCache()
    }
}
