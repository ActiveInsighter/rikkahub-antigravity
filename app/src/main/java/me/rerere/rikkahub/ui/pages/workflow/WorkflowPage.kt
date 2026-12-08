package me.rerere.rikkahub.ui.pages.workflow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Calendar03
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.hugeicons.stroke.File02
import me.rerere.hugeicons.stroke.FileImport
import me.rerere.hugeicons.stroke.Files02
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.rikkahub.data.workflow.DEFAULT_POCKETBASE_URL
import me.rerere.rikkahub.data.workflow.DispatchStatus
import me.rerere.rikkahub.data.workflow.LibraryFolderScope
import me.rerere.rikkahub.data.workflow.RunEditorTarget
import me.rerere.rikkahub.data.workflow.RuntimeDefaultsSnapshot
import me.rerere.rikkahub.data.workflow.WorkflowRun
import me.rerere.rikkahub.data.workflow.WorkflowRuntimeConfig
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.ui.components.RikkaConfirmDialog
import org.koin.androidx.compose.koinViewModel

private enum class WorkflowNavTab(
    val label: String,
    val title: String,
) {
    RUNS("工作流", "工作流"),
    SCHEDULES("重复", "重复计划"),
    LIBRARY("收藏", "收藏与模板"),
    FILES("资料库", "资料库"),
    CONVERTER("转换", "文件转换"),
}

private sealed interface WorkflowRoute {
    data object Home : WorkflowRoute
    data object RunDetail : WorkflowRoute
    data object DslEditor : WorkflowRoute
    data object Settings : WorkflowRoute
    data object SettingsStartLinks : WorkflowRoute
    data object SettingsModels : WorkflowRoute
    data object SettingsRuntime : WorkflowRoute
    data class RuntimeConfig(val route: RuntimeConfigRoute) : WorkflowRoute
}

