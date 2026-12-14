package me.rerere.rikkahub.data.agent

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentJobInvalidationsTest {
    @Test
    fun activeJobReconcilesAfterFallbackTimeoutAndBurstsPreserveJobRefresh() = runTest {
        val updates = AgentJobInvalidations(initiallyActive = true)
        assertTrue(updates.next())

        repeat(2) {
            val next = async { updates.next() }
            advanceTimeBy(20_000)
            assertFalse(next.isCompleted)
            updates.invalidate(refreshJob = false)
            assertFalse(next.await())
        }

        // Fallback reconciliation fires after 30s of silence so stalled SSE does not drop completion.
        val fallback = async { updates.next() }
        advanceTimeBy(29_000)
        assertFalse(fallback.isCompleted)
        advanceTimeBy(2_000)
        assertTrue(fallback.isCompleted)
        assertTrue(fallback.await())

        val next = async { updates.next() }
        updates.invalidate(refreshJob = false)
        updates.invalidate(refreshJob = true)
        updates.invalidate(refreshJob = false)
        advanceTimeBy(50)
        assertTrue(next.isCompleted)
        assertTrue(next.await())
    }

    @Test
    fun terminalJobWaitsForARealEventWithoutPolling() = runTest {
        val updates = AgentJobInvalidations(initiallyActive = true)
        assertTrue(updates.next())
        updates.setActive(false)
        val next = async { updates.next() }

        advanceTimeBy(120_000)
        assertFalse(next.isCompleted)

        updates.invalidate(refreshJob = true)
        assertTrue(next.await())
    }
}
