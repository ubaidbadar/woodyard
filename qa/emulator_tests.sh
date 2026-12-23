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
# TEMPORARY (removed before merge): small copies of the pictures in the log, for review.
pip install -q --break-system-packages pillow >/dev/null 2>&1 || pip install -q pillow >/dev/null 2>&1
python3 - "$out" <<'PY'
import base64, glob, io, os, sys
from PIL import Image
for p in sorted(glob.glob(sys.argv[1] + '/**/*.png', recursive=True)):
    if not any(k in p for k in ('/sign-in', '/reset/', '/urdu/', 'FAIL', '/names', 'new-owner', 'onboarding-regressions', 'workshop-navigation')): continue
    im = Image.open(p).convert('RGB'); im = im.resize((420, int(im.height * 420 / im.width)))
    b = io.BytesIO(); im.save(b, 'JPEG', quality=62)
    print('SHOT ' + '/'.join(p.split('/')[-2:]) + ' ' + base64.b64encode(b.getvalue()).decode())
PY
if [ "$code" != 0 ]; then
  # Print the test's own message (what was or wasn't on screen) into the job log.
  grep -h -A80 "<failure" app/build/outputs/androidTest-results/connected/debug/*.xml 2>/dev/null | head -200
fi
exit "$code"
