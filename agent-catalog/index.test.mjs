import test from "node:test"
import assert from "node:assert/strict"
import worker from "./index.mjs"
import catalog from "./catalog.json" with { type: "json" }

const get = (value, method = "GET", path = "/v1/models") =>
  worker.fetch(new Request("https://example.com" + path, { method }), { CATALOG: { get: () => value } })

test("serves catalog and strips private fields", async () => {
  const models = catalog.models.map(m => ({ ...m, apiKey: "private" }))
  const result = await (await get({ version: 1, models })).json()
  assert.deepEqual(result.models, catalog.models.map(m =>
    m.provider === "opencode" ? { ...m, provider: "antigravity-cli" } : m))
})
test("OpenCode uses the native CLI queue without duplicate v1 identities", async () => {
  const model = catalog.models.find(m => m.provider === "opencode")
  assert.equal(model.id, "opencode-go/deepseek-v4.1-flash")
  const v2 = await (await get(catalog, "GET", "/v2/models")).json()
  assert.deepEqual(v2, { ...catalog, version: 2 })
  assert.deepEqual(v2.models.filter(m => m.provider === "opencode").map(m => m.id), [
    "opencode-go/deepseek-v4.1-flash", "opencode-go/deepseek-v4.1-flash-fast", "opencode/deepseek-v4.1-flash-free",
  ])
  for (const models of [[model, { ...model, provider: "antigravity-cli" }],
    [{ ...model, id: "opencode-go/paid" }], [{ ...model, tools: true }]]) {
    assert.equal((await get({ version: 1, models })).status, 503)
  }
  const withImage = await (await get({ version: 1, models: [{ ...model, image: true }] })).json()
  assert.equal(withImage.models[0].image, true)
})
test("empty list clears cache, invalid lists fail closed", async () => {
  assert.equal((await get({ version: 1, models: [] })).status, 200)
  const m = { provider: "chat", id: "demo" }
  for (const models of [[m, m], [{}], [{ ...m, image: 1 }], null]) {
    assert.equal((await get({ version: 1, models })).status, 503)
  }
  assert.equal((await get(null)).status, 503)
  assert.equal((await get(catalog, "PUT")).status, 405)
  assert.equal((await get(catalog, "GET", "/")).status, 404)
})
