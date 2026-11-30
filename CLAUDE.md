# ZeroFrame — notes for Claude

Open-source (GPL-3.0-or-later) privacy gallery for Android: deep delete, leftover-photo scanner,
crypto-shredding vault, free-space wipe. Full brief: `docs/SPEC.md` (source of truth).
Status and the exact next step: `docs/PROGRESS.md` (read it first, keep it updated).

- Package / applicationId: `io.github.numanpaf885.zeroframe`
- Recovered files go to `Pictures/ZeroFrame/Recovered` (via MediaStore)
- minSdk 24, compileSdk/targetSdk = latest stable API (see PROGRESS.md for the chosen value)

## Commands

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug        # after every milestone, must be green
./gradlew connectedDebugAndroidTest                         # EMULATOR ONLY, never a physical device
./gradlew assembleRelease                                   # R8-minified release build
./gradlew :app:processDebugMainManifest                     # then check the merged manifest:
grep -rE 'permission\.(INTERNET|ACCESS_NETWORK_STATE|ACCESS_WIFI_STATE)' app/build/intermediates --include=AndroidManifest.xml   # must print nothing
```

Never claim a build or test passed without running it and seeing the result.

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
- Latest stable AGP/Gradle/Kotlin/Compose BOM/AndroidX — look them up (Google Maven, release notes), never guess.
  Check official Android docs when unsure how an API behaves on a given level.
- No root features. No OEM-specific paths or hacks. Every feature degrades gracefully without a permission.
- Deep delete, scanner actions and free-space wipe run ONLY on emulators against test-created files.

## Stop and ask the user before

- creating a remote repo or pushing anything
- adding a dependency, permission or feature not in SPEC; changing minSdk, license or any "Context" decision
- deleting or modifying anything outside the project folder

## Workflow

After each milestone: run the commands above (+ connectedDebugAndroidTest on an emulator), fix until
green, update `docs/PROGRESS.md`, commit (one commit per milestone), print
"✅ Milestone N — <what works>" with commands run and results, then continue.
Same failure surviving 3 genuinely different fixes → stop and report. Context running low → finish the
step, write the exact next step in PROGRESS.md, and tell the user to start a new session with:
"Read CLAUDE.md, docs/SPEC.md and docs/PROGRESS.md, then continue."
