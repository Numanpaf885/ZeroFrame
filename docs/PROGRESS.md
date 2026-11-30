# ZeroFrame — progress

## Current status (2026-11-30)

**All milestones (0–6) are implemented.** `main` and `claude/great-edison-p5mhwa` point to the same
commit. Last fully green run on this code: 46404059055 (commit 04e4a0e, identical tree), build job +
emulator tests on API 24, 26, 29, 30, 33, 34 and 37.0 all green.

What remains for the user:
- Add the four signing secrets (KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD) in the
  GitHub web UI: the cloud session's proxy blocks the Actions-secrets API, so they could not be set
  from here. The keystore was generated outside the repository and handed over in the chat.
- Decide whether to tag v0.1.0 (release.yml then builds, signs and publishes the APK + SHA-256).
  release.yml has not run yet (it needs the secrets and a tag).

Known limitations (also in README "Limits"):
- No app can guarantee erasure on flash storage (wear leveling, spare blocks); encryption + TRIM do that.
- Without All files access (API 30+): deep delete asks consent per batch, can't rename, can't reach
  `.thumbnails`; only the quick scan runs. Android/data and Android/obb are unreadable on API 30+.
- From Android 10, MediaProvider writes/invalidates thumbnails asynchronously and some releases keep
  them in private storage, so "Thumbnails removed (n)" counts the copies the app could see; tests
  verify that no reachable copy remains and that Android no longer serves a thumbnail.
- The vault is protected by the screen lock (BiometricPrompt + device credential); the Keystore key is
  not bound to user authentication (would make CI emulators without a lock screen unusable).
- Vault import goes through ZeroFrame's own gallery (so the originals can be deep-deleted after).
- Camera and biometric UI flows are not covered by instrumented tests (CI emulators have no camera
  and no lock screen); vault crypto, deep delete, scanner and wipe engines are.
- release.yml is untested until the secrets exist and a v* tag is pushed.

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

- [x] 0. Setup (skeleton, catalog, manifest, navigation, ci.yml, LICENSE, README)
- [x] 1. Gallery + permission matrix
- [x] 2. Deep delete + similar-copies finder + report
- [x] 3. Scanner
- [x] 4. Vault
- [x] 5. Free-space wipe
- [x] 6. Polish: Spanish, adaptive layouts, a11y labels/48 dp targets, settings/about, R8 release build,
      release.yml, READMEs, fastlane. Signing secrets: keystore generated, secrets to be added by the user.

## Notes / decisions

- AboutLibraries runs in offline mode (no network during the build), so Apache-2.0, BSD-3-Clause and
  MIT license texts must be supplied as JSON under `app/config/libraries/licenses/` in Milestone 6.
- Normal delete on API 30+ uses the system trash, so its dialog says it can be restored (honest), while
  below API 30 it says it can't be undone.
- Similar-copy hashing decodes with BitmapFactory in memory; ContentResolver.loadThumbnail() is not used
  because it would make Android write new thumbnail copies.
- dHash threshold 10/64 bits: simulated different images ≥ 16 bits apart, resized/recompressed copies ≤ 4.

## Exact next step

1. User adds the four repository secrets (see README "Release builds").
2. With the user's OK: `git tag v0.1.0 && git push origin v0.1.0`, then watch release.yml.
