#!/usr/bin/env bash
# Test the actual signed downloads in a disposable Android emulator.
set -euo pipefail
cd build/release-test
tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
abis=$(adb shell getprop ro.product.cpu.abilist)
echo "Emulator ABIs: $abis"
for apk in *-arm64-v8a-debug.apk *-universal-debug.apk; do
    "$tools/apksigner" verify "$apk"
    "$tools/aapt" dump badging "$apk" > badging.txt
    package=$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" badging.txt)
    [[ "$package" == me.rerere.rikkahub.debug* ]]
    echo "Testing $apk"
    if [[ "$apk" == *-arm64-v8a-debug.apk && "$abis" != *arm64-v8a* ]]; then
        echo "No ARM translation on this emulator. Testing the universal package."
        continue
    fi
    adb install -r -t "$apk"
    adb shell pm path "$package"
    adb shell dumpsys package "$package" > package.txt
    grep -E 'versionCode=|primaryCpuAbi=' package.txt
    # Use the emulator's native ABI for the launch check.
    if [[ "$apk" == *-universal-debug.apk ]]; then
        adb shell am start -W -n "$package/me.rerere.rikkahub.RouteActivity"
        sleep 4
        adb shell pidof "$package" || { adb logcat -d -b crash; exit 1; }
    fi
done
