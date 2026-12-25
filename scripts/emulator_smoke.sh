#!/usr/bin/env bash
# Runs inside the GitHub Actions emulator after the app is built.
set -uo pipefail
mkdir -p artifacts
PKG="app.meridian.calendar"
ACT="${PKG}/.MainActivity"
DEBUG_APK="app/build/outputs/apk/debug/app-debug.apk"
RELEASE_APK="app/build/outputs/apk/release/app-release.apk"

fail() { echo "SMOKE FAIL: $1"; adb logcat -d > artifacts/fail-logcat.txt; exit 1; }

echo "=== Installing debug APK ==="
adb install -r "$DEBUG_APK" || fail "debug install"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am force-stop "$PKG" || true
echo "=== Launching debug ==="
adb shell am start -W -n "$ACT" || fail "debug am start"
sleep 6
adb logcat -d > artifacts/logcat-debug.txt
adb exec-out screencap -p > artifacts/screen-debug.png
adb shell dumpsys activity activities | grep -q "mResumedActivity.*${PKG}" || fail "debug activity not resumed"
echo "DEBUG LAUNCH OK"

echo "=== Installing release APK (R8, CI test signing) ==="
adb install -r "$RELEASE_APK" || fail "release install"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am force-stop "$PKG" || true
echo "=== Launching release ==="
adb shell am start -W -n "$ACT" || fail "release am start"
sleep 6
adb logcat -d > artifacts/logcat-release.txt
adb exec-out screencap -p > artifacts/screen-release.png
adb shell dumpsys activity activities | grep -q "mResumedActivity.*${PKG}" || fail "release activity not resumed"
echo "RELEASE LAUNCH OK"

if grep -q "FATAL EXCEPTION" artifacts/logcat-debug.txt artifacts/logcat-release.txt; then
  fail "FATAL EXCEPTION in logcat"
fi
echo "SMOKE PASS"
