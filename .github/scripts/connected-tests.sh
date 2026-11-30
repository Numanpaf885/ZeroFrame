#!/usr/bin/env bash
# Runs instrumented tests; on failure prints each failed test case into the job log.
set -u
if ./gradlew connectedDebugAndroidTest; then exit 0; fi
for f in $(find app/build/outputs/androidTest-results -name '*.xml' 2>/dev/null); do
  grep -q '<failure' "$f" || continue
  echo "::group::Failures in $f"
  grep -B1 -A30 '<failure' "$f" | grep -vE '^\s+at (android|androidx|org\.junit|java|kotlin|dalvik|com\.android)\.' | head -200
  echo "::endgroup::"
done
exit 1
