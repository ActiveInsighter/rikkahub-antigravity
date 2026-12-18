# RikkaHub 远程开发 API

Worker 提供客户端 API 与任务派发。PocketBase 保存项目、会话、任务、审批和 ACP 事件。Linux Gateway 在会话专属的 Git Worktree 中启动适配器，私有 R2 桶保存附件与产物。现有 Android 和 AnyWorkflow 入口见[迁移方案](../docs/REMOTE_AGENT_MIGRATION.md)。

## API v1

使用 `Authorization: Bearer <aw_clients token>`。列表接口的 `page` 从 1 开始，返回 `items` 和 `nextPage`。除文件使用 UUID 外，资源 ID 均为 PocketBase 记录 ID。

| 方法和路径 | 请求与结果 |
| --- | --- |
| `GET /v1/machines` | 返回当前账号启用的执行机器、最近心跳、Gateway 版本/并发/声明的 Agent 及投影后的已绑定项目 |
| `GET /v1/projects` | 返回当前账号可访问的项目和启用的 Agent |
| `GET /v1/sessions` | 返回持久化会话列表，包含 `machineId` 和 `recoveryRequired` |
| `POST /v1/sessions` | 提交 `projectId`、`machineId`、`agent`、`title`，返回会话。项目只绑定一台启用机器时可省略 `machineId`，多台机器必须明确选择；机器声明了 Agent 能力时会校验 |
| `GET /v1/sessions/{id}` | 返回会话及最近一次 ACP 声明的配置项 |
| `GET /v1/sessions/{id}/tasks` | 按最新优先返回会话轮次 |
| `POST /v1/sessions/{id}/tasks` | 提交 `prompt`，可选 `runAt`（Unix 毫秒）、`config`、`files` 和 `verification`，返回任务。`recoveryRequired` 为真时返回 409 |
| `POST /v1/sessions/{id}/recover` | 提交 `{"confirm": true}`，用户检查工作区和外部操作后清除恢复标记 |
| `GET /v1/tasks/{id}` | 返回任务状态、事件游标、待处理审批、`stopReason`、`completionKind`、`verification` 和 `verificationState` |
| `GET /v1/tasks/{id}/diff` | 返回本轮快照差异摘要与补丁（`available`、`baseSha`、`summary`、`patch`）；未采集或无变化时也可读取 |
| `GET /v1/tasks/{id}/events?after=0` | 返回顺序事件、`cursor`、`state` 和 `done`。请求 `Accept: text/event-stream` 时提供 SSE |
| `POST /v1/tasks/{id}/approvals/{approvalId}` | 提交审批事件中提供的 `optionId` |
| `POST /v1/tasks/{id}/cancel` | 请求取消，返回任务状态 |
| `POST /v1/tasks/{id}/retry` | 可选 `runAt`，返回含 `retryOf` 的新任务；复制原任务的验证命令 |
| `PUT /v1/artifacts/{uuid}` | 上传文件字节，需要 `Content-Length`，单文件最大 20 MiB |
| `GET /v1/artifacts/{uuid}` | 下载当前账号的文件 |

创建会话、创建任务与重试时提供 `Idempotency-Key` 或 JSON 的 `requestKey`。每次新操作生成一个 UUID，重发同一次操作时复用。同一个键对应不同参数时返回 HTTP 409。

任务 `config` 支持 `model` 和 `thought_level`，取值来自该适配器声明的会话配置。首轮初始化后可从会话读取配置项。后续轮次使用相同 ACP 会话及 Worktree。

```json
{
  "prompt": "读取附件，并将结果写到指定路径。",
  "files": {
    "inputs": [{"id": "8e67cd33-4a0a-4682-ad86-bb47037d54f3", "name": "input.txt"}],
    "outputs": ["reports/result.txt"]
  }
}
```

先上传文件，再在任务中引用。Gateway 将文件放入该轮独立目录，并在成功结束时上传指定产物或日志。每个文件通过 `artifact` 事件返回 `id`、`path` 和 `size`。每轮最多五个输入和五个输出，单文件 20 MiB。

任务 `verification` 可包含最多 5 条命令，每条为 `{"command": "/bin/sh", "args": ["-lc", "./gradlew test"], "timeoutSeconds": 600}`。当 Agent 返回了停止原因且任务未被取消时，Gateway 按顺序在同一个 Worktree 执行验证命令并记录真实退出码、耗时、stdout/stderr 尾部（各 4,000 字符）和超时/截断标记；结果只影响 `verificationState` 与 `verification` 事件，不改写模型轮次的 `completionKind`。

