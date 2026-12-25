# Verification record

## Verified in this environment

- **APK structure and signing** (`scripts/release.sh`, `apksigner`, `aapt2 dump badging`):
  - `app/release/meridian-v1.apk` — 18,214,563 bytes, versionCode 1 / versionName 1.0
  - `app/release/meridian-v2.apk` — 18,218,659 bytes, versionCode 2 / versionName 2.0
  - `app/release/meridian-v4.apk` — 19,296,053 bytes, versionCode 4 / versionName 4.0, SHA-256 `d9cb8ee915bf6e473e7a7ed28d60e2bd24eb4d247a0c34b598dbb4d8c28db34c`
  - All four: `app.meridian.calendar`, minSdk 26, targetSdk 35, v2 signature true, one signer, well below GitHub's 100 MB limit. v1–v3 share certificate `a033f9852b99772134c968c51da9f5b3bba189672123cab110ed754c928d9c0c`; v4 uses the new permanent certificate `b403a5cab6e4c59db237171cd2b480a4035f12aee22d5ab5b578d2550a60354d` (see `docs/RELEASE_KEY.md`).
  - **DEX completeness** (`scripts/check_dex.py`): v1, v2 and v3 all had **84 unresolved non-framework class references** — including `androidx.arch.core.executor.ArchTaskExecutor`, `androidx.collection.ArraySet`/`ScatterMap`/`IntList`, `androidx.emoji2.text.EmojiCompat`, `androidx.customview.poolingcontainer.PoolingContainer`, `androidx.tracing.Trace`, `androidx.lifecycle.Lifecycling`/`MutableLiveData`, `androidx.concurrent.futures.ResolvableFuture`, `androidx.versionedparcelable.VersionedParcel`, `kotlinx.coroutines.android.HandlerDispatcher`, `com.google.common.util.concurrent.ListenableFuture`, and library `R$*` classes. This is the diagnosed cause of the v3 install/boot failure, and it was present in v1/v2 as well. v4 bundles the complete AndroidX dependency graph: 2 DEX files, 13,297 defined classes, **0 unresolved non-framework references**.
- **Release gate** rejects wrong applicationId, wrong versionCode, >100 MB, failed v2 signature, unresolved DEX class references, or a certificate differing from `app/release/signing-cert.sha256`.
- **Date and progress logic** (JVM unit checks against `model/Event.kt`): 10-second event progress 0% → 50% → 100%; 10-year event formatting and progress; Europe/Warsaw DST spring-forward day (23 hours) and wall-time preservation; yearly leap-day (Feb 29 → Feb 28 → Feb 29); daily recurrence across DST; repeating-event progress anchoring to the previous occurrence; numeric version comparison (v10 &gt; v2).
- **Website links and assets**: all local links are subpath-relative (`./index.html`, `./app/release/...`, `./docs/...`); `app/release/latest.json` and the GitHub contents API both resolve the newest APK.

## Could not be verified in this environment

No Android emulator or physical device is available (no `/dev/kvm`, no system image, no `adb` device, and Google's download hosts are unreachable from this sandbox). Consequently the following require testing on an Android device and are reported as **unverified**:

- Runtime UI rendering, 60 fps frame pacing, haptic feedback, dark/light theme switching, font scaling and reduced-motion behaviour.
- Live TTS latency on a mid-range phone. The app exposes its measurement in Settings → Voice engine (`lastSource`, `lastLatencyMs`), but no numeric hardware measurement was taken here. The comparison in `docs/TTS.md` is based on asset sizes, licence review and typical engine characteristics.
- Exact alarms firing while closed and after reboot, notification delivery, and home-screen widget updates.
- A physical install, first boot, and in-app update with data survival. Only v4 is recommended for installation; v1–v3 are withdrawn. Because v4 uses a new certificate, any v1–v3 install must be uninstalled (with a JSON backup exported first). Device install/boot of v4 still needs testing on hardware or an emulator.
- Page transition timing and interactive demos in a browser against the live Pages URL (verified by code inspection and asset checks only).

## Screenshots

The five images in `docs/assets/screens/` are layout-faithful visual renders generated from the application's Compose palette, metrics and component geometry. They are **not** device captures; once a device is available they should be replaced with real screenshots.

- **v3 changes retained in v4**: exact alarm cancellation tracks scheduled alarm request codes in on-device preferences; the progress bar duplicate text layer uses the measured full container width instead of scaling beyond parent constraints (prevents layout failures at very small progress fractions such as a ten-year event).
- **v4 fix**: complete AndroidX/library dependency closure compiled into DEX; v1–v3 are superseded and should not be installed.
