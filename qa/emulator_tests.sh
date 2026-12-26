#!/usr/bin/env bash
# Runs on a started emulator (called by .github/workflows/android-tests.yml):
#   emulator_tests.sh 2 5       the 2nd of 5 shares of the phone tests
#   emulator_tests.sh release   opens the shrunk release build and taps around in it
# The builds come from the jobs beside this one. The emulator starts at the same time as they do, which saves over a minute.
set -uo pipefail

fetch() { # artifact folder
  for _ in $(seq 90); do
    gh run download "$GITHUB_RUN_ID" -R "$GITHUB_REPOSITORY" -n "$1" -D "$2" 2>/dev/null && return 0
    if gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/jobs?per_page=30" --jq '.jobs[] | select(.name | startswith("Build")) | .conclusion' 2>/dev/null | grep -qE "failure|cancelled"; then
      echo "::error::The build failed, so there is nothing to test"; exit 1
    fi
    sleep 5
  done
  echo "::error::$1 never came"; exit 1
}

run_tests() { # share count
  local tests expected
  tests=$(python3 qa/pick_tests.py "$1" "$2")
  expected=$(tr ',' '\n' <<< "$tests" | wc -l)
  echo "Share $1 of $2: $expected tests"
  fetch test-apks /tmp/apks
  adb install -t "$(find /tmp/apks -name 'app-debug.apk')" && adb install -t "$(find /tmp/apks -name '*androidTest.apk')" || exit 1
  # Names each test in the job log as it runs, so a run that hangs says where.
  adb logcat -c || true
  adb logcat -v time -s TestRunner:I AndroidRuntime:E ActivityManager:E | grep --line-buffered -E "started:|failed:|nodes:|FATAL|ANR|Reason" &
  timeout 600 adb shell am instrument -w -e class "$tests" -e pictures "${PICTURES:-false}" \
    pk.woodyard.test/androidx.test.runner.AndroidJUnitRunner > /tmp/result.txt
  pkill -f "adb logcat" || true
  mkdir -p app/build
  adb pull /sdcard/Android/data/pk.woodyard/files/walk app/build/walk-shots >/dev/null 2>&1 || true
  [ "${PICTURES:-false}" = true ] && { pip install -q --break-system-packages pillow; python3 qa/pictures_in_log.py app/build/walk-shots partner new-owner stock-in truck; }
  # `am instrument` ends with 0 even when tests fail; only its last line tells. The number shows that none was left out.
  if ! grep -qF "OK ($expected test" /tmp/result.txt; then
    echo "::error::Phone tests failed"; head -c 60000 /tmp/result.txt; exit 1
  fi
  grep -E "^(OK|Time)" /tmp/result.txt
}

# Code that shrinking removed by mistake only fails here.
open_release() {
  fetch release-apk /tmp/release
  tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
  key=/tmp/smoke.jks
  keytool -genkeypair -keystore "$key" -storepass smoketest -keypass smoketest -alias smoke -keyalg RSA -dname "CN=smoke" -validity 1 2>/dev/null
  "$tools/zipalign" -f 4 "$(find /tmp/release -name '*.apk')" /tmp/smoke.apk || exit 1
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
}

if [ "$1" = release ]; then open_release; else run_tests "$1" "$2"; fi
