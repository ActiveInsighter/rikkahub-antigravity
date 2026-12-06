package me.rerere.rikkahub.ui.pages.workflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.rikkahub.data.workflow.PageRuntimeConfig
import me.rerere.rikkahub.data.workflow.RuntimeDefaultsSnapshot
import me.rerere.rikkahub.data.workflow.RuntimeModelSelection
import me.rerere.rikkahub.data.workflow.RuntimePage
import me.rerere.rikkahub.data.workflow.StartLink
import me.rerere.rikkahub.data.workflow.WorkflowRuntimeConfig
import me.rerere.rikkahub.ui.components.ui.CardGroup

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

    fun close() {
        focus.clearFocus(force = true)
        keyboard?.hide()
        onDismiss()
    }

    RikkaBottomSheet(
        onDismissRequest = ::close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f)
                .imePadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("运行配置", style = MaterialTheme.typography.titleLarge)
            Text(
                if (onApply == null) "此 Run 保存的配置" else "仅应用于此 Run",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (loading) LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())

            val current = working
            if (current != null) {
                key(formRevision) {
                    WorkflowRuntimeConfigFields(
                        config = current,
                        startLinks = startLinks,
                        onChange = if (onApply != null && !loading) ({ working = it }) else null,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(
                    "此 Run 暂无配置快照。",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            loadError?.let {
                WorkflowErrorBanner(message = it, onDismiss = { loadError = null })
            }
            if (loadDefaults != null) {
                OutlinedButton(
                    onClick = {
                        focus.clearFocus(force = true)
                        keyboard?.hide()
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
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("使用当前账号默认配置")
                }
            }
            Button(
                onClick = {
                    if (current != null) onApply?.invoke(current)
                    close()
                },
                enabled = onApply == null || (!loading && (current == null || current.isValid())),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) {
                Text("完成")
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
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(option.url, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "$timeout 分钟 · $model",
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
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

    CardGroup(title = { Text(page.label) }) {
        formItem(headlineContent = { Text("模型") }) {
            RuntimeChoice(
                value = selection.model,
                options = (listOf(null to "保持当前模型") + models.keys.map { it to it } +
                    listOfNotNull(selection.model?.let { it to it })).distinctBy { it.first },
                onSelect = if (editable) ({ model ->
                    updateSelection(RuntimeModelSelection(
                        model = model,
                        reasoningEffort = selection.reasoningEffort?.takeIf { it in model?.let(models::get).orEmpty() },
                    ))
                }) else null,
            )
        }
        if (efforts.isNotEmpty() || selection.reasoningEffort != null) {
            formItem(headlineContent = { Text("推理强度") }) {
                RuntimeChoice(
                    value = selection.reasoningEffort,
                    options = listOf(null to "保持当前设置") +
                        (efforts + listOfNotNull(selection.reasoningEffort)).distinct().map {
                            it to runtimeEffortLabels.getOrDefault(it, it)
                        },
                    onSelect = if (editable) ({ effort ->
                        updateSelection(selection.copy(reasoningEffort = effort))
                    }) else null,
                )
            }
        }
        formItem {
            RuntimeNumberField("回复超时（分钟）", browser.replyTimeoutMinutes, 1..1440, editable) {
                onChange?.invoke(value.copy(browser = browser.copy(replyTimeoutMinutes = it)))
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
            formItem {
                RuntimeNumberField("最短等待（秒）", wait.minSeconds, 0..86400, editable) {
                    onChange?.invoke(value.copy(browser = browser.copy(randomWait = wait.copy(minSeconds = it))))
                }
            }
            formItem {
                RuntimeNumberField("最长等待（秒）", wait.maxSeconds, wait.minSeconds.coerceAtLeast(0)..86400, editable) {
                    onChange?.invoke(value.copy(browser = browser.copy(randomWait = wait.copy(maxSeconds = it))))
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
            formItem {
                RuntimeNumberField("回收延迟（分钟）", deferred.delayMinutes, 0..1440, editable) {
                    onChange?.invoke(value.copy(browser = browser.copy(deferredReply = deferred.copy(delayMinutes = it))))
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