SSE 持久事件的 `id` 为序号。重连使用 `Last-Event-ID` 或 `after`。Worker 每约 25 秒结束一次连接，客户端使用退避策略重连，收到 `state` 事件中的 `done: true` 后停止。 `update` 事件携带 ACP 文本、思考和工具更新，其他持久事件包括 `approval`、`artifact`、`verification`、`diff`、`stop` 和 `error`。审批只接受本次选择，等待时间两分钟。

`diff` 事件和 `GET /v1/tasks/{id}/diff` 给出本轮开始/结束快照之间的变更，不受前一任务已留下的未提交修改影响。Gateway 使用 `snapshotRoot`（默认 `worktreeRoot/.snapshots`）下的独立 bare Git 仓库记录快照，不写入项目分支；默认排除 `.git`、`.rikka-files-*`、常见依赖构建缓存、`.env*`、`*.pem`、`*.key` 和 `id_rsa*`。摘要最多列出 50 个文件，补丁按 48 KiB 截断并在 `summary.truncated`/`truncated` 标记。

任务状态包括 `scheduled`、`queued`、`running`、`canceling`、`succeeded`、`failed`、`canceled`、`interrupted`。`stopReason` 保留适配器返回值，`completionKind` 单独描述业务完成情况：只有 `end_turn` 映射为 `succeeded`/`complete`；`max_tokens`、`max_turn_requests` 映射为 `interrupted`/`incomplete`，可直接继续；租约失效、Gateway 停止或持久化中断等结果不确定状态使用 `completionKind: interrupted`，并设置会话的 `recoveryRequired`，确认工作区和外部动作后通过 `recover` 清除，再显式重试。

## 并行部署

1. 备份现有 PocketBase，记录版本。将新增迁移和 hooks 安装到服务配置的目录。为 PocketBase 设置独立的随机 `RIKKA_GATEWAY_SECRET`、`RIKKA_DISPATCH_SECRET`；`RIKKA_GATEWAY_OWNER` 仅保留给旧部署兼容，机器归属由每台机器自己的凭据决定。以 PocketBase 服务账号执行迁移并重载服务，检查原有 Client 与 Agent 路由。
2. 准备 Node 24，确认 systemd 示例中的 Node 路径与服务器一致。随后在 Gateway 安装目录运行 `npm ci --omit=dev`。将适配器安装在配置的路径。已测试的 npm 版本为 `@agentclientprotocol/codex-acp@2.12.0`、`@agentclientprotocol/claude-agent-acp@0.112.0` 和 `opencode-ai@1.19.6`。原生入口为 `agy acp --sandbox`、`cmd acp` 和 `opencode acp`。
3. 按[部署示例](deploy/)配置专用 Linux 用户、持久目录和 systemd。Gateway 环境文件设置相同的 `RIKKA_GATEWAY_SECRET`、独立的 `RIKKA_ARTIFACT_SECRET`、用于订阅队列的 PocketBase superuser token `RIKKA_GATEWAY_TOKEN`，以及该机器在 `aw_remote_machines` 记录中的 `RIKKA_MACHINE_TOKEN`；配置 JSON 的 `machineId` 必须是同一记录 ID，`runtimeVersion` 默认为 `1.0.0`，`snapshotRoot` 可单独指定（默认 `worktreeRoot/.snapshots`）。Gateway 通过 PocketBase realtime 监听当前 owner 的 `aw_remote_tasks`（`state = "queued"`），收到事件后立即事务性 claim；启动、重连以及每 `idleSweepSeconds` 秒（默认 60）兜底 claim 一次，用于恢复断线期间遗漏的事件和过期租约。每次 claim 会把该机器的 Gateway 版本、并发和配置中的 Agent 名称声明回 `aw_remote_machines`。`keepaliveCollection`（默认 `aw_worker_ping`，由 AnyWorkflow workers 的 PocketBase cron 每分钟更新）使空闲 SSE 连接在反向代理后保持存活；集合不存在时自动退回仅订阅任务事件。同一进程会用会话级工作区锁串行化旧执行收尾与新执行，租约丢失后会终止该轮进程组并等待退出。以该用户完成各 CLI 的认证。公共工具由 `PATH` 提供，缓存和 Skills 放在该账号持久目录，公共 MCP 通过顶层 `mcpServers` 声明，适配器可按名称覆盖。GitHub 凭据使用仓库范围的 Git 凭证助手或部署密钥。验证命令也以该 Gateway 用户身份执行，不具备比 Agent 更高的权限，但仍应只给受信项目配置验证命令。
4. 管理员在 `aw_remote_projects` 添加项目，填写 `owner`、`name`、`workspaceKey`、`enabled` 和允许使用的 `agents`。为每台执行机器在 `aw_remote_machines` 创建一条记录（`owner`、`name`、随机 `token`、`enabled`），再在 `aw_remote_project_bindings` 建立项目与机器的绑定（`owner`、`project`、`machine`、`localRepoKey`、`enabled`）。Gateway 配置的 `projects` 以 `localRepoKey`（缺省回退 `workspaceKey`）为键映射到已经授权的本地检出。首次执行按配置的基准引用创建 detached Worktree。旧会话没有机器绑定，需要管理员回填或新建会话；未确认归属的旧会话不会被任何 Gateway 领取。
5. 按 [Wrangler 配置](wrangler.jsonc)绑定现有 PocketBase 的 HTTPS 地址、Queue 和私有 R2 桶。跨域 Web 客户端可通过 `CLIENT_ORIGINS` 配置以逗号分隔的可信 HTTPS Origin。设置 Worker Secret `DISPATCH_SECRET`、`ARTIFACT_GATEWAY_SECRET`，并将 `ARTIFACT_GATEWAY_OWNER` 指向同一授权账号。短期延迟用 Queue，长延时用 Workflow，Cron 补偿漏派发。启动 Gateway，验收后开放 Worker 地址。
6. 回退时关闭新 Worker 路由和 Gateway，保留会话记录和 Worktree 供恢复，原 AnyWorkflow 路由继续服务 Android。迁移的 down 步骤会删除新数据，仅适用于空的测试实例。

