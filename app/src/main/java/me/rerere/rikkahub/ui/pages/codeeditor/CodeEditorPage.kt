package me.rerere.rikkahub.ui.pages.codeeditor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.event.SelectionChangeEvent
import io.github.rosemoe.sora.widget.CodeEditor
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Alert01
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Clean
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.MoreVertical
import me.rerere.hugeicons.stroke.Play
import me.rerere.hugeicons.stroke.Redo
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.Terminal
import me.rerere.hugeicons.stroke.Undo
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.codeeditor.CodeRunResult
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.JetbrainsMono
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.surfaceTokens
import me.rerere.ui.toast.ToastType
import org.koin.androidx.compose.koinViewModel

private val QUICK_SYMBOLS = listOf(
    "Tab" to "    ",
    "(" to "(",
    ")" to ")",
    "{" to "{",
    "}" to "}",
    "[" to "[",
    "]" to "]",
    "\"" to "\"",
    "'" to "'",
    ";" to ";",
    ":" to ":",
    "=" to "=",
    "->" to "->",
    "//" to "//",
    "#" to "#",
    "<" to "<",
    ">" to ">",
    "_" to "_",
)

/**
 * Tracks the last values pushed into [CodeEditor] so Compose recompositions from unrelated
 * UI state (console drawer, run state, cursor position) never trigger redundant Sora relayouts.
 */
private class SoraSyncTracker {
    var fontSizeSp: Float = -1f
    var wordWrap: Boolean? = null
    var showLineNumbers: Boolean? = null
    var pinLineNumber: Boolean? = null
    var codeVersion: Int = -1
    var isSyncingText: Boolean = false
    var colorSchemeRef: RikkaSoraColorScheme? = null
    var languageRef: UniversalCodeLanguage? = null
}

