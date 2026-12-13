package me.rerere.rikkahub.ui.pages.workflow

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Calendar03
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.rikkahub.data.workflow.WorkflowTiming
import me.rerere.rikkahub.data.workflow.defaultDailyRecurrence
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceButtons
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceLabel
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class TimingMode(val label: String) {
    NOW("立即"), AT("定时"), AFTER("延时"), DAILY("每天")
}

private enum class DelayUnit(val minutes: Int, val label: String) {
    MINUTE(1, "分钟"), HOUR(60, "小时"), DAY(1440, "天")
}

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

@Composable
internal fun TimingButton(timing: WorkflowTiming, onClick: () -> Unit) {
    val label = when {
        timing.daily != null -> "每天 ${timing.daily.time} · ${timing.daily.formatUtcOffset()}"
        timing.at != null -> "定时 · ${formatDateTime(timing.at.toString())}"
        else -> "立即执行 · 设置定时或延时"
    }
    TextButton(onClick, Modifier.fillMaxWidth()) {
        Icon(HugeIcons.Calendar03, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
internal fun WorkflowTimingSheet(initial: WorkflowTiming, onDismiss: () -> Unit, onApply: (WorkflowTiming) -> Unit) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = Instant.now()
        }
    }
    var mode by remember { mutableStateOf(when {
        initial.daily != null -> TimingMode.DAILY
        initial.at != null -> TimingMode.AT
        else -> TimingMode.NOW
    }) }
    var selected by remember {
        val defaultTime = now.plusSeconds(3600).atZone(zone).toLocalDateTime().withSecond(0).withNano(0)
        mutableStateOf(initial.at?.atZone(zone)?.toLocalDateTime() ?: defaultTime)
    }
    var rule by remember { mutableStateOf(initial.daily ?: defaultDailyRecurrence()) }
    var amount by remember { mutableStateOf("30") }
    var delayUnit by remember { mutableStateOf(DelayUnit.MINUTE) }
    val minutes = amount.toLongOrNull()?.takeIf { it > 0 }?.times(delayUnit.minutes)
    val target = when (mode) {
        TimingMode.NOW -> null
        TimingMode.AT -> selected.atZone(zone).takeIf { it.toLocalDateTime() == selected }?.toInstant()
        TimingMode.AFTER -> minutes?.let { now.plusSeconds(it * 60) }
        TimingMode.DAILY -> if (rule.isValid()) WorkflowTiming(daily = rule).resolve(now) else null
    }
    val valid = mode == TimingMode.NOW || (target != null && target > now)
    RikkaBottomSheet(onDismissRequest = onDismiss, title = "执行时间") {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ConnectedChoiceButtons(
                options = TimingMode.entries,
                selected = mode,
                onSelect = { mode = it },
                minHeight = 44.dp,
            ) { option, isSelected ->
                ConnectedChoiceLabel(
                    text = option.label,
                    selected = isSelected,
                    icon = HugeIcons.Tick01,
                )
            }
            if (mode == TimingMode.AFTER) {
                OutlinedTextField(
                    amount, { if (it.length <= 6 && it.all { c -> c in '0'..'9' }) amount = it },
                    modifier = Modifier.fillMaxWidth(), label = { Text("延时时长") },
                    shape = RoundedCornerShape(16.dp), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = minutes == null,
                )
                ConnectedChoiceButtons(
                    options = DelayUnit.entries,
                    selected = delayUnit,
                    onSelect = { delayUnit = it },
                    minHeight = 42.dp,
                ) { option, isSelected ->
                    ConnectedChoiceLabel(
                        text = option.label,
                        selected = isSelected,
                    )
                }
            }
            if (mode == TimingMode.AT || mode == TimingMode.DAILY) {
                val daily = mode == TimingMode.DAILY
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!daily) {
                        FilledTonalButton(
                            onClick = {
                                DatePickerDialog(context, { _, y, m, d ->
                                    selected = LocalDate.of(y, m + 1, d).atTime(selected.toLocalTime())
                                }, selected.year, selected.monthValue - 1, selected.dayOfMonth).apply {
                                    datePicker.minDate = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
                                    show()
                                }
                            },
                            modifier = Modifier.weight(1.3f),
                            shape = CircleShape,
                        ) {
                            Icon(HugeIcons.Calendar03, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(selected.format(dateFormat))
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            val time = if (daily && rule.isValid()) LocalTime.parse(rule.time) else selected.toLocalTime()
                            TimePickerDialog(context, { _, h, m ->
                                val picked = LocalTime.of(h, m)
                                if (daily) rule = rule.copy(time = picked.format(timeFormat))
                                else selected = selected.toLocalDate().atTime(picked)
                            }, time.hour, time.minute, true).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                    ) {
                        Icon(HugeIcons.Clock01, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (daily) "每天 ${rule.time} · ${rule.formatUtcOffset()}" else selected.format(timeFormat))
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (valid) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    when {
                        mode == TimingMode.NOW -> "发布后立即进入执行队列"
                        mode == TimingMode.AFTER && minutes == null -> "请输入大于 0 的整数"
                        !valid -> "请选择有效且晚于当前时间的时刻"
                        else -> {
                            val local = requireNotNull(target).atZone(zone)
                            val prefix = if (mode == TimingMode.DAILY) "首次执行" else "预计执行"
                            "$prefix · ${local.format(dateFormat)} ${local.format(timeFormat)}\n设备时间 · $zone"
                        }
                    },
                    Modifier.fillMaxWidth().padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (valid) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Button(
                onClick = {
                    onApply(if (mode == TimingMode.DAILY) WorkflowTiming(daily = rule) else WorkflowTiming(at = target))
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
            ) { Text("确定") }
        }
    }
}
