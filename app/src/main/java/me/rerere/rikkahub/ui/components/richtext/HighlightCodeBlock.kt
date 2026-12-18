package me.rerere.rikkahub.ui.components.richtext

import android.content.ClipData
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import me.rerere.bettertext.highlight.HighlightTextColorPalette
import me.rerere.bettertext.highlight.LocalCodeHighlighter
import me.rerere.bettertext.highlight.MAX_HIGHLIGHTED_LENGTH
import me.rerere.bettertext.highlight.buildHighlightText
import me.rerere.bettertext.highlight.rememberHighlightedCode
import me.rerere.bettertext.text.BetterText
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Code
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Download04
import me.rerere.hugeicons.stroke.Eye
import me.rerere.hugeicons.stroke.MoreVertical
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.hugeicons.stroke.Tick02
import me.rerere.hugeicons.stroke.View
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.modifier.onClick
import me.rerere.rikkahub.ui.theme.AtomOneDarkPalette
import me.rerere.rikkahub.ui.theme.AtomOneLightPalette
import me.rerere.rikkahub.ui.theme.JetbrainsMono
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.utils.toDp
import me.rerere.ui.webview.WebView
import me.rerere.ui.webview.WebViewContentCache
import me.rerere.ui.webview.rememberWebViewState
import kotlin.time.Clock

private const val COLLAPSE_LINES = 10

internal val CodeBlockShape = RoundedCornerShape(14.dp)

@Composable
internal fun codeBlockBackground(): Color =
    if (LocalDarkMode.current) Color(0xFF1E1F22) else MaterialTheme.colorScheme.surfaceContainerLow

