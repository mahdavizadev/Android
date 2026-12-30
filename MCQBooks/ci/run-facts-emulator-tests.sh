#!/usr/bin/env bash
set -euo pipefail
cd "$GITHUB_WORKSPACE"

APK="$(find "$GITHUB_WORKSPACE/MCQBooks/app/build/outputs/apk/debug" -type f -name '*.apk' -print -quit)"
if [[ -z "$APK" ]]; then
  echo "No debug APK found under $GITHUB_WORKSPACE/MCQBooks/app/build/outputs/apk/debug"
  find "$GITHUB_WORKSPACE/MCQBooks/app/build/outputs" -maxdepth 5 -type f -name '*.apk' -print || true
  exit 1
fi

adb install -r "$APK"
adb shell pm path com.mcqbooks.study | grep -q '^package:'
adb logcat -G 16M || true
gradle -p MCQBooks :app:connectedDebugAndroidTest :facts-regex-test:connectedDebugAndroidTest --stacktrace
# Page counts of the same sample with each PDF font, shown on the build page.
adb logcat -d -s FACTS_PAGES:I | grep "lines=" | sed "s/.*FACTS_PAGES: */::notice::PDF pages /" || true

# targetContext writes to the main app package, not the .test package.
# PNG collection is optional: instrumentation assertions already validated the PDF.
rm -f ./facts-print-test-page.png
for attempt in 1 2 3; do
  if adb get-state >/dev/null 2>&1; then
    # Prefer the app cache path used by the instrumented test.
    if adb exec-out run-as com.mcqbooks.study cat cache/facts-print-test-page.png > ./facts-print-test-page.png 2>/dev/null \
      && [[ -s ./facts-print-test-page.png ]]; then
      break
    fi
    # Fallback: full absolute path under the app data dir (user 0).
    if adb exec-out run-as com.mcqbooks.study cat /data/user/0/com.mcqbooks.study/cache/facts-print-test-page.png > ./facts-print-test-page.png 2>/dev/null \
      && [[ -s ./facts-print-test-page.png ]]; then
      break
    fi
  fi
  echo "Emulator unavailable or PNG not ready while collecting optional visual PDF artifact (attempt $attempt/3)."
  rm -f ./facts-print-test-page.png
  adb reconnect || true
  sleep 5
done

if [[ -s ./facts-print-test-page.png ]]; then
  python3 - <<'PY'
from pathlib import Path
image = Path("facts-print-test-page.png").read_bytes()
if image.startswith(b"\x89PNG\r\n\x1a\n") and len(image) > 1000:
    print(f"Validated visual PDF test PNG: {len(image)} bytes")
else:
    # Do not fail the job: connected tests already asserted PDF rendering.
    print(f"WARNING: collected facts-print-test-page.png is not a usable PNG ({len(image)} bytes). Ignoring optional visual artifact.")
    Path("facts-print-test-page.png").unlink(missing_ok=True)
PY
else
  echo "WARNING: PDF tests passed, but the emulator disconnected before the optional PNG could be collected."
fi
