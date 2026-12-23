package me.rerere.rikkahub.ui.pages.codeeditor

import android.os.Bundle
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager
import io.github.rosemoe.sora.lang.analysis.SimpleAnalyzeManager
import io.github.rosemoe.sora.lang.completion.CompletionHelper
import io.github.rosemoe.sora.lang.completion.CompletionItemKind
import io.github.rosemoe.sora.lang.completion.CompletionPublisher
import io.github.rosemoe.sora.lang.completion.SimpleCompletionItem
import io.github.rosemoe.sora.lang.smartEnter.NewlineHandleResult
import io.github.rosemoe.sora.lang.smartEnter.NewlineHandler
import io.github.rosemoe.sora.lang.styling.MappedSpans
import io.github.rosemoe.sora.lang.styling.Styles
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.text.ContentReference
import io.github.rosemoe.sora.widget.SymbolPairMatch
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import me.rerere.rikkahub.data.codeeditor.SyntaxFamily
import me.rerere.rikkahub.ui.theme.AppSurfaceTokens
import me.rerere.rikkahub.ui.theme.AtomOneDarkPalette
import me.rerere.rikkahub.ui.theme.AtomOneLightPalette

internal class RikkaSoraColorScheme(
    private val dark: Boolean,
    private val colorScheme: ColorScheme,
    private val surfaceTokens: AppSurfaceTokens,
) : EditorColorScheme(dark) {

    init {
        applyPalette()
    }

    private fun applyPalette() {
        val syntax = if (dark) AtomOneDarkPalette else AtomOneLightPalette
        val editorBg = surfaceTokens.contentSheet
        // Borderless unified canvas: gutter blends seamlessly with editor surface
        val gutterBg = editorBg
        val currentLineBg = if (dark) {
            colorScheme.primary.copy(alpha = 0.065f)
        } else {
            colorScheme.primary.copy(alpha = 0.042f)
        }
        val selectionBg = colorScheme.primary.copy(alpha = if (dark) 0.28f else 0.18f)
        val matchedBg = colorScheme.tertiary.copy(alpha = if (dark) 0.25f else 0.18f)

        // Editor chrome & surfaces (borderless, no harsh gutter divider)
        setColor(WHOLE_BACKGROUND, editorBg.toArgb())
        setColor(LINE_NUMBER_BACKGROUND, gutterBg.toArgb())
        setColor(LINE_DIVIDER, Color.Transparent.toArgb())
        setColor(LINE_NUMBER, surfaceTokens.inkMuted.copy(alpha = 0.58f).toArgb())
        setColor(LINE_NUMBER_CURRENT, colorScheme.primary.toArgb())
        setColor(LINE_NUMBER_PANEL, colorScheme.primaryContainer.toArgb())
        setColor(LINE_NUMBER_PANEL_TEXT, colorScheme.onPrimaryContainer.toArgb())
        setColor(CURRENT_LINE, currentLineBg.toArgb())
        setColor(TEXT_NORMAL, surfaceTokens.inkPrimary.toArgb())
        setColor(SELECTION_INSERT, colorScheme.primary.toArgb())
        setColor(SELECTION_HANDLE, colorScheme.primary.toArgb())
        setColor(SELECTED_TEXT_BACKGROUND, selectionBg.toArgb())
        setColor(MATCHED_TEXT_BACKGROUND, matchedBg.toArgb())
        setColor(HIGHLIGHTED_DELIMITERS_BACKGROUND, matchedBg.toArgb())
        setColor(HIGHLIGHTED_DELIMITERS_FOREGROUND, colorScheme.primary.toArgb())
        setColor(HIGHLIGHTED_DELIMITERS_UNDERLINE, colorScheme.primary.toArgb())
        setColor(BLOCK_LINE, surfaceTokens.hairline.toArgb())
        setColor(BLOCK_LINE_CURRENT, colorScheme.primary.copy(alpha = 0.55f).toArgb())
        setColor(SIDE_BLOCK_LINE, surfaceTokens.hairline.toArgb())
        setColor(SCROLL_BAR_THUMB, surfaceTokens.inkMuted.copy(alpha = 0.35f).toArgb())
        setColor(SCROLL_BAR_THUMB_PRESSED, colorScheme.primary.copy(alpha = 0.65f).toArgb())
        setColor(SCROLL_BAR_TRACK, Color.Transparent.toArgb())
        setColor(NON_PRINTABLE_CHAR, surfaceTokens.inkMuted.copy(alpha = 0.35f).toArgb())

        // Completion popup & action window
        setColor(COMPLETION_WND_BACKGROUND, surfaceTokens.cardMuted.toArgb())
        setColor(COMPLETION_WND_CORNER, surfaceTokens.hairline.toArgb())
        setColor(COMPLETION_WND_TEXT_PRIMARY, surfaceTokens.inkPrimary.toArgb())
        setColor(COMPLETION_WND_TEXT_SECONDARY, surfaceTokens.inkSecondary.toArgb())
        setColor(COMPLETION_WND_TEXT_MATCHED, colorScheme.primary.toArgb())
        setColor(COMPLETION_WND_ITEM_CURRENT, colorScheme.primaryContainer.copy(alpha = 0.65f).toArgb())
        setColor(TEXT_ACTION_WINDOW_BACKGROUND, surfaceTokens.cardMuted.toArgb())
        setColor(TEXT_ACTION_WINDOW_ICON_COLOR, surfaceTokens.inkPrimary.toArgb())

        // Syntax tokens (Atom One Dark / Light)
        setColor(KEYWORD, syntax.keyword.toArgb())
        setColor(LITERAL, syntax.string.toArgb())
        setColor(COMMENT, syntax.comment.toArgb())
        setColor(OPERATOR, syntax.operator.toArgb())
        setColor(FUNCTION_NAME, syntax.function.toArgb())
        setColor(IDENTIFIER_NAME, syntax.className.toArgb())
        setColor(IDENTIFIER_VAR, syntax.property.toArgb())
        setColor(ANNOTATION, syntax.number.toArgb())
        setColor(ATTRIBUTE_NAME, syntax.attrName.toArgb())
        setColor(ATTRIBUTE_VALUE, syntax.attrValue.toArgb())
        setColor(HTML_TAG, syntax.tag.toArgb())
    }
}

