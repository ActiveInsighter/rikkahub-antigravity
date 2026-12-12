package me.rerere.rikkahub.data.agent

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import me.rerere.rikkahub.data.workflow.DEFAULT_POCKETBASE_URL
import me.rerere.rikkahub.data.workflow.WorkflowSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URI

/** Set RIKKA_TEST_ANDROID=1 in remote-agent's platform test to supply the disposable Worker. */
class AcpWorkerIntegrationTest {
    @Test
    fun submitAndResumeAgainstLocalGateway() = runBlocking {
        val port = System.getenv("RIKKA_FIXTURE_PORT")?.toIntOrNull()
        assumeNotNull(port)
        val account = WorkflowSession(
            checkNotNull(System.getenv("RIKKA_FIXTURE_TOKEN")), "fixture", "", baseUrl = DEFAULT_POCKETBASE_URL,
        )
        val client = AcpAgentCloudClient({ account }, AcpRequest { user, path, body, query ->
            val params = query.entries.joinToString("&") { "${it.key}=${it.value}" }
            val http = URI("http://127.0.0.1:$port/v1$path?$params").toURL().openConnection() as HttpURLConnection
            try {
                http.instanceFollowRedirects = false
                http.readTimeout = 10000
                http.setRequestProperty("Authorization", "Bearer ${user.token}")
                if (body != null) {
                    http.doOutput = true
                    http.setRequestProperty("Content-Type", "application/json")
                    http.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                Json.parseToJsonElement(http.inputStream.bufferedReader().use { it.readText() })
            } finally {
                http.disconnect()
            }
        })

        suspend fun finish(job: RemoteSubmittedJob) = withTimeout(30000) {
            var snapshot = client.fetchThreadConversation(job.jobId)
            while (snapshot.isActive) {
                delay(300)
                snapshot = client.fetchThreadConversation(job.jobId, snapshot)
            }
            assertEquals("succeeded", snapshot.job.status)
            snapshot
        }

        val project = client.projects().single { "alternate" in it.agents }
        val target = AcpTarget(project.id, "alternate")
        val first = client.submitMessage("remember from-android", target)
        assertTrue(finish(first).messageNodes.last().currentMessage.toText().contains("SECOND_REPO"))
        val bound = client.session(first.threadRoot)
        assertEquals("alternate", bound.agent)
        assertTrue(bound.options.any { it.text("category") == "thought_level" })
        val second = client.submitMessage("recall", target, first.threadRoot, thinkingLevelOverride = "high")
        val nodes = finish(second).messageNodes
        assertEquals(4, nodes.size)
        val text = nodes.last().currentMessage.toText()
        assertTrue(text.contains("remembered=from-android") && text.contains("effort=high"))
        assertEquals(second.jobId, client.listRemoteThreads().single { it.threadRoot == first.threadRoot }.jobId)
    }
}
