package me.rerere.rikkahub.ui.components.richtext

import android.content.ClipData
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import me.rerere.bettertext.highlight.HighlightTextColorPalette
import me.rerere.bettertext.highlight.buildHighlightText
import me.rerere.bettertext.highlight.CodeHighlighter
import me.rerere.bettertext.highlight.rememberHighlightedCode
import me.rerere.bettertext.text.BetterText
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Code
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Download04
import me.rerere.hugeicons.stroke.Fullscreen
import me.rerere.hugeicons.stroke.Tick02
import me.rerere.hugeicons.stroke.View
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.modifier.onClick
import me.rerere.rikkahub.ui.theme.AtomOneDarkPalette
import me.rerere.rikkahub.ui.theme.AtomOneLightPalette
import me.rerere.rikkahub.ui.theme.JetbrainsMono
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.NeutralLightSurfaces
import me.rerere.rikkahub.utils.toDp
import me.rerere.ui.webview.WebView
import me.rerere.ui.webview.WebViewContentCache
import me.rerere.ui.webview.rememberWebViewState
import kotlin.time.Clock

private const val COLLAPSE_LINES = 10

internal val CodeBlockShape = RoundedCornerShape(14.dp)

// 代码块正文：侧边栏/弹窗同色，比页面背景略深一点
@Composable
internal fun codeBlockBackground(): Color =
    if (LocalDarkMode.current) Color(0xFF1E1F22) else NeutralLightSurfaces.Raised

// 代码块顶部栏：和系统页面背景一致，与正文拉开层次
@Composable
internal fun codeBlockHeaderBackground(): Color =
    if (LocalDarkMode.current) Color(0xFF26282B) else NeutralLightSurfaces.SystemPage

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
    var showCodeFullscreen by remember(code) { mutableStateOf(false) }
    var exportMermaidPng by remember(mermaid) { mutableStateOf<(() -> Unit)?>(null) }
    val downloadMermaidPng = previewMode && mermaid != null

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

    val codePadding = if (showContainer) 14.dp else 8.dp
    val container = if (showContainer) Modifier.clip(CodeBlockShape) else Modifier
    // 展开按钮：预览类代码块打开各自的预览，普通代码打开两段式代码弹窗
    val onExpand: () -> Unit = when {
        svg != null -> { { showSvgFullscreen = true } }
        mermaid != null -> { { showMermaidFullscreen = true } }
        canInlinePreview && normalizedLanguage == "html" -> {
            val navigator = LocalNavController.current
            {
                val contentId = WebViewContentCache.store(context.cacheDir, code)
                navigator.navigate(Screen.WebView(contentId = contentId))
            }
        }
        else -> { { showCodeFullscreen = true } }
    }
    Column(modifier = modifier.then(container)) {
        if (showContainer) {
            // 顶部栏与正文分色：顶部栏跟随系统页背景，正文用浮起表面色
            HighlightCodeHeader(
                language = language,
                code = code,
                scope = scope,
                clipboardManager = clipboardManager,
                createDocumentLauncher = createDocumentLauncher,
                previewMode = previewMode,
                canInlinePreview = canInlinePreview,
                onTogglePreviewMode = { previewMode = !previewMode },
                onDownloadOverride = if (downloadMermaidPng) exportMermaidPng else null,
                downloadEnabled = !downloadMermaidPng || exportMermaidPng != null,
                onExpand = onExpand,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showContainer) Modifier.background(codeBlockBackground()) else Modifier)
                .padding(
                    start = codePadding,
                    end = codePadding,
                    top = if (showContainer) 12.dp else 6.dp,
                    bottom = 12.dp,
                )
        ) {
            if (!showContainer) {
                HighlightCodeHeader(
                    language = language,
                    code = code,
                    scope = scope,
                    clipboardManager = clipboardManager,
                    createDocumentLauncher = createDocumentLauncher,
                    previewMode = previewMode,
                    canInlinePreview = canInlinePreview,
                    onTogglePreviewMode = { previewMode = !previewMode },
                    onDownloadOverride = if (downloadMermaidPng) exportMermaidPng else null,
                    downloadEnabled = !downloadMermaidPng || exportMermaidPng != null,
                    onExpand = onExpand,
                    showBackground = false,
                )
            }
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
                            )
                        }
                    }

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
    if (showSvgFullscreen && svg != null) {
        SvgPreviewDialog(svg, onDismiss = { showSvgFullscreen = false })
    }
    if (showMermaidFullscreen && mermaid != null) {
        MermaidPreviewDialog(mermaid, onDismiss = { showMermaidFullscreen = false })
    }
    if (showCodeFullscreen) {
        CodeFullscreenSheet(
            code = code,
            language = language,
            colorPalette = colorPalette,
            onDismiss = { showCodeFullscreen = false },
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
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

/**
 * 代码块顶部栏：左侧语言标签，右侧操作按钮。
 * 复制成功后图标会短暂切换成对勾，并带一点缩放动效。
 */
@Composable
private fun HighlightCodeHeader(
    language: String,
    code: String,
    scope: CoroutineScope,
    clipboardManager: Clipboard,
    createDocumentLauncher: ManagedActivityResultLauncher<String, Uri?>,
    previewMode: Boolean = false,
    canInlinePreview: Boolean = false,
    onTogglePreviewMode: () -> Unit,
    onDownloadOverride: (() -> Unit)? = null,
    downloadEnabled: Boolean = true,
    onExpand: () -> Unit,
    showBackground: Boolean = true,
) {
    var copied by remember(code) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    val languageLabel = language.ifBlank { "text" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (showBackground) Modifier.background(codeBlockHeaderBackground()) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = languageLabel,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = JetbrainsMono,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
        Spacer(Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)

            CodeBlockIconButton(
                icon = HugeIcons.Download04,
                contentDescription = stringResource(id = R.string.chat_page_save),
                tint = if (downloadEnabled) iconTint else iconTint.copy(alpha = 0.38f),
                enabled = downloadEnabled,
                onClick = {
                    if (onDownloadOverride != null) {
                        onDownloadOverride()
                    } else {
                        createDocumentLauncher.launch(
                            "code_${
                                Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                            }.${codeFileExtension(language)}"
                        )
                    }
                },
            )

            CodeBlockCopyButton(
                tint = iconTint,
                copied = copied,
                onClick = {
                    scope.launch {
                        clipboardManager.setClipEntry(ClipEntry(ClipData.newPlainText("code", code)))
                        copied = true
                    }
                },
            )

            if (canInlinePreview) {
                CodeBlockIconButton(
                    icon = if (previewMode) HugeIcons.Code else HugeIcons.View,
                    contentDescription = if (previewMode) "Code" else stringResource(id = R.string.code_block_preview),
                    tint = iconTint,
                    onClick = onTogglePreviewMode,
                )
            }

            CodeBlockIconButton(
                icon = HugeIcons.Fullscreen,
                contentDescription = stringResource(id = R.string.code_block_expand),
                tint = iconTint,
                onClick = onExpand,
            )
        }
    }
}