private data class SyntaxSpec(
    val keywords: Set<String>,
    val builtins: Set<String>,
    val hashComment: Boolean = false,
    val slashComment: Boolean = true,
    val dashComment: Boolean = false,
    val blockComment: Boolean = true,
    val caseInsensitiveKeywords: Boolean = false,
    val colonIndent: Boolean = false,
)

internal class UniversalCodeLanguage(
    private val family: SyntaxFamily,
) : EmptyLanguage() {

    private val spec: SyntaxSpec = syntaxSpecFor(family)
    private val analyzer = UniversalAnalyzeManager(spec)
    private val symbolPairs = SymbolPairMatch.DefaultSymbolPairs()
    private val newlineHandlers = arrayOf<NewlineHandler>(
        BraceNewlineHandler(),
        ColonNewlineHandler(enabled = spec.colonIndent),
    )

    override fun getAnalyzeManager(): AnalyzeManager = analyzer

    override fun getSymbolPairs(): SymbolPairMatch = symbolPairs

    override fun getNewlineHandlers(): Array<NewlineHandler> = newlineHandlers

    override fun useTab(): Boolean = false

    override fun getIndentAdvance(content: ContentReference, line: Int, column: Int): Int {
        val text = content.getLine(line).substring(0, column.coerceIn(0, content.getLine(line).length)).trimEnd()
        return when {
            text.endsWith("{") || text.endsWith("(") || text.endsWith("[") -> 4
            spec.colonIndent && text.endsWith(":") -> 4
            else -> 0
        }
    }

    override fun requireAutoComplete(
        content: ContentReference,
        position: CharPosition,
        publisher: CompletionPublisher,
        extraArguments: Bundle,
    ) {
        val prefix = CompletionHelper.computePrefix(content, position) { ch ->
            ch.isLetterOrDigit() || ch == '_'
        }
        if (prefix.isEmpty()) return

        val lowerPrefix = prefix.lowercase()
        spec.keywords.forEach { kw ->
            if (kw.lowercase().startsWith(lowerPrefix) && kw != prefix) {
                publisher.addItem(
                    SimpleCompletionItem(kw, "keyword", prefix.length, kw)
                        .kind(CompletionItemKind.Keyword),
                )
            }
        }
        spec.builtins.forEach { builtin ->
            if (builtin.lowercase().startsWith(lowerPrefix) && builtin != prefix) {
                publisher.addItem(
                    SimpleCompletionItem(builtin, "builtin", prefix.length, builtin)
                        .kind(CompletionItemKind.Function),
                )
            }
        }
    }

    override fun destroy() {
        analyzer.destroy()
    }
}

