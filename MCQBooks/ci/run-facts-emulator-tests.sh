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
gradle -p MCQBooks :app:connectedDebugAndroidTest :facts-regex-test:connectedDebugAndroidTest --stacktrace

# targetContext writes to the main app package, not the .test package.
# PNG collection is optional: instrumentation assertions already validated the PDF.
for attempt in 1 2 3; do
  if adb get-state >/dev/null 2>&1 && adb exec-out run-as com.mcqbooks.study cat cache/facts-print-test-page.png > ./facts-print-test-page.png; then
    break
  fi
  echo "Emulator unavailable while collecting optional visual PDF artifact (attempt $attempt/3)."
  adb reconnect || true
  sleep 5
done

if [[ -s ./facts-print-test-page.png ]]; then
  python3 - <<'PY'
from pathlib import Path
image = Path("facts-print-test-page.png").read_bytes()
assert image.startswith(b"\\x89PNG\\r\\n\\x1a\\n"), "Visual PDF test output is not a valid PNG"
assert len(image) > 1000, "Visual PDF test PNG is unexpectedly small"
print(f"Validated visual PDF test PNG: {len(image)} bytes")
PY
else
  echo "WARNING: PDF tests passed, but the emulator disconnected before the optional PNG could be collected."
fi