@Composable
fun CodeEditorPage(
    vm: CodeEditorVM = koinViewModel(),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = LocalNavController.current
    val toaster = LocalToaster.current
    val darkMode = LocalDarkMode.current
    val colorScheme = MaterialTheme.colorScheme
    val surfaceTokens = MaterialTheme.surfaceTokens

    val preset = state.activePreset
    val langAccent = remember(preset.accentHex) { Color(preset.accentHex) }

    var showLanguageSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    var editorRef by remember { mutableStateOf<CodeEditor?>(null) }
    val syncTracker = remember { SoraSyncTracker() }
    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    var cursorLine by remember { mutableIntStateOf(1) }
    var cursorColumn by remember { mutableIntStateOf(1) }

    val monoTypeface = remember(context) {
        runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }
            .getOrNull() ?: Typeface.MONOSPACE
    }

    val soraColorScheme = remember(darkMode, colorScheme, surfaceTokens) {
        RikkaSoraColorScheme(
            dark = darkMode,
            colorScheme = colorScheme,
            surfaceTokens = surfaceTokens,
        )
    }

    val soraLanguage = remember(preset.syntaxFamily) {
        UniversalCodeLanguage(preset.syntaxFamily)
    }

    DisposableEffect(Unit) {
        onDispose {
            editorRef?.let { ed ->
                if (!ed.isReleased) {
                    ed.release()
                }
            }
            editorRef = null
        }
    }

    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val consoleOpen = state.consoleMode != ConsoleSheetMode.COLLAPSED

    // Collapse the overlay console automatically when the user starts typing in the editor.
    LaunchedEffect(imeVisible) {
        if (imeVisible && state.activeConsoleTab == ConsoleTab.OUTPUT && consoleOpen) {
            vm.collapseConsole()
        }
    }

    // Back gesture collapses the overlay console first before leaving the editor.
    BackHandler(enabled = consoleOpen) {
        vm.collapseConsole()
    }

    // Unified borderless full-bleed canvas
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceTokens.contentSheet)
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPadding(),
    ) {
        // 1) Minimalist single-row borderless Top Bar
        EditorTopBar(
            fileName = preset.fileName,
            compilerName = state.activeCompiler.name,
            accent = langAccent,
            isRunning = state.isRunning,
            canUndo = canUndo,
            canRedo = canRedo,
            showOverflowMenu = showOverflowMenu,
            onBack = { navController.popBackStack() },
            onSelectLanguage = { showLanguageSheet = true },
            onToggleOverflow = { showOverflowMenu = it },
            onUndo = { editorRef?.undo() },
            onRedo = { editorRef?.redo() },
            onCopyCode = {
                val code = editorRef?.text?.toString() ?: state.code
                copyToClipboard(context, "code", code)
                toaster.show("已复制代码", type = ToastType.Success)
            },
            onResetTemplate = {
                vm.resetToTemplate()
                toaster.show("已重置为 ${preset.fileName} 模板", type = ToastType.Info)
            },
            onOpenSettings = { showSettingsSheet = true },
            onRun = {
                val currentText = editorRef?.text?.toString()
                if (currentText != null) {
                    vm.onCodeChanged(currentText)
                }
                vm.runCode()
            },
        )

        HorizontalDivider(
            thickness = 0.5.dp,
            color = surfaceTokens.hairline.copy(alpha = 0.7f),
        )

        // 2) Full-bleed Editor Canvas + Non-disruptive Overlay Console Layer
        // Using a Box ensures expanding/collapsing the Console NEVER resizes or shakes CodeEditor.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            // Full-bleed borderless Sora CodeEditor
            SoraEditorCanvas(
                modifier = Modifier.fillMaxSize(),
                code = state.code,
                codeVersion = state.codeVersion,
                fontSizeSp = state.settings.fontSizeSp,
                wordWrap = state.settings.wordWrap,
                showLineNumbers = state.settings.showLineNumbers,
                pinLineNumber = state.settings.pinLineNumber,
                tabSize = state.settings.tabSize,
                monoTypeface = monoTypeface,
                soraColorScheme = soraColorScheme,
                soraLanguage = soraLanguage,
                syncTracker = syncTracker,
                onEditorReady = { editorRef = it },
                onCodeChanged = vm::onCodeChanged,
                onUndoRedoChanged = { u, r ->
                    canUndo = u
                    canRedo = r
                },
                onCursorChanged = { line, col ->
                    cursorLine = line
                    cursorColumn = col
                },
            )

            // Soft scrim over the editor when console overlay is open (tap to collapse)
            androidx.compose.animation.AnimatedVisibility(
                visible = consoleOpen,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (darkMode) 0.36f else 0.14f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = vm::collapseConsole,
                        ),
                )
            }

            // Smooth borderless Overlay Console Drawer
            androidx.compose.animation.AnimatedVisibility(
                visible = consoleOpen,
                enter = slideInVertically(
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    initialOffsetY = { it },
                ) + fadeIn(tween(150)),
                exit = slideOutVertically(
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    targetOffsetY = { it },
                ) + fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                OverlayConsoleDrawer(
                    state = state,
                    onSelectTab = vm::setConsoleTab,
                    onToggleExpand = vm::toggleConsoleExpanded,
                    onCollapse = vm::collapseConsole,
                    onStdinChange = vm::onStdinChanged,
                    onClearOutput = vm::clearOutput,
                    onCopyOutput = { text ->
                        copyToClipboard(context, "output", text)
                        toaster.show("已复制输出", type = ToastType.Success)
                    },
                )
            }
        }

        // 3) Context-aware flat borderless Bottom Bar
        if (imeVisible) {
            // Coding mode: slim borderless accessory strip right above keyboard
            ImeCodingAccessoryBar(
                canUndo = canUndo,
                canRedo = canRedo,
                onUndo = { editorRef?.undo() },
                onRedo = { editorRef?.redo() },
                onInsert = { symbol ->
                    editorRef?.let { ed ->
                        if (!ed.isReleased) {
                            ed.insertText(symbol, symbol.length)
                        }
                    }
                },
            )
        } else if (!consoleOpen) {
            // Idle / Review mode: sleek single-line borderless status bar
            EditorBottomStatusBar(
                isRunning = state.isRunning,
                result = state.lastResult,
                runError = state.runError,
                hasStdin = state.stdin.isNotBlank(),
                cursorLine = cursorLine,
                cursorColumn = cursorColumn,
                onOpenOutput = { vm.openConsole(ConsoleTab.OUTPUT) },
                onOpenStdin = { vm.openConsole(ConsoleTab.STDIN) },
            )
        }
    }

    if (showLanguageSheet) {
        LanguagePickerSheet(
            compilers = state.compilers,
            selectedCompilerId = state.selectedCompilerId,
            isLoading = state.isLoadingCompilers,
            onSelect = vm::selectCompiler,
            onRefresh = vm::refreshCompilers,
            onDismiss = { showLanguageSheet = false },
        )
    }

    if (showSettingsSheet) {
        CodeEditorSettingsSheet(
            settings = state.settings,
            onFontSizeChange = vm::updateFontSize,
            onWordWrapChange = vm::setWordWrap,
            onShowLineNumbersChange = vm::setShowLineNumbers,
            onPinLineNumberChange = vm::setPinLineNumber,
            onSaveApiKey = { key ->
                vm.updateApiKey(key)
                toaster.show("已保存 API Key", type = ToastType.Success)
            },
            onResetApiKey = {
                vm.resetDefaultApiKey()
                toaster.show("已恢复默认 API Key", type = ToastType.Info)
            },
            onTimeLimitChange = vm::updateTimeLimit,
            onMemoryLimitChange = vm::updateMemoryLimit,
            onDismiss = { showSettingsSheet = false },
        )
    }
}

