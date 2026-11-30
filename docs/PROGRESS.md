# ZeroFrame — progress

## Current status

- **Branch:** `main` (direct pushes to main work from the cloud session).
- **Milestone 0:** build job green (compile, unit tests, lint, merged-manifest network check, artifact).
  Emulator tests green on API 24, 26, 29, 30, 34 (run 46388212703); API 37 image name still unknown
  (`platforms;android-37` not found by the emulator runner) — a diagnostic step in ci.yml lists the
  real package names.
- **Milestone 1 (gallery + permission matrix):** code pushed, build job green; waiting for emulators.
- **Milestone 2 (deep delete):** engine, similar-copies finder (dHash + Room cache), UI, report and
  instrumented tests written locally, not pushed yet.
- Local builds are not possible in the cloud container (no Android SDK; `dl.google.com` is blocked),
  so GitHub Actions is the only build/test environment. Helper scripts used in the session:
  watch a run with the `gh api` calls in CLAUDE.md.

## Versions chosen (checked 2026-11-30)

Sources: developer.android.com release pages (AGP, AndroidX table, per-library pages, Compose BOM
mapping, Android 17 SDK setup), Maven Central metadata, Gradle plugin portal, services.gradle.org.

| Item | Version |
|------|---------|
| compileSdk / targetSdk | 37.2 / 37 (latest stable minor SDK; Compose 1.13 needs ≥ 37.1) · minSdk 24 |
| Gradle | 9.9.3 |
| AGP | 9.5.1 (built-in Kotlin, no kotlin-android plugin; needs Gradle ≥ 9.6, JDK 17) |
| Kotlin (compose compiler plugin aligns KGP) | 2.4.21 |
| KSP | 2.3.14 |
| Compose BOM | 2026.11.01 |
| activity / core-ktx / lifecycle | 1.13.0 / 1.19.1 / 2.11.1 |
| navigation / room / paging | 2.10.2 / 2.8.5 / 3.5.3 |
| media3 / camerax / biometric | 1.11.1 / 1.7.0 / 1.1.0 (1.4.0 is only RC) |
| androidx.hilt / Hilt (Dagger) | 1.4.0 / 2.60.1 |
| Coil 3 / tink-android / AboutLibraries | 3.6.3 / 1.24.0 / 15.3.0 |
| coroutines / JUnit / Robolectric | 1.11.0 / 4.13.2 / 4.18.1 |
| androidx.test core/runner/rules / ext.junit | 1.7.0 / 1.3.0 |
| GitHub Actions | checkout v7, setup-java v6, gradle/actions v6, upload-artifact v7, android-emulator-runner v2 (2.38.0) |

## Milestones

- [ ] 0. Setup: SPEC/CLAUDE/PROGRESS, skeleton, version catalog, manifest + permissions, navigation with
      empty screens, ci.yml, LICENSE, README stub. CI green + ZeroFrame-debug artifact.
- [ ] 1. Gallery + permission matrix
- [ ] 2. Deep delete + similar-copies finder + report
- [ ] 3. Scanner
- [ ] 4. Vault
- [ ] 5. Free-space wipe
- [ ] 6. Polish (es translations, adaptive, a11y, settings/about, R8 release, release.yml + signing
      secrets, READMEs, fastlane)

## Notes / decisions

- AboutLibraries runs in offline mode (no network during the build), so Apache-2.0, BSD-3-Clause and
  MIT license texts must be supplied as JSON under `app/config/libraries/licenses/` in Milestone 6.
- Normal delete on API 30+ uses the system trash, so its dialog says it can be restored (honest), while
  below API 30 it says it can't be undone.
- Similar-copy hashing decodes with BitmapFactory in memory; ContentResolver.loadThumbnail() is not used
  because it would make Android write new thumbnail copies.
- dHash threshold 10/64 bits: simulated different images ≥ 16 bits apart, resized/recompressed copies ≤ 4.

## Exact next step

1. Confirm Milestone 1 emulator jobs; read the API 37 package list from the diagnostic step and fix the
   emulator-runner inputs for the latest API.
2. Push Milestone 2 (deep delete) and get both CI jobs green.
3. Milestone 3: scanner.
