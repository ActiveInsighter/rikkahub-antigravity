package me.rerere.rikkahub.ui.components.richtext

import android.content.ClipData
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import me.rerere.bettertext.highlight.CodeHighlighter
import me.rerere.bettertext.highlight.HighlightTextColorPalette
import me.rerere.bettertext.highlight.buildHighlightText
import me.rerere.bettertext.highlight.rememberHighlightedCode
import me.rerere.bettertext.text.BetterText
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowExpandDiagonal01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Code
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Download04
import me.rerere.hugeicons.stroke.MoreVertical
import me.rerere.hugeicons.stroke.Tick02
import me.rerere.hugeicons.stroke.View
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet
import me.rerere.rikkahub.ui.components.ui.rememberRikkaBottomSheetState
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.modifier.onClick
import me.rerere.rikkahub.ui.theme.AtomOneDarkPalette
import me.rerere.rikkahub.ui.theme.AtomOneLightPalette
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.ui.theme.JetbrainsMono
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.extendColors
import me.rerere.rikkahub.utils.toDp
import me.rerere.ui.webview.WebView
import me.rerere.ui.webview.WebViewContentCache
import me.rerere.ui.webview.rememberWebViewState

private const val COLLAPSE_LINES = 10

internal val CodeBlockShape = RoundedCornerShape(14.dp)

@Composable
internal fun codeBlockBackground(): Color =
    CustomColors.codeBackground

internal fun codeBlockTextStyle(ratio: Float = 1f): TextStyle =
    TextStyle(fontFamily = JetbrainsMono, fontSize = 14.sp * ratio, lineHeight = 21.sp * ratio)