private class BraceNewlineHandler : NewlineHandler {
    override fun matchesRequirement(
        text: Content,
        position: CharPosition,
        style: Styles?,
    ): Boolean {
        val line = text.getLine(position.line)
        val col = position.column
        if (col <= 0 || col > line.length) return false
        val before = line.substring(0, col).trimEnd()
        val after = line.substring(col).trimStart()
        return before.endsWith("{") && after.startsWith("}")
    }

    override fun handleNewline(
        text: Content,
        position: CharPosition,
        style: Styles?,
        tabSize: Int,
    ): NewlineHandleResult {
        val line = text.getLine(position.line).toString()
        val baseIndent = line.takeWhile { it == ' ' || it == '\t' }
        val innerIndent = baseIndent + " ".repeat(tabSize.coerceAtLeast(2))
        val inserted = "\n$innerIndent\n$baseIndent"
        return NewlineHandleResult(inserted, baseIndent.length + 1)
    }
}

private class ColonNewlineHandler(
    private val enabled: Boolean,
) : NewlineHandler {
    override fun matchesRequirement(
        text: Content,
        position: CharPosition,
        style: Styles?,
    ): Boolean {
        if (!enabled) return false
        val line = text.getLine(position.line)
        val col = position.column.coerceIn(0, line.length)
        val before = line.substring(0, col).trimEnd()
        return before.endsWith(":") && !before.startsWith("#")
    }

    override fun handleNewline(
        text: Content,
        position: CharPosition,
        style: Styles?,
        tabSize: Int,
    ): NewlineHandleResult {
        val line = text.getLine(position.line).toString()
        val baseIndent = line.takeWhile { it == ' ' || it == '\t' }
        val nextIndent = baseIndent + " ".repeat(tabSize.coerceAtLeast(2))
        return NewlineHandleResult("\n$nextIndent", 0)
    }
}

