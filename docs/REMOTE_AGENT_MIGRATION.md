# RikkaHub 远程开发迁移

## 现状

Android 的 Agent 模块通过 AnyWorkflow 的 PocketBase hooks 提交任务，并通过 PocketBase Realtime 同步。线上使用 `aw_clients` 登录，`aw_gemini_jobs` 保存线程和任务，`aw_gemini_messages` 保存轮次和供应商状态，`aw_agent_parts` 保存流式分段。文件夹、用量和计划已有独立集合。Linux 上有独立的 Codex、Claude Code、Antigravity CLI、Command Code 和 Gemini systemd 服务，其工作目录、协议和环境文件各异。Android 图片资料库和版本发布已经使用 R2。

## 迁移顺序

1. 并行部署 `/v1`。沿用现有 PocketBase 实例及 `aw_clients`，新增远程开发专用集合。旧任务、计划、实时同步与文件转换继续通过老接口运行。Git 项目由管理员登记，并绑定到已授权的用户。
2. Gateway 使用 ACP v1 TypeScript SDK。Codex 与 Claude Code 使用 ACP 项目维护的适配器，Antigravity、OpenCode 和 Command Code 使用厂商的原生 ACP 命令。ACP 会话与服务端 Git Worktree 绑定，在 Linux 用户下运行。适配器的模型、思考程度和跨进程恢复能力通过 ACP 握手和会话配置实测。
3. Worker 暴露统一 API，使用 PocketBase 验证用户、按任务 ID 发布队列信号。短期延时用 Queue，长等待用 Workflow，Cron 补偿漏发并清理过期租约。PocketBase 事务处理重复派发、每会话串行领取和执行围栏；每台 Gateway 用独立机器凭据领取本机绑定项目，未知归属标记为中断并设置 `recoveryRequired`，由用户检查工作区后显式重试。
4. 按 Agent 开放新会话。现有 providerState 由原协议写入，旧会话继续使用其原执行器，直到有证据表明相应 ACP 适配器能可靠导入。Android 在 Agent 页面右上角「更多选项 → ACP 远程开发」提供独立入口，使用新的 `/v1` 接口：选择执行机器（显示 Gateway 版本、并发与已声明的 Agent）、绑定的项目和 Agent 创建会话；查看每轮任务、工具调用、审批卡片和产物并下载产物；断线后按事件游标补齐并在重连时重新读取当前审批；可填写本轮完成后的验证命令并分别查看退出码、stdout/stderr 与超时；每轮结束记录独立快照差异，展示本轮改动文件统计和补丁；结果不确定时显示恢复确认，确认后才能继续或重试。旧对话继续使用原链路。Worker 地址默认指向 `https://rikka-remote-agent.2212148739lbw.workers.dev`，可在页面右上角设置中修改并保存在本机。回退时停止新链路的入口和派发，保留已写入的记录与 Worktree。

参考资料：[ACP v1 会话](https://agentclientprotocol.com/protocol/v1/session-setup) · [ACP TypeScript SDK](https://agentclientprotocol.com/libraries/typescript) · [Claude 适配器](https://github.com/agentclientprotocol/claude-agent-acp) · [Codex 适配器](https://github.com/agentclientprotocol/codex-acp) · [Antigravity](https://antigravity.google/docs/cli/acp/) · [OpenCode](https://opencode.ai/docs/cli/acp/) · [Command Code](https://commandcode.ai/docs/acp) · [Queues](https://developers.cloudflare.com/queues/reference/delivery-guarantees/) · [Workflows](https://developers.cloudflare.com/workflows/) · [PocketBase 规则](https://pocketbase.io/docs/api-rules-and-filters/) · [R2 Workers API](https://developers.cloudflare.com/r2/api/workers/workers-api-reference/)。

## 生产部署记录

2026-11-25，将远程开发 Worker 发布到独立的 workers.dev 地址，并绑定 `rikka-agent-tasks`、`rikka-agent-delay` 和私有 R2 桶 `rikka-agent-private`。已有 PocketBase 实例完成在线备份后加载新增 hooks，Gateway 以 `rikka-agent` 专用用户运行。主 Agent 账号已登记公开的 RikkaHub Antigravity 项目。

五个 Agent 均通过生产链路读取该项目、调用 Git 并恢复 ACP 会话。生产 R2 的授权上传和下载已通过，原 Android 线程接口的授权读取返回 HTTP 200。GitHub 私有仓库和写入凭据需要按项目单独配置。

2026-12-18，部署远程开发 v2：应用 `1797600000_remote_agent_machines.js` 和 `1797700000_remote_agent_diff_verification.js`，为现有 GCP 账号创建 `GCP primary` 机器记录和 `rikka` 项目绑定，Gateway 配置加入 `machineId`、`runtimeVersion=1.0.0` 和独立 `snapshotRoot`，Worker 同步发布。生产冒烟通过 Antigravity 执行只读任务 `smoke-ok`，验证了机器绑定、任务领取、独立快照记录（本轮无文件改动）、验证命令 `echo smoke-verified` 退出码 0、SSE 完整事件流、R2 产物上传/下载、会话列表 `latestTask` 与删除接口；冒烟会话已清理。部署前数据库与文件备份位于 `/opt/pocketbase/backups/rikka-agent/20261218T163325Z-remote-agent-v2`。
