#!/usr/bin/env bash
set -u
OUT=ci-out
rm -rf "$OUT"; mkdir -p "$OUT"
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant app.pulse android.permission.POST_NOTIFICATIONS 2>/dev/null
adb logcat -c
if [[ "${PULSE_TESTS:-}" == *AnimationTest* || "${PULSE_TESTS:-}" == *TabJumpTest* || "${PULSE_TESTS:-}" == *TabJankTest* ]]; then
  adb shell settings put global animator_duration_scale 1
  adb shell settings put global transition_animation_scale 1
  adb shell settings put global window_animation_scale 1
fi
adb shell am instrument -w -r -e class "${PULSE_TESTS:-app.pulse.ScreenshotTest,app.pulse.WidgetScreenshotTest}" app.pulse.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/instrument.txt" 2>&1
echo "exit=$?" >> "$OUT/instrument.txt"
adb logcat -d -v time > "$OUT/logcat_full.txt" 2>&1
grep -E "AndroidRuntime|FATAL|app\.pulse|ANR in" "$OUT/logcat_full.txt" | tail -300 > "$OUT/logcat_app.txt"
adb pull /sdcard/Android/data/app.pulse/files/shots "$OUT/shots" || echo "no shots" >> "$OUT/instrument.txt"
adb pull /sdcard/Android/data/app.pulse/files/anim "$OUT/anim" || true
adb pull /sdcard/Android/data/app.pulse/files/widgets "$OUT/widgets" || echo "no widget shots" >> "$OUT/instrument.txt"
exit 0
