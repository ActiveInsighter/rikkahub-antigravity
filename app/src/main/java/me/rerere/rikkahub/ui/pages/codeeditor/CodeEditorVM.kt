package me.rerere.rikkahub.ui.pages.codeeditor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.codeeditor.CodeEditorSettings
import me.rerere.rikkahub.data.codeeditor.CodeEditorStore
import me.rerere.rikkahub.data.codeeditor.CodeLanguageCatalog
import me.rerere.rikkahub.data.codeeditor.CodeRunRequest
import me.rerere.rikkahub.data.codeeditor.CodeRunResult
import me.rerere.rikkahub.data.codeeditor.CompilerInfo
import me.rerere.rikkahub.data.codeeditor.DEFAULT_ONLINE_COMPILER_API_KEY
import me.rerere.rikkahub.data.codeeditor.LanguagePreset
import me.rerere.rikkahub.data.codeeditor.OnlineCompilerClient

enum class ConsoleTab {
    OUTPUT,
    STDIN,
}

enum class ConsoleSheetMode {
    COLLAPSED,
    PEEK,
    EXPANDED,
}

data class CodeEditorUiState(
    val settings: CodeEditorSettings = CodeEditorSettings(),
    val compilers: List<CompilerInfo> = CodeLanguageCatalog.fallbackCompilers,
    val isLoadingCompilers: Boolean = false,
    val compilersError: String? = null,
    val selectedCompilerId: String = "python-3.14",
    val code: String = "",
    /** Incremented only when code is replaced programmatically (switch language / reset template). */
    val codeVersion: Int = 0,
    val stdin: String = "",
    val isRunning: Boolean = false,
    val lastResult: CodeRunResult? = null,
    val runError: String? = null,
    val activeConsoleTab: ConsoleTab = ConsoleTab.OUTPUT,
    val consoleMode: ConsoleSheetMode = ConsoleSheetMode.COLLAPSED,
) {
    val activeCompiler: CompilerInfo
        get() = compilers.firstOrNull { it.id == selectedCompilerId }
            ?: CompilerInfo(
                id = selectedCompilerId,
                name = CodeLanguageCatalog.presetFor(selectedCompilerId).displayName,
            )

    val activePreset: LanguagePreset
        get() = CodeLanguageCatalog.presetFor(selectedCompilerId, activeCompiler.name)
}

