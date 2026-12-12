package me.rerere.rikkahub.ui.pages.pocketbase

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import me.rerere.rikkahub.data.pocketbase.PbLogStat
import me.rerere.rikkahub.data.pocketbase.logHour

@Composable
fun PbLogStatsChart(
    stats: List<PbLogStat>,
    errorStats: List<PbLogStat>,
    modifier: Modifier = Modifier,
    endMillis: Long? = null,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val hours = remember(stats) { stats.associate { logHour(it.date) to it.total } }
    val errors = remember(errorStats) { errorStats.associate { logHour(it.date) to it.total } }
    val last = endMillis?.div(3600000L) ?: hours.keys.maxOrNull() ?: 0L
    val first = if (endMillis != null) last - 24 else hours.keys.minOrNull() ?: last
    var selected by remember(first, last, stats) { mutableStateOf<Long?>(null) }
    val maxTotal = remember(hours) { max(1, hours.values.maxOrNull() ?: 1) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (hours.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(trackColor.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "暂无日志统计数据",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val count = (last - first + 1).coerceAtLeast(1L)
            val focus = selected
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(primaryColor, if (endMillis == null) "日志 / 时" else "请求 / 时")
                if (endMillis != null) LegendDot(errorColor, "≥400")
                Text("峰值 $maxTotal", style = MaterialTheme.typography.labelMedium)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .padding(vertical = 4.dp)
                    .pointerInput(first, last, stats) {
                        detectTapGestures { pos ->
                            val hour = first + (pos.x / size.width * count).toLong().coerceIn(0L, count - 1)
                            selected = hour.takeUnless { it == selected }
                        }
                    },
            ) {
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.62f).coerceAtMost(18.dp.toPx())
                val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())

                if (focus != null) {
                    val x = (focus - first + 0.5f) * slotWidth
                    drawLine(primaryColor, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                }
                hours.forEach { (hour, total) ->
                    val index = hour - first
                    val x = index.toFloat() * slotWidth + (slotWidth - barWidth) / 2f
                    // Background track
                    drawRoundRect(
                        color = trackColor.copy(alpha = 0.45f),
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = radius,
                    )
                    val ratio = (total.toFloat() / maxTotal.toFloat()).coerceIn(0f, 1f)
                    val barHeight = (size.height * ratio).coerceAtLeast(if (total > 0) 4.dp.toPx() else 0f)
                    if (barHeight > 0f) {
                        drawRoundRect(
                            color = primaryColor.copy(alpha = 0.85f),
                            topLeft = Offset(x, size.height - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = radius,
                        )
                    }
                    val errCount = errors[hour] ?: 0
                    if (errCount > 0) {
                        val errRatio = (errCount.toFloat() / maxTotal.toFloat()).coerceIn(0f, 1f)
                        val errHeight = (size.height * errRatio).coerceAtLeast(4.dp.toPx())
                        drawRoundRect(
                            color = errorColor,
                            topLeft = Offset(x, size.height - errHeight),
                            size = Size(barWidth, errHeight),
                            cornerRadius = radius,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatHour(first),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatHour(last),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (focus != null) {
                val label = if (endMillis == null) "日志" else "请求"
                val extra = if (endMillis == null) "" else " · 错误 ${errors[focus] ?: 0}"
                Text("${formatHour(focus)} · $label ${hours[focus] ?: 0}$extra", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun PbBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

private fun parseTime(raw: String): Instant = Instant.parse(raw.replace(' ', 'T'))

private fun formatHour(hour: Long): String =
    DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(hour * 3600))

fun formatPbTimestamp(raw: String): String = runCatching {
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault()).format(parseTime(raw))
}.getOrDefault(raw.ifBlank { "-" })
