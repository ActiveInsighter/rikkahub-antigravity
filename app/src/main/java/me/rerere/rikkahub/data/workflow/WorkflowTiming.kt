package me.rerere.rikkahub.data.workflow

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

internal fun parseWorkflowInstant(raw: String): Instant? =
    runCatching { OffsetDateTime.parse(raw.trim().replace(' ', 'T')).toInstant() }.getOrNull()

data class WorkflowTiming(val at: Instant? = null, val daily: DailyRecurrence? = null) {
    fun resolve(now: Instant): Instant? {
        val rule = daily ?: return at
        require(rule.isValid()) { "每天重复的时间或时区无效" }
        val offset = ZoneOffset.ofTotalSeconds(rule.utcOffsetMinutes * 60)
        val today = now.atOffset(offset).toLocalDate().atTime(LocalTime.parse(rule.time)).atOffset(offset)
        return if (today.toInstant() > now) today.toInstant() else today.plusDays(1).toInstant()
    }

    fun writeTo(body: JsonObjectBuilder, previous: String? = null, now: Instant = Instant.now()) {
        val instant = resolve(now)?.let { Instant.ofEpochMilli(it.toEpochMilli()) }
        require(instant == null || instant > now) { "执行时间已过，请重新选择时间或改成立即执行" }
        // PocketBase may reject writing an empty date to an already empty field.
        val prior = previous?.takeIf { it.isNotBlank() }
        if (instant != prior?.let(::parseWorkflowInstant) || (instant == null && prior != null)) {
            body.put("scheduledAt", instant?.toString().orEmpty())
        }
        if (daily != null) {
            body.put("recurrence", buildJsonObject {
                put("frequency", daily.frequency)
                put("time", daily.time)
                put("utcOffsetMinutes", daily.utcOffsetMinutes)
            })
        } else if (previous != null) {
            body.put("recurrence", JsonNull)
        }
    }
}