在 Ubuntu 启用了 AppArmor 用户命名空间限制、且 Codex 报 `bwrap: loopback: Failed RTM_NEWADDR` 时，可使用 [Gateway 专用的 AppArmor 配置](deploy/rikka-codex-bwrap.apparmor)。把发行版的 `/usr/bin/bwrap` 安装为 root 所有、权限 0755 的 `/opt/rikka-remote-agent/bin/bwrap`，将该目录放在 Gateway 的 `PATH` 前部。把配置安装到 `/etc/apparmor.d/rikka-codex-bwrap` 后，运行 `apparmor_parser -r /etc/apparmor.d/rikka-codex-bwrap`。发行版更新 bubblewrap 后同步更新该副本。[Ubuntu 用户命名空间限制](https://documentation.ubuntu.com/release-notes/24.04/) · [Codex Linux 沙盒](https://github.com/openai/codex/blob/main/codex-rs/linux-sandbox/README.md)

当前 Gateway 面向一个受信任的 PocketBase 账号和专用 Linux 用户。Worktree 隔离工作文件，系统权限和各适配器的沙盒决定工具权限。多租户部署需要独立的操作系统安全边界。

## Android 客户端

Agent 页面右上角「更多选项 → ACP 远程开发」进入独立客户端。它复用 AnyWorkflow 登录会话，默认连接 `https://rikka-remote-agent.2212148739lbw.workers.dev`，可在页面右上角设置中修改 Worker 地址。客户端通过 `/v1` 读取机器能力与项目绑定、创建会话、提交任务，使用 SSE 按游标补齐事件，并支持取消、重试、审批、产物下载、本轮 diff 摘要与补丁查看、验证命令及退出码/输出展示和中断后的恢复确认；旧的 AnyWorkflow 对话入口保持原实现。

## 验证

在 `remote-agent/` 中使用 Node 24 和与服务端版本匹配的 PocketBase。

```bash
npm ci
RIKKA_TEST_POCKETBASE=/path/to/pocketbase \
RIKKA_TEST_WRANGLER=/path/to/wrangler \
npm test
```

设置 `RIKKA_TEST_REAL_CONFIG` 指向以 Agent ID 为键的启动配置 JSON，并通过 `RIKKA_TEST_AGENT_HOME` 指定已经授权的测试账号目录，即可测试真实适配器。测试使用临时 PocketBase、R2 模拟绑定和临时 Git 仓库，要求 Agent 读取已提交文件、调用 `git --version`，再通过新的 ACP 进程续聊。
