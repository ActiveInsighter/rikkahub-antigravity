package me.rerere.rikkahub.data.agent

import kotlin.uuid.Uuid
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import me.rerere.rikkahub.data.datastore.BackgroundEffectType
import me.rerere.rikkahub.data.datastore.ChatFontFamily
import me.rerere.rikkahub.data.datastore.ChatScrollMode
import me.rerere.rikkahub.data.datastore.ConversationSortOrder
import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.utils.JsonInstant

@Serializable
data class AgentSchedule(
    val id: String,
    val title: String,
    val prompt: String,
    val systemPrompt: String = "",
    val model: String = "",
    val thinkingLevel: String = "",
    val cron: String = "0 9 * * *",
    val timezone: String = "Asia/Shanghai",
    val enabled: Boolean = true,
    val lastRunAt: String = "",
    val nextRunAt: String = "",
    val lastJobId: String = "",
    val lastStatus: String = "",
    val lastError: String = "",
)

/**
 * Isolated UI-only settings for the Agent page.
 * Completely separated from Chat's [me.rerere.rikkahub.data.datastore.SettingsStore].
 */
@Serializable
data class AgentUiSettings(
    val showUserAvatar: Boolean = true,
    val showAssistantBubble: Boolean = false,
    val splitAssistantBubbleByParagraph: Boolean = false,
    val bubbleOpacity: Float = 1.0f,
    val showModelIcon: Boolean = true,
    val showModelName: Boolean = true,
    val showDateTimeInMessage: Boolean = false,
    val showTokenUsage: Boolean = true,
    val showThinkingContent: Boolean = true,
    val autoCloseThinking: Boolean = true,
    val collapsedVisibleSteps: Int = 2,
    val showMessageJumper: Boolean = true,
    val messageJumperOnLeft: Boolean = false,
    val fontSizeRatio: Float = 1.0f,
    val codeBlockAutoWrap: Boolean = false,
    val codeBlockAutoCollapse: Boolean = false,
    val showLineNumbers: Boolean = false,
    val enableLatexRendering: Boolean = true,
    val sendOnEnter: Boolean = false,
    // Older settings stored a boolean. Use it until an explicit scroll mode is saved.
    val enableAutoScroll: Boolean = true,
    val chatScrollMode: ChatScrollMode? = null,
    val enableVolumeKeyScroll: Boolean = false,
    val volumeKeyScrollRatio: Float = 0.5f,
    val enableBlurEffect: Boolean = true,
    val backgroundEffectType: BackgroundEffectType = BackgroundEffectType.BLUR,
    val enableMessageGenerationHapticEffect: Boolean = false,
    val pasteLongTextAsFile: Boolean = false,
    val pasteLongTextThreshold: Int = AgentSettingsStore.DEFAULT_PASTE_LONG_TEXT_THRESHOLD,
    val pasteSettingsVersion: Int = AgentSettingsStore.CURRENT_PASTE_SETTINGS_VERSION,
    val skipCropImage: Boolean = false,
    val chatFontFamily: ChatFontFamily = ChatFontFamily.DEFAULT,
    val conversationSortOrder: ConversationSortOrder = ConversationSortOrder.UPDATE_TIME,
    val selectedAgentModel: String = "",
    val selectedAgentModelId: String = "",
    val antigravitySubModel: String = "",
    val codexSubModel: String = "",
    val gatewayBaseUrl: String = DEFAULT_GEMINI_GATEWAY_URL,
    val gatewayApiKey: String = "",
    val customGeminiModels: List<String> = emptyList(),
    val localAgentSchedules: List<AgentSchedule> = emptyList(),
) {
    fun resolvedChatScrollMode(): ChatScrollMode = chatScrollMode
        ?: if (enableAutoScroll) ChatScrollMode.FOLLOW_REPLY else ChatScrollMode.PIN_MESSAGE

    fun toDisplaySetting(): DisplaySetting = DisplaySetting(
        showUserAvatar = showUserAvatar,
        showAssistantBubble = showAssistantBubble,
        splitAssistantBubbleByParagraph = splitAssistantBubbleByParagraph,
        bubbleOpacity = bubbleOpacity,
        showModelIcon = showModelIcon,
        showModelName = showModelName,
        showDateTimeInMessage = showDateTimeInMessage,
        showTokenUsage = showTokenUsage,
        showThinkingContent = showThinkingContent,
        autoCloseThinking = autoCloseThinking,
        collapsedVisibleSteps = collapsedVisibleSteps,
        showMessageJumper = showMessageJumper,
        messageJumperOnLeft = messageJumperOnLeft,
        fontSizeRatio = fontSizeRatio,
        codeBlockAutoWrap = codeBlockAutoWrap,
        codeBlockAutoCollapse = codeBlockAutoCollapse,
        showLineNumbers = showLineNumbers,
        enableLatexRendering = enableLatexRendering,
        sendOnEnter = sendOnEnter,
        chatScrollMode = resolvedChatScrollMode(),
        enableVolumeKeyScroll = enableVolumeKeyScroll,
        volumeKeyScrollRatio = volumeKeyScrollRatio,
        enableBlurEffect = enableBlurEffect,
        backgroundEffectType = backgroundEffectType,
        enableMessageGenerationHapticEffect = enableMessageGenerationHapticEffect,
        pasteLongTextAsFile = pasteLongTextAsFile,
        pasteLongTextThreshold = pasteLongTextThreshold,
        skipCropImage = skipCropImage,
        chatFontFamily = chatFontFamily,
        conversationSortOrder = conversationSortOrder,
    )

    fun toCompositionSettings(base: Settings = Settings.dummy()): Settings =
        base.copy(displaySetting = toDisplaySetting())
}

class AgentSettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settingsFlow = MutableStateFlow(load())
    val settingsFlow: StateFlow<AgentUiSettings> = _settingsFlow.asStateFlow()

    val current: AgentUiSettings
        get() = _settingsFlow.value

    fun update(transform: (AgentUiSettings) -> AgentUiSettings) {
        val next = transform(_settingsFlow.value)
        _settingsFlow.value = next
        save(next)
    }

    fun threadServer(id: Uuid) = AgentServer.parse(prefs.getString("server.$id", null))

    fun setThreadServer(id: Uuid, server: AgentServer) {
        if (threadServer(id) != server) prefs.edit { putString("server.$id", server.key) }
    }

    fun threadModel(id: Uuid): Uuid? = prefs.getString("model.$id", null)?.let { Uuid.parse(it) }

    fun lastSelectedModel(): Uuid? = prefs.getString("lastSelectedModel", null)?.let { Uuid.parse(it) }

    fun selectModel(id: Uuid, model: Uuid) {
        prefs.edit {
            putString("model.$id", model.toString())
            putString("lastSelectedModel", model.toString())
        }
    }

    fun setThreadModel(id: Uuid, model: Uuid?) {
        prefs.edit { putString("model.$id", model?.toString()) }
    }

    fun reset() {
        val defaults = AgentUiSettings()
        _settingsFlow.value = defaults
        save(defaults)
    }

    private fun load(): AgentUiSettings {
        val raw = prefs.getString(KEY_UI_SETTINGS, null) ?: return AgentUiSettings()
        val decoded = runCatching {
            JsonInstant.decodeFromString<AgentUiSettings>(raw)
        }.getOrDefault(AgentUiSettings())
        // Migrate installs created with the old defaults (pasteLongTextAsFile=true, threshold=2000)
        // so pasted prompts are not converted into rejected .txt attachments.
        val needsPasteMigration = !raw.contains("\"pasteSettingsVersion\"") ||
            decoded.pasteSettingsVersion < CURRENT_PASTE_SETTINGS_VERSION
        return if (needsPasteMigration) {
            val migrated = decoded.copy(
                pasteLongTextAsFile = false,
                pasteLongTextThreshold = maxOf(decoded.pasteLongTextThreshold, DEFAULT_PASTE_LONG_TEXT_THRESHOLD),
                pasteSettingsVersion = CURRENT_PASTE_SETTINGS_VERSION,
            )
            save(migrated)
            migrated
        } else {
            decoded
        }
    }

    private fun save(settings: AgentUiSettings) {
        val encoded = JsonInstant.encodeToString(settings)
        prefs.edit { putString(KEY_UI_SETTINGS, encoded) }
    }

    companion object {
        private const val PREFS_NAME = "agent_ui_settings"
        private const val KEY_UI_SETTINGS = "ui_settings_json"
        const val DEFAULT_PASTE_LONG_TEXT_THRESHOLD = 50_000
        const val MAX_PASTE_LONG_TEXT_THRESHOLD = 200_000
        const val CURRENT_PASTE_SETTINGS_VERSION = 1
    }
}
