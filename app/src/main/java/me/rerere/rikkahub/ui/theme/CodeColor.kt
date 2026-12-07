package me.rerere.rikkahub.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import me.rerere.bettertext.highlight.CodeHighlighter
import me.rerere.bettertext.highlight.HighlightToken

private data class CodeColors(
    val ink: Color,
    val comment: Color,
    val keyword: Color,
    val string: Color,
    val number: Color,
    val type: Color,
    val title: Color,
    val property: Color,
    val attr: Color,
    val punctuation: Color,
    val regexp: Color,
)

private val light = CodeColors(
    ink = Color(0xFF14181F),
    comment = Color(0xFF636A79),
    keyword = Color(0xFF8100C2),
    string = Color(0xFF007A00),
    number = Color(0xFF007575),
    type = Color(0xFFAD4800),
    title = Color(0xFF0051C2),
    property = Color(0xFFB80A18),
    attr = Color(0xFFBD0F1E),
    punctuation = Color(0xFF2B303B),
    regexp = Color(0xFF067906),
)

private val dark = CodeColors(
    ink = Color(0xFFEAECF0),
    comment = Color(0xFF949BA8),
    keyword = Color(0xFFCC7BF4),
    string = Color(0xFF9BE963),
    number = Color(0xFF5EEDED),
    type = Color(0xFFFBAD60),
    title = Color(0xFF70B8FF),
    property = Color(0xFFF47B85),
    attr = Color(0xFFF07580),
    punctuation = Color(0xFFD3D7DE),
    regexp = Color(0xFF96E35F),
)

internal fun codeLineNumberColor(darkMode: Boolean): Color = (if (darkMode) dark else light).comment

private val declarationKeywords = setOf("class", "interface", "type", "enum", "record", "struct")

internal fun highlightClaudeCode(
    highlighter: CodeHighlighter,
    code: String,
    language: String,
    darkMode: Boolean,
): AnnotatedString {
    val colors = if (darkMode) dark else light
    val tokens = highlighter.highlight(code, language)
    return buildAnnotatedString {
        var previous: HighlightToken? = null
        for (token in tokens) {
            val color = when ((token as? HighlightToken.Styled)?.type) {
                "keyword", "meta", "doctag" -> colors.keyword
                "variable.language" -> if (token.content == "console") colors.type else colors.keyword
                "comment" -> colors.comment
                "string", "subst", "addition" -> colors.string
                "number", "literal", "symbol", "char.escape", "link" -> colors.number
                "built_in", "type", "variable" -> colors.type
                // BetterText uses title.class both for declarations and bare type names.
                "title.class" -> if (previous?.content?.let(declarationKeywords::contains) == true) colors.title else colors.type
                "title", "title.function" -> colors.title
                "attr", "selector-id", "selector-class", "selector-attr", "selector-pseudo" -> colors.attr
                "attribute", "property", "name", "selector-tag", "deletion" -> colors.property
                "punctuation", "tag", "template-tag", "bullet" -> colors.punctuation
                "regexp" -> colors.regexp
                else -> colors.ink
            }
            withStyle(SpanStyle(color = color)) { append(token.content) }
            if (token.content.isNotBlank()) previous = token
        }
    }
}
