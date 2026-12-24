# Verification record

## Verified in this environment

- **APK structure and signing** (`scripts/release.sh`, `apksigner`, `aapt2 dump badging`):
  - `app/release/meridian-v1.apk` — 18,214,563 bytes, versionCode 1 / versionName 1.0
  - `app/release/meridian-v2.apk` — 18,218,659 bytes, versionCode 2 / versionName 2.0
  - `app/release/meridian-v3.apk` — 18,218,659 bytes, versionCode 3 / versionName 3.0
  - All three: `app.meridian.calendar`, minSdk 26, targetSdk 35, v2 signature true, one signer, identical certificate SHA-256 `a033f9852b99772134c968c51da9f5b3bba189672123cab110ed754c928d9c0c`, well below GitHub's 100 MB limit.
  - DEX contents include all application classes (`MainActivity`, `FillingBar`, `BlobOverlay`, `OrbitView`, `MonthView`, `EventEditor`, `SettingsPanel`, `AndroidTtsEngine`, `UpdateChecker`, `NextEventWidget`, `ReminderScheduler`, `MeridianEvent`) and `androidx.compose.material3`.
- **Release gate** rejects wrong applicationId, wrong versionCode, >100 MB, failed v2 signature, or a certificate differing from v1.
- **Date and progress logic** (JVM unit checks against `model/Event.kt`): 10-second event progress 0% → 50% → 100%; 10-year event formatting and progress; Europe/Warsaw DST spring-forward day (23 hours) and wall-time preservation; yearly leap-day (Feb 29 → Feb 28 → Feb 29); daily recurrence across DST; repeating-event progress anchoring to the previous occurrence; numeric version comparison (v10 &gt; v2).
- **Website links and assets**: all local links are subpath-relative (`./index.html`, `./app/release/...`, `./docs/...`); `app/release/latest.json` and the GitHub contents API both resolve the newest APK.

## Could not be verified in this environment

No Android emulator or physical device is available (no `/dev/kvm`, no system image, no `adb` device, and Google's download hosts are unreachable from this sandbox). Consequently the following require testing on an Android device and are reported as **unverified**:

- Runtime UI rendering, 60 fps frame pacing, haptic feedback, dark/light theme switching, font scaling and reduced-motion behaviour.
- Live TTS latency on a mid-range phone. The app exposes its measurement in Settings → Voice engine (`lastSource`, `lastLatencyMs`), but no numeric hardware measurement was taken here. The comparison in `docs/TTS.md` is based on asset sizes, licence review and typical engine characteristics.
- Exact alarms firing while closed and after reboot, notification delivery, and home-screen widget updates.
- A physical v1 → v2 in-app update with data survival. Both signed APKs are published on main with matching certificates and the verifier checks package name, certificate and higher versionCode before installation; the end-to-end install and data survival check still needs a device.
- Page transition timing and interactive demos in a browser against the live Pages URL (verified by code inspection and asset checks only).

## Screenshots

The five images in `docs/assets/screens/` are layout-faithful visual renders generated from the application's Compose palette, metrics and component geometry. They are **not** device captures; once a device is available they should be replaced with real screenshots.

- **v3 fixes**: exact alarm cancellation now tracks scheduled alarm request codes in on-device preferences; the progress bar duplicate text layer uses the measured full container width instead of scaling beyond parent constraints (prevents layout failures at very small progress fractions such as a ten-year event).
