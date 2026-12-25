# Signing key and anti-conflict policy

`app.meridian.calendar` is a permanent, unique applicationId. Every published APK is signed with **one release key** so Android treats every update as an in-place upgrade and preserves on-device events and settings.

- Keystore (local, **not in Git**): `app/keys/meridian-release.jks`
- Alias: `meridian-release`
- Key algorithm: RSA 3072, SHA384withRSA, valid 10,000 days (~27 years)
- Certificate SHA-256 (v4+): `b403a5cab6e4c59db237171cd2b480a4035f12aee22d5ab5b578d2550a60354d`
- Pinned certificate SHA-256: `app/release/signing-cert.sha256` (checked by `scripts/release.sh`)
- Subject: `CN=Meridian, OU=Applications, O=Meridian, L=Warsaw, ST=Mazovia, C=PL`

## Certificate rotation at v4

v1–v3 were signed with certificate `a033f9852b99772134c968c51da9f5b3bba189672123cab110ed754c928d9c0c`, whose keystore was not preserved in the workspace. v1–v3 also shipped with an incomplete AndroidX dependency set (84 unresolved non-framework class references in DEX), so they are withdrawn as broken builds. v4 is therefore signed with the new permanent key above. If you have the original `meridian-release.jks` backed up, place it at `app/keys/meridian-release.jks` and re-run `scripts/release.sh 4 4.0` with `app/release/signing-cert.sha256` temporarily removed to restore the old certificate.

Any device that somehow installed v1–v3 and wants to move to v4 must uninstall first (Android refuses an update signed by a different certificate); export a JSON backup from Settings beforehand.

## Backup — do this now

1. Copy `app/keys/meridian-release.jks` to at least two durable locations outside this repository (e.g. an encrypted password manager attachment and offline encrypted storage).
2. Store the keystore password and key password in the same password manager entry. They are deliberately absent from the repository; supply them to `scripts/release.sh` via `MERIDIAN_STOREPASS` and `MERIDIAN_KEYPASS`.
3. **Losing this key means you can never publish another update that installs over existing Meridian installations.** Android will refuse an APK with a different signature under the same package name.
4. Never commit `app/keys/`, `*.jks` or `*.keystore` (enforced by `.gitignore`), and never publish a debug-signed APK.

## Installer gates

`scripts/release.sh` refuses to place an APK if applicationId, versionCode, size (<100 MB), v2 signature, DEX completeness, or certificate identity against `app/release/signing-cert.sha256` fails. In the app, `UpdateChecker.verifyCandidate()` checks package name, certificate SHA-256 set, and strictly higher versionCode before `ACTION_VIEW` install is offered. If the signature does not match, Meridian explains the situation and recommends exporting a backup rather than asking the user to uninstall.
