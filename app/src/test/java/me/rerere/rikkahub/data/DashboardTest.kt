package me.rerere.rikkahub.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.rikkahub.data.beszel.BeszelStatsPoint
import me.rerere.rikkahub.data.beszel.liveMetricsTopic
import me.rerere.rikkahub.data.beszel.parsePbInstant
import me.rerere.rikkahub.data.pocketbase.logFilter
import me.rerere.rikkahub.data.pocketbase.logHour
import me.rerere.rikkahub.data.pocketbase.logSearch
import me.rerere.rikkahub.data.pocketbase.parseSqlResult
import me.rerere.rikkahub.data.pocketbase.requestFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class DashboardTest {
    private fun obj(text: String) = Json.parseToJsonElement(text).jsonObject

    @Test
    fun overviewCountsOnlyRecordedRequestsInOneUtcWindow() {
        val filter = requestFilter(Instant.parse("2026-01-01T12:34:56.789Z"))
        assertTrue(filter.contains("data.type='request'"))
        assertTrue(filter.contains("data.auth!='_superusers'"))
        assertTrue(filter.contains("created >= '2025-12-31 12:34:56.789Z'"))
        assertTrue(filter.contains("created <= '2026-01-01 12:34:56.789Z'"))
    }

    @Test
    fun logFiltersPreserveOrGroupsAndAllowAllLogs() {
        assertNull(logFilter(true, null, logSearch(" ")))
        assertEquals(
            "(data.auth!='_superusers') && (level >= 4) && (data.status=403 || data.status=404)",
            logFilter(false, "level >= 4", logSearch("data.status=403 || data.status=404")),
        )
        assertTrue(logSearch("health")!!.contains("message ~ \"health\""))
    }

    @Test
    fun sparseLogsKeepTheMissingHoursAcrossMidnight() {
        val first = logHour("2026-01-31 22:00:00.000Z")
        val last = logHour("2026-02-01T02:00:00Z")
        assertEquals(4L, last - first)
    }

    @Test
    fun sqlAcceptsDescribedAndLegacyColumns() {
        val row = parseSqlResult(obj("""{"columns":[{"name":"answer","type":"","nullable":true}],"rows":[["42"]],"affectedRows":1}"""))
        assertEquals(listOf("answer"), row.columns)
        assertEquals("42", row.rows.single().single().jsonPrimitive.content)
        assertEquals(1, row.rowsAffected)
        assertEquals(listOf("id"), parseSqlResult(obj("""{"columns":["id"]}""")).columns)
    }

    @Test
    fun realtimeUsesPocketBaseSubscriptionOptions() {
        val topic = liveMetricsTopic("target")
        assertEquals("rt_metrics", topic.substringBefore('?'))
        val options = obj(topic.substringAfter("?options="))
        assertEquals("target", options.getValue("query").jsonObject.getValue("system").jsonPrimitive.content)
    }

    @Test
    fun modernMemoryOverridesLegacyAndNetworkUsesBytes() {
        val stats = obj("""{"mem":[4294967296,2147483648,0,0],"mu":1,"swap":[1073741824,0],"b":[12,34]}""")
        val point = BeszelStatsPoint(Instant.EPOCH, stats)
        assertEquals(4.0, point.memTotalGb, 0.0)
        assertEquals(2.0, point.memUsedGb, 0.0)
        assertEquals(1.0, point.swapTotalGb, 0.0)
        assertEquals(34.0, point.netRecvBytesPerSec, 0.0)
    }

    @Test
    fun legacyMetricsRemainReadable() {
        val point = BeszelStatsPoint(Instant.EPOCH, obj("""{"mu":1.5,"ns":2}"""))
        assertEquals(1.5, point.memUsedGb, 0.0)
        assertEquals(2097152.0, point.netSentBytesPerSec, 0.0)
        assertEquals(Instant.EPOCH, parsePbInstant("1970-01-01 00:00:00.000Z"))
    }
}