class CodeEditorVM(
    private val client: OnlineCompilerClient,
    private val store: CodeEditorStore,
) : ViewModel() {

    private val _uiState: MutableStateFlow<CodeEditorUiState>
    val uiState: StateFlow<CodeEditorUiState>

    private var saveDraftJob: Job? = null
    private var runJob: Job? = null

    init {
        val initialSettings = store.settings.value
        val initialCompilerId = initialSettings.selectedCompilerId.ifBlank { "python-3.14" }
        val initialPreset = CodeLanguageCatalog.presetFor(initialCompilerId)
        val initialCode = store.loadDraft(initialCompilerId) ?: initialPreset.starterCode
        val initialStdin = store.loadStdin(initialCompilerId)

        _uiState = MutableStateFlow(
            CodeEditorUiState(
                settings = initialSettings,
                selectedCompilerId = initialCompilerId,
                code = initialCode,
                stdin = initialStdin,
            ),
        )
        uiState = _uiState.asStateFlow()

        refreshCompilers()
    }

    fun refreshCompilers() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCompilers = true, compilersError = null) }
            runCatching {
                client.fetchCompilers()
            }.onSuccess { fetched ->
                if (fetched.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            compilers = fetched,
                            isLoadingCompilers = false,
                            compilersError = null,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoadingCompilers = false) }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingCompilers = false,
                        compilersError = err.message ?: "刷新编译器列表失败",
                    )
                }
            }
        }
    }

    fun selectCompiler(compilerId: String) {
        val current = _uiState.value
        if (compilerId == current.selectedCompilerId) return

        saveDraftJob?.cancel()
        store.saveDraft(current.selectedCompilerId, current.code)
        store.saveStdin(current.selectedCompilerId, current.stdin)

        store.updateSettings { it.copy(selectedCompilerId = compilerId) }

        val targetInfo = current.compilers.firstOrNull { it.id == compilerId }
        val preset = CodeLanguageCatalog.presetFor(compilerId, targetInfo?.name)
        val nextCode = store.loadDraft(compilerId) ?: preset.starterCode
        val nextStdin = store.loadStdin(compilerId)

        _uiState.update {
            it.copy(
                settings = store.settings.value,
                selectedCompilerId = compilerId,
                code = nextCode,
                codeVersion = it.codeVersion + 1,
                stdin = nextStdin,
                runError = null,
            )
        }
    }

    fun onCodeChanged(newCode: String) {
        val compilerId = _uiState.value.selectedCompilerId
        if (_uiState.value.code == newCode) return
        _uiState.update { it.copy(code = newCode) }
        saveDraftJob?.cancel()
        saveDraftJob = viewModelScope.launch {
            delay(350)
            store.saveDraft(compilerId, newCode)
        }
    }

    fun onStdinChanged(newStdin: String) {
        val compilerId = _uiState.value.selectedCompilerId
        _uiState.update { it.copy(stdin = newStdin) }
        store.saveStdin(compilerId, newStdin)
    }

    fun resetToTemplate() {
        val current = _uiState.value
        val preset = current.activePreset
        saveDraftJob?.cancel()
        store.clearDraft(current.selectedCompilerId)
        _uiState.update {
            it.copy(
                code = preset.starterCode,
                codeVersion = it.codeVersion + 1,
                runError = null,
            )
        }
    }

    fun clearOutput() {
        _uiState.update { it.copy(lastResult = null, runError = null) }
    }

    fun setConsoleTab(tab: ConsoleTab) {
        _uiState.update { it.copy(activeConsoleTab = tab) }
    }

    fun openConsole(tab: ConsoleTab = _uiState.value.activeConsoleTab) {
        _uiState.update {
            it.copy(
                activeConsoleTab = tab,
                consoleMode = if (it.consoleMode == ConsoleSheetMode.COLLAPSED) {
                    ConsoleSheetMode.PEEK
                } else {
                    it.consoleMode
                },
            )
        }
    }

    fun collapseConsole() {
        _uiState.update { it.copy(consoleMode = ConsoleSheetMode.COLLAPSED) }
    }

    fun toggleConsoleExpanded() {
        _uiState.update {
            val next = when (it.consoleMode) {
                ConsoleSheetMode.COLLAPSED -> ConsoleSheetMode.PEEK
                ConsoleSheetMode.PEEK -> ConsoleSheetMode.EXPANDED
                ConsoleSheetMode.EXPANDED -> ConsoleSheetMode.PEEK
            }
            it.copy(consoleMode = next)
        }
    }

    fun runCode() {
        val current = _uiState.value
        if (current.isRunning) return

        saveDraftJob?.cancel()
        store.saveDraft(current.selectedCompilerId, current.code)

        runJob?.cancel()
        runJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRunning = true,
                    runError = null,
                    activeConsoleTab = ConsoleTab.OUTPUT,
                    consoleMode = if (it.consoleMode == ConsoleSheetMode.EXPANDED) {
                        ConsoleSheetMode.EXPANDED
                    } else {
                        ConsoleSheetMode.PEEK
                    },
                )
            }

            runCatching {
                client.runCode(
                    apiKey = current.settings.apiKey,
                    compilerName = current.activeCompiler.name,
                    request = CodeRunRequest(
                        compiler = current.selectedCompilerId,
                        code = current.code,
                        input = current.stdin,
                        timeLimit = current.settings.timeLimitSec,
                        memoryLimit = current.settings.memoryLimitMb,
                    ),
                )
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        lastResult = result,
                        runError = null,
                        activeConsoleTab = ConsoleTab.OUTPUT,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        runError = err.message ?: "运行失败，请检查网络连接",
                        activeConsoleTab = ConsoleTab.OUTPUT,
                    )
                }
            }
        }
    }

    fun updateApiKey(apiKey: String) {
        updateSettings { it.copy(apiKey = apiKey.trim()) }
    }

    fun resetDefaultApiKey() {
        updateSettings { it.copy(apiKey = DEFAULT_ONLINE_COMPILER_API_KEY) }
    }

    fun updateFontSize(sizeSp: Float) {
        updateSettings { it.copy(fontSizeSp = sizeSp.coerceIn(10f, 20f)) }
    }

    fun setWordWrap(enabled: Boolean) {
        updateSettings { it.copy(wordWrap = enabled) }
    }

    fun setShowLineNumbers(enabled: Boolean) {
        updateSettings { it.copy(showLineNumbers = enabled) }
    }

    fun setPinLineNumber(enabled: Boolean) {
        updateSettings { it.copy(pinLineNumber = enabled) }
    }

    fun updateTimeLimit(seconds: Int) {
        updateSettings { it.copy(timeLimitSec = seconds.coerceIn(5, 30)) }
    }

    fun updateMemoryLimit(mb: Int) {
        updateSettings { it.copy(memoryLimitMb = mb.coerceIn(128, 1024)) }
    }

    private fun updateSettings(transform: (CodeEditorSettings) -> CodeEditorSettings) {
        store.updateSettings(transform)
        _uiState.update { it.copy(settings = store.settings.value) }
    }
}
