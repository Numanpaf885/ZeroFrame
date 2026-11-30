# Build ZeroFrame: open-source privacy gallery for Android (deep delete, leftover-photo scanner, encrypted vault)

## Before you start
- Repo: github.com/Numanpaf885/ZeroFrame (public). If this folder isn't already a clone of it, create it with `gh repo create Numanpaf885/ZeroFrame --public` and push.
- Builds and tests run on GitHub Actions; I have no Android Studio on my PC. Check that git and gh (GitHub CLI) are installed and logged in (`gh auth status`). If not, give me the exact steps and stop. If a JDK + Android SDK happen to exist locally, you may also build locally for faster feedback, but GitHub Actions results are the source of truth. Never claim a build or test passed without seeing the result.
- First save this entire brief verbatim to docs/SPEC.md. Create CLAUDE.md (build/verify workflow, architecture, the hard rules below) and docs/PROGRESS.md (milestone checklist, versions chosen, current status, current branch, exact next step). Keep PROGRESS.md updated; future sessions resume from it.

## Objective
Build a complete, public, open-source Android app in Kotlin named ZeroFrame: a gallery with (1) Deep delete, (2) a Scanner that finds recoverable leftover photos/videos and lets the user Recover or Deep delete them, (3) an encrypted Vault based on crypto-shredding, and (4) a Free-space wipe. It MUST run on every Android device from Android 7.0 (API 24) to the latest release: phones, tablets, foldables, any manufacturer skin (Xiaomi/HyperOS, Samsung One UI, Pixel, etc.).

## Context: design decisions already made (do not change without asking)
- Phone storage is flash memory: overwriting a file in place does NOT guarantee the old physical cells are overwritten (wear leveling, over-provisioning). Android encrypts all user storage and TRIM erases deleted blocks over time, so on modern phones deleted photos survive mainly as COPIES: trash folders, thumbnail caches, hidden/app folders, chat-app media, cloud backups. The app targets those copies.
- Every user-facing claim MUST be honest: never say "100% unrecoverable" or "military grade". Report exactly which steps succeeded.
- No-root recovery apps only see files Android lets them read. The Scanner searches those same places, so "scanner finds nothing" ≈ "a no-root recovery app finds nothing".
- Vault data is encrypted before it ever touches storage; plaintext is NEVER written to disk (no temp files, no plaintext thumbnails or caches). Deleting = destroying keys.
- No root features. No network access at all.

