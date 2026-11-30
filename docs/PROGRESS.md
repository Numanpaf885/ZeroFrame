# ZeroFrame — progress

## Current status

- **Branch:** `main` (direct pushes to main work from the cloud session).
- **CI facts learned:** Android 17 SDK packages are named `platforms;android-37.0/37.1/37.2` and the
  emulator image is requested with `api-level: '37.0'`; compileSdk is 37.2. Artifacts can't be
  downloaded from the cloud container (blob storage blocked), so `.github/scripts/connected-tests.sh`
  prints failed instrumented tests into the job log; read it with `gh api .../actions/jobs/<id>/logs`.
- **Milestone 0 + 1:** build job green; emulators green on API 24, 26, 29, 30, 33, 34 (run 46390127131).
- **Milestone 2 (deep delete):** pushed. API 24/26 green; API 29/30/33/34 failed in run 46391264122
  (details weren't printed then) — being re-run with failure printing in run 46392380049.
- **Milestone 3 (scanner):** pushed in run 46392380049 (build job green).
- **Milestone 4 (vault), 5 (wipe), 6 (settings/about, release.yml, license texts):** written locally,
  not pushed yet. Docs (READMEs, SECURITY, CONTRIBUTING, issue form, fastlane) delegated to a worker.
- Local builds are not possible in the cloud container (no Android SDK; `dl.google.com` is blocked),
  so GitHub Actions is the only build/test environment.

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

1. Read the failures of run 46392380049 (API 29+), fix deep delete / scanner tests until all emulator
   jobs are green.
2. Push Milestones 4–6 (vault, wipe, settings, release.yml, docs) and iterate until green.
3. Milestone 6 signing: generate the release keystore outside the repo, `gh secret set` the four
   secrets, print the backup instructions; then ask the user before tagging v0.1.0.
