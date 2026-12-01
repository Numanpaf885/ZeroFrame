# ZeroFrame

**Español:** [README.es.md](README.es.md)

ZeroFrame is an open-source privacy gallery for Android. It helps you find and delete photos and
videos, including copies that other apps and Android keep behind your back. It has a deep delete
that tries to overwrite files before removing them, a scanner for leftover copies, an encrypted
vault, and a free-space wipe. The app has no network access: it cannot send your files or data
anywhere.

## Features

- **Gallery.** Browse your photos and videos on the device.
- **Deep delete.** Overwrites each selected file once with random data, forces it to disk,
  truncates and renames it, deletes it, and removes the thumbnail copies Android keeps of it. The
  report shows which steps worked. Nothing is deleted unless you select it and confirm.
- **Similar copies.** Finds photos that look alike, so you can choose which similar copies to deep
  delete as well.
- **Scanner.** Looks for leftover photos and videos in the places a no-root recovery app can read.
  It sorts what it finds into these categories:
  - **Trash:** items in the system trash, trashed files and recycle-bin folders.
  - **Thumbnails & caches:** small copies kept by Android or apps.
  - **Hidden:** media in hidden folders or folders marked `.nomedia`.
  - **App media:** media kept by other apps.
  - **Disguised:** photos and videos with a wrong or missing extension.
  - **Embedded:** JPEG images found inside other files.
  - **Orphans:** thumbnails and cached images that match no photo in your gallery.
- **Vault.** Keeps photos and videos encrypted on the device, locked with biometrics or the
  screen lock. Photos can also be taken with the in-app camera straight into the vault. Each file
  has its own key, wrapped by a master key in the Android Keystore. Deleting a vault item destroys its key. This does
  not remove copies that were made before the file entered the vault.
