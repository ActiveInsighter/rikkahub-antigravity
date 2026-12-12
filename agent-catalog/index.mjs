const providers = new Set([
  "chat", "codex", "antigravity", "decision", "antigravity-cli",
  "command-code", "claude-code", "claude-code-gpt",
])

function catalogResponse(value) {
  if (value?.version !== 1 || !Array.isArray(value.models) || value.models.length > 500) {
    throw new Error("Invalid catalog")
  }
  const seen = new Set()
  const models = value.models.map(({ provider, id, name = id, image = false, reasoning = false, tools = false }) => {
    const key = provider + ":" + id
    if (!providers.has(provider) || seen.has(key) ||
        ![id, name].every(s => typeof s === "string" && s.trim() && s === s.trim() && s.length <= 160 && !/[\x00-\x1f]/.test(s)) ||
        ![image, reasoning, tools].every(v => typeof v === "boolean")) {
      throw new Error("Invalid model")
    }
    seen.add(key)
    return { provider, id, name, image, reasoning, tools }
  })
  return Response.json({ version: 1, models }, { headers: { "Cache-Control": "public, max-age=60" } })
}

export default {
  async fetch(request, env) {
    if (new URL(request.url).pathname !== "/v1/models") return new Response(null, { status: 404 })
    if (request.method !== "GET") return new Response(null, { status: 405, headers: { Allow: "GET" } })
    try {
      return catalogResponse(await env.CATALOG.get("catalog:v1", { type: "json", cacheTtl: 60 }))
    } catch {
      return Response.json({ error: "Catalog unavailable" }, { status: 503 })
    }
  },
}
