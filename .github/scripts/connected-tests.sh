#!/usr/bin/env bash
# Runs instrumented tests; on failure prints each failed test case into the job log.
set -u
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