@Composable
fun HighlightCodeBlock(
    code: String,
    language: String,
    modifier: Modifier = Modifier,
    completeCodeBlock: Boolean = true,
    svgPreviewByDefault: Boolean = false,
    showContainer: Boolean = true,
) {
    val darkMode = LocalDarkMode.current
    val colorPalette = if (darkMode) AtomOneDarkPalette else AtomOneLightPalette
    val scrollState = rememberScrollState()
    val clipboardManager = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val settings = LocalSettings.current
    val normalizedLanguage = remember(language) { language.lowercase() }
    val svg = remember(code, normalizedLanguage, completeCodeBlock) {
        if (completeCodeBlock && normalizedLanguage == "svg") code.toByteArray() else null
    }
    val isMermaid = completeCodeBlock && normalizedLanguage == "mermaid"
    val canInlinePreview = svg != null || (completeCodeBlock && normalizedLanguage == "html") || isMermaid
    var previewMode by remember(canInlinePreview, code, normalizedLanguage, svgPreviewByDefault) {
        mutableStateOf((svgPreviewByDefault && svg != null) || isMermaid)
    }
    var showSvgFullscreen by remember(svg) { mutableStateOf(false) }
    val mermaid = if (isMermaid) rememberMermaidPreviewState(code) else null
    var showMermaidFullscreen by remember(mermaid) { mutableStateOf(false) }
    var exportMermaidPng by remember(mermaid) { mutableStateOf<(() -> Unit)?>(null) }
    var showCodeSheet by rememberSaveable(language) { mutableStateOf(false) }
    var copyCount by remember(code) { mutableStateOf(0) }
    val copied = copyCount > 0
    LaunchedEffect(code, copyCount) {
        if (copyCount > 0) {
            delay(1_500)
            copyCount = 0
        }
    }

    val copyCode: () -> Unit = {
        scope.launch {
            clipboardManager.setClipEntry(ClipEntry(ClipData.newPlainText("code", code)))
            copyCount++
        }
    }
    val languageLabel = when (normalizedLanguage) {
        "js", "javascript" -> "JavaScript"
        "ts", "typescript" -> "TypeScript"
        "kt", "kotlin" -> "Kotlin"
        "py", "python" -> "Python"
        "html", "css", "xml", "json", "sql", "svg" -> normalizedLanguage.uppercase()
        "plaintext", "text", "" -> stringResource(R.string.code_block_plain_text)
        else -> language
    }

    var isExpanded by remember(settings.displaySetting.codeBlockAutoCollapse) {
        mutableStateOf(!settings.displaySetting.codeBlockAutoCollapse)
    }
    val autoWrap = settings.displaySetting.codeBlockAutoWrap
    val showLineNumbers = settings.displaySetting.showLineNumbers

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(it, "wt")?.use { outputStream ->
                        outputStream.write(code.toByteArray(Charsets.UTF_8))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    val saveCode: () -> Unit = {
        val extension = when (normalizedLanguage) {
            "kt", "kotlin" -> "kt"
            "java" -> "java"
            "py", "python" -> "py"
            "js", "javascript" -> "js"
            "ts", "typescript" -> "ts"
            "cpp", "c++" -> "cpp"
            "c", "html", "css", "xml", "json", "sql", "svg" -> normalizedLanguage
            "yaml", "yml" -> "yml"
            "markdown", "md" -> "md"
            "mermaid" -> "mmd"
            "sh", "bash" -> "sh"
            else -> "txt"
        }
        val timestamp = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        createDocumentLauncher.launch("code_$timestamp.$extension")
    }
    val navigator = if (canInlinePreview && normalizedLanguage == "html") LocalNavController.current else null
    val expandBlock: () -> Unit = {
        when {
            previewMode && svg != null -> showSvgFullscreen = true
            previewMode && mermaid != null -> showMermaidFullscreen = true
            previewMode && navigator != null -> {
                val contentId = WebViewContentCache.store(context.cacheDir, code)
                navigator.navigate(Screen.WebView(contentId = contentId))
            }
            else -> showCodeSheet = true
        }
    }

    val codePadding = if (showContainer) 14.dp else 8.dp
    val container = if (showContainer) Modifier.clip(CodeBlockShape).background(codeBlockBackground()) else Modifier
    Column(modifier = modifier.then(container)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showContainer) Modifier.background(CustomColors.codeHeader) else Modifier)
                .padding(start = codePadding, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = languageLabel,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = JetbrainsMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (canInlinePreview) {
                IconButton(onClick = { previewMode = !previewMode }) {
                    Icon(
                        imageVector = if (previewMode) HugeIcons.Code else HugeIcons.View,
                        contentDescription = stringResource(
                            if (previewMode) R.string.code_block_show_source else R.string.code_block_preview,
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (previewMode) {
                val savePreview = if (mermaid != null) exportMermaidPng else saveCode
                IconButton(
                    onClick = { savePreview?.invoke() },
                    enabled = savePreview != null,
                ) {
                    Icon(
                        imageVector = HugeIcons.Download04,
                        contentDescription = stringResource(R.string.chat_page_save),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            CodeCopyButton(copied = copied, onClick = copyCode)
            IconButton(onClick = expandBlock) {
                Icon(
                    imageVector = HugeIcons.ArrowExpandDiagonal01,
                    contentDescription = stringResource(
                        if (previewMode) R.string.code_block_expand_preview else R.string.code_block_open_viewer,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (showContainer) {
            // 头部与正文底色在浅色模式下非常接近，靠一条细分隔线让两段分明
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
        Column(
            modifier = Modifier.padding(
                start = codePadding,
                end = codePadding,
                top = if (showContainer) 12.dp else 4.dp,
                bottom = 12.dp,
            )
        ) {
            if (mermaid != null) {
                MermaidPreview(
                    state = mermaid,
                    visible = previewMode,
                    onExportReady = { exportMermaidPng = it },
                )
            }
            when {
                previewMode && svg != null -> {
                    SvgPreview(
                        model = svg,
                        description = stringResource(R.string.code_block_preview),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp, max = 480.dp),
                    )
                }
                previewMode && normalizedLanguage == "html" -> {
                    HtmlCodePreview(code, Modifier.fillMaxWidth().height(200.dp))
                }
                previewMode && mermaid != null -> Unit
                else -> {
                    val textStyle = LocalTextStyle.current.merge(codeBlockTextStyle(settings.displaySetting.fontSizeRatio))
                    val codeLines = remember(code) { code.lines() }
                    val collapsedCode = remember(codeLines) { codeLines.take(COLLAPSE_LINES).joinToString("\n") }
                    val displayCode = if (isExpanded) code else collapsedCode
                    val displayLines = remember(displayCode) { displayCode.lines() }

                    CodeBlockContent(
                        displayCode = displayCode,
                        displayLines = displayLines,
                        language = language,
                        colorPalette = colorPalette,
                        textStyle = textStyle,
                        autoWrap = autoWrap,
                        showLineNumbers = showLineNumbers,
                        scrollState = scrollState,
                    )

                    Spacer(Modifier.height(4.dp))
                    // 代码折叠按钮
                    if (settings.displaySetting.codeBlockAutoCollapse && codeLines.size > COLLAPSE_LINES) {
                        Box(
                            modifier = Modifier
                                .onClick {
                                    isExpanded = !isExpanded
                                }
                                .fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isExpanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    modifier = Modifier.size(textStyle.fontSize.toDp())
                                )
                                Text(
                                    text = if (isExpanded) {
                                        stringResource(id = R.string.code_block_collapse)
                                    } else {
                                        stringResource(id = R.string.code_block_expand)
                                    },
                                    fontSize = textStyle.fontSize,
                                    lineHeight = textStyle.lineHeight,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showCodeSheet) {
        CodeViewerSheet(
            code = code,
            language = language,
            languageLabel = languageLabel,
            initialAutoWrap = autoWrap,
            fontSizeRatio = settings.displaySetting.fontSizeRatio,
            copied = copied,
            onCopy = copyCode,
            onSave = saveCode,
            onDismiss = { showCodeSheet = false },
        )
    }
    if (showSvgFullscreen && svg != null) {
        SvgPreviewDialog(svg, onDismiss = { showSvgFullscreen = false })
    }
    if (showMermaidFullscreen && mermaid != null) {
        MermaidPreviewDialog(mermaid, onDismiss = { showMermaidFullscreen = false })
    }
}

@Composable
private fun CodeViewerSheet(
    code: String,
    language: String,
    languageLabel: String,
    initialAutoWrap: Boolean,
    fontSizeRatio: Float,
    copied: Boolean,
    onCopy: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var autoWrap by rememberSaveable { mutableStateOf(initialAutoWrap) }
    var showOptions by remember { mutableStateOf(false) }

    val sheetState = rememberRikkaBottomSheetState(allowPartialExpand = true)
    RikkaBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.fillMaxHeight(0.96f),
        title = stringResource(R.string.code_block_viewer_title, languageLabel),
        containerColor = codeBlockBackground(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        actions = {
            CodeCopyButton(copied = copied, onClick = onCopy)
            Box {
                IconButton(onClick = { showOptions = true }) {
                    Icon(HugeIcons.MoreVertical, stringResource(R.string.more_options))
                }
                DropdownMenu(
                    expanded = showOptions,
                    onDismissRequest = { showOptions = false },
                    containerColor = CustomColors.listItemColors.containerColor,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.code_block_auto_wrap)) },
                        leadingIcon = {
                            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                if (autoWrap) Icon(HugeIcons.Tick02, contentDescription = null)
                            }
                        },
                        onClick = {
                            autoWrap = !autoWrap
                            showOptions = false
                        },
                    )
                    if (sheetState.hasPartiallyExpandedState) {
                        val expanded = sheetState.currentValue == SheetValue.Expanded
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (expanded) R.string.code_block_viewer_half_screen
                                        else R.string.code_block_viewer_full_screen,
                                    ),
                                )
                            },
                            leadingIcon = { Icon(HugeIcons.ArrowExpandDiagonal01, contentDescription = null) },
                            onClick = {
                                showOptions = false
                                scope.launch {
                                    if (expanded) sheetState.partialExpand() else sheetState.expand()
                                }
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chat_page_save)) },
                        leadingIcon = { Icon(HugeIcons.Download04, contentDescription = null) },
                        onClick = {
                            showOptions = false
                            onSave()
                        },
                    )
                }
            }
        },
    ) {
        val lines = remember(code) { code.lines() }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            CodeBlockContent(
                displayCode = code,
                displayLines = lines,
                language = language,
                colorPalette = if (LocalDarkMode.current) AtomOneDarkPalette else AtomOneLightPalette,
                textStyle = LocalTextStyle.current.merge(codeBlockTextStyle(fontSizeRatio)),
                autoWrap = autoWrap,
                showLineNumbers = true,
                scrollState = rememberScrollState(),
            )
        }
    }
}

@Composable
private fun CodeCopyButton(copied: Boolean, onClick: () -> Unit) {
    val description = stringResource(if (copied) R.string.copied else R.string.code_block_copy)
    val successColor = MaterialTheme.extendColors.green8
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()

    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                (fadeIn(effectsSpec) + scaleIn(spatialSpec, initialScale = 0.65f)) togetherWith
                    (fadeOut(effectsSpec) + scaleOut(spatialSpec, targetScale = 0.65f))
            },
            label = "Code copy feedback",
        ) { showCheckmark ->
            Icon(
                imageVector = if (showCheckmark) HugeIcons.Tick02 else HugeIcons.Copy01,
                contentDescription = null,
                tint = if (showCheckmark) successColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun CodeBlockContent(
    displayCode: String,
    displayLines: List<String>,
    language: String,
    colorPalette: HighlightTextColorPalette,
    textStyle: TextStyle,
    autoWrap: Boolean,
    showLineNumbers: Boolean,
    scrollState: ScrollState,
) {
    if (showLineNumbers && autoWrap) {
        CodeBlockWithLineNumbersWrapped(displayLines, language, textStyle, colorPalette)
    } else {
        CodeBlockDefault(
            displayCode = displayCode,
            displayLines = displayLines,
            language = language,
            textStyle = textStyle,
            colorPalette = colorPalette,
            autoWrap = autoWrap,
            showLineNumbers = showLineNumbers,
            scrollState = scrollState,
        )
    }
}

@Composable
private fun CodeBlockWithLineNumbersWrapped(
    displayLines: List<String>,
    language: String,
    textStyle: TextStyle,
    colorPalette: HighlightTextColorPalette,
) {
    val lineNumberWidth = remember(displayLines.size) {
        displayLines.size.toString().length
    }
    val codeStyle = codeTextStyle(textStyle)
    // 行号用普通的 Text，不参与选择；每行代码是一个 BetterText，选中多行时以换行连接
    SelectableContent {
        Column {
            displayLines.forEachIndexed { index, line ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = (index + 1).toString().padStart(lineNumberWidth, ' '),
                        fontSize = textStyle.fontSize,
                        lineHeight = textStyle.lineHeight,
                        fontFamily = JetbrainsMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.76f),
                        softWrap = false,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    BetterText(
                        text = rememberHighlightedCode(line, language, colorPalette),
                        style = codeStyle,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeBlockDefault(
    displayCode: String,
    displayLines: List<String>,
    language: String,
    textStyle: TextStyle,
    colorPalette: HighlightTextColorPalette,
    autoWrap: Boolean,
    showLineNumbers: Boolean,
    scrollState: ScrollState,
) {
    Row(
        modifier = Modifier.then(
            if (autoWrap) {
                Modifier
            } else {
                Modifier.horizontalScroll(scrollState)
            }
        )
    ) {
        // 行号列
        if (showLineNumbers) {
            val lineNumberWidth = remember(displayLines.size) {
                displayLines.size.toString().length
            }
            Column(
                modifier = Modifier.padding(end = 8.dp)
            ) {
                displayLines.forEachIndexed { index, _ ->
                    Text(
                        text = (index + 1).toString().padStart(lineNumberWidth, ' '),
                        fontSize = textStyle.fontSize,
                        lineHeight = textStyle.lineHeight,
                        fontFamily = JetbrainsMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.76f),
                        softWrap = false,
                    )
                }
            }
        }

        // 代码列：在横向滚动里宽度不受限，不会折行；自动换行时按可用宽度折行
        SelectableContent {
            BetterText(
                text = rememberHighlightedCode(displayCode, language, colorPalette),
                modifier = Modifier.animateContentSize(),
                style = codeTextStyle(textStyle),
            )
        }
    }
}

/** 代码的文字样式：等宽字体、关掉连字；没有颜色时用 `LocalContentColor`，和 `Text` 一样 */
@Composable
private fun codeTextStyle(textStyle: TextStyle): TextStyle = textStyle.merge(
    TextStyle(
        color = textStyle.color.takeOrElse { LocalContentColor.current },
        fontFamily = JetbrainsMono,
        fontFeatureSettings = "'calt' 0, 'liga' 0, 'clig' 0",
    )
)

@Composable
private fun HtmlCodePreview(
    code: String,
    modifier: Modifier = Modifier,
) {
    val state = rememberWebViewState(
        data = code,
        baseUrl = "https://rikkahub.local",
        mimeType = "text/html",
        settings = {
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
        }
    )

    WebView(
        state = state,
        modifier = modifier.clip(RoundedCornerShape(4.dp)),
    )
}

class HighlightCodeVisualTransformation(
    val language: String,
    val highlighter: CodeHighlighter,
    val darkMode: Boolean
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val annotatedString = try {
            val colorPalette = if (darkMode) AtomOneDarkPalette else AtomOneLightPalette
            if (text.text.isEmpty()) {
                AnnotatedString("")
            } else {
                val tokens = highlighter.highlight(text.text, language)
                buildAnnotatedString {
                    tokens.forEach { token ->
                        buildHighlightText(token, colorPalette)
                    }
                }
            }
        } catch (e: Exception) {
            AnnotatedString(text.text)
        }

        return TransformedText(
            text = annotatedString,
            offsetMapping = OffsetMapping.Identity
        )
    }
}
