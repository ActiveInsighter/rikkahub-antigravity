# RikkaHub 远程开发迁移

## 现状

Android 在默认 AnyWorkflow 账号的新 Agent 对话中使用 ACP。登录后，在输入框上方选择工作区和 Agent。只有一个可用选项时自动选中。有多个选项时，发送前需要明确选择。首轮使用适配器默认配置，后续可在 ACP 栏选择适配器声明的模型与思考级别。普通聊天、决策和未登录时的自建网关保持原有行为。

Android 使用现有账号的 Bearer Token 访问 Worker 的 `/v1`。Worker 派发任务，Linux Gateway 按授权项目和会话创建 Git Worktree，再通过标准输入输出与适配器进行 ACP v1 通信。工作区来自 `GET /v1/projects`，手机仅提交项目 ID 和 Agent ID。项目登记和适配器配置见[部署说明](../remote-agent/README.md#并行部署)。新增 Agent 时在 Gateway 配置中注册命令并加入对应项目的 agents 列表。客户端可直接显示新的 ID。项目、Agent 和工作目录在会话内固定，切换时新建对话。

手机按事件游标增量拉取运行中的任务，展示思考、文本、工具调用和一次性审批。取消后可以重试，意外中断需要显式重试。文本附件内容与资料库图片链接随提示词提交。ACP 会话支持云端置顶、改名和删除，文件夹归属保存在本机。

Room 使用 `acp:` 前缀区分 ACP 会话和任务，向服务端提交时去掉前缀。两类会话独立同步，某一端列表读取失败时保留该端本地记录。旧对话、原有周期计划和自定义 PocketBase 继续使用 AnyWorkflow 的 PocketBase hooks 和 Realtime。自定义服务器凭据不会发送到公共 Worker。线上使用 `aw_clients` 登录，`aw_gemini_jobs` 保存线程和任务，`aw_gemini_messages` 保存轮次和供应商状态，`aw_agent_parts` 保存流式分段。文件夹、用量和计划已有独立集合。Linux 上有独立的 Codex、Claude Code、Antigravity CLI、Command Code 和 Gemini systemd 服务，其工作目录、协议和环境文件各异。Android 图片资料库和版本发布已经使用 R2。

## 后端部署与兼容策略

1. 并行部署 `/v1`。沿用现有 PocketBase 实例及 `aw_clients`，新增远程开发专用集合。旧任务、计划、实时同步与文件转换继续通过老接口运行。Git 项目由管理员登记，并绑定到已授权的用户。
2. Gateway 使用 ACP v1 TypeScript SDK。Codex 与 Claude Code 使用 ACP 项目维护的适配器，Antigravity、OpenCode 和 Command Code 使用厂商的原生 ACP 命令。ACP 会话与服务端 Git Worktree 绑定，在 Linux 用户下运行。适配器的模型、思考程度和跨进程恢复能力通过 ACP 握手和会话配置实测。
3. Worker 暴露统一 API，使用 PocketBase 验证用户、按任务 ID 发布队列信号。短期延时用 Queue，长等待用 Workflow，Cron 补偿漏发。PocketBase 事务处理重复派发、每会话串行领取和执行围栏。未知结果标记为中断，由用户检查工作区后显式重试。
4. 按 Agent 开放新会话。现有 providerState 由原协议写入，旧会话继续使用其原执行器，直到有证据表明相应 ACP 适配器能可靠导入。回退时停止新链路的入口和派发，保留已写入的记录与 Worktree。

参考资料：[ACP v1 会话](https://agentclientprotocol.com/protocol/v1/session-setup) · [ACP TypeScript SDK](https://agentclientprotocol.com/libraries/typescript) · [Claude 适配器](https://github.com/agentclientprotocol/claude-agent-acp) · [Codex 适配器](https://github.com/agentclientprotocol/codex-acp) · [Antigravity](https://antigravity.google/docs/cli/acp/) · [OpenCode](https://opencode.ai/docs/cli/acp/) · [Command Code](https://commandcode.ai/docs/acp) · [Queues](https://developers.cloudflare.com/queues/reference/delivery-guarantees/) · [Workflows](https://developers.cloudflare.com/workflows/) · [PocketBase 规则](https://pocketbase.io/docs/api-rules-and-filters/) · [R2 Workers API](https://developers.cloudflare.com/r2/api/workers/workers-api-reference/)。

## 生产部署记录

2026-11-25，将远程开发 Worker 发布到独立的 workers.dev 地址，并绑定 `rikka-agent-tasks`、`rikka-agent-delay` 和私有 R2 桶 `rikka-agent-private`。已有 PocketBase 实例完成在线备份后加载新增 hooks，Gateway 以 `rikka-agent` 专用用户运行。主 Agent 账号已登记公开的 RikkaHub Antigravity 项目。

五个 Agent 均通过生产链路读取该项目、调用 Git 并恢复 ACP 会话。生产 R2 的授权上传和下载已通过，原 Android 线程接口的授权读取返回 HTTP 200。GitHub 私有仓库和写入凭据需要按项目单独配置。
