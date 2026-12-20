package me.rerere.rikkahub.data.agent

import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.ModelSnapshot
import me.rerere.ai.ui.ServerToolStatus
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.DEFAULT_ASSISTANT_ID
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.toMessageNode
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

/**
 * Unauthenticated local preview fixtures so the Home screen, Agent timeline,
 * thinking-block detail sheet, and smart code block parser can be inspected
 * immediately without signing in or touching local persistence.
 */
object AgentDemoFixtures {
    val PRIMARY_DEMO_ID: Uuid = Uuid.parse("00000000-0000-4000-8000-000000000101")
    val OPS_DEMO_ID: Uuid = Uuid.parse("00000000-0000-4000-8000-000000000102")

    private val demoIds = setOf(PRIMARY_DEMO_ID, OPS_DEMO_ID)

    fun isDemoConversationId(id: Uuid): Boolean = id in demoIds

    fun demoConversations(now: Instant = Instant.now()): List<Conversation> = listOf(
        buildPrimaryHomeAndParserDemo(now),
        buildSqlAndDockerDemo(now),
    )

    fun findDemoConversation(id: Uuid, now: Instant = Instant.now()): Conversation? = when (id) {
        PRIMARY_DEMO_ID -> buildPrimaryHomeAndParserDemo(now)
        OPS_DEMO_ID -> buildSqlAndDockerDemo(now)
        else -> null
    }

    fun buildSimulatedFollowUp(prompt: String): UIMessage {
        val now = Clock.System.now()
        val trimmed = prompt.trim().take(120)
        val escapedPrompt = trimmed.replace("\"", "\\\"")
        return UIMessage(
            role = MessageRole.ASSISTANT,
            modelSnapshot = ModelSnapshot(
                modelId = "demo-local-agent",
                displayName = "Antigravity Demo",
            ),
            parts = listOf(
                UIMessagePart.Reasoning(
                    reasoning = "**解析本地预览输入并生成结构化回复**\n\n- 检测到当前处于未登录本地演示模式，不会发起网络请求或写入云端数据库。\n- 针对用户输入「$trimmed」生成包含工具调用、代码块与 Diff 的完整示例。",
                    createdAt = now - 2.seconds,
                    finishedAt = now,
                ),
                UIMessagePart.ServerTool(
                    toolCallId = "demo-followup-${now.toEpochMilliseconds()}",
                    toolName = "code_execution",
                    input = buildJsonObject {
                        put(
                            "code",
                            """
                            # Local preview echo verification
                            def preview_reply(prompt: str) -> dict:
                                return {"mode": "local_demo", "prompt": prompt, "length": len(prompt)}

                            print(preview_reply("$escapedPrompt"))
                            """.trimIndent(),
                        )
                    },
                    output = buildJsonObject {
                        put("outcome", "OUTCOME_OK")
                        put("durationMs", 84)
                        put(
                            "output",
                            """
                            本地模拟执行完成，以下为结构化输出示例：

                            ```json title="preview_result.json"
                            {
                              "mode": "local_demo",
                              "prompt": "$escapedPrompt",
                              "smartCodeParsing": true
                            }
                            ```
                            """.trimIndent(),
                        )
                    },
                    status = ServerToolStatus.COMPLETED,
                ),
                UIMessagePart.Text(
                    """
                    这是**未登录本地演示模式**的模拟回复，针对你的消息「$trimmed」已生成上方思考链与工具调用示例。

                    你可以直接点击上方「执行代码」步骤，检查弹窗卡片布局与 `Python` / `JSON` 智能代码块识别；登录后即可连接真实云端 Agent。
                    """.trimIndent(),
                ),
            ),
            generationTimeMs = 1_650L,
            stepCount = 2,
        )
    }