private class UniversalAnalyzeManager(
    private val spec: SyntaxSpec,
) : SimpleAnalyzeManager<Unit>() {

    override fun analyze(
        text: StringBuilder,
        delegate: Delegate<Unit>,
    ): Styles {
        val styles = Styles()
        val spans = MappedSpans.Builder()

        val styleNormal = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)
        val styleKeyword = TextStyle.makeStyle(EditorColorScheme.KEYWORD, 0, true, false, false)
        val styleString = TextStyle.makeStyle(EditorColorScheme.LITERAL)
        val styleComment = TextStyle.makeStyle(EditorColorScheme.COMMENT, 0, false, true, false)
        val styleNumber = TextStyle.makeStyle(EditorColorScheme.ANNOTATION)
        val styleOperator = TextStyle.makeStyle(EditorColorScheme.OPERATOR)
        val styleFunction = TextStyle.makeStyle(EditorColorScheme.FUNCTION_NAME)
        val styleType = TextStyle.makeStyle(EditorColorScheme.IDENTIFIER_NAME)
        val styleAnnotation = TextStyle.makeStyle(EditorColorScheme.ATTRIBUTE_NAME)

        val len = text.length
        var i = 0
        var line = 0
        var col = 0
        var inBlockComment = false
        var tripleQuote: Char? = null

        while (i < len && !delegate.isCancelled) {
            val ch = text[i]

            if (ch == '\n') {
                spans.determine(line)
                line++
                col = 0
                i++
                continue
            }
            if (ch == '\r') {
                i++
                continue
            }

            // Inside multi-line block comment /* ... */
            if (inBlockComment) {
                spans.addIfNeeded(line, col, styleComment)
                if (ch == '*' && i + 1 < len && text[i + 1] == '/') {
                    inBlockComment = false
                    i += 2
                    col += 2
                } else {
                    i++
                    col++
                }
                continue
            }

            // Inside triple-quoted string (Python/Kotlin)
            val tq = tripleQuote
            if (tq != null) {
                spans.addIfNeeded(line, col, styleString)
                if (ch == '\\' && i + 1 < len && text[i + 1] != '\n') {
                    i += 2
                    col += 2
                } else if (ch == tq && i + 2 < len && text[i + 1] == tq && text[i + 2] == tq) {
                    tripleQuote = null
                    i += 3
                    col += 3
                } else {
                    i++
                    col++
                }
                continue
            }

            // Block comment start /*
            if (spec.blockComment && ch == '/' && i + 1 < len && text[i + 1] == '*') {
                spans.addIfNeeded(line, col, styleComment)
                inBlockComment = true
                i += 2
                col += 2
                continue
            }

            // Line comments: //, #, --
            val isSlashLineComment = spec.slashComment && ch == '/' && i + 1 < len && text[i + 1] == '/'
            val isHashLineComment = spec.hashComment && ch == '#'
            val isDashLineComment = spec.dashComment && ch == '-' && i + 1 < len && text[i + 1] == '-'
            if (isSlashLineComment || isHashLineComment || isDashLineComment) {
                spans.addIfNeeded(line, col, styleComment)
                while (i < len && text[i] != '\n' && text[i] != '\r') {
                    i++
                    col++
                }
                continue
            }

            // Preprocessor directive (#include, #define) for C/C++
            if (!spec.hashComment && ch == '#' && col == 0) {
                spans.addIfNeeded(line, col, styleAnnotation)
                i++
                col++
                while (i < len && (text[i].isLetterOrDigit() || text[i] == '_')) {
                    i++
                    col++
                }
                continue
            }

            // Annotations / Decorators (@Override, @dataclass)
            if (ch == '@' && i + 1 < len && (text[i + 1].isLetter() || text[i + 1] == '_')) {
                spans.addIfNeeded(line, col, styleAnnotation)
                i++
                col++
                while (i < len && (text[i].isLetterOrDigit() || text[i] == '_')) {
                    i++
                    col++
                }
                continue
            }

            // Triple-quoted strings
            if ((ch == '"' || ch == '\'') && i + 2 < len && text[i + 1] == ch && text[i + 2] == ch) {
                spans.addIfNeeded(line, col, styleString)
                tripleQuote = ch
                i += 3
                col += 3
                continue
            }

            // Quoted strings (", ', `)
            if (ch == '"' || ch == '\'' || ch == '`') {
                spans.addIfNeeded(line, col, styleString)
                val quote = ch
                i++
                col++
                while (i < len && text[i] != '\n' && text[i] != '\r') {
                    val c = text[i]
                    if (c == '\\' && i + 1 < len && text[i + 1] != '\n') {
                        i += 2
                        col += 2
                        continue
                    }
                    i++
                    col++
                    if (c == quote) break
                }
                continue
            }

            // Numbers
            if (ch.isDigit()) {
                spans.addIfNeeded(line, col, styleNumber)
                i++
                col++
                while (i < len && (text[i].isLetterOrDigit() || text[i] == '.' || text[i] == '_')) {
                    i++
                    col++
                }
                continue
            }

            // Identifiers, keywords, types, function calls
            if (ch.isLetter() || ch == '_' || ch == '$') {
                val startIdx = i
                val startCol = col
                i++
                col++
                while (i < len && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '!')) {
                    i++
                    col++
                }
                val word = text.substring(startIdx, i)
                val lookup = if (spec.caseInsensitiveKeywords) word.uppercase() else word
                var nextNonSpace = i
                while (nextNonSpace < len && text[nextNonSpace] == ' ') nextNonSpace++
                val isCall = nextNonSpace < len && text[nextNonSpace] == '('

                val tokenStyle = when {
                    lookup in spec.keywords -> styleKeyword
                    lookup in spec.builtins -> styleType
                    isCall -> styleFunction
                    word.length > 1 && word[0].isUpperCase() && word.any { it.isLowerCase() } -> styleType
                    else -> styleNormal
                }
                spans.addIfNeeded(line, startCol, tokenStyle)
                continue
            }

            // Operators
            if (ch in OPERATORS) {
                spans.addIfNeeded(line, col, styleOperator)
                i++
                col++
                continue
            }

            // Default characters & whitespace
            spans.addIfNeeded(line, col, styleNormal)
            i++
            col++
        }

        spans.determine(line)
        spans.addNormalIfNull()
        styles.spans = spans.build()
        styles.finishBuilding()
        return styles
    }

    companion object {
        private val OPERATORS = setOf(
            '+', '-', '*', '/', '%', '=', '!', '<', '>', '&', '|', '^', '~', '?', ':',
        )
    }
}

