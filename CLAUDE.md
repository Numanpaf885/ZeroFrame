# ZeroFrame — notes for Claude

Open-source (GPL-3.0-or-later) privacy gallery for Android: deep delete, leftover-photo scanner,
crypto-shredding vault, free-space wipe. Full brief: `docs/SPEC.md` (source of truth).
Status, current branch and the exact next step: `docs/PROGRESS.md` (read it first, keep it updated).

- Repo: github.com/Numanpaf885/ZeroFrame (public). Package / applicationId: `io.github.numanpaf885.zeroframe`
- Recovered files go to `Pictures/ZeroFrame/Recovered` (via MediaStore)
- minSdk 24, compileSdk/targetSdk = latest stable API (value in PROGRESS.md)

## Build / verify workflow (GitHub Actions is the source of truth)

There is no local Android SDK in the cloud container (`dl.google.com` is blocked there), so every
build and test runs in `.github/workflows/ci.yml`:
- job `build`: `./gradlew assembleDebug testDebugUnitTest lintDebug`, uploads artifact `ZeroFrame-debug`
- job `emulator-tests` (needs build): `connectedDebugAndroidTest` on API 24, 26, 29, 30, 33, 34, latest

Loop after each meaningful chunk: commit → push → watch the run → on failure read the failed log → fix → push.
In the cloud container only `gh api` (REST) works, so instead of `gh run watch` / `gh run view`:

```bash
gh api "repos/Numanpaf885/ZeroFrame/actions/runs?head_sha=$(git rev-parse HEAD)" --jq '.workflow_runs[] | {id,status,conclusion,html_url}'
gh api repos/Numanpaf885/ZeroFrame/actions/runs/<run-id>/jobs --jq '.jobs[] | {id,name,status,conclusion}'
gh api repos/Numanpaf885/ZeroFrame/actions/jobs/<job-id>/logs > /tmp/job.log   # then grep for "e: ", "FAILED", "error:"
```

Instrumented tests run through `.github/scripts/connected-tests.sh`: it installs the APKs, grants
"All files access" with `appops` (changing that app-op kills the app process, so tests must never
toggle it), runs `connectedDebugAndroidTest` and prints failed test cases into the job log (artifacts
can't be downloaded from the cloud container). Android 17's emulator is `api-level: '37.0'`.
Pushes to another branch run CI in their own concurrency group (useful to test without cancelling main).

On a machine with full gh access the brief's commands also work: `gh run watch <id> --exit-status`,
`gh run view <id> --log-failed`. A milestone is done only when both jobs are green on its latest commit.
Never claim a build or test passed without seeing the result.

Merged-manifest network check (runs in CI after assembleDebug, must print nothing):
`grep -rE 'permission\.(INTERNET|ACCESS_NETWORK_STATE|ACCESS_WIFI_STATE|CHANGE_NETWORK_STATE)' app/build/intermediates --include=AndroidManifest.xml`

## Architecture

Single `:app` module, Gradle Kotlin DSL + version catalog (`gradle/libs.versions.toml`).
Packages by feature under `io.github.numanpaf885.zeroframe`:
`core` (permissions, MediaStore access, CSPRNG stream, perceptual hash, shared UI), `gallery`,
`deepdelete`, `scanner`, `vault`, `wipe`, `settings`.

Stack: Kotlin, Compose + Material 3 (dynamic color 12+, light/dark), Navigation Compose, window size
classes, edge-to-edge, coroutines/Flow, Hilt, Room, Paging 3, Coil 3 (compose + video only, NO network
module), Media3 ExoPlayer, CameraX, androidx.biometric, tink-android, AboutLibraries.
Tests: JUnit, Robolectric, AndroidX Test, Compose UI test. One universal APK, no native code.

## Hard rules (from SPEC — do not relax)

- No network: remove INTERNET with `tools:node="remove"`; merged manifest must have no network permission.
  No analytics, ads, crash reporters, Firebase, Play Services. FOSS deps only (F-Droid).
- Never write crypto primitives. Android Keystore + Google Tink only.
- Vault plaintext never touches disk (no temp files, thumbnails or caches). Delete = destroy keys.
- Every destructive action: confirmation dialog with item count + "can't be undone". Never touch
  files the user didn't select (except the app's own temp/fill files).
- Honest claims only: never "100% unrecoverable" / "military grade"; report exactly which steps succeeded.
- All strings in resources, English (`values`) + Spanish (`values-es`).
- Latest stable AGP/Gradle/Kotlin/Compose BOM/AndroidX — look them up, never guess.
  Check official Android docs when unsure how an API behaves on a given level.
- No root features. No OEM-specific paths or hacks. Every feature degrades gracefully without a permission.
- Deep delete, scanner actions and free-space wipe run ONLY on CI emulators against test-created files.
- Never commit a keystore, passwords or secrets.

## Stop and ask the user before

- adding a dependency, permission or feature not in SPEC; changing minSdk, license or any "Context" decision
- deleting or modifying anything outside the project folder
- force-pushing, rewriting history, deleting branches, changing repo visibility or deleting the repo
- creating the first release tag (v0.1.0)

## Releases

Raising `versionCode`/`versionName` in `app/build.gradle.kts` on `main` publishes a release
automatically once CI is green (release.yml, `workflow_run`). Only bump the version when the user
wants a release; every bump becomes a public GitHub Release `v<versionName>`.

## Session rules

- Push to `main` if allowed; otherwise use one branch for the whole session and open a PR into main at the end.
- After each milestone: both CI jobs green, PROGRESS.md updated, print "✅ Milestone N — <what works>"
  with the run URL and results, then continue.
- Same CI failure surviving 3 genuinely different fixes → stop and report.
- Context running low → push, write the exact next step and branch in PROGRESS.md, and tell the user:
  "Read CLAUDE.md, docs/SPEC.md and docs/PROGRESS.md in github.com/Numanpaf885/ZeroFrame, then continue."
