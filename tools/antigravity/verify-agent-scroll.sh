#!/usr/bin/env bash
# A successful Gradle task alone does not tell us how many tests the device ran.
# Exercise the minified branch build and require a positive instrumentation result.
set -euo pipefail

package=$(python3 tools/antigravity/prepare-debug.py --print-package-name)
test_dir=app/build/outputs/apk/androidTest/github/debug
test_apk=$(find "$test_dir" -name '*.apk' ! -name '*arm64-v8a*' -print -quit)
adb install -r -t app/build/outputs/apk/github/debug/app-github-x86_64-debug.apk
adb install -r -t "$test_apk"
runner=$(adb shell pm list instrumentation | grep -F "(target=$package)" | cut -d" " -f1 | cut -d: -f2)
echo "AgentScrollTest on $runner"
result=$(mktemp)
trap 'rm -f "$result"' EXIT
adb shell am instrument -w -e class me.rerere.rikkahub.ui.pages.agent.AgentScrollTest \
  "$runner" | tee "$result"
grep -Eq 'OK \([1-9][0-9]* tests?\)' "$result"