@Composable
internal fun codeBlockHeaderBackground(): Color =
    if (LocalDarkMode.current) Color(0xFF282A2E) else MaterialTheme.colorScheme.surfaceContainer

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
    onExpand: (() -> Unit)? = null,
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
    var showCodeSheet by remember { mutableStateOf(false) }
    var exportMermaidPng by remember(mermaid) { mutableStateOf<(() -> Unit)?>(null) }
    val downloadMermaidPng = previewMode && mermaid != null

    var isExpanded by remember(settings.displaySetting.codeBlockAutoCollapse) {
        mutableStateOf(!settings.displaySetting.codeBlockAutoCollapse)
    }
    val autoWrap = settings.displaySetting.codeBlockAutoWrap
    val showLineNumbers = settings.displaySetting.showLineNumbers

    val saveCode = rememberCodeDownload(code, language)

    val codePadding = if (showContainer) 14.dp else 8.dp
    val container = if (showContainer) Modifier.clip(CodeBlockShape).background(codeBlockBackground()) else Modifier
    Column(modifier = modifier.then(container)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showContainer) Modifier.background(codeBlockHeaderBackground()) else Modifier)
                .padding(horizontal = codePadding, vertical = if (showContainer) 9.dp else 6.dp)
        ) {
            HighlightCodeActions(
                language = language,
                scope = scope,
                clipboardManager = clipboardManager,
                code = code,
                previewMode = previewMode,
                canInlinePreview = canInlinePreview,
                onTogglePreviewMode = { previewMode = !previewMode },
                onFullscreen = when {
                    svg != null -> { { showSvgFullscreen = true } }
                    canInlinePreview && normalizedLanguage == "html" -> {
                        val navigator = LocalNavController.current
                        val open: () -> Unit = {
                            val contentId = WebViewContentCache.store(context.cacheDir, code)
                            navigator.navigate(Screen.WebView(contentId = contentId))
                        }
                        open
                    }
                    else -> null
                },
                onExpandSheet = onExpand ?: { showCodeSheet = true },
            )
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
                    onClick = { showCodeSheet = true },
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

                    // 如果显示行号且自动换行，需要逐行渲染以保持对齐
                    when {
                        showLineNumbers && autoWrap -> {
                            CodeBlockWithLineNumbersWrapped(
                                displayLines = displayLines,
                                language = language,
                                textStyle = textStyle,
                                colorPalette = colorPalette,
                            )
                        }
                        else -> {
                            CodeBlockDefault(
                                displayCode = displayCode,
                                displayLines = displayLines,
                                language = language,
                                textStyle = textStyle,
                                colorPalette = colorPalette,
                                autoWrap = autoWrap,
                                showLineNumbers = showLineNumbers,
                                scrollState = scrollState,
                                completeCodeBlock = completeCodeBlock,
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    // 代码折叠按钮
                    if (settings.displaySetting.codeBlockAutoCollapse && codeLines.size > COLLAPSE_LINES) {
                        Box(
                            modifier = Modifier
                                .onClick {
                                    if (onExpand != null && !isExpanded) onExpand() else isExpanded = !isExpanded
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
    if (showSvgFullscreen && svg != null) {
        SvgPreviewDialog(svg, onDismiss = { showSvgFullscreen = false })
    }
    if (showCodeSheet) {
        if (previewMode && mermaid != null) {
            MermaidModalSheet(
                state = mermaid,
                language = language,
                onDismiss = { showCodeSheet = false },
                onCopy = {
                    scope.launch {
                        clipboardManager.setClipEntry(ClipEntry(ClipData.newPlainText("code", code)))
                    }
                },
                onDownload = exportMermaidPng ?: saveCode,
            )
        } else {
            val options = remember(autoWrap) { CodeViewerOptions(autoWrap) }
            RikkaBottomSheet(
                onDismissRequest = { showCodeSheet = false },
                allowPartialExpand = true,
                containerColor = codeBlockBackground(),
                title = language.trim().takeIf { it.isNotEmpty() }?.let { "$it 代码" } ?: "代码",
                actions = {
                    CodeViewerActions(code, options, onDownload = {
                        if (downloadMermaidPng && exportMermaidPng != null) exportMermaidPng?.invoke() else saveCode()
                    })
                },
            ) {
                ExpandedCodeContent(code, language, options)
            }
        }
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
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

private data class HighlightCacheKey(
    val code: String,
    val language: String,
    val darkMode: Boolean,
)

private object HighlightCodeCache {
    val cache = LruCache<HighlightCacheKey, AnnotatedString>(96)
}

@Composable
private fun rememberCachedHighlightedCode(
    code: String,
    language: String,
    colorPalette: HighlightTextColorPalette,
    completeCodeBlock: Boolean,
): AnnotatedString {
    if (!completeCodeBlock) {
        return rememberHighlightedCode(code, language, colorPalette)
    }
    if (code.isEmpty() || code.length > MAX_HIGHLIGHTED_LENGTH) {
        return remember(code) { AnnotatedString(code) }
    }
    val darkMode = LocalDarkMode.current
    val key = remember(code, language, darkMode) { HighlightCacheKey(code, language, darkMode) }
    val cached = remember(key) { HighlightCodeCache.cache.get(key) }
    if (cached != null) return cached

    val highlighter = LocalCodeHighlighter.current
    if (code.length <= 300) {
        return remember(key, highlighter, colorPalette) {
            HighlightCodeCache.cache.get(key) ?: runCatching {
                buildAnnotatedString {
                    highlighter.highlight(code, language).forEach {
                        buildHighlightText(it, colorPalette)
                    }
                }
            }.getOrElse { AnnotatedString(code) }.also {
                HighlightCodeCache.cache.put(key, it)
            }
        }
    }

    val highlighted by produceState(
        initialValue = remember(code) { AnnotatedString(code) },
        key1 = key,
        key2 = highlighter,
        key3 = colorPalette,
    ) {
        value = withContext(Dispatchers.Default) {
            HighlightCodeCache.cache.get(key) ?: runCatching {
                buildAnnotatedString {
                    highlighter.highlight(code, language).forEach {
                        buildHighlightText(it, colorPalette)
                    }
                }
            }.getOrElse { AnnotatedString(code) }.also {
                HighlightCodeCache.cache.put(key, it)
            }
        }
    }
    return highlighted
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
    completeCodeBlock: Boolean = true,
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
        // 行号列：用单个 Text 渲染所有行号，避免百行代码创建上百个 Text 组合节点
        if (showLineNumbers) {
            val lineCount = displayLines.size
            val lineNumbersText = remember(lineCount) {
                val width = lineCount.toString().length
                buildString(lineCount * (width + 1)) {
                    for (i in 1..lineCount) {
                        if (i > 1) append('\n')
                        append(i.toString().padStart(width, ' '))
                    }
                }
            }
            Text(
                text = lineNumbersText,
                fontSize = textStyle.fontSize,
                lineHeight = textStyle.lineHeight,
                fontFamily = JetbrainsMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                softWrap = false,
                modifier = Modifier.padding(end = 8.dp),
            )
        }

        // 代码列：在横向滚动里宽度不受限，不会折行；自动换行时按可用宽度折行
        SelectableContent {
            BetterText(
                text = rememberCachedHighlightedCode(
                    code = displayCode,
                    language = language,
                    colorPalette = colorPalette,
                    completeCodeBlock = completeCodeBlock,
                ),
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
private fun HighlightCodeActions(
    language: String,
    scope: CoroutineScope,
    clipboardManager: Clipboard,
    code: String,
    previewMode: Boolean = false,
    canInlinePreview: Boolean = false,
    onTogglePreviewMode: () -> Unit,
    onFullscreen: (() -> Unit)?,
    onExpandSheet: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = language,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = JetbrainsMono,
            color = MaterialTheme.colorScheme.onSurfaceVariant
                .copy(alpha = 0.85f),
        )
        Spacer(Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconSize = 16.dp
            val iconTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)

            AnimatedCopyIcon(
                iconTint = iconTint,
                iconSize = iconSize,
                onCopy = {
                    scope.launch {
                        clipboardManager.setClipEntry(ClipEntry(ClipData.newPlainText("code", code)))
                    }
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .padding(4.dp)
            )

            if (canInlinePreview) {
                Icon(
                    imageVector = if (previewMode) HugeIcons.Code else HugeIcons.View,
                    contentDescription = if (previewMode) "Code" else stringResource(id = R.string.code_block_preview),
                    tint = iconTint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .onClick {
                            onTogglePreviewMode()
                        }
                        .padding(4.dp)
                        .size(iconSize)
                )
            }

            if (onFullscreen != null) {
                Icon(
                    imageVector = HugeIcons.Eye,
                    contentDescription = stringResource(id = R.string.code_block_preview),
                    tint = iconTint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .onClick { onFullscreen() }
                        .padding(4.dp)
                        .size(iconSize)
                )
            }

            Icon(
                imageVector = CodeExpandIcon,
                contentDescription = stringResource(id = R.string.code_block_expand),
                tint = iconTint,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .onClick { onExpandSheet() }
                    .padding(4.dp)
                    .size(iconSize)
            )
        }
    }
}

@Composable
internal fun AnimatedCopyIcon(
    iconTint: Color,
    iconSize: androidx.compose.ui.unit.Dp,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isCopied by remember { mutableStateOf(false) }
    val darkMode = LocalDarkMode.current
    val successTint = if (darkMode) Color(0xFF4ADE80) else Color(0xFF16A34A)

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(2000L)
            isCopied = false
        }
    }

    Box(
        modifier = Modifier
            .onClick {
                onCopy()
                isCopied = true
            }
            .then(modifier),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = isCopied,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(
                    initialScale = 0.65f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
                )) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.65f))
            },
            label = "CodeBlockCopyIcon",
        ) { copied ->
            Icon(
                imageVector = if (copied) HugeIcons.Tick02 else HugeIcons.Copy01,
                contentDescription = stringResource(id = R.string.code_block_copy),
                tint = if (copied) successTint else iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
internal fun rememberCodeDownload(code: String, language: String): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
    return { launchSaveCodeDocument(createDocumentLauncher, language, code) }
}

@Stable
internal class CodeViewerOptions(initialAutoWrap: Boolean) {
    var wrapLines by mutableStateOf(initialAutoWrap)
    var showLineNumbers by mutableStateOf(true)
}

@Composable
internal fun CodeViewerActions(code: String, options: CodeViewerOptions, onDownload: () -> Unit) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    var showMoreMenu by remember { mutableStateOf(false) }
    AnimatedCopyIcon(
        iconTint = MaterialTheme.colorScheme.onSurface,
        iconSize = 20.dp,
        onCopy = {
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("code", code)))
            }
        },
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .padding(10.dp)
    )
    Box {
        IconButton(onClick = { showMoreMenu = true }) {
            Icon(
                imageVector = HugeIcons.MoreVertical,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = showMoreMenu,
            onDismissRequest = { showMoreMenu = false },
        ) {
            DropdownMenuItem(
                text = { Text("自动换行") },
                trailingIcon = if (options.wrapLines) {
                    { Icon(HugeIcons.Tick01, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
                onClick = {
                    options.wrapLines = !options.wrapLines
                    showMoreMenu = false
                },
            )
            DropdownMenuItem(
                text = { Text("显示行号") },
                trailingIcon = if (options.showLineNumbers) {
                    { Icon(HugeIcons.Tick01, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
                onClick = {
                    options.showLineNumbers = !options.showLineNumbers
                    showMoreMenu = false
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(id = R.string.chat_page_save)) },
                leadingIcon = {
                    Icon(HugeIcons.Download04, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                onClick = {
                    showMoreMenu = false
                    onDownload()
                },
            )
        }
    }
}

@Composable
internal fun ExpandedCodeContent(code: String, language: String, options: CodeViewerOptions) {
    val colorPalette = if (LocalDarkMode.current) AtomOneDarkPalette else AtomOneLightPalette
    val fontSizeRatio = LocalSettings.current.displaySetting.fontSizeRatio
    val scrollState = rememberScrollState()
    val verticalScrollState = rememberScrollState()
    val codeLines = remember(code) { code.lines() }
    val textStyle = LocalTextStyle.current.merge(codeBlockTextStyle(fontSizeRatio))
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(verticalScrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .navigationBarsPadding(),
    ) {
        if (options.showLineNumbers && options.wrapLines) {
            CodeBlockWithLineNumbersWrapped(
                displayLines = codeLines,
                language = language,
                textStyle = textStyle,
                colorPalette = colorPalette,
            )
        } else {
            CodeBlockDefault(
                displayCode = code,
                displayLines = codeLines,
                language = language,
                textStyle = textStyle,
                colorPalette = colorPalette,
                autoWrap = options.wrapLines,
                showLineNumbers = options.showLineNumbers,
                scrollState = scrollState,
            )
        }
    }
}

@Composable
private fun MermaidModalSheet(
    state: MermaidPreviewState,
    language: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onDownload: () -> Unit,
) {
    var showMoreMenu by remember { mutableStateOf(false) }
    val title = remember(language) {
        val trimmed = language.trim()
        if (trimmed.isNotEmpty()) "$trimmed 图表" else "图表"
    }
    val diagram = state.diagram

    RikkaBottomSheet(
        onDismissRequest = onDismiss,
        allowPartialExpand = true,
        containerColor = codeBlockBackground(),
        title = title,
        actions = {
            AnimatedCopyIcon(
                iconTint = MaterialTheme.colorScheme.onSurface,
                iconSize = 20.dp,
                onCopy = onCopy,
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .padding(10.dp)
            )
            Box {
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(
                        imageVector = HugeIcons.MoreVertical,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(id = R.string.chat_page_save)) },
                        leadingIcon = {
                            Icon(HugeIcons.Download04, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showMoreMenu = false
                            onDownload()
                        },
                    )
                }
            }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                diagram != null -> {
                    ZoomableSvgBox(
                        model = diagram.svgBytes,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                state.failed -> {
                    Text(
                        text = stringResource(R.string.mermaid_preview_error),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    LoadingIndicator()
                }
            }
        }
    }
}

private fun launchSaveCodeDocument(
    createDocumentLauncher: ManagedActivityResultLauncher<String, Uri?>,
    language: String,
    code: String,
) {
    val extension = when (language.lowercase()) {
        "kotlin" -> "kt"
        "java" -> "java"
        "python" -> "py"
        "javascript" -> "js"
        "typescript" -> "ts"
        "cpp", "c++" -> "cpp"
        "c" -> "c"
        "html" -> "html"
        "css" -> "css"
        "xml" -> "xml"
        "json" -> "json"
        "yaml", "yml" -> "yml"
        "markdown", "md" -> "md"
        "mermaid" -> "mmd"
        "sql" -> "sql"
        "sh", "bash" -> "sh"
        "svg" -> "svg"
        else -> "txt"
    }
    createDocumentLauncher.launch(
        "code_${
            Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        }.$extension"
    )
}

internal val CodeExpandIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CodeExpand",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        // 右上角箭头 ↗
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(15f, 4f)
            horizontalLineTo(20f)
            verticalLineTo(9f)
            moveTo(20f, 4f)
            lineTo(14f, 10f)
        }
        // 左下角箭头 ↙
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(9f, 20f)
            horizontalLineTo(4f)
            verticalLineTo(15f)
            moveTo(4f, 20f)
            lineTo(10f, 14f)
        }
    }.build()
}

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
