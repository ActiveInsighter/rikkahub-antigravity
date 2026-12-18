package me.rerere.rikkahub.data.remotedev

import kotlinx.serialization.json.Json
import me.rerere.rikkahub.utils.JsonInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteDevModelsTest {
    @Test
    fun `sse parser handles comments multiline data ids and CRLF`() {
        val parser = RemoteDevSseParser()
        assertNull(parser.feedLine(": keep-alive"))
        assertNull(parser.feedLine("id: 12"))
        assertNull(parser.feedLine("event: update"))
        assertNull(parser.feedLine("data: {\"a\":1"))
        assertNull(parser.feedLine("data: ,\"b\":2}"))
        val frame = parser.feedLine("")
        assertNotNull(frame)
        assertEquals("update", frame!!.event)
        assertEquals("12", frame.id)
        assertEquals("{\"a\":1\n,\"b\":2}", frame.data)

        assertNull(parser.feedLine(": keep-alive"))
        assertNull(parser.feedLine("event: state\r"))
        assertNull(parser.feedLine("data: {\"state\":\"running\",\"done\":false}"))
        val stateFrame = parser.feedLine("")
        assertEquals("state", stateFrame?.event)
        assertEquals("{\"state\":\"running\",\"done\":false}", stateFrame?.data)
    }

    @Test
    fun `config options keep accepted task keys and parse string or object choices`() {
        val raw = Json.parseToJsonElement(
            """
            [
              {"id":"effort","name":"Effort","category":"thought_level","type":"select","currentValue":"low",
               "options":[{"value":"low","name":"Low"},{"value":"high","name":"High"}]},
              {"id":"model","name":"Model","category":"model","currentValue":"m1","options":["m1","m2"]},
              {"id":"sandbox","name":"Sandbox","category":"sandbox","currentValue":"on","options":["on"]}
            ]
            """.trimIndent()
        )
        val options = parseRemoteDevConfigOptions(raw)
        assertEquals(3, options.size)
        assertEquals("thought_level", options[0].configKey)
        assertTrue(options[0].acceptedByTaskApi)
        assertEquals("Low", options[0].choices.first().name)
        assertEquals("m2", options[1].choices.last().value)
        assertFalse(options[2].acceptedByTaskApi)
        assertTrue(parseRemoteDevConfigOptions(null).isEmpty())
    }

    @Test
    fun `events merge by sequence and ignore zero placeholders`() {
        val merged = mergeRemoteDevEvents(
            listOf(RemoteDevEvent(2, "update"), RemoteDevEvent(1, "update")),
            listOf(RemoteDevEvent(2, "update"), RemoteDevEvent(3, "stop"), RemoteDevEvent(0, "ignored")),
        )
        assertEquals(listOf(1L, 2L, 3L), merged.map { it.sequence })
        assertEquals("stop", merged.last().type)
    }

    @Test
    fun `projection merges streamed chunks and tool updates and keeps old approvals inactive`() {
        val task = RemoteDevTask(
            id = "task1",
            sessionId = "session1",
            prompt = "fix bug",
            state = "running",
            pendingApproval = RemoteDevPendingApproval(
                id = "approval-2",
                options = listOf(RemoteDevApprovalOption("allow", "Allow once", "allow_once")),
            ),
        )
        val events = listOf(
            RemoteDevEvent(1, "update", Json.parseToJsonElement(
                """{"sessionUpdate":"agent_message_chunk","content":{"type":"text","text":"Hel"}}"""
            )),
            RemoteDevEvent(2, "update", Json.parseToJsonElement(
                """{"sessionUpdate":"agent_message_chunk","content":{"type":"text","text":"lo"}}"""
            )),
            RemoteDevEvent(3, "update", Json.parseToJsonElement(
                """{"sessionUpdate":"agent_thought_chunk","content":{"type":"text","text":"check files"}}"""
            )),
            RemoteDevEvent(4, "update", Json.parseToJsonElement(
                """{"sessionUpdate":"tool_call","toolCallId":"call-1","title":"Read file","kind":"read","status":"in_progress","content":{"type":"text","text":"opening"}}"""
            )),
            RemoteDevEvent(5, "update", Json.parseToJsonElement(
                """{"sessionUpdate":"tool_call_update","toolCallId":"call-1","status":"completed","content":{"type":"text","text":"done"}}"""
            )),
            RemoteDevEvent(6, "approval", Json.parseToJsonElement(
                """{"id":"approval-1","toolCall":{"title":"Run tests","kind":"execute"},"options":[{"optionId":"yes","name":"允许一次","kind":"allow_once"},{"optionId":"no","name":"拒绝","kind":"reject_once"}]}"""
            )),
            RemoteDevEvent(7, "artifact", Json.parseToJsonElement(
                """{"id":"artifact-1","path":"report.txt","size":1536}"""
            )),
            RemoteDevEvent(8, "stop", Json.parseToJsonElement(
                """{"reason":"max_tokens","completionKind":"incomplete","retryable":true}"""
            )),
        )

        val items = projectRemoteDevTimeline(task, events)
        assertEquals(RemoteDevTimelineItem.AssistantText("Hello"), items[0])
        assertEquals(RemoteDevTimelineItem.Thought("check files"), items[1])
        val tool = items[2] as RemoteDevTimelineItem.ToolCall
        assertEquals("call-1", tool.toolCallId)
        assertEquals("Read file", tool.title)
        assertEquals("completed", tool.status)
        assertEquals("done", tool.detail)

        val oldApproval = items[3] as RemoteDevTimelineItem.Approval
        assertEquals("approval-1", oldApproval.id)
        assertEquals(2, oldApproval.options.size)
        assertFalse(isRemoteDevApprovalActive(task, oldApproval.id))

        val artifact = items[4] as RemoteDevTimelineItem.Artifact
        assertEquals("report.txt", artifact.path)
        assertEquals(1536L, artifact.size)
        assertTrue((items[5] as RemoteDevTimelineItem.Notice).text.contains("输出上限"))

        val pending = items.last() as RemoteDevTimelineItem.Approval
        assertEquals("approval-2", pending.id)
        assertEquals("工具调用需要授权", pending.title)
        assertEquals(1, pending.options.size)
        assertTrue(isRemoteDevApprovalActive(task, pending.id))
        assertFalse(isRemoteDevApprovalActive(task.copy(state = "interrupted"), pending.id))
    }

    @Test
    fun `error and stop events map to readable notices`() {
        val items = projectRemoteDevTimeline(
            RemoteDevTask(state = "failed"),
            listOf(
                RemoteDevEvent(1, "error", Json.parseToJsonElement("""{"code":"persistence_interrupted"}""")),
                RemoteDevEvent(2, "stop", Json.parseToJsonElement("""{"reason":"refusal","completionKind":"refused"}""")),
            ),
        )
        val error = items[0] as RemoteDevTimelineItem.Notice
        assertEquals(RemoteDevTone.ERROR, error.tone)
        assertTrue(error.text.contains("工作区状态未知"))
        val stop = items[1] as RemoteDevTimelineItem.Notice
        assertTrue(stop.text.contains("拒绝"))
    }

    @Test
    fun `worker base url requires https except loopback and strips trailing slash`() {
        assertEquals(
            "https://remote-agent.example.com",
            normalizeRemoteDevBaseUrl(" https://remote-agent.example.com/ "),
        )
        assertEquals("http://127.0.0.1:8787", normalizeRemoteDevBaseUrl("http://127.0.0.1:8787/"))
        assertEquals(
            "https://remote-agent.example.com",
            normalizeRemoteDevBaseUrl("remote-agent.example.com"),
        )
        assertTrue(runCatching { normalizeRemoteDevBaseUrl("http://remote-agent.example.com") }.isFailure)
        assertTrue(runCatching { normalizeRemoteDevBaseUrl("https://user:pass@remote-agent.example.com") }.isFailure)
        assertTrue(runCatching { normalizeRemoteDevBaseUrl(" ") }.isFailure)
    }

    @Test
    fun `decodes backend projections including machine recovery and completion fields`() {
        val machine = JsonInstant.decodeFromString<RemoteDevMachine>(
            """{"id":"abcdefghij12345","name":"腾讯云","enabled":true,"lastSeen":1797550000000,"runtimeVersion":"1.0.0","concurrency":3,"agents":["opencode","codex"],"projects":[{"projectId":"proj00000000001","name":"RikkaHub","agents":["opencode","codex"],"localRepoKey":"rikka"}]}"""
        )
        assertEquals("腾讯云", machine.name)
        assertEquals("1.0.0", machine.runtimeVersion)
        assertEquals(3, machine.concurrency)
        assertEquals(listOf("opencode", "codex"), machine.agents)
        assertEquals("proj00000000001", machine.projects.single().projectId)
        assertEquals(listOf("opencode", "codex"), machine.projects.single().agents)

        val session = JsonInstant.decodeFromString<RemoteDevSession>(
            """{"id":"sess00000000001","projectId":"proj00000000001","agent":"opencode","title":"修复重复消息","options":[{"id":"effort","name":"Effort","category":"thought_level","currentValue":"high","options":[{"value":"high","name":"High"}]}],"updated":"2026-12-18 10:00:00.000Z","machineId":"abcdefghij12345","recoveryRequired":true,"runtimeVersion":"1.19.6"}"""
        )
        assertEquals("abcdefghij12345", session.machineId)
        assertTrue(session.recoveryRequired)
        assertEquals("thought_level", parseRemoteDevConfigOptions(session.options).single().configKey)

        val task = JsonInstant.decodeFromString<RemoteDevTask>(
            """{"id":"task00000000001","sessionId":"sess00000000001","machineId":"abcdefghij12345","prompt":"运行测试","state":"interrupted","runAt":0,"retryOf":null,"config":{"thought_level":"high"},"files":{"inputs":[],"outputs":[]},"cursor":4,"created":"2026-12-18 10:01:00.000Z","stopReason":"max_tokens","completionKind":"incomplete","verification":[{"command":"/bin/sh","args":["-lc","./gradlew test"],"timeoutSeconds":600}],"verificationState":"passed","pendingApproval":{"id":"approval-1","options":[{"optionId":"allow","name":"允许一次","kind":"allow_once"}]}}"""
        )
        assertEquals("max_tokens", task.stopReason)
        assertEquals("incomplete", task.completionKind)
        assertEquals("high", task.config["thought_level"])
        assertEquals("passed", task.verificationState)
        assertEquals("/bin/sh", task.verification.single().command)
        assertEquals(listOf("-lc", "./gradlew test"), task.verification.single().args)
        assertEquals("approval-1", task.pendingApproval?.id)
        assertEquals("allow", task.pendingApproval?.options?.single()?.optionId)
        assertEquals("验证通过", remoteDevVerificationStateLabel(task.verificationState))
        assertTrue(remoteDevErrorCodeLabel("unsupported_agent").isNotBlank())
        assertEquals("/bin/sh -lc \"./gradlew test\"", formatRemoteDevCommand("/bin/sh", listOf("-lc", "./gradlew test")))
    }

    @Test
    fun `projection renders persisted verification results and turn diff`() {
        val task = RemoteDevTask(id = "t1", state = "succeeded", verificationState = "failed")
        val events = listOf(
            RemoteDevEvent(1, "verification", Json.parseToJsonElement(
                """{"state":"failed","commands":[{"command":"/bin/sh","args":["-lc","exit 7"],"exitCode":7,"durationMs":12,"timedOut":false,"skipped":false,"stdout":"","stderr":"boom","outputTruncated":false}]}"""
            )),
            RemoteDevEvent(2, "diff", Json.parseToJsonElement(
                """{"available":true,"taskId":"t1","baseSha":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","startSnapshot":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb","endSnapshot":"cccccccccccccccccccccccccccccccccccccccc","summary":{"files":[{"path":"A.kt","status":"modified","additions":2,"deletions":1},{"path":"B.kt","status":"added","additions":5,"deletions":0}],"additions":7,"deletions":1,"fileCount":2,"truncated":false,"patchTruncated":false},"patch":"diff --git a/A.kt b/A.kt","truncated":false}"""
            )),
        )
        val items = projectRemoteDevTimeline(task, events)
        val verification = items[0] as RemoteDevTimelineItem.Verification
        assertEquals("failed", verification.result.state)
        assertEquals(7, verification.result.commands.single().exitCode)
        assertEquals("boom", verification.result.commands.single().stderr)
        val diff = items[1] as RemoteDevTimelineItem.Diff
        assertTrue(diff.diff.available)
        assertEquals(2, diff.diff.summary.fileCount)
        assertEquals(7, diff.diff.summary.additions)
        assertEquals("added", diff.diff.summary.files[1].status)
        assertTrue(diff.diff.patch.contains("diff --git"))
    }

    @Test
    fun `task outcome labels keep protocol reason separate from completion`() {
        val limited = RemoteDevTask(state = "interrupted", stopReason = "max_tokens", completionKind = "incomplete")
        assertEquals("达到输出上限", remoteDevCompletionLabel(limited))
        assertTrue(limited.canRetry)
        assertTrue(limited.isTerminal)
        assertEquals("已中断", remoteDevStateLabel(limited.state))
        assertEquals(
            "达到轮次上限",
            remoteDevCompletionLabel(limited.copy(stopReason = "max_turn_requests")),
        )
        assertEquals("1.5 KiB", formatRemoteDevBytes(1536))
    }
}
