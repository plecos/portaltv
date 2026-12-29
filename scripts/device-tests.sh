#!/usr/bin/env bash
# Runs the tests in app/src/androidTest on a running emulator, and fails unless they really ran and all passed. (Gradle's
# connected tests can report success when the app couldn't even be installed.)
#
#   ./gradlew :app:assembleGithubDebug :app:assembleGithubDebugAndroidTest
#   scripts/device-tests.sh
#
# It uninstalls Portal first, which wipes its data, so it refuses anything but an emulator. Uses ANDROID_SERIAL if several
# devices are attached.
set -u

APP=app/build/outputs/apk/github/debug/app-github-debug.apk
TESTS=app/build/outputs/apk/androidTest/github/debug/app-github-debug-androidTest.apk
ADB="${ADB:-adb}"

[ -f "$APP" ] && [ -f "$TESTS" ] || { echo "Build the apks first (see the top of this file)."; exit 2; }
[ "$("$ADB" shell getprop ro.boot.qemu | tr -d '\r')" = 1 ] || { echo "Not an emulator: stopping."; exit 2; }

"$ADB" uninstall com.portal.tv >/dev/null 2>&1
"$ADB" uninstall com.portal.tv.test >/dev/null 2>&1
"$ADB" install -t "$APP" && "$ADB" install -t "$TESTS" || { echo "Couldn't install the apks."; exit 1; }

"$ADB" logcat -c
RESULT="$("$ADB" shell am instrument -w com.portal.tv.test/androidx.test.runner.AndroidJUnitRunner)"
echo "$RESULT"
echo "$RESULT" | grep -qE '^OK \([1-9][0-9]* tests?\)' && exit 0
"$ADB" logcat -d > device-tests-logcat.txt 2>/dev/null
exit 1
