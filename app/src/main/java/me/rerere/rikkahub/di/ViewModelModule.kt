package me.rerere.rikkahub.di

import me.rerere.rikkahub.ui.pages.assistant.AssistantVM
import me.rerere.rikkahub.ui.pages.assistant.detail.AssistantDetailVM
import me.rerere.rikkahub.ui.pages.backup.BackupVM
import me.rerere.rikkahub.ui.pages.chat.ChatDrawerVM
import me.rerere.rikkahub.ui.pages.chat.ChatVM
import me.rerere.rikkahub.ui.pages.debug.DebugVM
import me.rerere.rikkahub.ui.pages.extensions.PromptVM
import me.rerere.rikkahub.ui.pages.extensions.QuickMessagesVM
import me.rerere.rikkahub.ui.pages.extensions.skills.SkillDetailVM
import me.rerere.rikkahub.ui.pages.extensions.skills.SkillsVM
import me.rerere.rikkahub.ui.pages.extensions.workspace.WorkspaceDetailVM
import me.rerere.rikkahub.ui.pages.extensions.workspace.WorkspaceSshEditorVM
import me.rerere.rikkahub.ui.pages.extensions.workspace.WorkspaceVM
import me.rerere.rikkahub.ui.pages.favorite.FavoriteVM
import me.rerere.rikkahub.ui.pages.history.HistoryVM
import me.rerere.rikkahub.ui.pages.home.HomeVM
import me.rerere.rikkahub.ui.pages.home.ProfileVM
import me.rerere.rikkahub.ui.pages.imggen.ImgGenVM
import me.rerere.rikkahub.ui.pages.mediacreation.MediaCreationSessionsVM
import me.rerere.rikkahub.ui.pages.mediacreation.MediaCreationVM
import me.rerere.rikkahub.ui.pages.memory.MemoryFileVM
import me.rerere.rikkahub.ui.pages.quickstart.QuickStartVM
import me.rerere.rikkahub.ui.pages.search.SearchVM
import me.rerere.rikkahub.ui.pages.setting.SettingVM
import me.rerere.rikkahub.ui.pages.share.handler.ShareHandlerVM
import me.rerere.rikkahub.ui.pages.stats.AgentStatsVM
import me.rerere.rikkahub.ui.pages.stats.StatsVM
import me.rerere.rikkahub.ui.pages.translator.TranslatorVM
import me.rerere.rikkahub.ui.pages.workflow.WorkflowConverterVM
import me.rerere.rikkahub.ui.pages.workflow.WorkflowFilesVM
import me.rerere.rikkahub.ui.pages.workflow.WorkflowLibraryVM
import me.rerere.rikkahub.ui.pages.workflow.WorkflowSchedulesVM
import me.rerere.rikkahub.ui.pages.workflow.WorkflowSettingsVM
import me.rerere.rikkahub.ui.pages.workflow.WorkflowVM
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val viewModelModule = module {
    viewModel<ChatVM> { params ->
        ChatVM(
            id = params[0],
            assistantId = params[1],
            context = get(),
            settingsStore = get(),
            chatService = get(),
            updateChecker = get(),
            analytics = get(),
            filesManager = get(),
            favoriteRepository = get(),
            backgroundShellManager = get(),
            draftStore = get(),
            appScope = get(),
        )
    }
    viewModelOf(::ChatDrawerVM)
    viewModelOf(::HomeVM)
    viewModelOf(::ProfileVM)
    viewModelOf(::SettingVM)
    viewModelOf(::DebugVM)
    viewModelOf(::HistoryVM)
    viewModelOf(::AssistantVM)
    viewModel<AssistantDetailVM> {
        AssistantDetailVM(
            id = it.get(),
            settingsStore = get(),
            memoryRepository = get(),
            memoryConsolidationScheduler = get(),
            filesManager = get(),
            skillManager = get(),
            workspaceRepository = get(),
        )
    }
    viewModel<MemoryFileVM> {
        MemoryFileVM(
            memoryId = it[0],
            path = it[1],
            memoryRepository = get(),
        )
    }
    viewModelOf(::TranslatorVM)
    viewModel<ShareHandlerVM> {
        ShareHandlerVM(
            text = it.get(),
            settingsStore = get(),
        )
    }
    viewModelOf(::BackupVM)
    viewModelOf(::QuickStartVM)
    viewModelOf(::ImgGenVM)
    viewModelOf(::MediaCreationSessionsVM)
    viewModel<MediaCreationVM> {
        MediaCreationVM(
            id = it.get(),
            context = get(),
            settingsStore = get(),
            repository = get(),
            service = get(),
            remoteFileStore = get(),
            appScope = get(),
        )
    }
    viewModelOf(::PromptVM)
    viewModelOf(::QuickMessagesVM)
    viewModelOf(::SkillsVM)
    viewModelOf(::SkillDetailVM)
    viewModelOf(::WorkspaceVM)
    viewModel<WorkspaceDetailVM> {
        WorkspaceDetailVM(
            id = it.get(),
            repository = get(),
            terminalSessionManager = get(),
            backgroundShellManager = get(),
        )
    }
    viewModel<WorkspaceSshEditorVM> {
        WorkspaceSshEditorVM(
            id = it.getOrNull(),
            repository = get(),
        )
    }
    viewModelOf(::FavoriteVM)
    viewModelOf(::SearchVM)
    viewModelOf(::StatsVM)
    viewModelOf(::AgentStatsVM)
    viewModelOf(::WorkflowVM)
    viewModelOf(::WorkflowSchedulesVM)
    viewModelOf(::WorkflowLibraryVM)
    viewModelOf(::WorkflowFilesVM)
    viewModelOf(::WorkflowConverterVM)
    viewModelOf(::WorkflowSettingsVM)
    viewModel<me.rerere.rikkahub.ui.pages.agent.AgentVM> { params ->
        me.rerere.rikkahub.ui.pages.agent.AgentVM(
            catalog = get(),
            id = params.get(),
            repository = get(),
            settingsStore = get(),
            globalSettingsStore = get(),
            workflowRepository = get(),
            gatewayClient = get(),
        )
    }
    viewModel {
        me.rerere.rikkahub.ui.pages.agent.AgentDrawerVM(
            context = get(),
            repository = get(),
            settingsStore = get(),
        )
    }
    viewModel {
        me.rerere.rikkahub.ui.pages.agent.AgentWorkflowVM(
            catalog = get(),
            cloudClient = get(),
            settingsStore = get(),
            workflowRepository = get(),
        )
    }
    viewModel {
        me.rerere.rikkahub.ui.pages.remotedev.RemoteDevVM(
            repository = get(),
            artifactStore = get(),
        )
    }
    viewModel { params ->
        me.rerere.rikkahub.ui.pages.examdocs.ExamDocsVM(
            initialUrl = params.getOrNull(),
            repository = get(),
        )
    }
    viewModel {
        me.rerere.rikkahub.ui.pages.examdocs.ExamDocsStatsVM(
            examDocsRepository = get(),
            progressRepository = get(),
            accountRepository = get(),
        )
    }
    viewModel {
        me.rerere.rikkahub.ui.pages.beszel.BeszelVM(
            client = get(),
            settingsStore = get(),
        )
    }
    viewModel { params ->
        me.rerere.rikkahub.ui.pages.beszel.BeszelDetailVM(
            systemId = params.get(),
            client = get(),
            settingsStore = get(),
        )
    }
    viewModel {
        me.rerere.rikkahub.ui.pages.pocketbase.PocketBaseVM(
            client = get(),
            settingsStore = get(),
        )
    }
    viewModel { params ->
        me.rerere.rikkahub.ui.pages.pocketbase.PocketBaseCollectionVM(
            collectionName = params.get(),
            client = get(),
            settingsStore = get(),
        )
    }
}