- **Free-space wipe.** Overwrites the free space on the device with random data. It runs as a
  foreground service with a progress notification. See the [Limits](#limits) section.
- **Settings.** Storage access status, including whether "All files access" is allowed, theme,
  language, open-source licenses and the app version.

## Screenshots

<!-- screenshot: gallery -->
<!-- screenshot: deep-delete -->
<!-- screenshot: scanner -->
<!-- screenshot: vault -->
<!-- screenshot: wipe -->

Screenshots will be added in a future update.

## Install

1. Download the APK from the [releases page](https://github.com/Numanpaf885/ZeroFrame/releases).
2. Download the `.sha256` file attached to the same release, into the same folder as the APK.
3. Check the APK's SHA-256 checksum. On Linux or macOS, run:

   ```sh
   sha256sum -c ZeroFrame-v0.1.0.apk.sha256
   ```

   Each release has `ZeroFrame-<version>.apk` and `ZeroFrame-<version>.apk.sha256`; use the version
   you downloaded (`v0.1.0` above is an example). On macOS use `shasum -a 256 -c` instead of
   `sha256sum -c`. The command must report `OK`.
   If it does not, do not install the APK.
4. Open the APK on your phone. Android will ask you to allow installing apps from unknown sources
   for the app you used to open the file (for example, your browser or file manager). Allow it only
   if you trust the source.

ZeroFrame supports Android 7.0 (API 24) to Android 17. It does not need Google Play Services.

## Permissions

ZeroFrame asks only for the permissions it needs. Most of them depend on the Android version. The
app works with fewer permissions, but some features are then limited.

| Permission | Android versions | Why |
| --- | --- | --- |
| `READ_EXTERNAL_STORAGE` | Android 7–12 (API 24–32) | Show photos and videos, and run the scanner. |
| `WRITE_EXTERNAL_STORAGE` | Android 7–10 (API 24–29) | Deep delete and recovery write files directly. |
| `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` | Android 13 and later | Show photos and videos, and run the scanner. |
| `READ_MEDIA_VISUAL_USER_SELECTED` | Android 14 and later | Works with "selected photos only" access. A banner offers to select more or allow all. |
| `MANAGE_EXTERNAL_STORAGE` ("All files access") | Android 11 and later, optional | Full deep delete (overwrite and rename by path, remove `.thumbnails` copies) and the full scan. Without it, Android asks for consent per batch and only the quick scan runs. |
| `POST_NOTIFICATIONS` | Android 13 and later | Shows the progress notification of the free-space wipe. |
| `CAMERA` | All supported versions | The in-app vault camera. Photos go straight into the vault, encrypted in memory. |
| `USE_BIOMETRIC` (and `USE_FINGERPRINT`, added by the `androidx.biometric` library for older devices) | All supported versions | Lock and unlock the vault. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | All supported versions | The free-space wipe runs as a foreground service. |
| `WAKE_LOCK` | All supported versions | Keeps the CPU awake during the wipe. |

ZeroFrame removes the `INTERNET` permission from its build, so the app has no network access at
all. The app has no analytics, no ads, no crash reporting, and no Firebase or Google Play Services.
The build also strips the related network permissions (`ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`,
`CHANGE_NETWORK_STATE`).

## Limits

ZeroFrame is not a guarantee that data is gone. Please read these limits before you rely on it.

- **Flash memory.** Phones store data in flash memory. Overwriting a file does not guarantee that
  the old physical cells are overwritten, because the storage controller can move data around
  (wear leveling) and keeps spare areas (over-provisioning).
- **Encryption and TRIM.** Android encrypts user storage, and TRIM erases freed blocks over time.
  These protect deleted data at the storage level, but they work on their own schedule, not when
  you delete a file.
- **Copies.** Deleted photos survive mainly as copies: in trash folders, thumbnail caches, hidden or
  app folders, chat apps, and cloud backups. ZeroFrame can only act on the copies on your phone that
  it can reach.
- **Other apps' folders.** On Android 11 and later the app cannot read other apps' private folders
  (`Android/data` and `Android/obb`).
- **Cloud and other devices.** ZeroFrame cannot reach copies on servers, in cloud backups, or on
  other people's phones.
- **No root.** ZeroFrame has no root features.
- **Scanner results.** The scanner looks where no-root recovery apps can look. "The scanner finds
  nothing" roughly means "a no-root recovery app finds nothing too". It does not prove that no copy
  exists.
- **Free-space wipe.** It overwrites free space with random data. The same flash memory limits apply.
- **Vault.** The vault is protected by the screen lock. Anyone who can unlock your phone can open
  the vault.

## Building

You need JDK 17 or later and the Android SDK.

```sh
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`.

To run the unit tests and lint:

```sh
./gradlew testDebugUnitTest lintDebug
```

Instrumented tests run on Android emulators in GitHub Actions. The workflow is
[`.github/workflows/ci.yml`](.github/workflows/ci.yml) and runs them on API 24, 26, 29, 30, 33, 34
and 37.

During development, never run deep delete, scanner actions or the free-space wipe against the files
on a real phone. Test these features only on emulators, with files that the test itself creates.

### Release builds (maintainers)

Releases are automatic: when CI passes on `main` and the `versionName` in `app/build.gradle.kts`
has no release yet, the release workflow builds an R8-minified APK, signs it with a keystore stored
in repository secrets, creates the tag `v<versionName>` and attaches the APK and its SHA-256 checksum
to a GitHub Release. To publish a new version, raise `versionCode` and `versionName`. Pushing a tag
that starts with `v` also publishes.

You can also start it from the Actions tab (Release → Run workflow): enter a tag such as `v0.1.0` to
create that tag on the chosen commit and publish, or leave it empty for a dry run that only checks
that the signing secrets work.

The workflow needs these repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`
and `KEY_PASSWORD`. To create the keystore and the secrets:

```sh
mkdir -p ~/zeroframe-keys && cd ~/zeroframe-keys   # outside the repository
keytool -genkeypair -v -keystore zeroframe-release.jks -alias zeroframe \
  -keyalg RSA -keysize 4096 -validity 10000

openssl base64 -A -in zeroframe-release.jks > keystore.b64   # works on Linux and macOS
gh secret set KEYSTORE_BASE64 --repo Numanpaf885/ZeroFrame < keystore.b64
gh secret set KEYSTORE_PASSWORD --repo Numanpaf885/ZeroFrame
gh secret set KEY_ALIAS --repo Numanpaf885/ZeroFrame --body zeroframe
gh secret set KEY_PASSWORD --repo Numanpaf885/ZeroFrame
rm keystore.b64
```

Keep `zeroframe-release.jks` outside the repository, and make at least one offline backup of it and
of its passwords. If the keystore is lost, updates cannot be installed over existing installs, and
users would have to uninstall the app first.

## Privacy

ZeroFrame does not collect data. It has no accounts, no analytics, no ads and no network access.
Your photos, videos and vault contents stay on your device.

## License

ZeroFrame is free software, licensed under the
[GNU General Public License v3.0 or later](LICENSE) (GPL-3.0-or-later).
