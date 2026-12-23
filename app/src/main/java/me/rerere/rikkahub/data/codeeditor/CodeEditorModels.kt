package me.rerere.rikkahub.data.codeeditor

import kotlinx.serialization.Serializable

const val DEFAULT_ONLINE_COMPILER_API_KEY = "cffa5a5264dfec0810ca0d15506020e1"
const val ONLINE_COMPILER_BASE_URL = "https://api.onlinecompiler.io"

@Serializable
data class CompilerPackage(
    val name: String,
    val version: String = "",
)

@Serializable
data class CompilerInfo(
    val id: String,
    val name: String,
    val packages: List<CompilerPackage> = emptyList(),
)

data class CodeRunRequest(
    val compiler: String,
    val code: String,
    val input: String = "",
    val timeLimit: Int? = null,
    val memoryLimit: Int? = null,
)

data class CodeRunResult(
    val output: String,
    val error: String,
    val status: String,
    val exitCode: Int? = null,
    val signal: String? = null,
    val truncated: Boolean = false,
    val timeSec: String? = null,
    val memoryKb: String? = null,
    val totalSec: String? = null,
    val compilerId: String = "",
    val compilerName: String = "",
    val executedAtMs: Long = System.currentTimeMillis(),
) {
    val isSuccess: Boolean
        get() = status.equals("success", ignoreCase = true) && (exitCode == null || exitCode == 0)

    val formattedTime: String?
        get() {
            val sec = timeSec?.toDoubleOrNull() ?: return null
            return if (sec < 1.0) {
                "${(sec * 1000).toInt()} ms"
            } else {
                String.format(java.util.Locale.US, "%.2f s", sec)
            }
        }

    val formattedMemory: String?
        get() {
            val kb = memoryKb?.toDoubleOrNull() ?: return null
            return if (kb >= 1024.0) {
                String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
            } else {
                "${kb.toInt()} KB"
            }
        }
}

@Serializable
data class CodeEditorSettings(
    val apiKey: String = DEFAULT_ONLINE_COMPILER_API_KEY,
    val selectedCompilerId: String = "python-3.14",
    val fontSizeSp: Float = 13f,
    val wordWrap: Boolean = false,
    val showLineNumbers: Boolean = true,
    val pinLineNumber: Boolean = true,
    val tabSize: Int = 4,
    val timeLimitSec: Int = 15,
    val memoryLimitMb: Int = 512,
)

enum class SyntaxFamily {
    PYTHON,
    C_LIKE,
    JAVA,
    KOTLIN,
    JS_TS,
    GO,
    RUST,
    SQL,
    SHELL,
    RUBY,
    PHP,
    LUA,
    SWIFT,
    DART,
    CSHARP,
    PLAIN,
}

data class LanguagePreset(
    val compilerId: String,
    val displayName: String,
    val shortBadge: String,
    val fileName: String,
    val syntaxFamily: SyntaxFamily,
    val accentHex: Long,
    val starterCode: String,
    val sampleInput: String = "",
)