## Hard rules
- Remove INTERNET in the manifest with tools:node="remove" and verify the merged manifest has no network permission. No analytics, ads, crash reporters, Firebase or Google Play Services. F-Droid-compatible: FOSS dependencies only.
- NEVER write your own cryptographic primitives. Use Android Keystore + Google Tink.
- Every destructive action requires a confirmation dialog stating the item count and that it can't be undone. Never touch files the user didn't select (except the app's own temp/fill files).
- All strings in resources: English (default) and Spanish (values-es).
- Use the latest stable AGP, Gradle, Kotlin, Compose BOM and AndroidX versions, and compileSdk/targetSdk = latest stable API level. Look them up in official release notes / Google Maven instead of guessing.
- When unsure how an Android API behaves on a given API level, check the official Android documentation before implementing.
- Build only what this brief lists. Ask before adding features, dependencies or permissions not listed here.

## How to build and verify (GitHub Actions)
- .github/workflows/ci.yml, triggered on push to any branch, pull requests and workflow_dispatch, with two jobs:
  - build: assembleDebug, testDebugUnitTest, lintDebug; upload the debug APK as an artifact named ZeroFrame-debug.
  - emulator-tests (after build): connectedDebugAndroidTest on emulators API 24, 26, 29, 30, 33, 34 and latest (reactivecircus/android-emulator-runner).
  - Use gradle/actions/setup-gradle caching to keep runs fast.
- Loop: after each meaningful chunk of work (not every tiny edit) commit, push, run `gh run watch <run-id> --exit-status`; on failure read `gh run view <run-id> --log-failed`, fix, push again.
- A milestone counts as done only when both jobs are green on its latest commit.
- Push to main. If your environment only allows pushing to a separate branch, use one branch for the whole session, open a pull request into main at the end of the session, and tell me to merge it.

## Stack
Kotlin, Jetpack Compose + Material 3 (dynamic color on 12+, light/dark), Navigation Compose, adaptive layouts (window size classes), edge-to-edge, coroutines/Flow, Hilt, Room, Paging 3, Coil 3 (compose + video modules only, NO network module), Media3 ExoPlayer, CameraX, androidx.biometric, tink-android, AboutLibraries. Tests: JUnit, Robolectric, AndroidX Test, Compose UI test. Gradle Kotlin DSL + version catalog. Single :app module, packages by feature: core, gallery, deepdelete, scanner, vault, wipe, settings. Package name: io.github.numanpaf885.zeroframe. minSdk 24. One universal APK (no native code).

## Permissions & API-level matrix (implement every branch)
- API 24–28: READ/WRITE_EXTERNAL_STORAGE, direct file access.
- API 29: requestLegacyExternalStorage="true"; handle RecoverableSecurityException when modifying other apps' media.
- API 30+: MediaStore.createWriteRequest / createDeleteRequest / createTrashRequest. Optional MANAGE_EXTERNAL_STORAGE ("All files access") unlocks full Deep delete and Full scan. Android/data and Android/obb are unreadable: say so in the UI.
- API 33+: READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, POST_NOTIFICATIONS.
- API 34+: support partial access (READ_MEDIA_VISUAL_USER_SELECTED) with a "Limited access: select more / allow all" banner; correct foreground-service types; respect Android 15+ foreground-service time limits.
- Also: CAMERA, USE_BIOMETRIC, FOREGROUND_SERVICE + matching type permission, WAKE_LOCK. Set maxSdkVersion on legacy storage permissions.
- Every feature degrades gracefully when a permission is denied: explain what's missing and what still works. If a device lacks the per-app "All files access" settings screen, fall back to the general one. No OEM-specific paths or hacks.

## Features

### 1. Gallery
- Paged grid of all images and videos from MediaStore on all storage volumes (incl. SD cards), albums by bucket, sort by date, full-screen viewer (pinch-zoom, swipe), video playback, share, info sheet.
- Register for ACTION_VIEW image/* and video/* so it can be the default gallery.
- Normal delete (system trash on 30+) and Deep delete are separate, clearly labeled actions. No photo editing.

### 2. Deep delete
For each selected item:
1. Overwrite the whole file once with cryptographically secure random bytes (fast CSPRNG stream, e.g. AES-CTR keystream from a random key; NOT java.util.Random, NOT zeros), streamed in chunks, then force to disk (FileChannel.force(true)).
2. Truncate to 0 and, where path access exists, rename to a random name.
3. Delete the file and its MediaStore row; delete its thumbnails (MediaStore thumbnail entries where the API exposes them, and matching files in .thumbnails folders).
4. Verify (file gone, row gone) and show a per-item report: Overwritten ✓/✗, Renamed ✓/✗, Deleted ✓/✗, Thumbnails removed (n). If write access isn't available, fall back to normal delete and report "overwrite skipped" with the reason.
- Similar copies: before confirming, find visually similar copies (resized/recompressed, e.g. WhatsApp "Sent", Downloads, screenshots) with a 64-bit perceptual hash (dHash or pHash) and a Hamming-distance threshold tuned in tests; hashes cached in Room keyed by (uri/path, size, date modified). Show them with previews; the user picks which to include.
- After deletion, show a reminder card: empty other gallery apps' trash, delete cloud copies (Google Photos, manufacturer clouds) and chat-app copies, which the app can't reach.

### 3. Scanner
- Quick scan: MediaStore, including trashed items (API 30+, QUERY_ARG_MATCH_TRASHED).
- Full scan (All files access on 30+, storage permission below): walk every readable directory on every storage volume, skipping the app's own data. Identify media by magic bytes, not extension: JPEG, PNG, GIF, WebP, BMP, HEIC/HEIF/AVIF, MP4/MOV/3GP (ftyp brands).
- Result categories: Trash (MediaStore-trashed, `.trashed-*` files, trash/recycle-bin folders), Thumbnails & caches, Hidden (dot-folders, .nomedia folders), App media (WhatsApp/Telegram etc.), Disguised (media with wrong or no extension), Embedded (JPEGs carved from inside larger files: stream-search FFD8FF…FFD9, validate by decoding bounds, min 64×64, de-duplicate), Orphans (thumbnails/cached images whose perceptual hash matches no photo currently in the gallery = likely remains of deleted photos).
- Runs on Dispatchers.IO with bounded parallelism and streaming reads (never load large files fully into memory); shows progress (files scanned / found); cancelable.
- Results grouped by category with preview, size, location, date; multi-select; actions: Recover (MediaStore-trashed → untrash; others → copy into Pictures/ZeroFrame/Recovered via MediaStore, leaving the original), Deep delete, Ignore. Warn that items recovered from thumbnails are low resolution.

### 4. Vault
- Each file gets its own random key (DEK); content encrypted with a Tink StreamingAead AES-GCM-HKDF template; metadata (original name, date, MIME type) also encrypted; on-disk names random. DEKs live in an encrypted index wrapped by a master key in Android Keystore (non-exportable; StrongBox when available, else TEE). Store everything in noBackupFilesDir.
- Deleting one item: delete its ciphertext and DEK, then rotate: create a new Keystore master key, re-wrap the remaining DEKs, write the new index atomically (temp file → fsync → rename), then delete the old Keystore key. A crash at any point MUST NOT lose the remaining items.
- "Destroy vault": delete the Keystore key(s) first (instant crypto-shred), then the files. Two-step confirmation.
- Input: in-app camera (CameraX, photos only, captured to memory with OnImageCapturedCallback and encrypted before writing) and import from the gallery, which then offers Deep delete of the original plus its similar copies.
- Viewing decrypts into memory only (downsampled decoding for large images); videos play through a Media3 DataSource that decrypts on the fly (Tink seekable decrypting channel). Thumbnails kept in memory only.
- Lock with BiometricPrompt + device-credential fallback (follow androidx.biometric's per-API authenticator rules), auto-lock when the app goes to background, FLAG_SECURE on all vault screens.
- android:allowBackup="false", plus fullBackupContent / dataExtractionRules excluding everything.

### 5. Free-space wipe
- Foreground service with notification, progress, cancel and partial wake lock; starts only when charging or battery ≥ 30%.
- Fill free space on the chosen volume (fill files in the app's own directories on that volume: filesDir for internal, getExternalFilesDirs for SD cards) with fast CSPRNG data in large chunked files, fsync, until free space reaches a safety margin (default: the larger of 500 MB or 2% of the volume; never push the device into its low-storage state), then delete the fill files.
- ALWAYS clean up fill files: on finish, cancel, failure, low-storage broadcast, and on next app start after a crash.
- Explain before starting: takes a long time, causes slight flash wear, meant for occasional use, not after every delete.

### 6. Settings & About
All files access status + button, theme, language, a "What deep delete can and can't guarantee" screen, open-source licenses, link to github.com/Numanpaf885/ZeroFrame (via intent; no network code).

## Repository
- One commit per logical step with clear messages.
- LICENSE: GPL-3.0-or-later. README.md (English) + README.es.md: features, screenshot placeholders, how to install the APK from GitHub Releases, every permission and why, honest "Limits" section (flash memory, Android encryption/TRIM, other apps' private folders, cloud and chat copies, no root), build instructions. Also SECURITY.md, CONTRIBUTING.md, .github/ISSUE_TEMPLATE/bug_report.yml (device model, Android version, manufacturer skin), fastlane/metadata/android/en-US and es-ES, .gitignore (local.properties, *.jks, *.keystore, *.p12, build outputs).
- release.yml (on tag v*): R8-minified release APK signed with a keystore from secrets (KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD); attach the APK + SHA-256 checksum to a GitHub Release.
- Signing key (milestone 6): generate the release keystore (keytool if a JDK exists, otherwise openssl PKCS12) with strong random passwords, keep it OUTSIDE the repo folder, NEVER commit it, set the four secrets with `gh secret set`. Then tell me exactly how to back up the keystore and passwords (if you're in a temporary cloud environment, print the base64 keystore and passwords once so I can save them). Explain that losing them means future updates won't install over old versions.

## Tests (required)
- Unit: magic-byte detection; JPEG carving from a synthetic blob; perceptual hash (resized copy matches, different image doesn't); wipe safety-margin math with fake storage stats; atomic index write and crash recovery.
- Instrumented (CI emulators): Deep delete on a test-created image (bytes overwritten before deletion via a test hook, file gone, MediaStore row gone, thumbnail gone); Vault round trip, tamper detection (one flipped byte fails), rotation (a saved copy of the old index can't be decrypted after deleting an item), destroy; free-space wipe with a 50 MB test cap.
- NEVER run deep delete, scanner actions or free-space wipe against real user files or a physical device during development: only emulators and test-created files.

## Milestones
0. Setup: SPEC/CLAUDE/PROGRESS files, project skeleton, version catalog, manifest + permissions, navigation with empty screens, ci.yml, LICENSE, README stub. CI green and ZeroFrame-debug artifact produced.
1. Gallery + permission matrix.
2. Deep delete + similar-copies finder + report.
3. Scanner.
4. Vault.
5. Free-space wipe.
6. Polish: Spanish translations, adaptive layouts, accessibility (TalkBack labels, 48 dp touch targets), settings/about, R8 release build, release.yml + signing secrets, final READMEs, fastlane metadata.

After each milestone: both CI jobs green, PROGRESS.md updated, then print "✅ Milestone N — <what works>" with the run URL and results. Then continue to the next milestone.

## Stop and ask me before
- adding a dependency, permission or feature not listed here, or changing minSdk, the license or any decision in "Context"
- deleting or modifying anything outside the project folder
- force-pushing, rewriting history, deleting branches, changing repo visibility or deleting the repo
- creating the first release tag (v0.1.0)

## Stop conditions
- git/gh missing or not logged in → give me the exact steps, stop.
- The same CI failure survives 3 genuinely different fixes → stop, show the error and what you tried.
- Context or usage running low → push your work, write the exact next step (and branch) in PROGRESS.md, stop and tell me to start a new session with: "Read CLAUDE.md, docs/SPEC.md and docs/PROGRESS.md in github.com/Numanpaf885/ZeroFrame, then continue."
- Milestone 6 done → stop with a final summary: what works, CI results per API level, known limitations, where to download the APK, and ask me whether to tag v0.1.0.
