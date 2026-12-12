package me.rerere.rikkahub.data.agent

import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.datastore.CODEX_PROVIDER_ID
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
}