@Composable
private fun SoraEditorCanvas(
    modifier: Modifier,
    code: String,
    codeVersion: Int,
    fontSizeSp: Float,
    wordWrap: Boolean,
    showLineNumbers: Boolean,
    pinLineNumber: Boolean,
    tabSize: Int,
    monoTypeface: Typeface,
    soraColorScheme: RikkaSoraColorScheme,
    soraLanguage: UniversalCodeLanguage,
    syncTracker: SoraSyncTracker,
    onEditorReady: (CodeEditor) -> Unit,
    onCodeChanged: (String) -> Unit,
    onUndoRedoChanged: (Boolean, Boolean) -> Unit,
    onCursorChanged: (Int, Int) -> Unit,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            CodeEditor(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                typefaceText = monoTypeface
                typefaceLineNumber = monoTypeface
                tabWidth = tabSize
                setLineSpacing(2f, 1.24f)
                setDividerWidth(0f)
                setDividerMargin(10f, 14f)
                setLineNumberMarginLeft(12f)
                setPadding(0, 12, 0, 16)
                setTextSize(fontSizeSp)
                isWordwrap = wordWrap
                isLineNumberEnabled = showLineNumbers
                setPinLineNumber(pinLineNumber)
                setColorScheme(soraColorScheme)
                setEditorLanguage(soraLanguage)

                syncTracker.fontSizeSp = fontSizeSp
                syncTracker.wordWrap = wordWrap
                syncTracker.showLineNumbers = showLineNumbers
                syncTracker.pinLineNumber = pinLineNumber
                syncTracker.colorSchemeRef = soraColorScheme
                syncTracker.languageRef = soraLanguage

                syncTracker.isSyncingText = true
                setText(code)
                syncTracker.codeVersion = codeVersion
                syncTracker.isSyncingText = false

                subscribeEvent(ContentChangeEvent::class.java) { _, _ ->
                    onUndoRedoChanged(this.canUndo(), this.canRedo())
                    if (!syncTracker.isSyncingText) {
                        onCodeChanged(this.text.toString())
                    }
                }
                subscribeEvent(SelectionChangeEvent::class.java) { event, _ ->
                    onCursorChanged(event.left.line + 1, event.left.column + 1)
                }
                onEditorReady(this)
            }
        },
        update = { editor ->
            if (editor.isReleased) return@AndroidView

            if (syncTracker.colorSchemeRef !== soraColorScheme) {
                editor.setColorScheme(soraColorScheme)
                syncTracker.colorSchemeRef = soraColorScheme
            }
            if (syncTracker.languageRef !== soraLanguage) {
                editor.setEditorLanguage(soraLanguage)
                syncTracker.languageRef = soraLanguage
            }
            if (syncTracker.fontSizeSp != fontSizeSp) {
                editor.setTextSize(fontSizeSp)
                syncTracker.fontSizeSp = fontSizeSp
            }
            if (syncTracker.wordWrap != wordWrap) {
                editor.isWordwrap = wordWrap
                syncTracker.wordWrap = wordWrap
            }
            if (syncTracker.showLineNumbers != showLineNumbers) {
                editor.isLineNumberEnabled = showLineNumbers
                syncTracker.showLineNumbers = showLineNumbers
            }
            if (syncTracker.pinLineNumber != pinLineNumber) {
                editor.setPinLineNumber(pinLineNumber)
                syncTracker.pinLineNumber = pinLineNumber
            }
            if (syncTracker.codeVersion != codeVersion) {
                syncTracker.isSyncingText = true
                editor.setText(code)
                syncTracker.codeVersion = codeVersion
                syncTracker.isSyncingText = false
                onUndoRedoChanged(editor.canUndo(), editor.canRedo())
                onCursorChanged(1, 1)
            }
        },
    )
}