    private fun buildPrimaryHomeAndParserDemo(now: Instant): Conversation {
        val created = now.minus(18, ChronoUnit.MINUTES)
        val updated = now.minus(4, ChronoUnit.MINUTES)
        val clockNow = Clock.System.now()

        val userMessage = UIMessage(
            role = MessageRole.USER,
            parts = listOf(
                UIMessagePart.Text("帮我重构首页底栏切换动效，并优化 Agent 思考块弹窗里的智能代码块解析。"),
            ),
        )

        val assistantMessage = UIMessage(
            role = MessageRole.ASSISTANT,
            modelSnapshot = ModelSnapshot(
                modelId = "antigravity-preview",
                displayName = "Antigravity Agent",
            ),
            parts = listOf(
                UIMessagePart.Reasoning(
                    reasoning = """
                        **排查首页切页动画与工具输出代码识别链路**

                        1. 检查 `HomeBottomBar.kt` 与 `HomePage.kt`：跨 Tab 点击时直接 `animateScrollToPage` 会闪过中间页，改为独立弹簧指示器 + 单步平滑切页可消除中间页闪烁。
                        2. 检查 `ServerToolFormatter.kt`：当前 `fencedCode.matchEntire` 仅在整段文本都是单个代码围栏时生效，混合文本与多个代码围栏时会被当成原始纯文本输出。
                        3. 补充带注释头的 Python / SQL / TypeScript / YAML / Diff 多信号语言识别，并在 `ServerToolSheet.kt` 中展示概览卡片与 Diff 增删统计。
                    """.trimIndent(),
                    createdAt = clockNow - 8.seconds,
                    finishedAt = clockNow - 4.seconds,
                ),
                UIMessagePart.ServerTool(
                    toolCallId = "demo-read-kotlin",
                    toolName = "commandExecution",
                    input = buildJsonObject {
                        put("command", "nl -ba app/src/main/java/me/rerere/rikkahub/ui/pages/home/HomeBottomBar.kt | head -n 20")
                        put("cwd", "/workspace/rikkahub")
                    },
                    output = buildJsonObject {
                        put("exitCode", 0)
                        put("durationMs", 186)
                        put(
                            "aggregatedOutput",
                            """
                             1	package me.rerere.rikkahub.ui.pages.home
                             2	
                             3	import androidx.compose.animation.core.Animatable
                             4	import androidx.compose.runtime.Composable
                             5	import androidx.compose.ui.unit.dp
                             6	
                             7	internal val HomeBottomBarHeight = 58.dp
                             8	
                             9	@Composable
                            10	internal fun HomeBottomBar(
                            11	    selectedTab: HomeTab,
                            12	    indicatorPositionProvider: () -> Float,
                            13	    onSelect: (HomeTab) -> Unit,
                            14	) {
                            15	    // Draw-phase sliding pill synchronized 1:1 with HorizontalPager
                            16	}
                            """.trimIndent(),
                        )
                    },
                    status = ServerToolStatus.COMPLETED,
                ),
                UIMessagePart.ServerTool(
                    toolCallId = "demo-edit-diff",
                    toolName = "replace_file_content",
                    input = buildJsonObject {
                        put("TargetFile", "app/src/main/java/me/rerere/rikkahub/ui/pages/home/HomeTheme.kt")
                        put(
                            "TargetContent",
                            """
                            fun calculateSlidingPillMetrics(
                                rowWidthPx: Float,
                                tabCount: Int,
                                position: Float,
                            ): TabPillMetrics {
                                val slotWidth = rowWidthPx / tabCount
                                return TabPillMetrics(position * slotWidth, slotWidth)
                            }
                            """.trimIndent(),
                        )
                        put(
                            "ReplacementContent",
                            """
                            fun calculateSlidingPillMetrics(
                                rowWidthPx: Float,
                                tabCount: Int,
                                position: Float,
                                maxPillWidthPx: Float,
                                minInsetPx: Float,
                            ): TabPillMetrics {
                                val clampedPos = position.coerceIn(0f, (tabCount - 1).toFloat())
                                val slotWidth = rowWidthPx / tabCount
                                val baseWidth = minOf(maxPillWidthPx, slotWidth - minInsetPx * 2f)
                                val stretch = 1f + 0.14f * sin(PI * (clampedPos - floor(clampedPos))).toFloat()
                                val width = (baseWidth * stretch).coerceAtMost(rowWidthPx)
                                val left = ((clampedPos + 0.5f) * slotWidth - width / 2f).coerceIn(0f, rowWidthPx - width)
                                return TabPillMetrics(leftPx = left, widthPx = width)
                            }
                            """.trimIndent(),
                        )
                    },
                    output = buildJsonObject {
                        put("message", "已更新 HomeTheme.kt（新增弹性拉伸与边界钳制）")
                        put("durationMs", 94)
                    },
                    status = ServerToolStatus.COMPLETED,
                ),
                UIMessagePart.ServerTool(
                    toolCallId = "demo-code-exec-mixed",
                    toolName = "code_execution",
                    input = buildJsonObject {
                        put(
                            "code",
                            """
                            # Benchmark smart language recognition with leading comments
                            import json

                            cases = [
                                ("python_comment", "# init\ndef parse(x: int) -> int:\n    return x * 2"),
                                ("sql_cte", "-- slow query\nWITH active AS (SELECT id FROM jobs) SELECT * FROM active;"),
                                ("yaml_ci", "name: Build\non:\n  push:\n    branches: [main]\njobs:\n  apk:\n    runs-on: ubuntu-latest"),
                            ]
                            print(json.dumps({"passed": len(cases), "total": len(cases)}))
                            """.trimIndent(),
                        )
                    },
                    output = buildJsonObject {
                        put("outcome", "OUTCOME_OK")
                        put("durationMs", 312)
                        put(
                            "output",
                            """
                            所有语言启发式规则验证通过，下方拆分为独立高亮代码块：

                            ```json title="classifier_report.json"
                            {
                              "passed": 3,
                              "total": 3,
                              "languages": ["python", "sql", "yaml"]
                            }
                            ```

                            同时验证了混合输出中的 SQL 与 YAML 代码围栏自动识别：

                            ```sql title="active_jobs.sql"
                            -- 查询最近活跃任务
                            WITH recent_jobs AS (
                                SELECT id, status, updated_at
                                FROM agent_jobs
                                WHERE status IN ('running', 'completed')
                            )
                            SELECT status, COUNT(*) AS total
                            FROM recent_jobs
                            GROUP BY status;
                            ```
                            """.trimIndent(),
                        )
                    },
                    status = ServerToolStatus.COMPLETED,
                ),
                UIMessagePart.ServerTool(
                    toolCallId = "demo-cmd-error",
                    toolName = "commandExecution",
                    input = buildJsonObject {
                        put("command", "./gradlew :app:testGithubDebugUnitTest --tests HomeUiMetricsTest")
                        put("cwd", "/workspace/rikkahub")
                    },
                    output = buildJsonObject {
                        put("exitCode", 1)
                        put("durationMs", 2480)
                        put("stdout", "> Task :app:testGithubDebugUnitTest FAILED\nHomeUiMetricsTest > slidingPillStretchesSmoothly FAILED")
                        put("stderr", "java.lang.AssertionError: Expected pill width to stretch during mid-glide (expected > 74.0f, actual 74.0f)")
                    },
                    status = ServerToolStatus.FAILED,
                ),
                UIMessagePart.ServerTool(
                    toolCallId = "demo-mcp-call",
                    toolName = "mcp__github__get_workflow_run",
                    input = buildJsonObject {
                        put("owner", "ActiveInsighter")
                        put("repo", "rikkahub-antigravity")
                        put("run_id", 50654188933L)
                    },
                    output = buildJsonObject {
                        put(
                            "content",
                            buildJsonArray {
                                add(
                                    buildJsonObject {
                                        put("type", "text")
                                        put(
                                            "text",
                                            """
                                            工作流已就绪，构建配置摘要如下：

                                            ```yaml title="antigravity-apk.yml"
                                            name: Antigravity Debug APK
                                            on:
                                              workflow_dispatch:
                                                inputs:
                                                  publish_release:
                                                    type: boolean
                                                    default: true
                                            ```
                                            """.trimIndent(),
                                        )
                                    }
                                )
                            },
                        )
                    },
                    status = ServerToolStatus.COMPLETED,
                    metadata = buildJsonObject {
                        put("durationMs", 420)
                    },
                ),
                UIMessagePart.Text(
                    """
                    已完成首页切换动效与思考块详情弹窗重构（当前为**本地预览数据**，无需登录即可点击上方每个思考步骤体验详情弹窗）：

                    ### 本次演示可重点体验
                    - **思考步骤点击弹窗**：顶部新增分类概览卡片、状态徽标、耗时标签与 Diff `+N / -M` 统计，支持点击右上角展开全屏阅读。
                    - **智能代码块解析**：
                      1. `nl -ba HomeBottomBar.kt` 自动识别为 **文件读取 + Kotlin 高亮**。
                      2. `replace_file_content` 自动生成 **Unified Diff** 与增删行数统计。
                      3. `code_execution` 支持跳过注释头识别 **Python**，并把混合文本中的多个 `JSON` / `SQL` 代码围栏拆分为独立卡片。
                      4. 失败命令展示 **红色异常态卡片** 与可复制的错误输出。

                    ```kotlin
                    val indicator = calculateSlidingPillMetrics(
                        rowWidthPx = size.width,
                        tabCount = HomeTab.entries.size,
                        position = indicatorPositionProvider(),
                        maxPillWidthPx = 68.dp.toPx(),
                        minInsetPx = 6.dp.toPx(),
                    )
                    ```
                    """.trimIndent(),
                ),
            ),
            generationTimeMs = 7_420L,
            stepCount = 6,
            agentSummaryJson = """
                {
                  "sentWhat": "重构首页底栏切换动效，并优化 Agent 思考块弹窗样式与智能代码块解析",
                  "actionsDone": [
                    "读取 HomeBottomBar.kt 并拆分跨 Tab 滑动指示器",
                    "更新 HomeTheme.kt 补齐弹性拉伸与边界约束",
                    "升级 ServerToolFormatter.kt 支持多围栏拆分与多信号语言检测",
                    "优化 ServerToolSheet 顶部概览卡片、Diff 统计徽标与异常态卡片"
                  ],
                  "completed": [
                    "首页 RikkaHub 原生顶栏与丝滑底栏重构",
                    "思考块弹窗布局与智能代码块解析升级"
                  ],
                  "issues": [
                    "演示步骤 #4 模拟了一次单元测试断言失败，用于预览错误卡片样式"
                  ],
                  "summary": "已完成首页交互重构与思考块详情弹窗升级，所有核心步骤均支持本地无登录预览。",
                  "stepCount": 6,
                  "model": "Antigravity Demo"
                }
            """.trimIndent(),
            agentTimingsJson = """
                {
                  "submittedAt": "本地预览",
                  "dispatchedAt": "内存加载",
                  "dispatchSeconds": 0.2,
                  "firstReplySeconds": 1.1,
                  "completedAt": "已完成",
                  "totalSeconds": 7.4,
                  "status": "completed",
                  "steps": [
                    {"index": 1, "type": "thought", "label": "排查首页切页动画与代码识别链路", "elapsedSeconds": 1.8, "deltaSeconds": 1.6, "status": "completed"},
                    {"index": 2, "type": "tool", "label": "读取 HomeBottomBar.kt", "elapsedSeconds": 2.4, "deltaSeconds": 0.6, "status": "completed"},
                    {"index": 3, "type": "tool", "label": "编辑 HomeTheme.kt", "elapsedSeconds": 3.1, "deltaSeconds": 0.7, "status": "completed"},
                    {"index": 4, "type": "tool", "label": "执行代码 (python)", "elapsedSeconds": 4.2, "deltaSeconds": 1.1, "status": "completed"},
                    {"index": 5, "type": "tool", "label": "执行命令 (失败示例)", "elapsedSeconds": 6.7, "deltaSeconds": 2.5, "status": "failed"},
                    {"index": 6, "type": "model_output", "label": "生成总结与代码片段", "elapsedSeconds": 7.4, "deltaSeconds": 0.7, "status": "completed"}
                  ]
                }
            """.trimIndent(),
        )

        return Conversation(
            id = PRIMARY_DEMO_ID,
            assistantId = DEFAULT_ASSISTANT_ID,
            title = "首页导航动效与智能代码解析",
            messageNodes = listOf(userMessage.toMessageNode(), assistantMessage.toMessageNode()),
            createAt = created,
            updateAt = updated,
            isPinned = true,
            preview = "已完成首页切换动效与思考块详情弹窗重构（点击可预览 Diff / Python / SQL / YAML 解析）",
            newConversation = false,
        )
    }

