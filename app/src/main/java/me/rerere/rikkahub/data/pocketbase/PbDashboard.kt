package me.rerere.rikkahub.data.pocketbase

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val utc = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS'Z'", java.util.Locale.ROOT)
    .withZone(ZoneOffset.UTC)

internal fun logFilter(includeAdmins: Boolean, vararg expressions: String?): String? =
    (listOfNotNull("data.auth!='_superusers'".takeUnless { includeAdmins }) + expressions.filterNotNull())
        .filter { it.isNotBlank() }
        .joinToString(" && ") { "($it)" }
        .ifEmpty { null }

internal fun requestFilter(now: Instant): String = logFilter(
    false,
    "data.type='request'",
    "created >= '${utc.format(now.minusSeconds(86400))}'",
    "created <= '${utc.format(now)}'",
)!!

internal fun logSearch(input: String): String? {
    val term = input.trim()
    if (term.isEmpty()) return null
    if (term.any { it in "=<>~" }) return term
    val quoted = JsonPrimitive(term).toString()
    return "level ~ $quoted || message ~ $quoted || data ~ $quoted"
}

internal fun logHour(date: String): Long = Instant.parse(date.replace(' ', 'T')).epochSecond / 3600

internal fun parseSqlResult(json: JsonObject): PbSqlResult {
    val columns = json["columns"]?.jsonArray.orEmpty().map {
        (if (it is JsonObject) it["name"] else it)?.jsonPrimitive?.contentOrNull.orEmpty()
    }
    return PbSqlResult(
        columns = columns,
        rows = json["rows"]?.jsonArray.orEmpty().map { it.jsonArray.toList() },
        rowsAffected = (json["affectedRows"] ?: json["rowsAffected"])?.jsonPrimitive?.intOrNull,
        execTimeMs = json["execTime"]?.jsonPrimitive?.doubleOrNull,
        rawJson = json,
    )
}
