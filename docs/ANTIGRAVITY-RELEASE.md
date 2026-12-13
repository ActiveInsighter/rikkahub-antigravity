基于官方 RikkaHub **3.3.4** 的 Antigravity Interactions API Debug 版。

### 本次更新

- 在 AnyWorkflow 运行详情右上角点下载图标，可将完整对话或仅 AI 回复导出为 Markdown ZIP。可以关闭面板，稍后回来查看进度、历史记录和文件到期时间。
- 在工作流编辑器底部选择立即执行、指定日期时间、延时或每天执行。延时支持分钟、小时和天。草稿会保留预约时间，切回立即执行可取消预约。
- 修复每天重复计划缺少首次执行时间的问题。

### Updates

- Export the full conversation or just AI replies from AnyWorkflow run details. Return to the download panel to check progress and save the Markdown ZIP.
- Schedule a run for a specific date and time, after a delay, or daily. Drafts retain the scheduled time. Daily runs now include the first execution time.

### Agent

- 在 Agent 页右上角打开「更多选项 → ACP 远程开发」。使用已连接的 AnyWorkflow 账号选择授权项目与 Agent，提交后台任务、查看实时输出和审批工具调用。
- ACP 入口支持 Claude Code、Codex、Antigravity、OpenCode 和 Command Code。模型和思考程度取决于所选 Agent 的会话配置。

- Claude Code 和 Claude Code GPT 分组改用云端 Claude Code Agent，支持会话续接、实时输出、图片和 Markdown 附件。
- 在 Agent 输入栏可调整思考深度。两个分组使用已连接的 PocketBase 账号。

### Agent features

- Open **Agent → More options → ACP remote development** with your connected AnyWorkflow account. Select an authorized project and Agent, submit background tasks, stream results, and approve tool calls.

- Run both Claude Code model groups through the cloud Claude Code Agent, with session continuity, streaming, images and Markdown attachments.
- Set reasoning effort in the Agent composer. Both groups use the connected PocketBase account.

- Android 8.0 及以上；普通手机优先下载 **arm64-v8a-debug.apk**，不确定架构时下载 **universal-debug.apk**。
- 独立包名 `me.rerere.rikkahub.debug`，可与官方正式版并存；**Build 6 起**显式使用固定签名，并核对 APK 证书。Build 3/4 的临时签名不同，升级前请导出数据，再卸载旧修改版、安装新版并导入；从 Build 6 升级后续构建可直接覆盖。
- 提供商选 Google Gemini，Base URL 为 `https://generativelanguage.googleapis.com/v1beta`，开启 **Interactions API**，关闭 Vertex AI。
- 手动添加模型 ID：`antigravity-preview-09-2026`。清空旧的自定义 `model`、`agent`、`generation_config`；在 APK 中填写自己的 AI Studio API Key。
- 先新建聊天，发送「你好」。温度、top-p、普通输出 token 上限不适用于 Agent，本补丁不发送这些参数。
- 普通聊天直连 Antigravity 时可在同一对话续用 Google 沙盒。文件转换智能体由云端执行器按上文消息续接沙盒。
- 支持通过私人提供商二维码配置 GitHub HTTPS Git/REST 出站认证；公开 APK 不含任何个人 GitHub Token。新版隐藏请求日志中的远程环境/MCP 认证信息。
- Agent 页面使用 PocketBase Realtime 同步所有活跃会话。切换会话时，其他任务继续更新 Room，重连后会补齐遗漏分段。
- Agent 新增本地输入草稿、侧边栏运行和未读状态，以及完成与失败通知。成功回复会显示最终保存的全文，历史消息也会按自身状态显示。
- Agent 支持手动添加 Gemini 模型。普通 Gemini 可设置思考程度，Antigravity 使用托管推理。
- Agent 侧栏的「工作流」可定时执行提示词。每个任务可设置模型、系统提示词、Cron 和时区，也可暂停或立即执行。
- Antigravity 的新对话由 Gemini 3.5 Flash-Lite 生成标题。点击运行耗时或消息末尾的执行详情，可查看执行总结及派发、首响和步骤时间线。
- 文档阅读器复用 Chat 的三点菜单，修复「设置」「站点设置」「UI 设置」的跳转崩溃。
- Agent 遇到 HTTP 400 后发送下一条消息时，原轮次已同步的工具步骤、推理和错误仍会显示。
- 首页的「下载与更新」支持签名构建列表、增量更新和完整 APK 下载。更新源启用前可通过本页下载完整 APK。
- Actions 运行请求及同步回归测试，构建 APK 并验证签名。
- Debug 版关闭 Firebase Analytics 和 Crashlytics 数据收集，使用本地占位配置，无需 Firebase 密钥。

源代码及详细说明见仓库的 [ANTIGRAVITY.md](https://github.com/ActiveInsighter/rikkahub-antigravity/blob/main/ANTIGRAVITY.md)。
