#!/usr/bin/env bash
# Runs on a started phone: the test database, then the app with it.
set -uo pipefail
qa/rules/node_modules/.bin/firebase emulators:start --only auth,firestore --project demo-woodyard --config firebase.qa.json > /tmp/database.log 2>&1 &
for _ in $(seq 60); do grep -q "All emulators ready" /tmp/database.log && break; sleep 2; done
grep -q "All emulators ready" /tmp/database.log || { cat /tmp/database.log; exit 1; }
adb install -t "$(find app/build/outputs/apk -name 'app-debug.apk')" && adb install -t "$(find app/build/outputs/apk -name '*androidTest.apk')" || exit 1
adb logcat -c || true
timeout 900 adb shell am instrument -w -e class app.woodyard.real.TwoRealBusinessesTest -e pictures true pk.woodyard.test/androidx.test.runner.AndroidJUnitRunner > /tmp/result.txt
adb pull /sdcard/Android/data/pk.woodyard/files/walk app/build/walk-shots >/dev/null 2>&1 || true
pip install -q --break-system-packages pillow; python3 qa/pictures_in_log.py app/build/walk-shots
head -c 60000 /tmp/result.txt
adb logcat -d | grep -E "PERMISSION_DENIED|Firestore.*(W|E)|FATAL" | tail -30
grep -iE "error|denied|false for" /tmp/database.log | tail -20
[ -f firestore-debug.log ] && grep -iE "PERMISSION_DENIED" firestore-debug.log | tail -10
grep -qF "OK (1 test" /tmp/result.txt
