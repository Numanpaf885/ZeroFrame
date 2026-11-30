# Contributing to ZeroFrame

Thank you for wanting to help. ZeroFrame is a privacy app, so the rules below are strict. Please read
them before you open a pull request.

## Build and test

You need JDK 17 or later and the Android SDK.

```sh
./gradlew assembleDebug                  # debug APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest lintDebug    # unit tests and lint
```

Instrumented tests run on Android emulators in GitHub Actions
([`.github/workflows/ci.yml`](.github/workflows/ci.yml)), on API 24, 26, 29, 30, 33, 34 and 37.

Destructive features (deep delete, scanner actions and the free-space wipe) are tested only on
emulators, with files that the test itself creates. Never run them against files on a real phone,
including your own phone during development.

## Project rules

These rules are not optional. A pull request that breaks one will not be merged.

- **No network.** Do not add network code, and do not add the `INTERNET` permission or any other
  network permission. The merged manifest must not contain network permissions. CI checks this.
- **Dependencies.** Use free and open-source dependencies only, and keep them compatible with
  F-Droid. Ask in an issue before you add a dependency.
- **Cryptography.** Never write custom cryptographic code. Use the Android Keystore and Google Tink
  only.
- **Strings.** Every user-facing string goes in both `app/src/main/res/values/strings.xml` (English)
  and `app/src/main/res/values-es/strings.xml` (Spanish). Do not hard-code text in the UI.
- **Confirmation for destructive actions.** Every destructive action needs a confirmation dialog
  that shows the number of items it will affect.
- **Honest wording.** Describe what the app really does. Never write claims such as "100%
  unrecoverable", "military grade", "guaranteed" or "untraceable", in code, strings, docs or commit
  messages. Say which steps succeeded, and do not hide failures.
- **Permissions and dependencies need discussion.** Ask in an issue before you add a permission or a
  dependency, or change the minimum Android version.
- **Code style.** Follow the official Kotlin code style.
- **Commits.** Make one logical change per commit, with a clear message.
- **Pull requests.** Open pull requests against `main`. CI must be green before review.

## Testing destructive features

- Test deep delete, scanner actions and the free-space wipe only on emulators.
- Create the test files inside the test, and delete only those files.
- Never test against your personal photos, your personal folders, or a real device.

## Opening a pull request

1. Open an issue first for anything large, for a new permission, or for a new dependency.
2. Create a branch from `main`.
3. Make your change, with tests where they make sense.
4. Run `./gradlew testDebugUnitTest lintDebug` locally, and check that CI is green.
5. Open the pull request against `main`. Describe what changed and why, and how you tested it.

## Security issues

Do not report security problems in a public issue or pull request. See [SECURITY.md](SECURITY.md).
