package me.rerere.rikkahub.ui.pages.workflow

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Refresh01
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.rikkahub.data.workflow.PageRuntimeConfig
import me.rerere.rikkahub.data.workflow.RuntimeModelSelection
import me.rerere.rikkahub.data.workflow.RuntimePage
import me.rerere.rikkahub.data.workflow.StartLink
import me.rerere.rikkahub.data.workflow.WorkflowRuntimeConfig
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.RikkaMultiLevelBottomSheet
import me.rerere.rikkahub.ui.components.ui.rememberRikkaSheetNavigator

private sealed interface RuntimeConfigRoute {
    data object Overview : RuntimeConfigRoute
    data object StartLinkPicker : RuntimeConfigRoute
    data class PageDetail(val page: RuntimePage) : RuntimeConfigRoute
    data class ModelPicker(val page: RuntimePage) : RuntimeConfigRoute
    data class EffortPicker(val page: RuntimePage) : RuntimeConfigRoute
}

@Composable
internal fun WorkflowRuntimeConfigSheet(
    initialConfig: WorkflowRuntimeConfig?,
    startLinks: List<StartLink>,
    subtitle: String,
    onDismissRequest: () -> Unit,
    onApply: ((WorkflowRuntimeConfig) -> Unit)? = null,
    applyLabel: String = "应用配置",
    requireChanges: Boolean = false,
    loadDefaults: (suspend () -> Result<WorkflowRuntimeConfig>)? = null,
    onRefresh: (() -> Unit)? = null,
    busy: Boolean = false,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
) {
    val navigator = rememberRikkaSheetNavigator<RuntimeConfigRoute>(RuntimeConfigRoute.Overview)
    val scope = rememberCoroutineScope()
    var working by remember(initialConfig) { mutableStateOf(initialConfig) }
    var reloading by remember { mutableStateOf(false) }
    var reloadError by remember { mutableStateOf<String?>(null) }
    val current = working
    val loading = busy || reloading
    val canEdit = onApply != null && !loading
    val scrollStates = remember(initialConfig) { mutableMapOf<RuntimeConfigRoute, ScrollState>() }

    fun onUpdateWorking(config: WorkflowRuntimeConfig) {
        working = config
    }

    RikkaMultiLevelBottomSheet(
        navigator = navigator,
        onDismissRequest = onDismissRequest,
        title = { route ->
            when (route) {
                RuntimeConfigRoute.Overview -> "运行配置"
                RuntimeConfigRoute.StartLinkPicker -> "默认开始链接"
                is RuntimeConfigRoute.PageDetail -> route.page.label
                is RuntimeConfigRoute.ModelPicker -> "选择模型"
                is RuntimeConfigRoute.EffortPicker -> "推理强度"
            }
        },
        subtitle = { route ->
            when (route) {
                RuntimeConfigRoute.Overview -> subtitle
                RuntimeConfigRoute.StartLinkPicker -> "任务未填写开始链接时使用"
                is RuntimeConfigRoute.PageDetail -> route.page.url
                is RuntimeConfigRoute.ModelPicker -> route.page.label
                is RuntimeConfigRoute.EffortPicker -> current?.page(route.page)?.modelSelection?.model
                    ?: route.page.label
            }
        },
        actions = { route ->
            if (route == RuntimeConfigRoute.Overview && (loadDefaults != null || onRefresh != null)) {
                IconButton(
                    onClick = {
                        if (loadDefaults == null) {
                            onRefresh?.invoke()
                        } else if (!reloading) {
                            reloading = true
                            reloadError = null
                            scope.launch {
                                try {
                                    loadDefaults().onSuccess {
                                        working = it
                                        scrollStates.clear()
                                    }.onFailure {
                                        reloadError = it.message ?: "读取默认配置失败"
                                    }
                                } finally {
                                    reloading = false
                                }
                            }
                        }
                    },
                    enabled = !loading,
                ) {
                    Icon(
                        HugeIcons.Refresh01,
                        contentDescription = if (loadDefaults != null) "恢复账号默认配置" else "刷新",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
    ) { route ->
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current

        fun clearInputFocus() {
            focus.clearFocus(force = true)
            keyboard?.hide()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            (reloadError ?: errorMessage)?.let {
                WorkflowErrorBanner(
                    message = it,
                    onDismiss = if (reloadError != null) ({ reloadError = null }) else onClearError,
                )
            }

            if (current == null) {
                if (!loading) {
                    Text(if (onRefresh != null) "暂时无法读取账号默认配置" else "此 Run 暂无配置快照。")
                    if (onRefresh != null) {
                        OutlinedButton(onClick = onRefresh) { Text("重试") }
                    }
                }
            } else {
                val startLinkOptions = remember(current.defaultStartUrl, startLinks) {
                    (startLinks.map { it.url to it.label } +
                        RuntimePage.entries.map { it.url to it.label } +
                        (current.defaultStartUrl to current.defaultStartUrl)).distinctBy { it.first }
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(scrollStates.getOrPut(route) { ScrollState(0) })
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (route) {
                        RuntimeConfigRoute.Overview -> {
                            val currentStartLabel = startLinkOptions
                                .firstOrNull { it.first == current.defaultStartUrl }
                                ?.second ?: current.defaultStartUrl
                            CardGroup {
                                item(
                                    onClick = if (canEdit) {
                                        {
                                            clearInputFocus()
                                            navigator.push(RuntimeConfigRoute.StartLinkPicker)
                                        }
                                    } else {
                                        null
                                    },
                                    headlineContent = { Text("默认开始链接") },
                                    supportingContent = {
                                        Text(
                                            text = "$currentStartLabel · ${current.defaultStartUrl}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    trailingContent = if (canEdit) {
                                        { Icon(HugeIcons.ArrowRight01, contentDescription = null) }
                                    } else {
                                        null
                                    },
                                )
                            }

                            CardGroup(title = { Text("页面默认配置") }) {
                                RuntimePage.entries.forEach { option ->
                                    val settings = current.page(option)
                                    val model = settings.modelSelection.model ?: "保持当前模型"
                                    val timeout = settings.browser.replyTimeoutMinutes
                                    item(
                                        onClick = {
                                            clearInputFocus()
                                            navigator.push(RuntimeConfigRoute.PageDetail(option))
                                        },
                                        headlineContent = { Text(option.label) },
                                        supportingContent = {
                                            Text(
                                                text = "$timeout 分钟 · $model",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        trailingContent = {
                                            Icon(HugeIcons.ArrowRight01, contentDescription = null)
                                        },
                                    )
                                }
                            }
                        }

                        RuntimeConfigRoute.StartLinkPicker -> {
                            CardGroup {
                                startLinkOptions.forEach { (url, label) ->
                                    val selected = url == current.defaultStartUrl
                                    item(
                                        onClick = {
                                            onUpdateWorking(current.withStartUrl(url))
                                            navigator.pop()
                                        },
                                        headlineContent = { Text(label) },
                                        supportingContent = {
                                            Text(url, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        },
                                        trailingContent = if (selected) {
                                            {
                                                Icon(
                                                    HugeIcons.Tick01,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        }

                        is RuntimeConfigRoute.PageDetail -> {
                            PageRuntimeFields(
                                page = route.page,
                                value = current.page(route.page),
                                onChange = if (canEdit) ({ onUpdateWorking(current.withPage(route.page, it)) }) else null,
                                onPickModel = if (canEdit) {
                                    {
                                        clearInputFocus()
                                        navigator.push(RuntimeConfigRoute.ModelPicker(route.page))
                                    }
                                } else {
                                    null
                                },
                                onPickEffort = if (canEdit) {
                                    {
                                        clearInputFocus()
                                        navigator.push(RuntimeConfigRoute.EffortPicker(route.page))
                                    }
                                } else {
                                    null
                                },
                            )
                        }

                        is RuntimeConfigRoute.ModelPicker -> {
                            val pageValue = current.page(route.page)
                            val models = runtimeModelOptions.getValue(route.page.surface)
                            val selection = pageValue.modelSelection
                            val options = (listOf(null to "保持当前模型") +
                                models.keys.map { it to it } +
                                listOfNotNull(selection.model?.let { it to it })).distinctBy { it.first }

                            CardGroup {
                                options.forEach { (model, label) ->
                                    val selected = selection.model == model
                                    item(
                                        onClick = {
                                            val nextSelection = RuntimeModelSelection(
                                                model = model,
                                                reasoningEffort = selection.reasoningEffort?.takeIf {
                                                    it in model?.let(models::get).orEmpty()
                                                },
                                            )
                                            onUpdateWorking(
                                                current.withPage(
                                                    route.page,
                                                    pageValue.copy(modelSelection = nextSelection),
                                                ),
                                            )
                                            navigator.pop()
                                        },
                                        headlineContent = { Text(label) },
                                        trailingContent = if (selected) {
                                            {
                                                Icon(
                                                    HugeIcons.Tick01,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        }

                        is RuntimeConfigRoute.EffortPicker -> {
                            val pageValue = current.page(route.page)
                            val models = runtimeModelOptions.getValue(route.page.surface)
                            val selection = pageValue.modelSelection
                            val efforts = selection.model?.let(models::get).orEmpty()
                            val options = listOf(null to "保持当前设置") +
                                (efforts + listOfNotNull(selection.reasoningEffort)).distinct().map {
                                    it to runtimeEffortLabels.getOrDefault(it, it)
                                }

                            CardGroup {
                                options.forEach { (effort, label) ->
                                    val selected = selection.reasoningEffort == effort
                                    item(
                                        onClick = {
                                            onUpdateWorking(
                                                current.withPage(
                                                    route.page,
                                                    pageValue.copy(
                                                        modelSelection = selection.copy(reasoningEffort = effort),
                                                    ),
                                                ),
                                            )
                                            navigator.pop()
                                        },
                                        headlineContent = { Text(label) },
                                        trailingContent = if (selected) {
                                            {
                                                Icon(
                                                    HugeIcons.Tick01,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (route == RuntimeConfigRoute.Overview && onApply != null) {
                Button(
                    onClick = {
                        clearInputFocus()
                        current?.let(onApply)
                    },
                    enabled = canEdit && current?.isValid() == true &&
                        (!requireChanges || current != initialConfig),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(applyLabel)
                }
            }
        }
    }
}

@Composable
private fun PageRuntimeFields(
    page: RuntimePage,
    value: PageRuntimeConfig,
    onChange: ((PageRuntimeConfig) -> Unit)?,
    onPickModel: (() -> Unit)? = null,
    onPickEffort: (() -> Unit)? = null,
) {
    val browser = value.browser
    val wait = browser.randomWait
    val deferred = browser.deferredReply
    val selection = value.modelSelection
    val models = runtimeModelOptions.getValue(page.surface)
    val efforts = selection.model?.let(models::get).orEmpty()
    val editable = onChange != null

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CardGroup(title = { Text("模型与推理") }) {
            item(
                onClick = onPickModel,
                headlineContent = { Text("模型") },
                supportingContent = { Text(selection.model ?: "保持当前模型") },
                trailingContent = onPickModel?.let {
                    { Icon(HugeIcons.ArrowRight01, contentDescription = null) }
                },
            )

            if (efforts.isNotEmpty() || selection.reasoningEffort != null) {
                val effortLabel = selection.reasoningEffort?.let {
                    runtimeEffortLabels.getOrDefault(it, it)
                } ?: "保持当前设置"
                item(
                    onClick = onPickEffort,
                    headlineContent = { Text("推理强度") },
                    supportingContent = { Text(effortLabel) },
                    trailingContent = onPickEffort?.let {
                        { Icon(HugeIcons.ArrowRight01, contentDescription = null) }
                    },
                )
            }
        }

        CardGroup(title = { Text("超时与等待") }) {
            if (!editable) {
                item(
                    headlineContent = { Text("回复超时") },
                    trailingContent = {
                        Text(
                            text = "${browser.replyTimeoutMinutes} 分钟",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            } else {
                formItem {
                    RuntimeNumberField("回复超时（分钟）", browser.replyTimeoutMinutes, 1..1440, true) {
                        onChange?.invoke(value.copy(browser = browser.copy(replyTimeoutMinutes = it)))
                    }
                }
            }
            item(
                headlineContent = { Text("随机等待") },
                trailingContent = {
                    Switch(
                        checked = wait.enabled,
                        onCheckedChange = if (editable) ({ enabled ->
                            val min = if (enabled) wait.minSeconds else wait.minSeconds.coerceIn(0, 86400)
                            val max = if (enabled) wait.maxSeconds else wait.maxSeconds.coerceIn(min, 86400)
                            val next = wait.copy(enabled = enabled, minSeconds = min, maxSeconds = max)
                            onChange?.invoke(value.copy(browser = browser.copy(randomWait = next)))
                        }) else null,
                        enabled = editable,
                    )
                },
            )
            if (wait.enabled) {
                if (!editable) {
                    item(
                        headlineContent = { Text("等待区间") },
                        trailingContent = {
                            Text(
                                text = "${wait.minSeconds} – ${wait.maxSeconds} 秒",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                } else {
                    formItem {
                        RuntimeNumberField("最短等待（秒）", wait.minSeconds, 0..86400, true) {
                            onChange?.invoke(value.copy(browser = browser.copy(randomWait = wait.copy(minSeconds = it))))
                        }
                    }
                    formItem {
                        RuntimeNumberField("最长等待（秒）", wait.maxSeconds, wait.minSeconds.coerceAtLeast(0)..86400, true) {
                            onChange?.invoke(value.copy(browser = browser.copy(randomWait = wait.copy(maxSeconds = it))))
                        }
                    }
                }
            }
            item(
                headlineContent = { Text("异步回收") },
                supportingContent = { Text("发送后由浏览器扩展在后台收集回复") },
                trailingContent = {
                    Switch(
                        checked = deferred.enabled,
                        onCheckedChange = if (editable) ({ enabled ->
                            val next = deferred.copy(
                                enabled = enabled,
                                delayMinutes = if (!enabled && deferred.delayMinutes !in 0..1440) 10 else deferred.delayMinutes,
                            )
                            onChange?.invoke(value.copy(browser = browser.copy(deferredReply = next)))
                        }) else null,
                        enabled = editable,
                    )
                },
            )
            if (deferred.enabled) {
                if (!editable) {
                    item(
                        headlineContent = { Text("回收延迟") },
                        trailingContent = {
                            Text(
                                text = "${deferred.delayMinutes} 分钟",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                } else {
                    formItem {
                        RuntimeNumberField("回收延迟（分钟）", deferred.delayMinutes, 0..1440, true) {
                            onChange?.invoke(value.copy(browser = browser.copy(deferredReply = deferred.copy(delayMinutes = it))))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuntimeNumberField(
    label: String,
    value: Int,
    range: IntRange,
    editable: Boolean,
    onChange: (Int) -> Unit,
) {
    if (!editable) {
        Text("$label · $value")
        return
    }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = if (value >= 0) value.toString() else "",
        onValueChange = { onChange(it.filter { char -> char in '0'..'9' }.take(5).toIntOrNull() ?: -1) },
        label = { Text(label) },
        supportingText = if (value !in range) ({ Text("请输入 ${range.first}–${range.last}") }) else null,
        isError = value !in range,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focus.clearFocus(force = true)
            keyboard?.hide()
        }),
        modifier = Modifier.fillMaxWidth(),
    )
}

private val cloudEfforts = listOf("low", "medium", "high", "xhigh")
private val claudeEfforts = cloudEfforts + "max"

// Browser model names and supported efforts match the AnyWorkflow Remote picker.
private val runtimeModelOptions = mapOf(
    "chatgpt" to listOf("GPT-6", "GPT-5.6 Sol").associateWith { listOf("none", "medium", "high") },
    "chatgptCloud" to listOf(
        "GPT-6.1 Sol", "GPT-6 Astra", "GPT-6 Sol", "GPT-6 Luna", "GPT-5.6 Sol", "GPT-5.6 Terra", "GPT-5.6 Luna",
    ).associateWith { cloudEfforts },
    "claude" to listOf(
        "Opus 5.5", "Sonnet 5.5", "Haiku 5.5", "Opus 5", "Sonnet 5", "Opus 4.8", "Opus 4.7",
    ).associateWith { claudeEfforts } + mapOf(
        "Opus 4.6" to claudeEfforts - "xhigh",
        "Sonnet 4.6" to claudeEfforts - "xhigh",
        "Haiku 4.5" to emptyList(),
    ),
)

private val runtimeEffortLabels = mapOf(
    "none" to "无", "minimal" to "最低", "low" to "低", "medium" to "中等",
    "high" to "高", "xhigh" to "超高", "max" to "最高", "standard" to "标准",
    "extended" to "扩展", "heavy" to "深度",
)
