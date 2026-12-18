package me.rerere.rikkahub.data.agent

import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.datastore.OPENCODE_PROVIDER_ID

enum class AgentServer(val key: String, val title: String, val description: String) {
    GCP("gcp", "Google Cloud", "默认 · 全部已配置的 Agent"),
    TENCENT("tencent", "腾讯云", "OpenCode · DeepSeek");

    fun filterProviders(all: List<ProviderSetting>): List<ProviderSetting> = when (this) {
        GCP -> all
        TENCENT -> all.filter { it.id == OPENCODE_PROVIDER_ID }.map { provider ->
            provider.copyProvider(models = provider.models.filter { it.modelId in tencentModels })
        }
    }

    companion object {
        private val tencentModels = setOf(
            "opencode-go/deepseek-v4.1-flash",
            "opencode-go/deepseek-v4.1-flash-fast",
            "opencode/deepseek-v4.1-flash-free",
        )

        fun parse(key: String?) = entries.firstOrNull { it.key == key } ?: GCP
    }
}