private fun syntaxSpecFor(family: SyntaxFamily): SyntaxSpec = when (family) {
    SyntaxFamily.PYTHON -> SyntaxSpec(
        keywords = setOf(
            "and", "as", "assert", "async", "await", "break", "case", "class", "continue",
            "def", "del", "elif", "else", "except", "False", "finally", "for", "from",
            "global", "if", "import", "in", "is", "lambda", "match", "None", "nonlocal",
            "not", "or", "pass", "raise", "return", "True", "try", "while", "with", "yield",
        ),
        builtins = setOf(
            "print", "len", "range", "int", "float", "str", "bool", "list", "dict", "set",
            "tuple", "sum", "min", "max", "abs", "sorted", "enumerate", "zip", "map", "filter",
            "input", "open", "type", "isinstance", "super", "self", "cls", "math", "sys", "os",
        ),
        hashComment = true,
        slashComment = false,
        blockComment = false,
        colonIndent = true,
    )

    SyntaxFamily.C_LIKE -> SyntaxSpec(
        keywords = setOf(
            "auto", "bool", "break", "case", "catch", "char", "class", "const", "constexpr",
            "continue", "default", "delete", "do", "double", "else", "enum", "explicit", "extern",
            "false", "float", "for", "friend", "goto", "if", "inline", "int", "long", "namespace",
            "new", "noexcept", "nullptr", "NULL", "operator", "override", "private", "protected",
            "public", "register", "return", "short", "signed", "sizeof", "static", "struct",
            "switch", "template", "this", "throw", "true", "try", "typedef", "typename", "union",
            "unsigned", "using", "virtual", "void", "volatile", "while",
        ),
        builtins = setOf(
            "std", "cout", "cin", "cerr", "endl", "string", "vector", "map", "unordered_map",
            "set", "pair", "printf", "scanf", "malloc", "free", "size_t", "int32_t", "int64_t",
        ),
    )

    SyntaxFamily.JAVA -> SyntaxSpec(
        keywords = setOf(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
            "continue", "default", "do", "double", "else", "enum", "extends", "false", "final",
            "finally", "float", "for", "if", "implements", "import", "instanceof", "int",
            "interface", "long", "native", "new", "null", "package", "private", "protected",
            "public", "record", "return", "sealed", "short", "static", "super", "switch",
            "synchronized", "this", "throw", "throws", "transient", "true", "try", "var", "void",
            "volatile", "while", "yield",
        ),
        builtins = setOf(
            "String", "System", "List", "Map", "Set", "ArrayList", "HashMap", "Integer",
            "Double", "Boolean", "Object", "Optional", "Stream", "Math", "Arrays", "Collections",
        ),
    )

    SyntaxFamily.KOTLIN -> SyntaxSpec(
        keywords = setOf(
            "abstract", "actual", "annotation", "as", "break", "by", "catch", "class", "companion",
            "const", "constructor", "continue", "crossinline", "data", "do", "else", "enum",
            "expect", "external", "false", "final", "finally", "for", "fun", "if", "import", "in",
            "infix", "init", "inline", "inner", "interface", "internal", "is", "lateinit", "noinline",
            "null", "object", "open", "operator", "out", "override", "package", "private", "protected",
            "public", "reified", "return", "sealed", "super", "suspend", "tailrec", "this", "throw",
            "true", "try", "typealias", "val", "var", "vararg", "when", "where", "while",
        ),
        builtins = setOf(
            "println", "print", "listOf", "mutableListOf", "mapOf", "setOf", "arrayOf", "Int",
            "Long", "Double", "Float", "Boolean", "String", "Unit", "Any", "Nothing", "Pair", "Result",
        ),
    )

    SyntaxFamily.JS_TS -> SyntaxSpec(
        keywords = setOf(
            "as", "async", "await", "break", "case", "catch", "class", "const", "continue",
            "debugger", "declare", "default", "delete", "do", "else", "enum", "export", "extends",
            "false", "finally", "for", "from", "function", "if", "implements", "import", "in",
            "instanceof", "interface", "let", "new", "null", "of", "private", "protected", "public",
            "readonly", "return", "static", "super", "switch", "this", "throw", "true", "try",
            "type", "typeof", "undefined", "var", "void", "while", "yield",
        ),
        builtins = setOf(
            "console", "Math", "JSON", "Array", "Object", "String", "Number", "Boolean", "Promise",
            "Map", "Set", "Date", "RegExp", "Error", "process", "Deno", "fetch", "setTimeout",
        ),
    )

    SyntaxFamily.GO -> SyntaxSpec(
        keywords = setOf(
            "break", "case", "chan", "const", "continue", "default", "defer", "else", "fallthrough",
            "false", "for", "func", "go", "goto", "if", "import", "interface", "iota", "map", "nil",
            "package", "range", "return", "select", "struct", "switch", "true", "type", "var",
        ),
        builtins = setOf(
            "fmt", "len", "cap", "make", "new", "append", "copy", "delete", "panic", "recover",
            "int", "int64", "uint", "float64", "string", "bool", "byte", "rune", "error", "any",
        ),
    )

    SyntaxFamily.RUST -> SyntaxSpec(
        keywords = setOf(
            "as", "async", "await", "break", "const", "continue", "crate", "dyn", "else", "enum",
            "extern", "false", "fn", "for", "if", "impl", "in", "let", "loop", "match", "mod",
            "move", "mut", "pub", "ref", "return", "self", "Self", "static", "struct", "super",
            "trait", "true", "type", "unsafe", "use", "where", "while",
        ),
        builtins = setOf(
            "println!", "print!", "format!", "vec!", "eprintln!", "Vec", "String", "Option",
            "Result", "Some", "None", "Ok", "Err", "Box", "Rc", "Arc", "HashMap", "i32", "i64",
            "u32", "u64", "usize", "f64", "bool", "str", "char",
        ),
    )

    SyntaxFamily.SQL -> SyntaxSpec(
        keywords = setOf(
            "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE",
            "CREATE", "TABLE", "DROP", "ALTER", "INDEX", "VIEW", "JOIN", "INNER", "LEFT", "RIGHT",
            "OUTER", "ON", "GROUP", "BY", "ORDER", "ASC", "DESC", "HAVING", "LIMIT", "OFFSET",
            "AS", "AND", "OR", "NOT", "IN", "IS", "NULL", "PRIMARY", "KEY", "FOREIGN", "UNIQUE",
            "DEFAULT", "DISTINCT", "UNION", "ALL", "CASE", "WHEN", "THEN", "ELSE", "END", "WITH",
        ),
        builtins = setOf(
            "INTEGER", "INT", "TEXT", "VARCHAR", "REAL", "FLOAT", "DOUBLE", "BOOLEAN", "BLOB",
            "DATE", "TIMESTAMP", "COUNT", "SUM", "AVG", "MIN", "MAX", "COALESCE", "CAST",
        ),
        slashComment = false,
        dashComment = true,
        blockComment = true,
        caseInsensitiveKeywords = true,
    )

    SyntaxFamily.SHELL -> SyntaxSpec(
        keywords = setOf(
            "if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done", "case",
            "esac", "in", "function", "return", "exit", "local", "export", "readonly", "unset",
            "shift", "break", "continue", "true", "false",
        ),
        builtins = setOf(
            "echo", "printf", "read", "cd", "pwd", "ls", "cat", "grep", "awk", "sed", "find",
            "sort", "uniq", "wc", "head", "tail", "cut", "tr", "xargs", "curl", "jq", "env",
        ),
        hashComment = true,
        slashComment = false,
        blockComment = false,
    )

    SyntaxFamily.RUBY -> SyntaxSpec(
        keywords = setOf(
            "alias", "and", "begin", "break", "case", "class", "def", "defined?", "do", "else",
            "elsif", "end", "ensure", "false", "for", "if", "in", "module", "next", "nil", "not",
            "or", "redo", "rescue", "retry", "return", "self", "super", "then", "true", "undef",
            "unless", "until", "when", "while", "yield",
        ),
        builtins = setOf("puts", "print", "p", "gets", "require", "include", "Array", "Hash", "String"),
        hashComment = true,
        slashComment = false,
        blockComment = false,
    )

    SyntaxFamily.PHP -> SyntaxSpec(
        keywords = setOf(
            "abstract", "and", "array", "as", "break", "case", "catch", "class", "const",
            "continue", "default", "do", "echo", "else", "elseif", "enum", "extends", "false",
            "final", "finally", "fn", "for", "foreach", "function", "if", "implements", "include",
            "interface", "match", "namespace", "new", "null", "or", "private", "protected",
            "public", "readonly", "require", "return", "static", "switch", "throw", "trait",
            "true", "try", "use", "var", "while", "yield",
        ),
        builtins = setOf("array_map", "array_filter", "array_sum", "count", "strlen", "var_dump", "json_encode"),
        hashComment = true,
    )

    SyntaxFamily.LUA -> SyntaxSpec(
        keywords = setOf(
            "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto",
            "if", "in", "local", "nil", "not", "or", "repeat", "return", "then", "true", "until",
            "while",
        ),
        builtins = setOf("print", "pairs", "ipairs", "tonumber", "tostring", "type", "table", "string", "math"),
        slashComment = false,
        dashComment = true,
        blockComment = false,
    )

    SyntaxFamily.SWIFT -> SyntaxSpec(
        keywords = setOf(
            "actor", "as", "async", "await", "break", "case", "catch", "class", "continue",
            "default", "defer", "do", "else", "enum", "extension", "false", "for", "func", "guard",
            "if", "import", "in", "init", "internal", "is", "let", "nil", "open", "private",
            "protocol", "public", "repeat", "return", "self", "Self", "static", "struct", "super",
            "switch", "throw", "throws", "true", "try", "typealias", "var", "where", "while",
        ),
        builtins = setOf("print", "Int", "Double", "Float", "Bool", "String", "Array", "Dictionary", "Set", "Optional"),
    )

    SyntaxFamily.DART -> SyntaxSpec(
        keywords = setOf(
            "abstract", "as", "assert", "async", "await", "break", "case", "catch", "class",
            "const", "continue", "default", "do", "else", "enum", "extends", "extension", "false",
            "final", "finally", "for", "if", "implements", "import", "in", "is", "late", "mixin",
            "new", "null", "on", "override", "required", "return", "sealed", "static", "super",
            "switch", "this", "throw", "true", "try", "typedef", "var", "void", "while", "with", "yield",
        ),
        builtins = setOf("print", "int", "double", "num", "bool", "String", "List", "Map", "Set", "Future", "Stream"),
    )

    SyntaxFamily.CSHARP -> SyntaxSpec(
        keywords = setOf(
            "abstract", "as", "async", "await", "base", "bool", "break", "byte", "case", "catch",
            "char", "class", "const", "continue", "decimal", "default", "delegate", "do", "double",
            "else", "enum", "event", "false", "finally", "float", "for", "foreach", "if", "in",
            "int", "interface", "internal", "is", "lock", "long", "namespace", "new", "null",
            "object", "out", "override", "params", "private", "protected", "public", "readonly",
            "record", "ref", "return", "sealed", "short", "static", "string", "struct", "switch",
            "this", "throw", "true", "try", "typeof", "using", "var", "virtual", "void", "while", "yield",
        ),
        builtins = setOf("Console", "Math", "Enumerable", "List", "Dictionary", "Task", "String", "Guid", "DateTime"),
    )

    SyntaxFamily.PLAIN -> SyntaxSpec(
        keywords = emptySet(),
        builtins = emptySet(),
        hashComment = true,
    )
}