@Composable
fun WorkflowPage(
    vm: WorkflowVM = koinViewModel(),
    schedulesVm: WorkflowSchedulesVM = koinViewModel(),
    libraryVm: WorkflowLibraryVM = koinViewModel(),
    filesVm: WorkflowFilesVM = koinViewModel(),
    converterVm: WorkflowConverterVM = koinViewModel(),
    settingsVm: WorkflowSettingsVM = koinViewModel(),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val schedulesState by schedulesVm.uiState.collectAsStateWithLifecycle()
    val libraryState by libraryVm.uiState.collectAsStateWithLifecycle()
    val filesState by filesVm.uiState.collectAsStateWithLifecycle()
    val converterState by converterVm.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var activeTab by rememberSaveable { mutableStateOf(WorkflowNavTab.RUNS) }
    var editorTarget by remember { mutableStateOf<RunEditorTarget?>(null) }
    var editorRuntimeConfig by remember { mutableStateOf<WorkflowRuntimeConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<WorkflowRun?>(null) }
    var showCreateTemplateDialog by remember { mutableStateOf(false) }
    var pendingFileUploadTrigger by remember { mutableStateOf(false) }

    var runtimeWorking by remember { mutableStateOf<WorkflowRuntimeConfig?>(null) }
    var runtimeEditable by remember { mutableStateOf(false) }
    var runtimeLoading by remember { mutableStateOf(false) }
    var runtimeLoadError by remember { mutableStateOf<String?>(null) }
    var runtimeFormRevision by remember { mutableIntStateOf(0) }
    var runtimeLoadDefaults by remember { mutableStateOf<(suspend () -> Result<RuntimeDefaultsSnapshot>)?>(null) }
    var runtimeOnApply by remember { mutableStateOf<((WorkflowRuntimeConfig) -> Unit)?>(null) }

    val subBackStack = remember { mutableStateListOf<WorkflowRoute>(WorkflowRoute.Home) }

    fun openEditor(target: RunEditorTarget) {
        val sourceRun = when (target) {
            RunEditorTarget.Create, is RunEditorTarget.FromTemplate -> null
            is RunEditorTarget.EditDraft -> target.run
            is RunEditorTarget.EditedRerun -> target.source
        }
        editorTarget = target
        editorRuntimeConfig = sourceRun?.runtimeConfig
        if (subBackStack.lastOrNull() != WorkflowRoute.DslEditor) {
            subBackStack.add(WorkflowRoute.DslEditor)
        }
    }

    fun openRuntimeConfig(
        config: WorkflowRuntimeConfig?,
        editable: Boolean,
        loadDefaults: (suspend () -> Result<RuntimeDefaultsSnapshot>)?,
        onApply: ((WorkflowRuntimeConfig) -> Unit)?,
    ) {
        runtimeWorking = config
        runtimeEditable = editable
        runtimeLoading = false
        runtimeLoadError = null
        runtimeFormRevision = 0
        runtimeLoadDefaults = loadDefaults
        runtimeOnApply = onApply
        subBackStack.add(WorkflowRoute.RuntimeConfig(RuntimeConfigRoute.Overview))
    }

    fun popSubRoute() {
        if (subBackStack.size <= 1) return
        val popped = subBackStack.removeAt(subBackStack.lastIndex)
        when (popped) {
            WorkflowRoute.RunDetail -> vm.selectRun(null)
            WorkflowRoute.DslEditor -> {
                vm.clearError()
                editorTarget = null
                editorRuntimeConfig = null
            }
            is WorkflowRoute.RuntimeConfig -> {
                if (popped.route is RuntimeConfigRoute.Overview) {
                    runtimeLoadDefaults = null
                    runtimeOnApply = null
                }
            }
            else -> Unit
        }
    }

    LaunchedEffect(state.selectedRun) {
        if (state.selectedRun != null) {
            if (WorkflowRoute.RunDetail !in subBackStack) {
                subBackStack.add(WorkflowRoute.RunDetail)
            }
        } else {
            subBackStack.removeAll { it == WorkflowRoute.RunDetail || it is WorkflowRoute.RuntimeConfig && WorkflowRoute.DslEditor !in subBackStack }
        }
    }

    LaunchedEffect(state.session == null) {
        if (state.session == null && subBackStack.size > 1) {
            subBackStack.clear()
            subBackStack.add(WorkflowRoute.Home)
            editorTarget = null
            editorRuntimeConfig = null
            runtimeLoadDefaults = null
            runtimeOnApply = null
        }
    }

    val activeRefreshing = when (activeTab) {
        WorkflowNavTab.RUNS -> state.isRefreshing
        WorkflowNavTab.SCHEDULES -> schedulesState.isRefreshing
        WorkflowNavTab.LIBRARY -> libraryState.isRefreshing
        WorkflowNavTab.FILES -> filesState.isRefreshing
        WorkflowNavTab.CONVERTER -> converterState.isRefreshingJobs
    }

    NavDisplay(
        backStack = subBackStack,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
        modifier = Modifier.fillMaxSize(),
        onBack = ::popSubRoute,
        transitionSpec = {
            slideInHorizontally { it } togetherWith
                slideOutHorizontally { -it / 2 } + scaleOut(targetScale = 0.7f) + fadeOut()
        },
        popTransitionSpec = {
            slideInHorizontally { -it / 2 } + scaleIn(initialScale = 0.7f) + fadeIn() togetherWith
                slideOutHorizontally { it }
        },
        predictivePopTransitionSpec = {
            slideInHorizontally { -it / 2 } + scaleIn(initialScale = 0.7f) + fadeIn() togetherWith
                slideOutHorizontally { it }
        },
        entryProvider = entryProvider {
            entry<WorkflowRoute.Home> {

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(if (state.session == null) "工作流" else activeTab.title)
                },
                subtitle = {
                    Text(
                        text = state.session?.let { "已连接 · ${it.email}" }
                            ?: "编排任务，追踪每一次执行",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = { BackButton() },
                actions = {
                    if (state.session != null) {
                        IconButton(
                            onClick = {
                                when (activeTab) {
                                    WorkflowNavTab.RUNS -> vm.refresh()
                                    WorkflowNavTab.SCHEDULES -> schedulesVm.refresh()
                                    WorkflowNavTab.LIBRARY -> libraryVm.refresh()
                                    WorkflowNavTab.FILES -> filesVm.refresh()
                                    WorkflowNavTab.CONVERTER -> converterVm.refresh()
                                }
                            },
                            enabled = !activeRefreshing,
                        ) {
                            if (activeRefreshing) {
                                LoadingIndicator(modifier = Modifier.size(20.dp))
                            } else {
                                Icon(
                                    imageVector = HugeIcons.Refresh03,
                                    contentDescription = "刷新",
                                )
                            }
                        }
                        FilledTonalIconButton(
                            onClick = {
                                if (subBackStack.lastOrNull() != WorkflowRoute.Settings) {
                                    subBackStack.add(WorkflowRoute.Settings)
                                }
                            },
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = CustomColors.listItemColors.containerColor,
                            ),
                        ) {
                            Icon(
                                imageVector = HugeIcons.Settings03,
                                contentDescription = "工作流设置",
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        bottomBar = {
            if (state.session != null) {
                NavigationBar {
                    WorkflowNavTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            WorkflowNavTab.RUNS -> HugeIcons.GitFork
                            WorkflowNavTab.SCHEDULES -> HugeIcons.Calendar03
                            WorkflowNavTab.LIBRARY -> HugeIcons.Favourite
                            WorkflowNavTab.FILES -> HugeIcons.Files02
                            WorkflowNavTab.CONVERTER -> HugeIcons.File02
                        }
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (state.session != null) {
                when (activeTab) {
                    WorkflowNavTab.RUNS, WorkflowNavTab.SCHEDULES -> {
                        FloatingActionButton(
                            onClick = { openEditor(RunEditorTarget.Create) },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Icon(HugeIcons.Add01, contentDescription = "新建工作流")
                        }
                    }
                    WorkflowNavTab.LIBRARY -> {
                        if (libraryState.activeScope == LibraryFolderScope.TEMPLATE) {
                            FloatingActionButton(
                                onClick = { showCreateTemplateDialog = true },
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ) {
                                Icon(HugeIcons.Add01, contentDescription = "新建模板")
                            }
                        }
                    }
                    WorkflowNavTab.FILES -> {
                        FloatingActionButton(
                            onClick = { pendingFileUploadTrigger = true },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Icon(HugeIcons.FileImport, contentDescription = "上传文件")
                        }
                    }
                    WorkflowNavTab.CONVERTER -> Unit
                }
            }
        },
    ) { innerPadding ->
        val session = state.session
        if (session == null) {
            ConnectWorkflowView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
                initialBaseUrl = state.baseUrl.ifEmpty { DEFAULT_POCKETBASE_URL },
                isLoading = state.isLoggingIn,
                errorMessage = state.loginError,
                onConnect = { identity, password, url ->
                    vm.login(identity, password, url)
                },
            )
        } else {
            val contentModifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
            val bottomPad = 0.dp

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val enter = fadeIn() + slideInHorizontally { width -> if (forward) width / 8 else -width / 8 }
                    val exit = fadeOut() + slideOutHorizontally { width -> if (forward) -width / 8 else width / 8 }
                    enter togetherWith exit
                },
                label = "workflow_tab_transition",
            ) { tab ->
            when (tab) {
                WorkflowNavTab.RUNS -> WorkflowRunsTab(
                    modifier = contentModifier,
                    bottomPadding = bottomPad,
                    state = state,
                    favoriteRunIds = libraryState.favoriteRunIds,
                    onRefresh = vm::refresh,
                    onFilterChange = vm::setFilter,
                    onSearchChange = vm::setSearchInput,
                    onPageChange = vm::setPage,
                    onSelectRun = vm::selectRun,
                    onEditDraft = { run -> openEditor(RunEditorTarget.EditDraft(run)) },
                    onEditAsNewVersion = { run -> openEditor(RunEditorTarget.EditedRerun(run)) },
                    onCommandRun = vm::commandRun,
                    onCloneRun = vm::cloneRun,
                    onToggleFavorite = libraryVm::toggleFavoriteRun,
                    onSaveAsTemplate = libraryVm::saveRunAsTemplate,
                    onRequestDelete = { deleteTarget = it },
                    onClearError = vm::clearError,
                    onOpenCreate = { openEditor(RunEditorTarget.Create) },
                )

                WorkflowNavTab.SCHEDULES -> WorkflowSchedulesTab(
                    modifier = contentModifier,
                    state = schedulesState,
                    bottomPadding = bottomPad,
                    onRefresh = schedulesVm::refresh,
                    onPageChange = schedulesVm::setPage,
                    onToggle = schedulesVm::toggle,
                    onDelete = schedulesVm::delete,
                    onOpenRun = vm::openRunById,
                    onOpenCreateRun = { openEditor(RunEditorTarget.Create) },
                    onClearError = schedulesVm::clearError,
                )

                WorkflowNavTab.LIBRARY -> WorkflowLibraryTab(
                    modifier = contentModifier,
                    state = libraryState,
                    bottomPadding = bottomPad,
                    onRefresh = libraryVm::refresh,
                    onScopeChange = libraryVm::setScope,
                    onOpenFolder = libraryVm::openFolder,
                    onSearchChange = libraryVm::setSearchQuery,
                    onCreateFolder = libraryVm::createFolder,
                    onRenameFolder = libraryVm::renameFolder,
                    onDeleteFolder = libraryVm::deleteFolder,
                    onOpenRun = vm::openRunById,
                    onMoveFavorite = libraryVm::moveFavorite,
                    onDeleteFavorite = libraryVm::deleteFavorite,
                    onUseTemplate = { tpl ->
                        openEditor(
                            RunEditorTarget.FromTemplate(
                                title = tpl.title,
                                planText = tpl.planText,
                            ),
                        )
                    },
                    onCreateTemplate = libraryVm::createTemplate,
                    onUpdateTemplate = libraryVm::updateTemplate,
                    onMoveTemplate = libraryVm::moveTemplate,
                    onDuplicateTemplate = libraryVm::duplicateTemplate,
                    onDeleteTemplate = libraryVm::deleteTemplate,
                    onClearError = libraryVm::clearError,
                    onClearNotice = libraryVm::clearNotice,
                    showCreateTemplateDialog = showCreateTemplateDialog,
                    onDismissCreateTemplateDialog = { showCreateTemplateDialog = false },
                )

                WorkflowNavTab.FILES -> WorkflowFilesTab(
                    modifier = contentModifier,
                    state = filesState,
                    bottomPadding = bottomPad,
                    onRefresh = filesVm::refresh,
                    onOpenFolder = filesVm::openFolder,
                    onSearchChange = filesVm::setSearchQuery,
                    onTypeFilterChange = filesVm::setTypeFilter,
                    onSortChange = filesVm::setSort,
                    onUploadUri = filesVm::uploadFromUri,
                    onOpenPreview = filesVm::openPreview,
                    onClosePreview = filesVm::closePreview,
                    onRenameFile = filesVm::renameFile,
                    onMoveFile = filesVm::moveFile,
                    onDeleteFile = filesVm::deleteFile,
                    onCreateFolder = filesVm::createFolder,
                    onRenameFolder = filesVm::renameFolder,
                    onDeleteFolder = filesVm::deleteFolder,
                    onUseFileInRun = { file ->
                        val baseTitle = file.fileName.substringBeforeLast('.')
                        val plan = buildString {
                            appendLine("@run=$baseTitle")
                            appendLine("@mode=serial")
                            appendLine()
                            appendLine("@task Task {")
                            appendLine("  @mode=serial")
                            appendLine("  @let source_file=<${file.sourceUrl}>")
                            appendLine()
                            appendLine("  @event Event {")
                            appendLine("    {")
                            appendLine("      请阅读并处理资料：%source_file%")
                            appendLine("    }")
                            appendLine("  }")
                            appendLine("}")
                        }
                        openEditor(RunEditorTarget.FromTemplate(baseTitle, plan))
                    },
                    onClearError = filesVm::clearError,
                    onClearNotice = filesVm::clearNotice,
                    pendingUploadTrigger = pendingFileUploadTrigger,
                    onConsumeUploadTrigger = { pendingFileUploadTrigger = false },
                )

                WorkflowNavTab.CONVERTER -> WorkflowConverterTab(
                    modifier = contentModifier,
                    state = converterState,
                    libraryFiles = filesState.drive.files,
                    bottomPadding = bottomPad,
                    onRefresh = converterVm::refresh,
                    onPageChange = converterVm::setPage,
                    onUploadPdf = converterVm::uploadPdfFromUri,
                    onClearUploadedPdf = converterVm::clearUploadedPdf,
                    onCreateJob = converterVm::createJob,
                    onCancelJob = converterVm::cancelJob,
                    onRerunJob = converterVm::rerunJob,
                    onRequestDownload = converterVm::requestDownloadUrl,
                    onSaveConfig = converterVm::saveConfig,
                    onClearError = converterVm::clearError,
                    onClearNotice = converterVm::clearNotice,
                )
            }
            }
        }
    }
            }

            entry<WorkflowRoute.RunDetail> {
                val run = state.selectedRun
                if (run != null) {
                    WorkflowRunDetailPage(
                        run = run,
                        detail = state.detail,
                        isMutating = state.isMutating,
                        onDismiss = ::popSubRoute,
                        onRefresh = vm::refreshSelectedRunDetail,
                        onSelectVersion = vm::selectRun,
                        onEditDraft = { targetRun -> openEditor(RunEditorTarget.EditDraft(targetRun)) },
                        onEditAsNewVersion = { targetRun -> openEditor(RunEditorTarget.EditedRerun(targetRun)) },
                        onCommand = { action -> vm.commandRun(run, action) },
                        onClone = { status -> vm.cloneRun(run, status) },
                        onDelete = {
                            vm.selectRun(null)
                            deleteTarget = run
                        },
                        onOpenRuntimeConfig = { config ->
                            openRuntimeConfig(
                                config = config,
                                editable = false,
                                loadDefaults = null,
                                onApply = null,
                            )
                        },
                        onLoadEvents = { taskId -> vm.loadEventsForTask(taskId) },
                        onLoadActs = { event -> vm.loadActsForEvent(event) },
                        onLoadMessages = { actId, page -> vm.loadMessagesForAct(actId, page) },
                        onOpenMessage = vm::openMessageDetail,
                        onRetryMessage = vm::retryMessageDetail,
                        onCloseMessage = vm::closeMessageDetail,
                    )
                }
            }

            entry<WorkflowRoute.DslEditor> {
                val target = editorTarget
                if (target != null && state.session != null) {
                    WorkflowDslEditorPage(
                        target = target,
                        isMutating = state.isMutating,
                        errorMessage = state.errorMessage,
                        onClearError = vm::clearError,
                        onDismiss = ::popSubRoute,
                        loadRuntimeDefaults = settingsVm::loadRuntimeDefaults,
                        runtimeConfig = editorRuntimeConfig,
                        onRuntimeConfigChange = { editorRuntimeConfig = it },
                        onOpenRuntimeConfig = { config, editable, onApply ->
                            openRuntimeConfig(
                                config = config,
                                editable = editable,
                                loadDefaults = if (editable) settingsVm::loadRuntimeDefaults else null,
                                onApply = onApply,
                            )
                        },
                        onSubmit = { title, planText, status, recurrence, runtimeConfig ->
                            val onDone: (WorkflowRun) -> Unit = {
                                popSubRoute()
                                if (recurrence != null) {
                                    schedulesVm.refresh()
                                }
                            }
                            when (target) {
                                RunEditorTarget.Create, is RunEditorTarget.FromTemplate ->
                                    vm.createRun(title, planText, status, recurrence, runtimeConfig, onDone)
                                is RunEditorTarget.EditDraft -> vm.updateDraft(
                                    runId = target.run.id,
                                    title = title,
                                    planText = planText,
                                    publish = status == DispatchStatus.QUEUED,
                                    recurrence = recurrence,
                                    runtimeConfig = runtimeConfig,
                                    onSuccess = onDone,
                                )
                                is RunEditorTarget.EditedRerun -> vm.createEditedRun(
                                    sourceId = target.source.id,
                                    title = title,
                                    planText = planText,
                                    status = status,
                                    recurrence = recurrence,
                                    runtimeConfig = runtimeConfig,
                                    onSuccess = onDone,
                                )
                            }
                        },
                    )
                }
            }

            entry<WorkflowRoute.Settings> {
                state.session?.let { session ->
                    WorkflowSettingsPage(
                        session = session,
                        state = settingsState,
                        onBack = ::popSubRoute,
                        onRefresh = settingsVm::refreshAll,
                        onDisconnect = {
                            subBackStack.clear()
                            subBackStack.add(WorkflowRoute.Home)
                            vm.logout()
                        },
                        onOpenStartLinks = { subBackStack.add(WorkflowRoute.SettingsStartLinks) },
                        onOpenModels = { subBackStack.add(WorkflowRoute.SettingsModels) },
                        onOpenRuntime = { subBackStack.add(WorkflowRoute.SettingsRuntime) },
                        onClearError = settingsVm::clearError,
                        onClearNotice = settingsVm::clearNotice,
                    )
                }
            }

            entry<WorkflowRoute.SettingsStartLinks> {
                WorkflowSettingsStartLinksPage(
                    state = settingsState,
                    onBack = ::popSubRoute,
                    onRefresh = settingsVm::refreshAll,
                    onAdd = settingsVm::addStartLink,
                    onUpdate = settingsVm::updateStartLink,
                    onDelete = settingsVm::deleteStartLink,
                    onReset = settingsVm::resetStartLinks,
                    onClearError = settingsVm::clearError,
                    onClearNotice = settingsVm::clearNotice,
                )
            }

            entry<WorkflowRoute.SettingsModels> {
                WorkflowSettingsModelsPage(
                    state = settingsState,
                    onBack = ::popSubRoute,
                    onRefreshCatalog = settingsVm::refreshModelCatalog,
                    onAddSavedModel = settingsVm::addSavedModel,
                    onRemoveSavedModel = settingsVm::removeSavedModel,
                    onClearError = settingsVm::clearError,
                    onClearNotice = settingsVm::clearNotice,
                )
            }

            entry<WorkflowRoute.SettingsRuntime> {
                WorkflowSettingsRuntimePage(
                    state = settingsState,
                    onBack = ::popSubRoute,
                    onRefresh = settingsVm::refreshAll,
                    onSaveRuntimeDefaults = settingsVm::saveRuntimeDefaults,
                    onClearError = settingsVm::clearError,
                    onClearNotice = settingsVm::clearNotice,
                )
            }

            entry<WorkflowRoute.RuntimeConfig> { entry ->
                WorkflowRuntimeConfigSubPage(
                    route = entry.route,
                    working = runtimeWorking,
                    editable = runtimeEditable,
                    startLinks = settingsState.preferences.startLinks,
                    loading = runtimeLoading,
                    loadError = runtimeLoadError,
                    formRevision = runtimeFormRevision,
                    onClearError = { runtimeLoadError = null },
                    onReloadDefaults = runtimeLoadDefaults?.let { loader ->
                        {
                            runtimeLoading = true
                            runtimeLoadError = null
                            scope.launch {
                                try {
                                    loader().onSuccess {
                                        runtimeWorking = it.config
                                        runtimeFormRevision++
                                    }.onFailure {
                                        runtimeLoadError = it.message ?: "读取默认配置失败"
                                    }
                                } finally {
                                    runtimeLoading = false
                                }
                            }
                        }
                    },
                    onUpdateWorking = { runtimeWorking = it },
                    onPushRoute = { next -> subBackStack.add(WorkflowRoute.RuntimeConfig(next)) },
                    onPopRoute = ::popSubRoute,
                    onApply = runtimeOnApply?.let { apply ->
                        { next ->
                            apply(next)
                            popSubRoute()
                        }
                    },
                )
            }
        },
    )

    deleteTarget?.let { target ->
        RikkaConfirmDialog(
            show = true,
            title = "删除 Run？",
            confirmText = "删除",
            dismissText = "取消",
            onConfirm = {
                deleteTarget = null
                vm.deleteRun(target)
            },
            onDismiss = { deleteTarget = null },
        ) {
            Text(
                text = "确定要删除「${target.displayTitle}」(${target.versionLabel}) 吗？此操作无法撤销。",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