object CodeLanguageCatalog {
    val popularPresets: List<LanguagePreset> = listOf(
        LanguagePreset(
            compilerId = "python-3.14",
            displayName = "Python 3.14",
            shortBadge = "PY",
            fileName = "main.py",
            syntaxFamily = SyntaxFamily.PYTHON,
            accentHex = 0xFF3B82F6,
            starterCode = """
                # Python 3.14 · OnlineCompiler Cloud Runner
                import math

                def fibonacci(n: int) -> list[int]:
                    seq = [0, 1]
                    for _ in range(2, n):
                        seq.append(seq[-1] + seq[-2])
                    return seq[:n]

                nums = fibonacci(10)
                print("Hello from RikkaHub Code Editor!")
                print(f"Fibonacci(10) = {nums}")
                print(f"Golden ratio approx = {nums[-1] / nums[-2]:.6f} (phi = {(1 + math.sqrt(5)) / 2:.6f})")
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "g++-15-cpp23",
            displayName = "C++23 (g++ 15)",
            shortBadge = "C++",
            fileName = "main.cpp",
            syntaxFamily = SyntaxFamily.C_LIKE,
            accentHex = 0xFF6366F1,
            starterCode = """
                #include <iostream>
                #include <vector>
                #include <numeric>

                int main() {
                    std::vector<int> values = {1, 2, 3, 5, 8, 13, 21};
                    int total = std::accumulate(values.begin(), values.end(), 0);
                    std::cout << "Hello from C++23!\n";
                    std::cout << "Sum of " << values.size() << " numbers = " << total << "\n";
                    return 0;
                }
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "gcc-15",
            displayName = "C (gcc 15)",
            shortBadge = "C",
            fileName = "main.c",
            syntaxFamily = SyntaxFamily.C_LIKE,
            accentHex = 0xFF64748B,
            starterCode = """
                #include <stdio.h>

                int main(void) {
                    const char *name = "RikkaHub";
                    printf("Hello from C17/23 on %s!\n", name);
                    for (int i = 1; i <= 5; i++) {
                        printf("  %d^2 = %d\n", i, i * i);
                    }
                    return 0;
                }
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "openjdk-25",
            displayName = "Java 25",
            shortBadge = "JAVA",
            fileName = "Main.java",
            syntaxFamily = SyntaxFamily.JAVA,
            accentHex = 0xFFEF4444,
            starterCode = """
                import java.util.List;

                public class Main {
                    public static void main(String[] args) {
                        var langs = List.of("Java 25", "Sora Editor", "OnlineCompiler");
                        System.out.println("Hello from Java 25!");
                        langs.forEach(item -> System.out.println("  - " + item));
                    }
                }
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "kotlin-2.4",
            displayName = "Kotlin 2.4",
            shortBadge = "KT",
            fileName = "main.kt",
            syntaxFamily = SyntaxFamily.KOTLIN,
            accentHex = 0xFF8B5CF6,
            starterCode = """
                data class Language(val name: String, val year: Int)

                fun main() {
                    val items = listOf(
                        Language("Kotlin", 2011),
                        Language("Rust", 2010),
                        Language("Go", 2009),
                    )
                    println("Hello from Kotlin 2.4!")
                    items.forEach { println("  ${'$'}{it.name} (${'$'}{it.year})") }
                }
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "nodejs-24",
            displayName = "JavaScript (Node.js 24)",
            shortBadge = "JS",
            fileName = "index.js",
            syntaxFamily = SyntaxFamily.JS_TS,
            accentHex = 0xFFF59E0B,
            starterCode = """
                // Node.js 24
                const items = [2, 4, 6, 8, 10];
                const squares = items.map((n) => n * n);

                console.log("Hello from Node.js", process.version);
                console.log("Squares:", squares.join(", "));
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "typescript-deno",
            displayName = "TypeScript (Deno)",
            shortBadge = "TS",
            fileName = "main.ts",
            syntaxFamily = SyntaxFamily.JS_TS,
            accentHex = 0xFF0EA5E9,
            starterCode = """
                interface Task {
                  title: string;
                  done: boolean;
                }

                const tasks: Task[] = [
                  { title: "Write TypeScript", done: true },
                  { title: "Run in cloud sandbox", done: true },
                ];

                console.log("Hello from TypeScript (Deno)!");
                for (const t of tasks) {
                  console.log(`[${'$'}{t.done ? "x" : " "}] ${'$'}{t.title}`);
                }
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "go-1.26",
            displayName = "Go 1.26",
            shortBadge = "GO",
            fileName = "main.go",
            syntaxFamily = SyntaxFamily.GO,
            accentHex = 0xFF06B6D4,
            starterCode = """
                package main

                import "fmt"

                func main() {
                    fmt.Println("Hello from Go 1.26!")
                    sum := 0
                    for i := 1; i <= 100; i++ {
                        sum += i
                    }
                    fmt.Printf("Sum(1..100) = %d\n", sum)
                }
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "rust-1.93",
            displayName = "Rust 1.93",
            shortBadge = "RS",
            fileName = "main.rs",
            syntaxFamily = SyntaxFamily.RUST,
            accentHex = 0xFFEA580C,
            starterCode = """
                fn main() {
                    let primes: Vec<i32> = (2..30)
                        .filter(|&n| (2..n).all(|d| n % d != 0))
                        .collect();
                    println!("Hello from Rust!");
                    println!("Primes < 30: {:?}", primes);
                }
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "sqlite-3",
            displayName = "SQL (SQLite 3)",
            shortBadge = "SQL",
            fileName = "query.sql",
            syntaxFamily = SyntaxFamily.SQL,
            accentHex = 0xFF10B981,
            starterCode = """
                CREATE TABLE languages (id INTEGER PRIMARY KEY, name TEXT, paradigm TEXT);
                INSERT INTO languages VALUES (1, 'Python', 'Multi-paradigm');
                INSERT INTO languages VALUES (2, 'Rust', 'Systems');
                INSERT INTO languages VALUES (3, 'Kotlin', 'JVM / Multiplatform');

                SELECT id, name, paradigm FROM languages ORDER BY id;
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "bash-5.2",
            displayName = "Bash 5.2",
            shortBadge = "SH",
            fileName = "script.sh",
            syntaxFamily = SyntaxFamily.SHELL,
            accentHex = 0xFF22C55E,
            starterCode = """
                #!/usr/bin/env bash
                echo "Hello from Bash ${'$'}{BASH_VERSION}!"
                for lang in Python Rust Go Kotlin; do
                  echo "  * ${'$'}lang"
                done
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "dotnet-csharp-10",
            displayName = "C# (.NET 10)",
            shortBadge = "C#",
            fileName = "Program.cs",
            syntaxFamily = SyntaxFamily.CSHARP,
            accentHex = 0xFF7C3AED,
            starterCode = """
                using System;
                using System.Linq;

                var nums = Enumerable.Range(1, 10).Select(x => x * x);
                Console.WriteLine("Hello from C# (.NET 10)!");
                Console.WriteLine("Squares: " + string.Join(", ", nums));
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "php-8.5",
            displayName = "PHP 8.5",
            shortBadge = "PHP",
            fileName = "index.php",
            syntaxFamily = SyntaxFamily.PHP,
            accentHex = 0xFF6366F1,
            starterCode = """
                <?php
                echo "Hello from PHP " . PHP_VERSION . "!\n";
                ${'$'}sum = array_sum(range(1, 10));
                echo "Sum(1..10) = ${'$'}sum\n";
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "ruby-4.0",
            displayName = "Ruby 4.0",
            shortBadge = "RB",
            fileName = "main.rb",
            syntaxFamily = SyntaxFamily.RUBY,
            accentHex = 0xFFDC2626,
            starterCode = """
                puts "Hello from Ruby #{RUBY_VERSION}!"
                squares = (1..6).map { |n| n * n }
                puts "Squares: #{squares.join(', ')}"
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "swift-6.4",
            displayName = "Swift 6.4",
            shortBadge = "SW",
            fileName = "main.swift",
            syntaxFamily = SyntaxFamily.SWIFT,
            accentHex = 0xFFF97316,
            starterCode = """
                let numbers = [1, 2, 3, 4, 5]
                let doubled = numbers.map { ${'$'}0 * 2 }
                print("Hello from Swift!")
                print("Doubled:", doubled)
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "dart-3.13",
            displayName = "Dart 3.13",
            shortBadge = "DART",
            fileName = "main.dart",
            syntaxFamily = SyntaxFamily.DART,
            accentHex = 0xFF0284C7,
            starterCode = """
                void main() {
                  final items = [for (var i = 1; i <= 5; i++) i * i];
                  print('Hello from Dart!');
                  print('Squares: ${'$'}items');
                }
            """.trimIndent() + "\n",
        ),
        LanguagePreset(
            compilerId = "lua-5.5",
            displayName = "Lua 5.5",
            shortBadge = "LUA",
            fileName = "main.lua",
            syntaxFamily = SyntaxFamily.LUA,
            accentHex = 0xFF2563EB,
            starterCode = """
                print("Hello from " .. _VERSION .. "!")
                local sum = 0
                for i = 1, 10 do
                    sum = sum + i
                end
                print("Sum(1..10) = " .. sum)
            """.trimIndent() + "\n",
        ),
    )

    private val presetMap: Map<String, LanguagePreset> = popularPresets.associateBy { it.compilerId }

    val fallbackCompilers: List<CompilerInfo> = popularPresets.map {
        CompilerInfo(id = it.compilerId, name = it.displayName)
    }

    fun presetFor(compilerId: String, compilerName: String? = null): LanguagePreset {
        presetMap[compilerId]?.let { return it }
        val lower = compilerId.lowercase()
        val display = compilerName?.takeIf { it.isNotBlank() } ?: compilerId
        return when {
            lower.startsWith("python") -> popularPresets.first { it.compilerId == "python-3.14" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("g++") || lower.contains("cpp") -> popularPresets.first { it.compilerId == "g++-15-cpp23" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("gcc") || lower.startsWith("clang") -> popularPresets.first { it.compilerId == "gcc-15" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("openjdk") || lower.contains("java") -> popularPresets.first { it.compilerId == "openjdk-25" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("kotlin") -> popularPresets.first { it.compilerId == "kotlin-2.4" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("nodejs") -> popularPresets.first { it.compilerId == "nodejs-24" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("typescript") -> popularPresets.first { it.compilerId == "typescript-deno" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("go-") -> popularPresets.first { it.compilerId == "go-1.26" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("rust") -> popularPresets.first { it.compilerId == "rust-1.93" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("sqlite") || lower.startsWith("duckdb") -> popularPresets.first { it.compilerId == "sqlite-3" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("bash") || lower.startsWith("powershell") -> popularPresets.first { it.compilerId == "bash-5.2" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.contains("csharp") -> popularPresets.first { it.compilerId == "dotnet-csharp-10" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("php") -> popularPresets.first { it.compilerId == "php-8.5" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("ruby") -> popularPresets.first { it.compilerId == "ruby-4.0" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("swift") -> popularPresets.first { it.compilerId == "swift-6.4" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("dart") -> popularPresets.first { it.compilerId == "dart-3.13" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            lower.startsWith("lua") -> popularPresets.first { it.compilerId == "lua-5.5" }.copy(
                compilerId = compilerId,
                displayName = display,
            )
            else -> LanguagePreset(
                compilerId = compilerId,
                displayName = display,
                shortBadge = compilerId.substringBefore('-').take(4).uppercase(),
                fileName = "main.${inferExtension(lower)}",
                syntaxFamily = inferSyntaxFamily(lower),
                accentHex = 0xFF6366F1,
                starterCode = "// $display\n",
            )
        }
    }

    private fun inferExtension(lowerId: String): String = when {
        lowerId.startsWith("scala") -> "scala"
        lowerId.startsWith("groovy") -> "groovy"
        lowerId.startsWith("zig") -> "zig"
        lowerId.startsWith("nim") -> "nim"
        lowerId.startsWith("julia") -> "jl"
        lowerId.startsWith("haskell") -> "hs"
        lowerId.startsWith("perl") -> "pl"
        lowerId.startsWith("r-") -> "R"
        lowerId.startsWith("elixir") -> "exs"
        lowerId.startsWith("erlang") -> "erl"
        lowerId.startsWith("clojure") -> "clj"
        lowerId.startsWith("ocaml") -> "ml"
        lowerId.startsWith("fsharp") || lowerId.contains("fsharp") -> "fs"
        lowerId.startsWith("crystal") -> "cr"
        lowerId.startsWith("fpc") -> "pas"
        lowerId.startsWith("gfortran") -> "f90"
        lowerId.startsWith("nasm") -> "asm"
        lowerId.startsWith("racket") -> "rkt"
        lowerId.startsWith("ldc") -> "d"
        else -> "txt"
    }

    private fun inferSyntaxFamily(lowerId: String): SyntaxFamily = when {
        lowerId.startsWith("scala") || lowerId.startsWith("groovy") -> SyntaxFamily.JAVA
        lowerId.startsWith("zig") || lowerId.startsWith("ldc") -> SyntaxFamily.C_LIKE
        lowerId.startsWith("r-") || lowerId.startsWith("perl") || lowerId.startsWith("elixir") || lowerId.startsWith("nim") || lowerId.startsWith("julia") -> SyntaxFamily.PYTHON
        lowerId.startsWith("crystal") -> SyntaxFamily.RUBY
        else -> SyntaxFamily.PLAIN
    }
}
