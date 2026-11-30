#!/usr/bin/env bash
# Runs instrumented tests; on failure prints each failed test case into the job log.
set -u
PKG=io.github.numanpaf885.zeroframe
# On API 30+ deep delete (path mode) and the full scan need "All files access". Changing that app-op
# kills the app process, so grant it once before the instrumentation starts (no-op below API 30).
./gradlew installDebug installDebugAndroidTest < /dev/null || exit 1
adb shell appops set --uid "$PKG" MANAGE_EXTERNAL_STORAGE allow < /dev/null || true
adb shell appops get "$PKG" MANAGE_EXTERNAL_STORAGE < /dev/null || true
if ./gradlew connectedDebugAndroidTest < /dev/null; then exit 0; fi
# Result file names contain spaces and parentheses ("TEST-test(AVD) - 10-_app-.xml"): use -print0.
find app/build/outputs/androidTest-results -name '*.xml' -print0 2>/dev/null |
  while IFS= read -r -d '' f; do
    grep -q '<failure' -- "$f" < /dev/null || continue
    echo "::group::Failures in $f"
    grep -B1 -A30 '<failure' -- "$f" < /dev/null |
      grep -vE '^\s+at (android|androidx|org\.junit|java|kotlin|dalvik|com\.android)\.' | head -200
    echo "::endgroup::"
  done
exit 1
