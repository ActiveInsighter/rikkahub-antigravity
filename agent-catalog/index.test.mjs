import test from "node:test"
import assert from "node:assert/strict"
import worker from "./index.mjs"
import catalog from "./catalog.json" with { type: "json" }

const get = (value, method = "GET", path = "/v1/models") =>
  worker.fetch(new Request("https://example.com" + path, { method }), { CATALOG: { get: () => value } })

test("serves catalog and strips private fields", async () => {
  const models = catalog.models.map(m => ({ ...m, apiKey: "private" }))
  assert.deepEqual(await (await get({ version: 1, models })).json(), catalog)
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
