# Agent 模型目录

Android Agent 页面从 [只读 Worker](https://rikka-agent-models.2212148739lbw.workers.dev/v2/models) 获取模型。在 Cloudflare KV 的 `rikka-agent-models` 命名空间编辑 `catalog:v1` 即可更新。仓库里的 catalog.json 是初始导入样本，客户端不打包它。修改前先读取线上最新值，避免覆盖其他人的编辑。

```json
{"version":1,"models":[{"provider":"codex","id":"example","name":"Example","image":true,"reasoning":true,"tools":false}]}
```

- provider 可选 chat、decision、codex、antigravity、antigravity-cli、opencode、command-code、claude-code、claude-code-gpt。服务端需已支持相应模型和路由。
- provider 和 id 共同决定模型身份。仅改展示名时修改 name。name 默认与 id 相同，三个能力开关默认为 false。禁止写入密钥、地址和用户信息，接口公开可读。
- 有效的空数组会清空远端列表。格式错误、重复条目或读取失败返回 503，客户端保留上次成功的目录。KV 和客户端各缓存约一分钟，传播期间可能短暂看到旧版本。可在 Agent 右上角点击“刷新模型列表”。
- 本地通过设置中的提供商手动添加，同提供商同名 ID 本地优先。对话按本机 UUID 保存模型选择，模型下架、停用或历史记录无法唯一匹配时需重新选择。

在本目录运行 `node --test index.test.mjs` 测试 Worker。仅修改 Worker 代码时需要 `wrangler deploy`。更新 KV 可使用以下命令。

```sh
wrangler kv key get catalog:v1 --binding CATALOG --remote --text > current.json
# 编辑并核对 current.json 后写回
wrangler kv key put catalog:v1 --binding CATALOG --remote --path current.json
```

新版客户端通过 `/v2/models` 获取独立的 OpenCode 分组。Go 下提供 DeepSeek V4.1 Flash 和 Flash Fast，免费版保留给已有会话。推理可选自动、低、高、最高。旧版 `/v1/models` 仍使用 `antigravity-cli`，两版均通过完整 `agentModel` 指定实际模型。先部署 agy 队列执行器，再部署 Worker，最后更新 KV。回滚时先恢复旧 KV 并等待缓存刷新。
