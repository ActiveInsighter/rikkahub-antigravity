#!/usr/bin/env bash
# Helper: run REA CLI with the local toolchain (JDK 21 + Node 26 + jadx-headless-mcp jar)
ROOT=/home/dev/Documents/Project/claude-reverse
export PATH="$ROOT/tools/node/bin:$ROOT/tools/jdk/bin:$PATH"
export JAVA_HOME="$ROOT/tools/jdk"
export REA_JADX_MCP_JAR="$ROOT/tools/jadx-mcp/jadx-headless-mcp.jar"
exec node "$ROOT/tools/rea/node_modules/rea-agents/scripts/rea.mjs" "$@"
