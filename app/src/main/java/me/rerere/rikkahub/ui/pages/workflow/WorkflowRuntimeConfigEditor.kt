package me.rerere.rikkahub.ui.pages.workflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Refresh01
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.rikkahub.data.workflow.PageRuntimeConfig
import me.rerere.rikkahub.data.workflow.RuntimeDefaultsSnapshot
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
    config: WorkflowRuntimeConfig?,
    startLinks: List<StartLink>,
    onDismiss: () -> Unit,
    loadDefaults: (suspend () -> Result<RuntimeDefaultsSnapshot>)? = null,
    onApply: ((WorkflowRuntimeConfig) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var working by remember(config) { mutableStateOf(config) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var formRevision by remember { mutableStateOf(0) }
    val navigator = rememberRikkaSheetNavigator<RuntimeConfigRoute>(RuntimeConfigRoute.Overview)

    fun clearInputFocus() {
        focus.clearFocus(force = true)
        keyboard?.hide()
    }

    fun close() {
        clearInputFocus()
        onDismiss()
    }

    RikkaMultiLevelBottomSheet(
        navigator = navigator,
        onDismissRequest = ::close,
        allowPartialExpand = true,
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
                RuntimeConfigRoute.Overview ->
                    if (onApply == null) "此 Run 保存的配置" else "仅应用于此 Run"
                RuntimeConfigRoute.StartLinkPicker -> "任务未填写开始链接时使用"
                is RuntimeConfigRoute.PageDetail -> route.page.url
                is RuntimeConfigRoute.ModelPicker -> route.page.label
                is RuntimeConfigRoute.EffortPicker ->
                    working?.page(route.page)?.modelSelection?.model ?: route.page.label
            }
        },
        actions = { route ->
            if (route is RuntimeConfigRoute.Overview && loadDefaults != null) {
                IconButton(
                    onClick = {
                        clearInputFocus()
                        loading = true
                        loadError = null
                        scope.launch {
                            try {
                                loadDefaults().onSuccess {
                                    working = it.config
                                    formRevision++
                                }.onFailure {
                                    loadError = it.message ?: "读取默认配置失败"
                                }
                            } finally {
                                loading = false
                            }
                        }
                    },
                    enabled = !loading,
                ) {
                    Icon(HugeIcons.Refresh01, contentDescription = "恢复账号默认配置", modifier = Modifier.size(20.dp))
                }
            }
        },
    ) { route ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            loadError?.let {
                WorkflowErrorBanner(message = it, onDismiss = { loadError = null })
            }

            val current = working
            if (current == null) {
                Text(
                    text = "此 Run 暂无配置快照。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                val editable = onApply != null && !loading
                val startLinkOptions = remember(current.defaultStartUrl, startLinks) {
                    (startLinks.map { it.url to it.label } +
                        RuntimePage.entries.map { it.url to it.label } +
                        (current.defaultStartUrl to current.defaultStartUrl)).distinctBy { it.first }
                }

                key(formRevision, route) {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        when (route) {
                            RuntimeConfigRoute.Overview -> {
                                val currentStartLabel = startLinkOptions
                                    .firstOrNull { it.first == current.defaultStartUrl }
                                    ?.second ?: current.defaultStartUrl
                                CardGroup {
                                    item(
                                        onClick = if (editable) {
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
                                        trailingContent = if (editable) {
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
                                                working = current.withStartUrl(url)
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
                                    onChange = if (editable) ({ working = current.withPage(route.page, it) }) else null,
                                    onPickModel = if (editable) {
                                        {
                                            clearInputFocus()
                                            navigator.push(RuntimeConfigRoute.ModelPicker(route.page))
                                        }
                                    } else {
                                        null
                                    },
                                    onPickEffort = if (editable) {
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
                                                working = current.withPage(
                                                    route.page,
                                                    pageValue.copy(modelSelection = nextSelection),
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
                                                working = current.withPage(
                                                    route.page,
                                                    pageValue.copy(
                                                        modelSelection = selection.copy(reasoningEffort = effort),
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
            }

            if (onApply != null && route is RuntimeConfigRoute.Overview) {
                Button(
                    onClick = {
                        if (current != null) onApply.invoke(current)
                        close()
                    },
                    enabled = !loading && (current == null || current.isValid()),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("应用配置")
                }
            }
        }
    }
}

@Composable
internal fun WorkflowRuntimeConfigFields(
    config: WorkflowRuntimeConfig,
    startLinks: List<StartLink>,
    onChange: ((WorkflowRuntimeConfig) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var selectedPage by rememberSaveable { mutableStateOf<RuntimePage?>(null) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val page = selectedPage
    val scrollState = key(page) { rememberScrollState() }

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (page == null) {
            val links = remember(config.defaultStartUrl, startLinks) {
                (startLinks.map { it.url to it.label } + RuntimePage.entries.map { it.url to it.label } +
                    (config.defaultStartUrl to config.defaultStartUrl)).distinctBy { it.first }
            }
            CardGroup {
                formItem(
                    headlineContent = { Text("默认开始链接") },
                    supportingContent = { Text("任务未填写开始链接时使用") },
                ) {
                    RuntimeChoice(
                        value = config.defaultStartUrl,
                        options = links,
                        onSelect = onChange?.let { change -> { change(config.withStartUrl(it)) } },
                    )
                }
            }
            CardGroup(title = { Text("页面默认配置") }) {
                RuntimePage.entries.forEach { option ->
                    val settings = config.page(option)
                    item(
                        onClick = { selectedPage = option },
                        headlineContent = { Text(option.label) },
                        supportingContent = {
                            val model = settings.modelSelection.model ?: "保持当前模型"
                            val timeout = settings.browser.replyTimeoutMinutes
                            Text(
                                text = "$timeout 分钟 · $model",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = { Icon(HugeIcons.ArrowRight01, contentDescription = null) },
                    )
                }
            }
        } else {
            TextButton(onClick = {
                focus.clearFocus(force = true)
                keyboard?.hide()
                selectedPage = null
            }) {
                Text("返回页面列表")
            }
            PageRuntimeFields(
                page = page,
                value = config.page(page),
                onChange = onChange?.let { change -> { change(config.withPage(page, it)) } },
            )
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

    fun updateSelection(modelSelection: RuntimeModelSelection) {
        onChange?.invoke(value.copy(modelSelection = modelSelection))
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CardGroup(title = { Text("模型与推理") }) {
            if (onPickModel != null || !editable) {
                item(
                    onClick = onPickModel,
                    headlineContent = { Text("模型") },
                    supportingContent = { Text(selection.model ?: "保持当前模型") },
                    trailingContent = if (onPickModel != null) {
                        { Icon(HugeIcons.ArrowRight01, contentDescription = null) }
                    } else {
                        null
                    },
                )
            } else {
                formItem(headlineContent = { Text("模型") }) {
                    RuntimeChoice(
                        value = selection.model,
                        options = (listOf(null to "保持当前模型") + models.keys.map { it to it } +
                            listOfNotNull(selection.model?.let { it to it })).distinctBy { it.first },
                        onSelect = { model ->
                            updateSelection(
                                RuntimeModelSelection(
                                    model = model,
                                    reasoningEffort = selection.reasoningEffort?.takeIf {
                                        it in model?.let(models::get).orEmpty()
                                    },
                                ),
                            )
                        },
                    )
                }
            }

            if (efforts.isNotEmpty() || selection.reasoningEffort != null) {
                val effortLabel = selection.reasoningEffort?.let {
                    runtimeEffortLabels.getOrDefault(it, it)
                } ?: "保持当前设置"
                if (onPickEffort != null || !editable) {
                    item(
                        onClick = onPickEffort,
                        headlineContent = { Text("推理强度") },
                        supportingContent = { Text(effortLabel) },
                        trailingContent = if (onPickEffort != null) {
                            { Icon(HugeIcons.ArrowRight01, contentDescription = null) }
                        } else {
                            null
                        },
                    )
                } else {
                    formItem(headlineContent = { Text("推理强度") }) {
                        RuntimeChoice(
                            value = selection.reasoningEffort,
                            options = listOf(null to "保持当前设置") +
                                (efforts + listOfNotNull(selection.reasoningEffort)).distinct().map {
                                    it to runtimeEffortLabels.getOrDefault(it, it)
                                },
                            onSelect = { effort ->
                                updateSelection(selection.copy(reasoningEffort = effort))
                            },
                        )
                    }
                }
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
private fun <T> RuntimeChoice(value: T, options: List<Pair<T, String>>, onSelect: ((T) -> Unit)?) {
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val label = options.firstOrNull { it.first == value }?.second.orEmpty()
    if (onSelect == null) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        return
    }

    Box {
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                focus.clearFocus(force = true)
                keyboard?.hide()
                expanded = true
            },
        ) {
            Text(label, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(HugeIcons.ArrowDown01, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (option, title) ->
                DropdownMenuItem(
                    text = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = if (value == option) ({ Icon(HugeIcons.Tick01, contentDescription = null) }) else null,
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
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
