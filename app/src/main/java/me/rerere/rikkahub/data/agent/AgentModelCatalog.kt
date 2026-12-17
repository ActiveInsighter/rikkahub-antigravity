package me.rerere.rikkahub.data.agent

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.datastore.ANTIGRAVITY_CLI_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.ANTIGRAVITY_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.CHAT_GATEWAY_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.CLAUDE_CODE_GPT_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.CLAUDE_CODE_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.CODEX_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.COMMAND_CODE_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.OPENCODE_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.DECISION_PROVIDER_ID
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid

private const val URL = "https://rikka-agent-models.2212148739lbw.workers.dev/v2/models"

// Remote favorites live in settings, but remote model definitions only live in the catalog.
private const val CATALOG_PREFIX = "b2000000-"
internal fun isCatalogModelId(id: Uuid) = id.toString().startsWith(CATALOG_PREFIX)

private val legacyAgentId = Regex("b100000[1-8]-0000-4000-8000-00000000000[1-6]")

private val providerIds = mapOf(
    "chat" to CHAT_GATEWAY_PROVIDER_ID,
    "codex" to CODEX_PROVIDER_ID,
    "antigravity" to ANTIGRAVITY_PROVIDER_ID,
    "decision" to DECISION_PROVIDER_ID,
    "antigravity-cli" to ANTIGRAVITY_CLI_PROVIDER_ID,
    "opencode" to OPENCODE_PROVIDER_ID,
    "command-code" to COMMAND_CODE_PROVIDER_ID,
    "claude-code" to CLAUDE_CODE_PROVIDER_ID,
    "claude-code-gpt" to CLAUDE_CODE_GPT_PROVIDER_ID,
)

internal fun agentModelType(provider: Uuid) = when (provider) {
    DECISION_PROVIDER_ID -> ModelType.DECISION
    CHAT_GATEWAY_PROVIDER_ID -> ModelType.CHAT
    in providerIds.values -> ModelType.AGENT
    else -> ModelType.CHAT
}

@Serializable
private data class Catalog(val version: Int, val models: List<Entry>)

@Serializable
private data class Entry(
    val provider: String,
    val id: String,
    val name: String = id,
    val image: Boolean = false,
    val reasoning: Boolean = false,
    val tools: Boolean = false,
)

internal fun decodeCatalog(raw: String): Map<Uuid, List<Model>> {
    val catalog = Json.decodeFromString<Catalog>(raw)
    require(catalog.version in 1..2 && catalog.models.size <= 500)
    val seen = mutableSetOf<Pair<String, String>>()
    // Keep the v1 model UUIDs so saved threads and favorites survive the provider split.
    fun Entry.group() = if (provider == "antigravity-cli" && isOpenCodeModel(id)) "opencode" else provider
    return catalog.models.groupBy({ providerIds.getValue(it.group()) }) { entry ->
        val identity = if (entry.group() == "opencode") "antigravity-cli" else entry.provider
        require(entry.id.isNotBlank() && entry.name.isNotBlank() && seen.add(identity to entry.id))
        val key = "rikka-agent:$identity:${entry.id}"
        val hash = UUID.nameUUIDFromBytes(key.encodeToByteArray()).toString()
        Model(
            id = Uuid.parse(CATALOG_PREFIX + hash.substringAfter('-')),
            modelId = entry.id,
            displayName = entry.name,
            type = agentModelType(providerIds.getValue(entry.group())),
            inputModalities = if (entry.image) listOf(Modality.TEXT, Modality.IMAGE) else listOf(Modality.TEXT),
            abilities = buildList {
                if (entry.reasoning) add(ModelAbility.REASONING)
                if (entry.tools) add(ModelAbility.TOOL)
            },
        )
    }
}

// Overlay only on the Agent page. Never write remote entries into editable provider settings.
internal fun List<ProviderSetting>.withCatalog(catalog: Map<Uuid, List<Model>>) = map { provider ->
    if (provider.id !in providerIds.values) return@map provider
    val local = provider.models.filterNot { legacyAgentId.matches(it.id.toString()) }
    val models = (local + catalog[provider.id].orEmpty()).distinctBy { it.modelId }
    if (models == provider.models) provider else provider.copyProvider(models = models)
}

internal fun resolveThreadModel(providers: List<ProviderSetting>, saved: Uuid?, historical: String?): Model? {
    val models = providers.asSequence().filter { it.enabled }.flatMap { it.models.asSequence() }
        .filter { it.type == ModelType.AGENT || it.type == ModelType.CHAT || it.type == ModelType.DECISION }
    if (saved != null) return models.singleOrNull { it.id == saved }
    return historical?.let { id -> models.singleOrNull { it.modelId == id } }
}

class AgentModelCatalog(context: Context, client: OkHttpClient) {
    private val prefs = context.getSharedPreferences("agent_catalog", Context.MODE_PRIVATE)
    private val http = client.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()
    private val mutex = Mutex()
    private val models = MutableStateFlow(
        runCatching { decodeCatalog(prefs.getString("v1", null).orEmpty()) }.getOrDefault(emptyMap())
    )
    val entries = models.asStateFlow()
    private var refreshedAt = 0L

    suspend fun refresh(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!force && System.currentTimeMillis() - refreshedAt in 0L..60_000L) return@withLock true
            try {
                val request = Request.Builder().url(URL).build()
                val raw = http.newCall(request).execute().use {
                    check(it.isSuccessful)
                    it.body.string()
                }
                val next = decodeCatalog(raw)
                prefs.edit { putString("v1", raw) }
                models.value = next
                refreshedAt = System.currentTimeMillis()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }
    }
}