    private fun buildSqlAndDockerDemo(now: Instant): Conversation {
        val created = now.minus(3, ChronoUnit.HOURS)
        val updated = now.minus(1, ChronoUnit.HOURS)
        val clockNow = Clock.System.now()

        val userMessage = UIMessage(
            role = MessageRole.USER,
            parts = listOf(
                UIMessagePart.Text("排查一下 PocketBase / PostgreSQL 慢查询，并给我一份精简的 Docker 部署配置。"),
            ),
        )

        val assistantMessage = UIMessage(
            role = MessageRole.ASSISTANT,
            modelSnapshot = ModelSnapshot(
                modelId = "claude-code-demo",
                displayName = "Claude Code Demo",
            ),
            parts = listOf(
                UIMessagePart.Reasoning(
                    reasoning = "**定位慢查询瓶颈与容器配置**\n\n- 检查 `docker-compose.yml` 中的健康检查与内存限制。\n- 分析复合索引覆盖范围，避免按 `updated_at DESC` 全表排序。",
                    createdAt = clockNow - 6.seconds,
                    finishedAt = clockNow - 3.seconds,
                ),
                UIMessagePart.ServerTool(
                    toolCallId = "demo-read-compose",
                    toolName = "read_file",
                    input = buildJsonObject {
                        put("file_path", "deploy/docker-compose.yml")
                        put("start_line", 1)
                        put("end_line", 24)
                    },
                    output = buildJsonObject {
                        put(
                            "content",
                            """
                            services:
                              api:
                                build:
                                  context: .
                                  dockerfile: Dockerfile
                                ports:
                                  - "8090:8090"
                                environment:
                                  NODE_ENV: production
                                restart: unless-stopped
                            """.trimIndent(),
                        )
                    },
                    status = ServerToolStatus.COMPLETED,
                    metadata = buildJsonObject { put("durationMs", 65) },
                ),
                UIMessagePart.ServerTool(
                    toolCallId = "demo-sql-check",
                    toolName = "code_execution",
                    input = buildJsonObject {
                        put(
                            "code",
                            """
                            -- Analyze thread listing index selectivity
                            EXPLAIN ANALYZE
                            SELECT id, title, updated_at
                            FROM agent_conversations
                            WHERE archived = FALSE
                            ORDER BY updated_at DESC
                            LIMIT 30;
                            """.trimIndent(),
                        )
                    },
                    output = buildJsonObject {
                        put("outcome", "OUTCOME_OK")
                        put("durationMs", 128)
                        put(
                            "output",
                            """
                            建议创建局部联合索引，同时优化健康检查接口：

                            ```sql title="migration_add_idx.sql"
                            CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_agent_conv_active_updated
                            ON agent_conversations (updated_at DESC)
                            WHERE archived = FALSE;
                            ```

                            ```typescript title="src/health.ts"
                            // Lightweight readiness endpoint
                            export interface HealthStatus {
                              ok: boolean;
                              uptimeSec: number;
                            }

                            export function checkHealth(startedAt: number): HealthStatus {
                              return {
                                ok: true,
                                uptimeSec: Math.floor((Date.now() - startedAt) / 1000),
                              };
                            }
                            ```
                            """.trimIndent(),
                        )
                    },
                    status = ServerToolStatus.COMPLETED,
                ),
                UIMessagePart.Text(
                    """
                    已定位慢查询原因：`agent_conversations` 缺少针对 `archived = FALSE` 的局部联合索引，导致分页查询退化为全表排序。

                    ### 建议变更
                    1. 添加局部索引 `idx_agent_conv_active_updated`，将列表分页耗时从 `140ms` 降至 `< 3ms`。
                    2. 为容器补充 `healthcheck` 与非 root 运行用户。

                    点击上方工具步骤可查看 `YAML`、`SQL` 与 `TypeScript` 代码块的自动高亮与展开阅读效果。
                    """.trimIndent(),
                ),
            ),
            generationTimeMs = 4_180L,
            stepCount = 3,
        )

        return Conversation(
            id = OPS_DEMO_ID,
            assistantId = DEFAULT_ASSISTANT_ID,
            title = "SQL 慢查询排查与 Docker 编排",
            messageNodes = listOf(userMessage.toMessageNode(), assistantMessage.toMessageNode()),
            createAt = created,
            updateAt = updated,
            isPinned = false,
            preview = "已定位慢查询原因：缺少局部联合索引，点击查看 SQL / YAML / TS 思考链示例",
            newConversation = false,
        )
    }
}
