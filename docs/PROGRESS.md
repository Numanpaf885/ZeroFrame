# ZeroFrame — progress

## Current status (2026-11-30)

**Blocked before Milestone 0: toolchain incomplete.** Only SPEC.md, CLAUDE.md and this file exist.
Nothing has been built yet; no build or test has been run.

Toolchain check (cloud container, 4 CPUs, 15 GB RAM):

| Tool | Status |
|------|--------|
| JDK | OK: OpenJDK 21.0.13 (`/usr/lib/jvm/java-21-openjdk-amd64`) |
| Gradle (system) | /opt/gradle present; the project will use the Gradle wrapper anyway |
| Android SDK | MISSING: no SDK installed; `dl.google.com` (SDK downloads) is blocked by the environment's network policy (403 from proxy). `maven.google.com` (AGP/AndroidX) is reachable. |
| Emulator | NOT POSSIBLE here: no `/dev/kvm` and no vmx/svm CPU flags, so no hardware acceleration |

## Versions chosen

Not chosen yet. Look up at the start of Milestone 0 (Google Maven / official release notes):
AGP, Gradle, Kotlin, Compose BOM, AndroidX libs, Hilt, Room, Coil 3, Media3, CameraX, biometric,
tink-android, AboutLibraries, Robolectric.
Known so far: latest stable platform per developer.android.com/tools/releases/platforms (checked
2026-11-30) is Android 16, API 36 → compileSdk/targetSdk 36 unless a newer stable one is out by then.

## Milestones

- [ ] 0. Setup: SPEC/CLAUDE/PROGRESS (done), project skeleton, version catalog, manifest + permissions,
      navigation with empty screens, ci.yml, LICENSE, README stub. Build green.
- [ ] 1. Gallery + permission matrix
- [ ] 2. Deep delete + similar-copies finder + report
- [ ] 3. Scanner
- [ ] 4. Vault
- [ ] 5. Free-space wipe
- [ ] 6. Polish (es translations, adaptive, a11y, settings/about, R8 release, release.yml,
      emulator matrix, READMEs, fastlane)

## Exact next step

1. Get a working Android SDK + emulator (user decision pending, see the options in the last session reply):
   - cloud: allow `dl.google.com`, install cmdline-tools + `platform-tools`, `platforms;android-36`,
     `build-tools;36.x` into the container; build/unit/lint/Robolectric here, emulator tests in GitHub
     Actions (needs push permission), or
   - local machine with Android Studio + emulator.
2. Then Milestone 0: look up versions, create the Gradle wrapper + skeleton, run
   `./gradlew assembleDebug testDebugUnitTest lintDebug`.
