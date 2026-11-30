# Security policy

## Reporting a vulnerability

Please report security problems privately. Do not open a public issue, pull request or discussion
for a security problem.

Use GitHub's private reporting form:

https://github.com/Numanpaf885/ZeroFrame/security/advisories/new

You can also reach it from the repository's **Security** tab, under **Report a vulnerability**.

Include what you need to reproduce the problem: the ZeroFrame version, the Android version and
device, the steps, and what you expected to happen. Please remove personal data (photos, file names,
account details) from any logs or screenshots you send.

This is a small open-source project run by volunteers, so we cannot promise fixed response times.
We read every report and will reply as soon as we can. We do not offer a bug bounty.

## Scope

These areas are in scope:

- **Deep delete.** Any way that ZeroFrame deletes, overwrites or renames a file the user did not
  select, or leaves a file it reports as deleted still readable by ZeroFrame.
- **Scanner.** Any way that a scanner action touches files outside what the user selected, or that
  leaks scanned content outside the app.
- **Vault crypto.** The vault encrypts each file with its own Tink `StreamingAead` key
  (AES-GCM-HKDF). Each file key is wrapped by a master key in the Android Keystore. Deleting a vault
  item rotates or destroys the keys (crypto-shredding). Plaintext must never be written to disk:
  no temporary files, thumbnails or caches. A report that shows any of this failing is in scope.
- **Network.** Any code path that opens a network connection, or any merged manifest that gains a
  network permission. ZeroFrame must not use the network.

## Out of scope

- Devices that are rooted, or that run a modified Android build.
- Attackers who know or can obtain the screen lock of the device. The vault is protected by the
  screen lock, so anyone who can unlock the phone can open it.
- Flash-level forensics: recovering data from physical memory cells, wear-leveling areas or
  over-provisioned storage. The app's documentation explains these limits.
- Recovering copies held by other apps, cloud backups, chat services or other people's devices.
- Problems in third-party libraries that are not reachable through ZeroFrame. Please report those to
  the library's own project.

Thank you for helping keep ZeroFrame and its users safe.
