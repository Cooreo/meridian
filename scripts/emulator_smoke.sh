#!/usr/bin/env bash
# Runs inside the GitHub Actions emulator after the app is built.
set -uo pipefail
mkdir -p artifacts
PKG="app.meridian.calendar"
ACT="${PKG}/.MainActivity"
DEBUG_APK="app/build/outputs/apk/debug/app-debug.apk"
RELEASE_APK="app/build/outputs/apk/release/app-release.apk"

fail() {
  echo "SMOKE FAIL: $1"
  adb logcat -d > artifacts/fail-logcat.txt
  echo "=== CRASH EXCERPT ==="
  grep -n -A35 -B3 "FATAL EXCEPTION" artifacts/fail-logcat.txt | head -n 80 || true
  echo "=== FILTERED LOGCAT ==="
  grep -iE "meridian|AndroidRuntime|FATAL|ActivityTaskManager|Force finishing|has died|Killing" artifacts/fail-logcat.txt | tail -n 60 || true
  echo "=== PROCESSES ==="
  adb shell ps -A | grep -i meridian || true
  exit 1
}

echo "=== Installing debug APK ==="
adb install -r "$DEBUG_APK" || fail "debug install"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am force-stop "$PKG" || true
echo "=== Launching debug ==="
adb shell am start -W -n "$ACT" || fail "debug am start"
sleep 6
adb shell ps -A | grep -i meridian || true
adb logcat -d > artifacts/logcat-debug.txt
adb exec-out screencap -p > artifacts/screen-debug.png
adb shell pidof "$PKG" >/dev/null || fail "debug process not alive"
adb shell dumpsys window | grep -q "app.meridian.calendar" || fail "debug window not present"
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
adb shell pidof "$PKG" >/dev/null || fail "release process not alive"
adb shell dumpsys window | grep -q "app.meridian.calendar" || fail "release window not present"
echo "RELEASE LAUNCH OK"

if grep -q "FATAL EXCEPTION" artifacts/logcat-debug.txt artifacts/logcat-release.txt; then
  fail "FATAL EXCEPTION in logcat"
fi
echo "SMOKE PASS"
