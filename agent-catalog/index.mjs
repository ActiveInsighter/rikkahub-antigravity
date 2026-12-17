const providers = new Set([
  "chat", "codex", "antigravity", "decision", "antigravity-cli",
  "command-code", "claude-code", "claude-code-gpt",
])

const openCodeModels = new Set([
  "opencode-go/deepseek-v4.1-flash",
  "opencode-go/deepseek-v4.1-flash-fast",
  "opencode/deepseek-v4.1-flash-free",
])

function catalogResponse(value, version) {
  if (value?.version !== 1 || !Array.isArray(value.models) || value.models.length > 500) {
    throw new Error("Invalid catalog")
  }
  const seen = new Set()
  const models = value.models.map(({ provider, id, name = id, image = false, reasoning = false, tools = false }) => {
    // v1 clients reject the entire catalog if a provider is unknown.
    // The native CLI executor routes by the full agentModel ID.
    if (provider === "opencode") {
      if (!openCodeModels.has(id) || image || tools) throw new Error("Invalid OpenCode model")
      if (version === 1) provider = "antigravity-cli"
    } else if (!providers.has(provider) || (provider === "antigravity-cli" && openCodeModels.has(id))) {
      throw new Error("Invalid provider")
    }
    const key = provider + ":" + id
    if (seen.has(key) ||
        ![id, name].every(s => typeof s === "string" && s.trim() && s === s.trim() && s.length <= 160 && !/[\x00-\x1f]/.test(s)) ||
        ![image, reasoning, tools].every(v => typeof v === "boolean")) {
      throw new Error("Invalid model")
    }
    seen.add(key)
    return { provider, id, name, image, reasoning, tools }
  })
  return Response.json({ version, models }, { headers: { "Cache-Control": "public, max-age=60" } })
}

export default {
  async fetch(request, env) {
    const path = new URL(request.url).pathname
    if (path !== "/v1/models" && path !== "/v2/models") return new Response(null, { status: 404 })
    if (request.method !== "GET") return new Response(null, { status: 405, headers: { Allow: "GET" } })
    try {
      return catalogResponse(await env.CATALOG.get("catalog:v1", { type: "json", cacheTtl: 60 }), path === "/v2/models" ? 2 : 1)
    } catch {
      return Response.json({ error: "Catalog unavailable" }, { status: 503 })
    }
  },
}
