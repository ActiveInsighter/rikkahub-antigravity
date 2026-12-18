package me.rerere.rikkahub.di

import android.content.Context
import me.rerere.rikkahub.data.files.ChatDraftStore
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.FavoriteRepository
import me.rerere.rikkahub.data.repository.FilesRepository
import me.rerere.rikkahub.data.repository.FolderRepository
import me.rerere.rikkahub.data.repository.GenMediaRepository
import me.rerere.rikkahub.data.repository.MediaCreationRepository
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.TranslationHistoryRepository
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.rikkahub.data.skills.SkillManager
import me.rerere.rikkahub.data.sync.importer.DeepSeekMigrator
import me.rerere.rikkahub.data.workflow.WorkflowRepository
import me.rerere.workspace.ProotShellRunner
import me.rerere.workspace.RootfsInstaller
import me.rerere.workspace.WorkspaceBindMount
import me.rerere.workspace.WorkspaceManager
import me.rerere.workspace.ssh.SshConnectionPool
import org.koin.dsl.module
import org.koin.dsl.onClose
import java.io.File

val repositoryModule = module {
    single {
        ConversationRepository(get(), get(), get(), get(), get(), get())
    }

    single {
        FolderRepository(get(), get())
    }

    single {
        MemoryRepository(get())
    }

    single {
        TranslationHistoryRepository(get())
    }

    single {
        GenMediaRepository(get())
    }

    single {
        MediaCreationRepository(context = get(), database = get(), dao = get(), json = get())
    }

    single {
        FilesRepository(get())
    }

    single {
        FavoriteRepository(get())
    }

    single {
        val context: Context = get()
        WorkspaceManager(
            baseDir = File(context.filesDir, "workspaces"),
            shellRunner = ProotShellRunner(
                nativeLibraryDir = File(context.applicationInfo.nativeLibraryDir),
            ),
            // 同一份挂载表同时用于 PRoot 的 -b 参数 (命令执行与终端)、文件工具的路径解析和写入审批, 避免多处漂移
            bindMounts = listOf(
                WorkspaceBindMount(
                    source = File(context.filesDir, FileFolders.SKILLS).apply { mkdirs() },
                    target = "/skills",
                    writable = true,
                ),
                WorkspaceBindMount(
                    source = File(context.filesDir, FileFolders.BUILTIN_SKILLS).apply { mkdirs() },
                    target = "/builtin_skills",
                ),
                WorkspaceBindMount(
                    source = File(context.filesDir, FileFolders.TOOL_OUTPUTS).apply { mkdirs() },
                    target = "/tool_outputs",
                ),
                WorkspaceBindMount(
                    source = File(context.filesDir, FileFolders.UPLOAD).apply { mkdirs() },
                    target = "/upload",
                ),
            ),
        )
    }

    single {
        RootfsInstaller(get())
    }

    single {
        SshConnectionPool()
    } onClose { it?.close() }

    single {
        WorkspaceRepository(get(), get(), get(), get(), get())
    }

    single {
        FilesManager(get(), get(), get())
    }

    single {
        ChatDraftStore(get(), get())
    }

    single {
        SkillManager(get(), get())
    }

    single {
        WorkflowRepository(get(), get(), get())
    }

    single {
        me.rerere.rikkahub.data.workflow.WorkflowLibraryRepository(get())
    }

    single {
        me.rerere.rikkahub.data.workflow.WorkflowConverterRepository(get())
    }

    single {
        me.rerere.rikkahub.data.workflow.WorkflowSettingsRepository(get())
    }

    single<me.rerere.rikkahub.data.agent.AgentCloudClient> {
        me.rerere.rikkahub.data.agent.PocketBaseAgentCloudClient(get())
    }

    single {
        me.rerere.rikkahub.data.agent.AgentGatewayClient(get())
    }

    single {
        me.rerere.rikkahub.data.agent.AgentRepository(get(), get(), get(), get(), get(), get(), get(), get())
    }

    single {
        me.rerere.rikkahub.data.agent.PocketBaseAgentRealtime(get())
    }

    single {
        me.rerere.rikkahub.data.remotedev.RemoteDevSettingsStore(get())
    }

    single {
        me.rerere.rikkahub.data.remotedev.RemoteDevClient(get(), get())
    }

    single {
        me.rerere.rikkahub.data.remotedev.RemoteDevRepository(get(), get(), get())
    }

    single {
        me.rerere.rikkahub.data.remotedev.RemoteDevArtifactStore(get())
    }

    single(createdAtStart = true) {
        me.rerere.rikkahub.data.agent.AgentRealtimeSync(get(), get(), get(), get())
    }

    single {
        me.rerere.rikkahub.data.examdocs.ExamDocsRepository(get(), get(), get(), get())
    }
    single { me.rerere.rikkahub.data.examdocs.DocsDatabase.create(get()) }
    single { me.rerere.rikkahub.data.examdocs.DocsCloudClient(get()) }
    single { me.rerere.rikkahub.data.examdocs.DocsAccountRepository(get(), get()) }
    single { me.rerere.rikkahub.data.examdocs.DocsProgressRepository(get(), get(), get(), get()) }
    single { me.rerere.rikkahub.data.beszel.BeszelSettingsStore(get()) }
    single { me.rerere.rikkahub.data.beszel.BeszelClient(get()) }
    single { me.rerere.rikkahub.data.pocketbase.PocketBaseSettingsStore(get()) }
    single { me.rerere.rikkahub.data.pocketbase.PocketBaseClient(get(), get()) }

    single {
        DeepSeekMigrator(get(), get(), get(), get())
    }
}
