#!/usr/bin/env bash
# Runs the phone walkthrough on the running emulator (called by .github/workflows/android-tests.yml).
# Maven Central sometimes answers "429 Too Many Requests" while Gradle fetches the test runner; that is
# a download problem, not a test result, so only that case is tried again. A failing test is never retried.
set -uo pipefail
out=app/build/walk-shots
for try in 1 2 3; do
  ./gradlew :app:connectedDebugAndroidTest --no-daemon -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true 2>&1 | tee /tmp/connected.log
  code=${PIPESTATUS[0]}
  [ "$code" = 0 ] && break
  if grep -q "Could not resolve" /tmp/connected.log && ! ls app/build/outputs/androidTest-results/connected/debug/*.xml >/dev/null 2>&1; then
    echo "::warning::Download of the test runner failed (try $try), trying again in 60 s"; sleep 60; continue
  fi
  break
done
adb pull /sdcard/Android/data/pk.woodyard/files/walk "$out" || true
if [ "$code" != 0 ]; then
  # Print the test's own message (what was or wasn't on screen) into the job log.
  grep -h -A80 "<failure" app/build/outputs/androidTest-results/connected/debug/*.xml 2>/dev/null | head -200
fi
exit "$code"
