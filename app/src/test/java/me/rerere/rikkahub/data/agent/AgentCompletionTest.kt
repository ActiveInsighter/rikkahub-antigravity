package me.rerere.rikkahub.data.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentCompletionTest {
    private val row = AgentConversationEntity(
        id = "thread", title = "task", createAt = 1L, updateAt = 2L, remoteJobId = "job",
    )

    @Test
    fun followOnlyTheCurrentUnfinishedTurn() {
        for (status in listOf("queued", "dispatching", "pending", "running")) {
            val running = row.copy(remoteStatus = status)
            assertTrue(running.isTracking("job"))
            assertFalse(running.isTracking("old-job"))
        }
    }

    @Test
    fun stopOnCompletionCancellationOrDeletion() {
        for (status in listOf("succeeded", "failed", "partial", "canceled", "cancelled", null)) {
            assertFalse(row.copy(remoteStatus = status).isTracking("job"))
        }
        val deleted: AgentConversationEntity? = null
        assertFalse(deleted.isTracking("job"))
    }
}
