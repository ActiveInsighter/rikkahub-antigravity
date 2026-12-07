package me.rerere.rikkahub.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import me.rerere.bettertext.highlight.CodeHighlighter
import org.junit.Assert.assertEquals
import org.junit.Test

class ClaudeCodeColorsTest {
    private val highlighter = CodeHighlighter()

    @Test
    fun distinguishesDeclarationsFromBareTypes() {
        val source = "interface User { id: number; }\nRunNode { type:'run' }"
        val result = highlightClaudeCode(highlighter, source, "typescript", darkMode = false)

        assertEquals(source, result.text)
        assertEquals(Color(0xFF8100C2), result.colorOf("interface"))
        assertEquals(Color(0xFF0051C2), result.colorOf("User"))
        assertEquals(Color(0xFFAD4800), result.colorOf("RunNode"))
        assertEquals(Color(0xFFAD4800), result.colorOf("number"))
        assertEquals(Color(0xFFBD0F1E), result.colorOf("id"))
        assertEquals(Color(0xFF007A00), result.colorOf("'run'"))
    }

    @Test
    fun mapsJavaScriptBuiltinsAndPreservesMultilineSyntax() {
        val source = "const sum = (a, b) => a + b;\nconsole.log(sum(2, 3)); /* note\ncontinued */"
        val result = highlightClaudeCode(highlighter, source, "javascript", darkMode = false)

        assertEquals(source, result.text)
        assertEquals(Color(0xFFAD4800), result.colorOf("console"))
        assertEquals(Color(0xFF0051C2), result.colorOf("log"))
        assertEquals(Color(0xFF007575), result.colorOf("2"))
        assertEquals(codeLineNumberColor(false), result.colorOf("continued"))
    }

    @Test
    fun switchesSyntaxColorsInDarkModeAndRetainsPlainText() {
        val source = "const value = 'text';"
        val result = highlightClaudeCode(highlighter, source, "javascript", darkMode = true)

        assertEquals(Color(0xFFCC7BF4), result.colorOf("const"))
        assertEquals(Color(0xFF9BE963), result.colorOf("'text'"))
        assertEquals(source, highlightClaudeCode(highlighter, source, "unknown-language", darkMode = true).text)
    }

    private fun AnnotatedString.colorOf(fragment: String): Color {
        val index = text.indexOf(fragment)
        return spanStyles.first { index in it.start until it.end }.item.color
    }
}
