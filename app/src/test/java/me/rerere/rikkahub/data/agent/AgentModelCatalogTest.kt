package me.rerere.rikkahub.data.agent

import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.datastore.CODEX_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.OPENCODE_PROVIDER_ID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentModelCatalogTest {
    private val local = Model(modelId = "local", type = ModelType.AGENT)
    private val providers = listOf(ProviderSetting.Google(
        id = CODEX_PROVIDER_ID, enabled = true, models = listOf(local),
    ))
    private val catalog = decodeCatalog("""{"version":1,"models":[{"id":"a","provider":"codex"}]}""")

    @Test
    fun serverFiltersByProviderAndModelWithoutChangingDefaults() {
        val supported = Model(modelId = "opencode-go/deepseek-v4.1-flash", type = ModelType.AGENT)
        val all = providers + ProviderSetting.Google(
            id = OPENCODE_PROVIDER_ID, enabled = true, models = listOf(local, supported),
        )
        assertEquals(all, AgentServer.parse(null).filterProviders(all))
        assertEquals(listOf(supported), AgentServer.TENCENT.filterProviders(all).single().models)
    }

    @Test
    fun stableIdsAndThreadIsolation() {
        val all = providers.withCatalog(catalog)
        val remote = all.single().models.last()
        val renamed = decodeCatalog("""{"version":1,"models":[{"provider":"codex","name":"A","id":"a"}]}""")
        assertEquals(remote.id, renamed.getValue(CODEX_PROVIDER_ID).single().id)
        assertEquals(ModelType.AGENT, remote.type)
        assertEquals(remote, resolveThreadModel(all, remote.id, "local"))
        assertEquals(local, resolveThreadModel(all, local.id, "a"))
        assertEquals(remote, resolveThreadModel(all, null, "a"))
        assertNull(resolveThreadModel(all, null, null))
        assertNull(resolveThreadModel(providers, remote.id, "local"))
        assertNull(resolveThreadModel(all.map { it.copyProvider(enabled = false) }, local.id, null))
    }

    @Test
    fun manualModelsWinAndInvalidCatalogsAreRejected() {
        val same = decodeCatalog("""{"version":1,"models":[{"provider":"codex","id":"local"}]}""")
        assertEquals(listOf(local), providers.withCatalog(same).single().models)
        assertTrue(decodeCatalog("""{"version":1,"models":[]}""").isEmpty())
        assertTrue(runCatching { decodeCatalog("""{"version":1,"models":[{"provider":"other","id":"m"}]}""") }.isFailure)
    }

    @Test
    fun legacyDefaultsAreHiddenEvenOfflineWithoutEditingChatSettings() {
        val old = local.copy(id = kotlin.uuid.Uuid.parse("b1000002-0000-4000-8000-000000000001"))
        val original = listOf(providers.single().copyProvider(models = listOf(old, local)))
        assertEquals(listOf(local), original.withCatalog(emptyMap()).single().models)
        assertEquals(2, original.single().models.size)
        assertTrue(isCatalogModelId(catalog.getValue(CODEX_PROVIDER_ID).single().id))
    }

    @Test
    fun ambiguousHistoryNeverSelectsTheFirstProvider() {
        val second = ProviderSetting.Google(models = listOf(Model(modelId = "local")))
        assertNull(resolveThreadModel(providers + second, null, "local"))
        assertEquals(local, resolveThreadModel(providers + second, local.id, "local"))
    }

    @Test
    fun openCodeHasItsOwnGroupAndPreservesLegacyModelId() {
        fun decode(provider: String, version: Int) = decodeCatalog(
            """{"version":$version,"models":[{"id":"opencode-go/deepseek-v4.1-flash","provider":"$provider","reasoning":true}]}"""
        ).getValue(OPENCODE_PROVIDER_ID).single()
        val model = decode("opencode", 2)
        assertEquals(ModelType.AGENT, model.type)
        assertEquals(decode("antigravity-cli", 1).id, model.id)
        assertEquals(AgentModelCategory.AGENT, AgentModelCategory.inferFromModelId(model.modelId))
    }
}
