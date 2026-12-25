#!/usr/bin/env bash
# Runs the phone walkthrough on the running emulator (called by .github/workflows/android-tests.yml).
# Maven Central sometimes answers "429 Too Many Requests" while Gradle fetches the test runner; that is
# a download problem, not a test result, so only that case is tried again. A failing test is never retried.
set -uo pipefail
out=app/build/walk-shots
# Names each test in the job log as it runs, so a run that hangs says where.
adb logcat -c || true
adb logcat -v time -s TestRunner:I AndroidRuntime:E ActivityManager:E | grep --line-buffered -E "started:|failed:|FATAL|ANR|Reason" &
( sleep 200; for k in 1 2; do sleep 40; pid=$(adb shell pidof pk.woodyard); echo "DUMP pid $pid"; adb root; sleep 3; adb shell debuggerd -b $pid | head -5; adb shell kill -3 $pid; sleep 4; adb shell 'cat $(ls -t /data/anr/trace* | head -1)' | grep -A60 '"main" prio' | head -90; adb shell ls -t /sdcard/Android/data/pk.woodyard/files/walk/stock-in /sdcard/Android/data/pk.woodyard/files/walk/stock-in-dark; done; pkill -f gradlew; pkill java ) &
for try in 1; do
  ./gradlew :app:connectedDebugAndroidTest --no-daemon -Pandroid.testInstrumentationRunnerArguments.class=app.woodyard.walk.StockInFormTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true 2>&1 | tee /tmp/connected.log
  code=${PIPESTATUS[0]}
  [ "$code" = 0 ] && break
  if grep -q "Could not resolve" /tmp/connected.log && ! ls app/build/outputs/androidTest-results/connected/debug/*.xml >/dev/null 2>&1; then
    echo "::warning::Download of the test runner failed (try $try), trying again in 60 s"; sleep 60; continue
  fi
  break
done
kill %1 2>/dev/null || true
adb pull /sdcard/Android/data/pk.woodyard/files/walk "$out" || true
if [ "$code" != 0 ]; then
  # Print the test's own message (what was or wasn't on screen) into the job log.
  grep -h -A80 "<failure" app/build/outputs/androidTest-results/connected/debug/*.xml 2>/dev/null | head -200
fi
[ "$code" = 0 ] || exit "$code"

# Open the shrunk release build and tap around in it: code that shrinking removed by mistake only fails there.
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
key=/tmp/smoke.jks
keytool -genkeypair -keystore "$key" -storepass smoketest -keypass smoketest -alias smoke -keyalg RSA -dname "CN=smoke" -validity 1 2>/dev/null
"$tools/zipalign" -f 4 app/build/outputs/apk/release/*.apk /tmp/smoke.apk
"$tools/apksigner" sign --ks "$key" --ks-pass pass:smoketest /tmp/smoke.apk
adb uninstall pk.woodyard >/dev/null 2>&1 || true
adb install /tmp/smoke.apk || exit 1
adb logcat -c
adb shell monkey -p pk.woodyard -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 8
adb shell pidof pk.woodyard || { echo "::error::The release build closed right after opening"; adb logcat -d -s AndroidRuntime | tail -60; exit 1; }
adb shell monkey -p pk.woodyard --pct-syskeys 0 --throttle 120 -s 7 600 > /tmp/monkey.log 2>&1
if grep -q "CRASH: pk.woodyard" /tmp/monkey.log; then
  echo "::error::The release build crashed"; grep -A40 "CRASH: pk.woodyard" /tmp/monkey.log; exit 1
fi
echo "Release build opened and survived the tapping."
