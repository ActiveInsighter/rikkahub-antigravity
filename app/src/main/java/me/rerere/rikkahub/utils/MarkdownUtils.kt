package me.rerere.rikkahub.utils

import me.rerere.bettertext.markdown.MarkdownBlock
import me.rerere.bettertext.markdown.MarkdownInline
import me.rerere.bettertext.markdown.parseMarkdown

/**
 * 移除字符串中的 Markdown 格式，得到用于朗读的纯文本
 *
 * 复用渲染用的 [parseMarkdown]，哪些内容算 HTML 标签、链接或代码都和界面上显示的一致，
 * 不会把 `x<y && y>0` 这种正文当成标签删掉。代码、公式和图片不朗读。
 * 输出是已解码的纯文本，不要再对结果调用一次，否则 `&lt;tag&gt;` 解码出的文字会被当成标签。
 * @return 移除Markdown格式后的纯文本
 */
fun String.stripMarkdown(): String {
    return buildString { appendBlocks(parseMarkdown(this@stripMarkdown).blocks) }
        // 去掉代码等内容后会留下空行和连续空格
        .replace(Regex("[ \t]*\n\\s*"), "\n")
        .replace(Regex("[ \t]{2,}"), " ")
        .trim()
}

private fun StringBuilder.appendBlocks(blocks: List<MarkdownBlock>) {
    for (block in blocks) {
        when (block) {
            is MarkdownBlock.Paragraph -> appendInlines(block.content)
            is MarkdownBlock.Heading -> appendInlines(block.content)
            is MarkdownBlock.Quote -> appendBlocks(block.children)
            is MarkdownBlock.ListBlock -> block.items.forEach { appendBlocks(it.children) }
            is MarkdownBlock.Table -> (listOf(block.header) + block.rows).forEach { row ->
                row.forEach { cell ->
                    appendInlines(cell.content)
                    append(' ')
                }
                append('\n')
            }

            is MarkdownBlock.Details -> {
                appendInlines(block.summary)
                append('\n')
                appendBlocks(block.children)
            }

            is MarkdownBlock.Container -> appendBlocks(block.children)
            is MarkdownBlock.CodeBlock, MarkdownBlock.Divider -> Unit
        }
        append('\n')
    }
}

private fun StringBuilder.appendInlines(nodes: List<MarkdownInline>) {
    for (node in nodes) {
        when (node) {
            is MarkdownInline.Text -> append(node.text)
            is MarkdownInline.Styled -> appendInlines(node.children)
            is MarkdownInline.Link -> appendInlines(node.children)
            is MarkdownInline.Code, is MarkdownInline.Image, is MarkdownInline.Math -> Unit
        }
    }
}

/**
 * 从后往前查找最后一个整行加粗的文本（`**标题**`）并返回其中的内容。
 *
 * 思考内容在流式输出时会不断增长，这里直接倒序扫描原始字符串，不拆出整份行列表、
 * 也不为每一行重新编译正则，避免在每次组合或计时刷新时产生大量临时对象。
 */
fun String.extractThinkingTitle(): String? {
    var end = length
    while (true) {
        var separator = -1
        var index = end - 1
        while (index >= 0) {
            val c = this[index]
            if (c == '\n' || c == '\r') {
                separator = index
                break
            }
            index--
        }
        var lineStart = separator + 1
        var lineEnd = end
        while (lineStart < lineEnd && this[lineStart].isWhitespace()) lineStart++
        while (lineEnd > lineStart && this[lineEnd - 1].isWhitespace()) lineEnd--
        if (lineEnd - lineStart >= 5 &&
            this[lineStart] == '*' && this[lineStart + 1] == '*' &&
            this[lineEnd - 1] == '*' && this[lineEnd - 2] == '*'
        ) {
            // 与 ^\*\*(.+?)\*\*$ 匹配整行的结果一致：首次遇到这样的行就返回，内容为空也返回 null
            return substring(lineStart + 2, lineEnd - 2).trim().takeUnless { it.isBlank() }
        }
        if (separator < 0) return null
        end = if (this[separator] == '\n' && separator > 0 && this[separator - 1] == '\r') {
            separator - 1
        } else {
            separator
        }
    }
}
