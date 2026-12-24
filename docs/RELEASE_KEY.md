# Signing key and anti-conflict policy

`app.meridian.calendar` is a permanent, unique applicationId. Every published APK is signed with **one release key** so Android treats every update as an in-place upgrade and preserves on-device events and settings.

- Keystore (local, **not in Git**): `app/keys/meridian-release.jks`
- Alias: `meridian-release`
- Key algorithm: RSA 3072, SHA384withRSA, valid 10,000 days (~27 years)
- Certificate SHA-256: `a033f9852b99772134c968c51da9f5b3bba189672123cab110ed754c928d9c0c`
- Subject: `CN=Meridian, OU=Applications, O=Meridian, L=Warsaw, ST=Mazovia, C=PL`

## Backup — do this now

1. Copy `app/keys/meridian-release.jks` to at least two durable locations outside this repository (e.g. an encrypted password manager attachment and offline encrypted storage).
2. Store the keystore password and key password in the same password manager entry. They are deliberately absent from the repository; supply them to `scripts/release.sh` via `MERIDIAN_STOREPASS` and `MERIDIAN_KEYPASS`.
3. **Losing this key means you can never publish another update that installs over existing Meridian installations.** Android will refuse an APK with a different signature under the same package name.
4. Never commit `app/keys/`, `*.jks` or `*.keystore` (enforced by `.gitignore`), and never publish a debug-signed APK.

## Installer gates

`scripts/release.sh` refuses to place an APK if applicationId, versionCode, size (<100 MB), v2 signature, or certificate identity differs from v1. In the app, `UpdateChecker.verifyCandidate()` checks package name, certificate SHA-256 set, and strictly higher versionCode before `ACTION_VIEW` install is offered. If the signature does not match, Meridian explains the situation and recommends exporting a backup rather than asking the user to uninstall.
