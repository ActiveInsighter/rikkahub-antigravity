package me.rerere.rikkahub.data.agent

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.Build
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.conversationIntent
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.event.AppEvent
import me.rerere.rikkahub.data.event.AppEventBus
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.workflow.WorkflowRepository
import me.rerere.rikkahub.utils.JsonInstant
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import kotlin.uuid.Uuid

@RunWith(AndroidJUnit4::class)
class AgentContinuationTest {
    @Test
    fun concurrentRefreshPostsOneNotificationLinkedToTheAgentThread() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        val koin = GlobalContext.get()
        val settings = koin.get<SettingsStore>()
        val previous = settings.awaitLoaded().displaySetting.enableNotificationOnMessageGeneration
        val events = koin.get<AppEventBus>()
        val notifications = app.getSystemService(NotificationManager::class.java)
        val id = Uuid.random()
        val db = Room.inMemoryDatabaseBuilder(app, AgentDatabase::class.java).build()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val body = when (chain.request().url.encodedPath) {
                "/api/collections/aw_clients/auth-with-password" ->
                    """{"token":"fixture","record":{"id":"owner","email":"agent@example.test"}}"""
                "/api/anyworkflow/gemini/jobs/finished" ->
                    """{"job":{"id":"finished","status":"succeeded","prompt":"test","title":"fixture"},"messages":[]}"""
                else -> error("Unexpected request")
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(body.toResponseBody()).build()
        }.build()
        val workflow = WorkflowRepository(instrumentation.context, http, JsonInstant)
        val repo = AgentRepository(db, PocketBaseAgentCloudClient(workflow), workflow,
            koin.get<AppScope>(), events, AgentGatewayClient(http), app, AgentSettingsStore(app))
        val received = mutableListOf<AppEvent.AgentJobFinished>()
        val listener = launch(start = CoroutineStart.UNDISPATCHED) {
            events.events.filterIsInstance<AppEvent.AgentJobFinished>().collect {
                if (it.conversationId == id) received.add(it)
            }
        }
        try {
            settings.update { it.copy(displaySetting = it.displaySetting.copy(enableNotificationOnMessageGeneration = true)) }
            workflow.login("agent@example.test", "fixture", "https://example.test").getOrThrow()
            db.conversationDao().upsert(AgentConversationEntity(
                id.toString(), "fixture", 1, 1, remoteJobId = "finished", remoteStatus = "running",
            ))
            val refreshes = List(2) { async { repo.syncConversationFromRemote(id).getOrThrow() } }
            refreshes.forEach { it.await() }
            val notificationId = 100_000 + (id.hashCode() and 0x0FFFFFFF)
            withTimeout(10_000) {
                while (notifications.activeNotifications.none { it.id == notificationId }) delay(100)
            }
            assertEquals(1, received.size)
            val notification = notifications.activeNotifications.single { it.id == notificationId }.notification
            val expected = PendingIntent.getActivity(
                app, notificationId, conversationIntent(app, id.toString(), agent = true),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            check(expected != null)
            assertEquals(expected, notification.contentIntent)
            repo.showConversation(id)
            withTimeout(10_000) {
                while (notifications.activeNotifications.any { it.id == notificationId }) delay(100)
            }
        } finally {
            listener.cancel()
            workflow.logout()
            db.close()
            events.emit(AppEvent.AgentConversationOpened(id))
            settings.update { it.copy(displaySetting = it.displaySetting.copy(enableNotificationOnMessageGeneration = previous)) }
        }
    }

    @Test
    fun continuationRestoresFailedTurnWithStepsAndNoReply() = runBlocking {
        val responses = mapOf(
            "/api/collections/aw_clients/auth-with-password" to
                """{"token":"fixture","record":{"id":"owner","email":"agent@example.test"}}""",
            "/api/anyworkflow/gemini/jobs/next" to """
                {
                  "job":{"id":"next","model":"Antigravity","status":"running","prompt":"继续完成",
                         "parentMessage":"failed","history":[{"role":"user","text":"原始任务"}]},
                  "messages":[{"id":"next-message"}]
                }
            """.trimIndent(),
            "/api/anyworkflow/gemini/jobs/next/messages/next-message" to
                """{"id":"next-message","job":"next","status":"running","streamRevision":0}""",
            "/api/anyworkflow/gemini/jobs/next/messages/next-message/parts" to """{"items":[]}""",
            "/api/collections/aw_gemini_messages/records/failed" to """
                {"id":"failed","job":"first","status":"failed","streamRevision":2,
                 "error":"Antigravity 请求失败（HTTP 400）"}
            """.trimIndent(),
            "/api/collections/aw_gemini_jobs/records/first" to
                """{"id":"first","model":"Antigravity","status":"failed","prompt":"原始任务"}""",
            "/api/anyworkflow/gemini/jobs/first/messages/failed/parts" to """
                {
                  "items":[
                    {"key":"think","sequence":1,"revision":1,
                     "part":{"type":"reasoning","reasoning":"分析任务","status":"completed"}},
                    {"key":"tool","sequence":2,"revision":2,
                     "part":{"type":"server_tool","status":"failed","toolCallId":"list-1","toolName":"list_dir",
                             "input":{"cwd":"/workspace"},"output":{"exitCode":1}}}
                  ],
                  "nextCursor":2,"hasMore":false
                }
            """.trimIndent(),
        )
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = responses.getValue(request.url.encodedPath)
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody())
                .build()
        }.build()
        val workflow = WorkflowRepository(InstrumentationRegistry.getInstrumentation().context, http, JsonInstant)
        try {
            workflow.login("agent@example.test", "fixture", "https://example.test").getOrThrow()
            val cloud = PocketBaseAgentCloudClient(workflow)
            val thread = cloud.fetchThreadConversation("next")
            val messages = thread.messageNodes.map { it.currentMessage }

            assertEquals(
                listOf(MessageRole.USER, MessageRole.ASSISTANT, MessageRole.USER, MessageRole.ASSISTANT),
                messages.map { it.role },
            )
            assertEquals("原始任务", (messages[0].parts.single() as UIMessagePart.Text).text)
            assertEquals("分析任务", messages[1].parts.filterIsInstance<UIMessagePart.Reasoning>().single().reasoning)
            val tool = messages[1].parts.filterIsInstance<UIMessagePart.ServerTool>().single()
            assertEquals("list_dir", tool.toolName)
            assertEquals("""{"exitCode":1}""", tool.output.toString())
            assertEquals("Antigravity 请求失败（HTTP 400）", messages[1].parts.filterIsInstance<UIMessagePart.Notice>().single().text)
            assertEquals("继续完成", (messages[2].parts.single() as UIMessagePart.Text).text)

            val refreshed = cloud.fetchThreadConversation("next", previous = thread, refreshJob = false)
            assertEquals(thread.messageNodes.dropLast(1), refreshed.messageNodes.dropLast(1))
        } finally {
            workflow.logout()
        }
    }
}