/** 复制按钮：点击后图标切换成对勾，带缩放 + 淡入动效 */
@Composable
private fun CodeBlockCopyButton(
    tint: Color,
    copied: Boolean,
    onClick: () -> Unit,
) {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(copied) {
        if (copied) {
            scale.animateTo(
                targetValue = 1.18f,
                animationSpec = tween(durationMillis = 120),
            )
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = 520f),
            )
        }
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button) {
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                (
                    fadeIn(tween(140)) + scaleIn(initialScale = 0.6f, animationSpec = tween(140))
                    ) togetherWith (
                    fadeOut(tween(100)) + scaleOut(targetScale = 0.6f, animationSpec = tween(100))
                    )
            },
            label = "CodeBlockCopyIcon",
        ) { isCopied ->
            Icon(
                imageVector = if (isCopied) HugeIcons.Tick02 else HugeIcons.Copy01,
                contentDescription = stringResource(id = R.string.code_block_copy),
                tint = if (isCopied) MaterialTheme.colorScheme.primary else tint,
                modifier = Modifier
                    .size(17.dp)
                    .scale(scale.value),
            )
        }
    }
}

@Composable
private fun CodeBlockIconButton(
    icon: ImageVector,
    contentDescription: String?,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
    }
}

private fun codeFileExtension(language: String): String = when (language.lowercase()) {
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

private val CodeFullscreenSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * 代码块展开弹窗：两段式底部弹窗。
 * 第一段是正常高度的预览（可上滑展开），第二段是全屏高度，内容超过屏幕时在第二段里滚动。
 */
@Composable
private fun CodeFullscreenSheet(
    code: String,
    language: String,
    colorPalette: HighlightTextColorPalette,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var copied by remember(code) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    val clipboardManager = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val languageLabel = language.ifBlank { "text" }
    val codeLines = remember(code) { code.lines() }
    val lineNumberWidth = remember(codeLines.size) { codeLines.size.toString().length }
    // 用窗口高度给一个确定的高度，弹窗内容高度约束有界
    val configuration = LocalConfiguration.current
    val sheetHeight = (configuration.screenHeightDp * 0.88f).dp

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CodeFullscreenSheetShape,
        containerColor = codeBlockBackground(),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetHeight)
        ) {
            // 顶部拖拽把手
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f))
                )
            }
            // 顶部栏：关闭 / 标题 / 复制
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CodeBlockIconButton(
                    icon = HugeIcons.Cancel01,
                    contentDescription = stringResource(id = R.string.update_card_close),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onDismiss,
                )
                Text(
                    text = if (languageLabel == "text") {
                        stringResource(id = R.string.code_block_preview)
                    } else {
                        "$languageLabel 代码"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                )
                CodeBlockCopyButton(
                    tint = MaterialTheme.colorScheme.onSurface,
                    copied = copied,
                    onClick = {
                        scope.launch {
                            clipboardManager.setClipEntry(ClipEntry(ClipData.newPlainText("code", code)))
                            copied = true
                        }
                    },
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // 代码正文：行号 + 高亮代码，可滚动
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.padding(end = 10.dp)) {
                    codeLines.forEachIndexed { index, _ ->
                        Text(
                            text = (index + 1).toString().padStart(lineNumberWidth, ' '),
                            fontSize = 13.sp,
                            lineHeight = 22.sp,
                            fontFamily = JetbrainsMono,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            softWrap = false,
                        )
                    }
                }
                SelectableContent {
                    BetterText(
                        text = rememberHighlightedCode(code, language, colorPalette),
                        style = codeBlockTextStyle().merge(
                            TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = JetbrainsMono,
                                fontFeatureSettings = "'calt' 0, 'liga' 0, 'clig' 0",
                            )
                        ),
                    )
                }
            }
        }
    }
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
