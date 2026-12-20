package me.rerere.rikkahub.ui.components.message.tools

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.ui.ServerToolStatus
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerToolFormatterTest {

    @Test
    fun `formats codex commandExecution with bash command and exit code`() {
        val tool = UIMessagePart.ServerTool(
            toolCallId = "call-1",
            toolName = "commandExecution",
            input = buildJsonObject {
                put("command", "./gradlew test")
                put("cwd", "/workspace/app")
            },
            output = buildJsonObject {
                put("exitCode", 0)
                put("durationMs", 1250)
                put("aggregatedOutput", "BUILD SUCCESSFUL")
            },
            status = ServerToolStatus.COMPLETED,
            metadata = buildJsonObject {
                put("providerType", "commandExecution")
            },
        )

        val formatted = formatServerTool(tool)
        assertEquals(ServerToolCategory.COMMAND_EXECUTION, formatted.category)
        assertFalse(formatted.isError)
        assertEquals("退出码 0 · 1250 ms", formatted.statusText)
        assertEquals("1.3s", formatted.stepDurationText)
        assertTrue(formatted.inputSections.any { it is ToolDetailSection.Code && it.language == "bash" && it.code == "./gradlew test" })
        assertTrue(formatted.outputSections.any { it is ToolDetailSection.Code && it.language == "bash" && it.code == "BUILD SUCCESSFUL" })
    }

    @Test
    fun `detects codex commandActions read and claude bash cat ts file as typescript`() {
        val codexRead = UIMessagePart.ServerTool(
            toolCallId = "call-codex-read",
            toolName = "commandExecution",
            input = buildJsonObject {
                put("command", "nl -ba src/index.ts")
                put("commandActions", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "read")
                        put("path", "src/index.ts")
                    })
                })
            },
            output = buildJsonObject {
                put("exitCode", 0)
                put("aggregatedOutput", "1\tconst x: number = 1;")
            },
            status = ServerToolStatus.COMPLETED,
        )

        val formattedCodex = formatServerTool(codexRead)
        assertEquals(ServerToolCategory.FILE_READ, formattedCodex.category)
        assertEquals("读取 index.ts", formattedCodex.title)
        assertNull(formattedCodex.stepDurationText)
        val codexOut = formattedCodex.outputSections.filterIsInstance<ToolDetailSection.Code>().single()
        assertEquals("typescript", codexOut.language)

        val claudeBashRead = UIMessagePart.ServerTool(
            toolCallId = "call-claude-read",
            toolName = "Bash",
            input = buildJsonObject {
                put("command", "cat -n src/app.ts | head -n 20")
            },
            output = buildJsonObject {
                put("exitCode", 0)
                put("duration_ms", 420)
                put("stdout", "     1\texport function hello(): string { return 'hi'; }")
            },
            status = ServerToolStatus.COMPLETED,
        )

        val formattedClaude = formatServerTool(claudeBashRead)
        assertEquals(ServerToolCategory.FILE_READ, formattedClaude.category)
        assertEquals("读取 app.ts", formattedClaude.title)
        assertEquals("420ms", formattedClaude.stepDurationText)
        val claudeOut = formattedClaude.outputSections.filterIsInstance<ToolDetailSection.Code>().single()
        assertEquals("typescript", claudeOut.language)
    }

    @Test
    fun `formats mcp calls, file add, file delete, antigravity replace, and builtin tools`() {
        val claudeMcp = UIMessagePart.ServerTool(
            toolCallId = "mcp-1",
            toolName = "mcp__github__get_issue",
            input = buildJsonObject {
                put("owner", "ActiveInsighter")
                put("repo", "rikkahub-antigravity")
                put("issue_number", 15)
            },
            output = buildJsonObject {
                put("content", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "text")
                        put("text", "{\"title\":\"Bug report\"}")
                    })
                })
            },
            status = ServerToolStatus.COMPLETED,
        )
        val formattedMcp = formatServerTool(claudeMcp)
        assertEquals(ServerToolCategory.MCP_CALL, formattedMcp.category)
        assertEquals("MCP: github / get_issue", formattedMcp.title)
        val mcpOut = formattedMcp.outputSections.filterIsInstance<ToolDetailSection.Code>().single()
        assertEquals("json", mcpOut.language)

        val codexDelete = UIMessagePart.ServerTool(
            toolCallId = "del-1",
            toolName = "fileChange",
            input = buildJsonObject {
                put("changes", buildJsonArray {
                    add(buildJsonObject {
                        put("path", "src/old.ts")
                        put("kind", "delete")
                    })
                })
            },
            output = buildJsonObject {
                put("status", "completed")
            },
            status = ServerToolStatus.COMPLETED,
        )
        val formattedDelete = formatServerTool(codexDelete)
        assertEquals(ServerToolCategory.FILE_DELETE, formattedDelete.category)
        assertEquals("删除 old.ts", formattedDelete.title)

        val codexAdd = UIMessagePart.ServerTool(
            toolCallId = "add-1",
            toolName = "fileChange",
            input = buildJsonObject {
                put("changes", buildJsonArray {
                    add(buildJsonObject {
                        put("path", "src/new.ts")
                        put("kind", "add")
                    })
                })
            },
            status = ServerToolStatus.COMPLETED,
        )
        val formattedAdd = formatServerTool(codexAdd)
        assertEquals(ServerToolCategory.FILE_ADD, formattedAdd.category)
        assertEquals("新建 new.ts", formattedAdd.title)

        val antigravityReplace = UIMessagePart.ServerTool(
            toolCallId = "ag-edit-1",
            toolName = "replace_file_content",
            input = buildJsonObject {
                put("TargetFile", "src/Main.kt")
                put("TargetContent", "val a = 1")
                put("ReplacementContent", "val a = 2")
            },
            status = ServerToolStatus.COMPLETED,
        )
        val formattedReplace = formatServerTool(antigravityReplace)
        assertEquals(ServerToolCategory.FILE_EDIT, formattedReplace.category)
        assertEquals("编辑 Main.kt", formattedReplace.title)
        assertTrue(formattedReplace.inputSections.any { it is ToolDetailSection.Diff && it.diff.contains("+val a = 2") })

        val todoTool = UIMessagePart.ServerTool(
            toolCallId = "todo-1",
            toolName = "TodoWrite",
            input = buildJsonObject {
                put("todos", buildJsonArray { add(JsonPrimitive("step 1")) })
            },
            status = ServerToolStatus.COMPLETED,
        )
        val formattedTodo = formatServerTool(todoTool)
        assertEquals(ServerToolCategory.BUILTIN_TOOL, formattedTodo.category)
        assertEquals("更新任务计划", formattedTodo.title)
    }

    @Test
    fun `formats antigravity code_execution with java and kotlin detection`() {
        val kotlinTool = UIMessagePart.ServerTool(
            toolCallId = "exec-kt",
            toolName = "code_execution",
            input = buildJsonObject {
                put("code", "data class User(val name: String)\nfun main() {\n    println(User(\"Alice\"))\n}")
            },
            output = buildJsonObject {
                put("outcome", "OUTCOME_OK")
                put("output", "User(name=Alice)")
            },
            status = ServerToolStatus.COMPLETED,
        )

        val formattedKt = formatServerTool(kotlinTool)
        assertEquals(ServerToolCategory.CODE_EXECUTION, formattedKt.category)
        assertEquals("成功", formattedKt.statusText)
        val ktCode = formattedKt.inputSections.filterIsInstance<ToolDetailSection.Code>().single()
        assertEquals("kotlin", ktCode.language)

        val javaTool = UIMessagePart.ServerTool(
            toolCallId = "exec-java",
            toolName = "code_execution",
            input = buildJsonObject {
                put("code", "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hi\");\n    }\n}")
            },
            output = buildJsonObject {
                put("outcome", "OUTCOME_FAILED")
                put("stderr", "Compilation error")
            },
            status = ServerToolStatus.FAILED,
        )

        val formattedJava = formatServerTool(javaTool)
        assertTrue(formattedJava.isError)
        val javaCode = formattedJava.inputSections.filterIsInstance<ToolDetailSection.Code>().single()
        assertEquals("java", javaCode.language)
        assertTrue(formattedJava.outputSections.any { it is ToolDetailSection.Text && it.isError && it.text == "Compilation error" })
    }

    @Test
    fun `formats antigravity read_file and edit_file with kotlin and java extensions`() {
        val readKt = UIMessagePart.ServerTool(
            toolCallId = "read-1",
            toolName = "read_file",
            input = buildJsonObject {
                put("file_path", "app/src/MainActivity.kt")
                put("start_line", 1)
                put("end_line", 20)
            },
            output = JsonPrimitive("{\"content\":\"class MainActivity\"}"),
            status = ServerToolStatus.COMPLETED,
        )

        val formattedRead = formatServerTool(readKt)
        assertEquals(ServerToolCategory.FILE_READ, formattedRead.category)
        assertEquals("读取 MainActivity.kt", formattedRead.title)
        val codeSection = formattedRead.outputSections.filterIsInstance<ToolDetailSection.Code>().single()
        assertEquals("kotlin", codeSection.language)
        assertEquals("class MainActivity", codeSection.code)

        val editJava = UIMessagePart.ServerTool(
            toolCallId = "edit-1",
            toolName = "edit_file",
            input = buildJsonObject {
                put("path", "src/Helper.java")
                put("old_str", "int x = 1;")
                put("new_str", "int x = 2;")
            },
            output = buildJsonObject {
                put("message", "Updated successfully")
            },
            status = ServerToolStatus.COMPLETED,
        )

        val formattedEdit = formatServerTool(editJava)
        assertEquals(ServerToolCategory.FILE_EDIT, formattedEdit.category)
        assertEquals("编辑 Helper.java", formattedEdit.title)
        assertTrue(formattedEdit.inputSections.any { it is ToolDetailSection.Diff && it.diff.contains("-int x = 1;") && it.diff.contains("+int x = 2;") })
    }

    @Test
    fun `formats google_search without showing raw json`() {
        val search = UIMessagePart.ServerTool(
            toolCallId = "gs-1",
            toolName = "google_search",
            input = buildJsonObject {
                put("queries", buildJsonArray { add(JsonPrimitive("kotlin coroutines")) })
            },
            output = buildJsonArray {
                add(buildJsonObject {
                    put("title", "Kotlin Coroutines Guide")
                    put("url", "https://kotlinlang.org/docs/coroutines-guide.html")
                })
            },
            status = ServerToolStatus.COMPLETED,
        )

        val formatted = formatServerTool(search)
        assertEquals(ServerToolCategory.WEB_SEARCH, formatted.category)
        assertTrue(formatted.inputSections.any { it is ToolDetailSection.Chips && it.items == listOf("kotlin coroutines") })
        val textOut = formatted.outputSections.filterIsInstance<ToolDetailSection.Text>().single()
        assertTrue(textOut.text.contains("Kotlin Coroutines Guide"))
    }

    @Test
    fun `unwraps bash -lc wrapper for codex commandExecution summary and read detection`() {
        val wrappedRead = UIMessagePart.ServerTool(
            toolCallId = "call-wrapped-read",
            toolName = "commandExecution",
            input = buildJsonObject {
                put("command", "/bin/bash -lc 'cat src/counter.py'")
            },
            output = buildJsonObject {
                put("exitCode", 0)
                put("aggregatedOutput", "def count():\n    return 1\n")
            },
            status = ServerToolStatus.COMPLETED,
        )

        val formatted = formatServerTool(wrappedRead)
        assertEquals(ServerToolCategory.FILE_READ, formatted.category)
        assertEquals("读取 counter.py", formatted.title)
        assertEquals("cat src/counter.py", formatted.subtitle)
    }

    @Test
    fun nestedFilesAndEncodedCommandsBecomeSeparateBlocks() {
        val tool = UIMessagePart.ServerTool(
            toolCallId = "nested",
            toolName = "batch",
            input = buildJsonObject {
                put("files", buildJsonArray {
                    add(buildJsonObject {
                        put("path", "a.kt")
                        put("content", "val a = 1")
                    })
                    add(buildJsonObject {
                        put("language", "py")
                        put("script", "x = 1\nprint(x)")
                    })
                })
                put("arguments", """{"cmd":"echo ok","sql":"SELECT 1"}""")
            },
            status = ServerToolStatus.COMPLETED,
        )
        val code = formatServerTool(tool).inputSections.filterIsInstance<ToolDetailSection.Code>()
        assertEquals(listOf("kotlin", "python", "bash", "sql"), code.map { it.language })
        assertEquals("x = 1\nprint(x)", code[1].code)
        assertEquals("echo ok", code[2].code)
    }

    @Test
    fun commandOutputDecodesJsonOrKeepsRawText() {
        val tool = UIMessagePart.ServerTool(
            toolCallId = "shell",
            toolName = "bash",
            input = buildJsonObject { put("command", "echo ok") },
            output = buildJsonObject { put("stdout", """{"files":[{"filename":"a.ts","content":"const x = 1"}]}""") },
            status = ServerToolStatus.COMPLETED,
        )
        val code = formatServerTool(tool).outputSections.filterIsInstance<ToolDetailSection.Code>().single()
        assertEquals("typescript", code.language)
        assertEquals("const x = 1", code.code)
        val malformed = tool.copy(output = JsonPrimitive("{broken}"))
        assertEquals("{broken}", formatServerTool(malformed).outputSections.filterIsInstance<ToolDetailSection.Code>().single().code)
    }

    @Test
    fun `splits mixed prose and multiple fenced code or diff blocks cleanly`() {
        val outputText = """
            已完成分析，结果如下：

            ```json title="report.json"
            {"passed": 3, "total": 3}
            ```

            需要修改的差异：

            ```diff title="src/App.kt"
            --- a/src/App.kt
            +++ b/src/App.kt
            @@ -1,2 +1,2 @@
            -val old = 1
            +val next = 2
            ```

            附带未标注语言的代码块：

            ```
            # check status
            def check(ok: bool) -> int:
                return 0 if ok else 1
            ```
        """.trimIndent()

        val sections = splitSmartTextSections(outputText, label = "输出")
        val texts = sections.filterIsInstance<ToolDetailSection.Text>()
        val codes = sections.filterIsInstance<ToolDetailSection.Code>()
        val diffs = sections.filterIsInstance<ToolDetailSection.Diff>()

        assertEquals(3, texts.size)
        assertEquals(2, codes.size)
        assertEquals("json", codes[0].language)
        assertEquals("report.json", codes[0].label)
        assertEquals("python", codes[1].language)
        assertEquals(1, diffs.size)
        assertEquals("src/App.kt", diffs[0].path)
        assertEquals(DiffStats(added = 1, removed = 1), parseDiffStats(diffs[0].diff))
    }

    @Test
    fun `detects languages accurately with leading comments and across ecosystems`() {
        assertEquals(
            "python",
            inferCodeLanguage(code = "# Verify metrics\nimport json\ndef run(x: int) -> int:\n    return x + 1"),
        )
        assertEquals(
            "sql",
            inferCodeLanguage(code = "-- Query active jobs\nWITH active AS (SELECT id FROM jobs)\nSELECT * FROM active;"),
        )
        assertEquals(
            "typescript",
            inferCodeLanguage(code = "// Health check\nexport interface Status { ok: boolean }\nexport const check = (): boolean => true;"),
        )
        assertEquals(
            "yaml",
            inferCodeLanguage(code = "name: CI\non:\n  push:\n    branches: [main]\njobs:\n  build:\n    runs-on: ubuntu-latest"),
        )
        assertEquals(
            "rust",
            inferCodeLanguage(code = "use std::fmt;\npub struct Point { x: i32 }\nfn main() {\n    let mut n = 1;\n    println!(\"{n}\");\n}"),
        )
        assertEquals(
            "go",
            inferCodeLanguage(code = "package main\nimport \"fmt\"\nfunc main() {\n    fmt.Println(\"ok\")\n}"),
        )
        assertEquals(
            "dockerfile",
            inferCodeLanguage(code = "FROM node:22-alpine\nWORKDIR /app\nCOPY . .\nRUN pnpm install\nCMD [\"node\", \"index.js\"]"),
        )
        assertEquals(
            "svg",
            inferCodeLanguage(code = "<svg viewBox=\"0 0 24 24\"><circle cx=\"12\" cy=\"12\" r=\"8\"/></svg>"),
        )
        assertEquals("kotlin", inferCodeLanguage(path = "app/build.gradle.kts"))
        assertEquals("ini", inferCodeLanguage(path = ".env.production"))
    }

    @Test
    fun `demo fixtures parse into structured tools, diffs, and smart code blocks`() {
        val demos = me.rerere.rikkahub.data.agent.AgentDemoFixtures.demoConversations()
        assertEquals(2, demos.size)
        val primary = demos.first()
        val tools = primary.currentMessages
            .flatMap { it.parts }
            .filterIsInstance<UIMessagePart.ServerTool>()
        assertTrue(tools.size >= 4)

        val formattedTools = tools.map(::formatServerTool)
        assertTrue(formattedTools.any { it.category == ServerToolCategory.FILE_READ && it.outputSections.any { s -> s is ToolDetailSection.Code && s.language == "kotlin" } })
        assertTrue(formattedTools.any { it.category == ServerToolCategory.FILE_EDIT && it.inputSections.any { s -> s is ToolDetailSection.Diff } })
        assertTrue(formattedTools.any { it.category == ServerToolCategory.CODE_EXECUTION && it.outputSections.filterIsInstance<ToolDetailSection.Code>().map { c -> c.language }.containsAll(listOf("json", "sql")) })
        assertTrue(formattedTools.any { it.isError })
    }
}
