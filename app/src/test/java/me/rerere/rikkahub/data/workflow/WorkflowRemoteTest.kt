package me.rerere.rikkahub.data.workflow

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.Instant

class WorkflowRemoteTest {
    private val now = Instant.parse("2026-12-31T15:59:00Z")

    private fun write(timing: WorkflowTiming, previous: String? = null) =
        buildJsonObject { timing.writeTo(this, previous, now) }

    @Test
    fun dailyFirstRunUsesFixedOffsetAndRollsOverAtExactMinute() {
        val timing = WorkflowTiming(daily = DailyRecurrence(time = "00:00", utcOffsetMinutes = 480))
        val first = Instant.parse("2026-12-31T16:00:00Z")
        assertEquals(first, timing.resolve(now))
        assertEquals(first.plusSeconds(86400), timing.resolve(first))
        assertEquals(first.toString(), write(timing)["scheduledAt"]?.jsonPrimitive?.content)
        assertEquals("00:00", write(timing)["recurrence"]?.jsonObject?.get("time")?.jsonPrimitive?.content)
        val west = WorkflowTiming(daily = DailyRecurrence(time = "12:30", utcOffsetMinutes = -210))
        assertEquals(first, west.resolve(now))
    }

    @Test
    fun delayUsesMillisecondPrecisionAndClearsPreviousDailyRule() {
        val timing = WorkflowTiming(at = now.plusSeconds(3600).plusNanos(123456789))
        val body = write(timing, "")
        assertEquals("2026-12-31T16:59:00.123Z", body["scheduledAt"]?.jsonPrimitive?.content)
        assertEquals(JsonNull, body["recurrence"])
    }

    @Test
    fun immediateAndUnchangedDraftsOnlySendNecessaryDates() {
        assertTrue(write(WorkflowTiming()).isEmpty())
        assertFalse(write(WorkflowTiming(), "").containsKey("scheduledAt"))
        val raw = "2026-12-31 16:00:00.000Z"
        assertFalse(write(WorkflowTiming(parseWorkflowInstant(raw)), raw).containsKey("scheduledAt"))
        val cleared = write(WorkflowTiming(), raw)
        assertEquals("", cleared["scheduledAt"]?.jsonPrimitive?.content)
        assertEquals(JsonNull, cleared["recurrence"])
    }

    @Test
    fun rejectExpiredOrInvalidTimes() {
        assertThrows(IllegalArgumentException::class.java) { write(WorkflowTiming(now)) }
        assertThrows(IllegalArgumentException::class.java) { write(WorkflowTiming(now.minusSeconds(1))) }
        assertThrows(IllegalArgumentException::class.java) { write(WorkflowTiming(daily = DailyRecurrence(time = "24:00"))) }
    }

    private val row = Json.parseToJsonElement("""
        {"id":"abcdefghijklmno","owner":"o","run":"r","status":"succeeded","progress":100,
         "messageCount":8,"documentCount":2,"contentMode":"assistant","fileSize":5,"file":"test.zip",
         "expiresAt":"2026-12-31 16:00:00.000Z","warnings":["缺少一条回复"]}
    """).jsonObject

    @Test
    fun exportRequiresOwnerVersionSizeAndUnexpiredFile() {
        val job = parseExport(row, "o", "r")
        assertEquals(ExportMode.AI, job.mode)
        assertEquals(1, job.warnings.size)
        assertTrue(job.available(now))
        assertFalse(job.available(now.plusSeconds(60)))
        assertFalse(job.copy(status = ExportStatus.PACKAGING).available(now))
        assertThrows(IllegalArgumentException::class.java) { parseExport(row, "x", "r") }
        assertThrows(IllegalArgumentException::class.java) { parseExport(row, "o", "x") }
        val oversized = JsonObject(row + ("fileSize" to JsonPrimitive(104857601)))
        assertThrows(IllegalArgumentException::class.java) { parseExport(oversized, "o", "r") }
    }

    @Test
    fun streamRejectsBothShortAndOversizedResponses() {
        val data = ByteArray(100000) { it.toByte() }
        fun copy(size: Long) = ByteArrayOutputStream().also { copyExport(data.inputStream(), it, size) {} }
        assertArrayEquals(data, copy(100000).toByteArray())
        assertThrows(IllegalStateException::class.java) { copy(99999) }
        assertThrows(IllegalStateException::class.java) { copy(100001) }
    }
}
