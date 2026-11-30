package me.rerere.rikkahub.data.workflow

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

private const val DEFAULT_RUNTIME_START_URL = "https://chatgpt.com/"
private val runtimeStartUrlPattern = Regex("^https://[A-Za-z0-9.-]+(?::\\d{1,5})?(?:[/?#][^\\s<>\"'`\\\\]*)?$")
private val runtimeJson = Json { encodeDefaults = true }

@Serializable
data class BrowserRuntimeConfig(
    val replyTimeoutMinutes: Int = 30,
    val randomWait: RandomWaitConfig = RandomWaitConfig(),
    val deferredReply: DeferredReplyConfig = DeferredReplyConfig(),
) {
    fun isValid(): Boolean =
        replyTimeoutMinutes in 1..1440 &&
            randomWait.minSeconds in 0..86400 &&
            randomWait.maxSeconds in randomWait.minSeconds..86400 &&
            deferredReply.delayMinutes in 0..1440
}

@Serializable
data class RandomWaitConfig(val enabled: Boolean = false, val minSeconds: Int = 0, val maxSeconds: Int = 0)

@Serializable
data class DeferredReplyConfig(val enabled: Boolean = false, val delayMinutes: Int = 10)

@Serializable
data class RuntimeModelSelection(val model: String? = null, val reasoningEffort: String? = null)

@Serializable
data class PageRuntimeConfig(
    val browser: BrowserRuntimeConfig,
    val modelSelection: RuntimeModelSelection,
)

enum class RuntimePage(val url: String, val label: String, val surface: String) {
    CHATGPT(DEFAULT_RUNTIME_START_URL, "ChatGPT 主界面", "chatgpt"),
    CHATGPT_IMAGES("https://chatgpt.com/images", "ChatGPT 图片", "chatgpt"),
    CHATGPT_CLOUD("https://chatgpt.com/cloud", "ChatGPT Cloud", "chatgptCloud"),
    CLAUDE("https://claude.ai/new", "Claude 主界面", "claude"),
    CLAUDE_CODE("https://claude.ai/code", "Claude Code", "claude"),
}

@Serializable
data class WorkflowRuntimeConfig(
    val schemaVersion: Int = 1,
    val browser: BrowserRuntimeConfig = BrowserRuntimeConfig(),
    val modelSelection: Map<String, RuntimeModelSelection> = emptyMap(),
    val defaultStartUrl: String = DEFAULT_RUNTIME_START_URL,
    val pageOverrides: Map<String, PageRuntimeConfig> = emptyMap(),
) {
    fun page(page: RuntimePage): PageRuntimeConfig = pageOverrides[page.url]
        ?: PageRuntimeConfig(browser, modelSelection[page.surface] ?: RuntimeModelSelection())

    fun withStartUrl(url: String): WorkflowRuntimeConfig =
        if (url == defaultStartUrl) this else copy(
            schemaVersion = maxOf(schemaVersion, 3),
            defaultStartUrl = url,
        )

    fun withPage(page: RuntimePage, config: PageRuntimeConfig): WorkflowRuntimeConfig =
        if (config == page(page)) this else copy(
            schemaVersion = 4,
            pageOverrides = pageOverrides + (page.url to config),
        )

    fun isValid(): Boolean =
        schemaVersion in 1..4 && defaultStartUrl.length <= 2048 &&
            runtimeStartUrlPattern.matches(defaultStartUrl) &&
            browser.isValid() && pageOverrides.values.all { it.browser.isValid() }

    // The backend requires different root keys for each schema version.
    internal fun toJson(): JsonObject {
        require(isValid()) { "运行配置无效" }
        return buildJsonObject {
            put("schemaVersion", schemaVersion)
            put("browser", runtimeJson.encodeToJsonElement(browser))
            if (schemaVersion >= 2) {
                put("modelSelection", buildJsonObject {
                    val surfaces = if (schemaVersion == 2) listOf("chatgpt", "claude")
                    else listOf("chatgpt", "chatgptCloud", "claude")
                    for (surface in surfaces) {
                        put(surface, runtimeJson.encodeToJsonElement(modelSelection[surface] ?: RuntimeModelSelection()))
                    }
                })
            }
            if (schemaVersion >= 3) put("defaultStartUrl", defaultStartUrl)
            if (schemaVersion == 4) put("pageOverrides", runtimeJson.encodeToJsonElement(pageOverrides))
        }
    }

    companion object {
        internal fun fromJson(value: JsonObject): WorkflowRuntimeConfig =
            runtimeJson.decodeFromJsonElement<WorkflowRuntimeConfig>(value).also {
                require(it.schemaVersion in 1..4) { "不支持此运行配置版本" }
            }
    }
}