@Composable
private fun EditorTopBar(
    fileName: String,
    compilerName: String,
    accent: Color,
    isRunning: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    showOverflowMenu: Boolean,
    onBack: () -> Unit,
    onSelectLanguage: () -> Unit,
    onToggleOverflow: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCopyCode: () -> Unit,
    onResetTemplate: () -> Unit,
    onOpenSettings: () -> Unit,
    onRun: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = HugeIcons.ArrowLeft01,
                contentDescription = "返回",
                modifier = Modifier.size(21.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }

        // Borderless interactive file & language title
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onSelectLanguage)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(accent, CircleShape),
            )
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetbrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp,
                            lineHeight = 18.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = HugeIcons.ArrowDown01,
                        contentDescription = "切换语言",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = compilerName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Compact borderless actions
        Box {
            IconButton(
                onClick = { onToggleOverflow(true) },
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = HugeIcons.MoreVertical,
                    contentDescription = "更多操作",
                    modifier = Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { onToggleOverflow(false) },
                shape = RoundedCornerShape(16.dp),
            ) {
                DropdownMenuItem(
                    text = { Text("撤销") },
                    enabled = canUndo,
                    leadingIcon = { Icon(HugeIcons.Undo, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        onToggleOverflow(false)
                        onUndo()
                    },
                )
                DropdownMenuItem(
                    text = { Text("重做") },
                    enabled = canRedo,
                    leadingIcon = { Icon(HugeIcons.Redo, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        onToggleOverflow(false)
                        onRedo()
                    },
                )
                DropdownMenuItem(
                    text = { Text("复制代码") },
                    leadingIcon = { Icon(HugeIcons.Copy01, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        onToggleOverflow(false)
                        onCopyCode()
                    },
                )
                DropdownMenuItem(
                    text = { Text("重置为模板") },
                    leadingIcon = { Icon(HugeIcons.Refresh03, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        onToggleOverflow(false)
                        onResetTemplate()
                    },
                )
                DropdownMenuItem(
                    text = { Text("编辑器与 API 设置") },
                    leadingIcon = { Icon(HugeIcons.Settings03, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        onToggleOverflow(false)
                        onOpenSettings()
                    },
                )
            }
        }

        Spacer(Modifier.width(4.dp))

        // Crisp compact primary Run pill
        Button(
            onClick = onRun,
            enabled = !isRunning,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.height(34.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            AnimatedContent(
                targetState = isRunning,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "run_btn",
            ) { running ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (running) {
                        LoadingIndicator(
                            modifier = Modifier.size(14.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Text(
                            text = "运行中",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        Icon(
                            imageVector = HugeIcons.Play,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "运行",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImeCodingAccessoryBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onInsert: (String) -> Unit,
) {
    val surfaceTokens = MaterialTheme.surfaceTokens
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 0.5.dp, color = surfaceTokens.hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(surfaceTokens.cardMuted)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(HugeIcons.Undo, contentDescription = "撤销", modifier = Modifier.size(17.dp))
            }
            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(HugeIcons.Redo, contentDescription = "重做", modifier = Modifier.size(17.dp))
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(0.8.dp)
                    .height(18.dp)
                    .background(surfaceTokens.hairline),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                QUICK_SYMBOLS.forEach { (label, value) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onInsert(value) }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetbrainsMono,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorBottomStatusBar(
    isRunning: Boolean,
    result: CodeRunResult?,
    runError: String?,
    hasStdin: Boolean,
    cursorLine: Int,
    cursorColumn: Int,
    onOpenOutput: () -> Unit,
    onOpenStdin: () -> Unit,
) {
    val surfaceTokens = MaterialTheme.surfaceTokens
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 0.5.dp, color = surfaceTokens.hairline.copy(alpha = 0.7f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(surfaceTokens.pageBackground)
                .clickable(onClick = onOpenOutput)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Left: live status indicator
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                when {
                    isRunning -> {
                        LoadingIndicator(modifier = Modifier.size(14.dp))
                        Text(
                            text = "云端执行中…",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                    runError != null -> {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(MaterialTheme.colorScheme.error, CircleShape),
                        )
                        Text(
                            text = "请求失败 · 点击查看",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    result != null -> {
                        val dotColor = if (result.isSuccess) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(dotColor, CircleShape),
                        )
                        val summary = buildList {
                            add("Exit ${result.exitCode ?: 0}")
                            result.formattedTime?.let { add(it) }
                            result.formattedMemory?.let { add(it) }
                        }.joinToString(" · ")
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetbrainsMono,
                                fontSize = 11.5.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = HugeIcons.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "控制台",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            // STDIN quick trigger
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenStdin)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (hasStdin) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
                Text(
                    text = "STDIN",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetbrainsMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                    ),
                    color = if (hasStdin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = "$cursorLine:$cursorColumn",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetbrainsMono,
                    fontSize = 11.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )

            Icon(
                imageVector = HugeIcons.ArrowUp01,
                contentDescription = "展开控制台",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun OverlayConsoleDrawer(
    state: CodeEditorUiState,
    onSelectTab: (ConsoleTab) -> Unit,
    onToggleExpand: () -> Unit,
    onCollapse: () -> Unit,
    onStdinChange: (String) -> Unit,
    onClearOutput: () -> Unit,
    onCopyOutput: (String) -> Unit,
) {
    val surfaceTokens = MaterialTheme.surfaceTokens
    val isExpanded = state.consoleMode == ConsoleSheetMode.EXPANDED
    val heightFraction by animateFloatAsState(
        targetValue = if (isExpanded) 0.74f else 0.42f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "console_drawer_fraction",
    )

    val combinedOutputText = remember(state.lastResult, state.runError) {
        buildString {
            state.runError?.let { appendLine(it) }
            state.lastResult?.let { res ->
                if (res.output.isNotEmpty()) append(res.output)
                if (res.error.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append(res.error)
                }
            }
        }.trimEnd()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(heightFraction),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = surfaceTokens.pageBackground,
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Subtle drag handle (tap to toggle half/full)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleExpand,
                    )
                    .padding(top = 8.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 4.dp)
                        .background(
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                            CircleShape,
                        ),
                )
            }

            // Clean borderless console header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Tab switcher (borderless tonal pill)
                Row(
                    modifier = Modifier
                        .background(surfaceTokens.cardMuted, CircleShape)
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ConsoleTabPill(
                        label = "输出",
                        selected = state.activeConsoleTab == ConsoleTab.OUTPUT,
                        onClick = { onSelectTab(ConsoleTab.OUTPUT) },
                    )
                    ConsoleTabPill(
                        label = if (state.stdin.isNotBlank()) "输入 •" else "输入",
                        selected = state.activeConsoleTab == ConsoleTab.STDIN,
                        onClick = { onSelectTab(ConsoleTab.STDIN) },
                    )
                }

                // Inline status dot & exit code
                ConsoleInlineStatus(
                    isRunning = state.isRunning,
                    result = state.lastResult,
                    runError = state.runError,
                )

                Spacer(Modifier.weight(1f))

                if (state.activeConsoleTab == ConsoleTab.OUTPUT && combinedOutputText.isNotEmpty()) {
                    IconButton(
                        onClick = { onCopyOutput(combinedOutputText) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Copy01,
                            contentDescription = "复制输出",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onClearOutput,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Clean,
                            contentDescription = "清空输出",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = if (isExpanded) HugeIcons.ArrowDown01 else HugeIcons.ArrowUp01,
                        contentDescription = if (isExpanded) "缩小面板" else "放大面板",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Cancel01,
                        contentDescription = "收起控制台",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = surfaceTokens.hairline.copy(alpha = 0.7f))

            when (state.activeConsoleTab) {
                ConsoleTab.OUTPUT -> ConsoleOutputBody(
                    isRunning = state.isRunning,
                    result = state.lastResult,
                    runError = state.runError,
                    compilerName = state.activeCompiler.name,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )

                ConsoleTab.STDIN -> Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = surfaceTokens.cardMuted,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(modifier = Modifier.padding(14.dp)) {
                            if (state.stdin.isEmpty()) {
                                Text(
                                    text = "输入标准输入数据 (stdin)，每行对应一次 input() / Scanner / scanf()…",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetbrainsMono,
                                        fontSize = 12.5.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                )
                            }
                            BasicTextField(
                                value = state.stdin,
                                onValueChange = onStdinChange,
                                modifier = Modifier.fillMaxSize(),
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetbrainsMono,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.surfaceTokens.contentSheet else Color.Transparent,
        label = "console_tab_bg",
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 12.sp,
            ),
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun ConsoleInlineStatus(
    isRunning: Boolean,
    result: CodeRunResult?,
    runError: String?,
) {
    when {
        isRunning -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LoadingIndicator(modifier = Modifier.size(13.dp))
                Text(
                    text = "运行中",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        runError != null -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(MaterialTheme.colorScheme.error, CircleShape),
                )
                Text(
                    text = "请求失败",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        result != null -> {
            val ok = result.isSuccess
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(
                            if (ok) Color(0xFF16A34A) else MaterialTheme.colorScheme.error,
                            CircleShape,
                        ),
                )
                Text(
                    text = "Exit ${result.exitCode ?: 0}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetbrainsMono,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (ok) Color(0xFF15803D) else MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun ConsoleOutputBody(
    isRunning: Boolean,
    result: CodeRunResult?,
    runError: String?,
    compilerName: String,
    modifier: Modifier = Modifier,
) {
    when {
        isRunning -> Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LoadingIndicator(modifier = Modifier.size(20.dp))
                Text(
                    text = "正在云端沙箱运行 $compilerName…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        runError != null -> Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = HugeIcons.Alert01,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = runError,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetbrainsMono,
                            lineHeight = 18.sp,
                        ),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }

        result != null -> Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Subtle single-line telemetry metadata
            val meta = buildList {
                result.formattedTime?.let { add(it) }
                result.formattedMemory?.let { add(it) }
                if (result.compilerName.isNotBlank()) add(result.compilerName)
            }.joinToString("  ·  ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetbrainsMono,
                        fontSize = 11.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                )
            }

            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (result.output.isNotEmpty()) {
                        Text(
                            text = result.output.trimEnd('\n'),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetbrainsMono,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (result.error.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = result.error.trimEnd('\n'),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetbrainsMono,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                ),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    if (result.output.isEmpty() && result.error.isEmpty()) {
                        Text(
                            text = "(程序正常结束，无输出)",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetbrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (result.truncated) {
                        Text(
                            text = "输出过长，已截断",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }
        }

        else -> Box(
            modifier = modifier.padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "点击右上角「运行」在云端沙箱执行当前代码",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
