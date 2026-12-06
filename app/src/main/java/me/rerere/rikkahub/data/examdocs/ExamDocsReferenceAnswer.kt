package me.rerere.rikkahub.data.examdocs

import me.rerere.bettertext.markdown.MarkdownBlock
import me.rerere.bettertext.markdown.MarkdownDocument
import me.rerere.bettertext.markdown.MarkdownInline
import me.rerere.bettertext.markdown.plainText

internal data class ExamDocsFormattedAnswer(
    val preview: List<ExamDocsSegment>,
    val remainingSolution: List<ExamDocsSegment>,
)

/**
 * The exporter writes a labeled Markdown preview at the top of each solution.
 * Use that parsed content for display; the separate JSON answer is for grading.
 */
internal fun formattedExamDocsBlankAnswer(
    solution: ExamDocsSegment.CustomBlock,
): ExamDocsFormattedAnswer? {
    val first = solution.blocks.firstOrNull() as? ExamDocsSegment.Markdown ?: return null
    val paragraph = first.document.blocks.singleOrNull() as? MarkdownBlock.Paragraph ?: return null
    val label = paragraph.content.firstOrNull() as? MarkdownInline.Styled ?: return null
    if (label.children.plainText().trim() !in setOf("答案：", "答案:")) return null

    val answer = paragraph.content.drop(1).dropWhile { it is MarkdownInline.Text && it.text.isBlank() }
    // Leave plain answers and old solution formats on their existing path.
    if (answer.none { it is MarkdownInline.Math }) return null

    return ExamDocsFormattedAnswer(
        preview = listOf(ExamDocsSegment.Markdown(MarkdownDocument("", listOf(MarkdownBlock.Paragraph(answer))))),
        remainingSolution = solution.blocks.drop(1),
    )
}
