# Meridian — overnight report

**Date:** 2026-12-24/25 (UTC)
**Branch:** `arena/44c6fefa-meridian` → merged to `main` via PR #6
**Status:** Stage 1–6 complete. CI green; GitHub Pages deployed (`51801289066`). Published APK unchanged at v4.

## What happened

### Stage 1 — launch crash fixed, real CI established
- Reproduced the fatal launch crash in a real API 34 x86_64 emulator and traced it from logcat to `ui/BlobOverlay.kt:92`: `java.lang.IllegalArgumentException: ending radius must be > 0` in `android.graphics.RadialGradient.<init>` when the appear animation started at `0f`. Clamped both the base and glow radii to `>= 1f` (`4535363`). Issue #5 holds the full diagnostic trail.
- Built a real Gradle 8.9 / AGP 8.7.3 / Kotlin 2.0.21 / Compose BOM 2024.10.01 project with 19 JVM unit tests, an instrumentation smoke test, deterministic AVD bootstrap (KVM chown, `image.sysdir.1`, notification pre-grant), and `scripts/emulator_smoke.sh` that cold-launches both debug and R8 release builds and dumps filtered logcat.

### Stage 2 — "event horizon" redesign
- Near-black `#08090C`, warm ivory `#F3EFE6`, amber `#E9A24B`, rare cool blue `#6D9EC7`; matching paper/ink light theme; seven bundled SIL OFL static TTFs (Space Grotesk 500/700, Inter 400/500/600, JetBrains Mono 400/500) with licences in `docs/`.
- Rebuilt Orbit (five depth rings, ambient halo, drifting luminous arcs, pinch zoom, tap ripple, cluster counts), FillingBar (liquid gradient, glowing edge, 25/50/75% ticks, rolling tabular digits, 24 h expansion ramp), ListView (Today / This Week / Later + collapsible Past, swipe complete/delete with undo), MonthView (busy-day heat, selected-day bars), EventEditor (quick chips, pickers, live preview), BlobOverlay (audio-reactive fluid with zero-radius guard), SettingsPanel and MainActivity (onboarding, search/filters, detail sheet, day sheet, cluster dialog, adaptive icon, splash scoped to `values-v31`, widget styling, edge-to-edge, haptics, predictive back).
- Fixed compile and resource blockers found by CI: non-framework `android:postSplashScreenTheme` removed, splash attrs scoped to `values-v31`, missing Compose imports/parameter mismatches, `LocalDate.plusDays(Long)`, `PointerInputScope.size` Float conversion, `RadialGradient` LongArray colors.

### Stage 3 — on-device features
- `model/QuickAddParser.kt`: natural language → Draft preview ("Dentist tomorrow 15:00", "Call mom in 2 hours", "Review at 4pm tomorrow", ISO dates, weekdays, next week/month/year, category guessing); span blanking preserves regex indices across patterns.
- Notification snooze 10 m / 1 h (`SnoozeReceiver`), pinned event on the main filling bar, JSON-backed event templates, duplicate event, and 1080 × 1350 countdown share card (`ui/ShareCard.kt`, `FileProvider`).

### Stage 4 — spectacular website
- Full-bleed interactive orbit hero with huge display typography and hover/tap node labels; GSAP 3.12.5 (pinned CDN) scroll story with pinned device mockup and scroll-driven filling bar; interactive lab (audio blob with Web Speech API, 10 s → 10 y time slider, category highlight chips).
- Download page resolves the newest APK from `latest.json` and the public GitHub contents API, showing version, size, SHA-256, install steps and v2 certificate fingerprint.
- Fixed every footer "Repository" link to `https://github.com/Cooreo/meridian`, added inline SVG favicon, OG/Twitter metadata and staged bundled OFL fonts in `pages.yml`.
- Replaced the stylized PIL mockups with genuine Android 14 emulator captures.

### Stage 5 — quality loop
- `scripts/capture_screens.py` drives the real app via uiautomator (dark mode, 1080 × 2160, animations disabled), seeds five events through Quick Add and captures onboarding, voice blob, orbit, list, month, settings and editor (`docs/assets/screens/device/`).
- `scripts/site_check.py` renders all four pages in headless Chrome at 360 px and 1440 px (`docs/assets/screens/web/`): **BROWSER CONSOLE CLEAN**.
- Two full inspection passes fixed mobile nav overflow, section vertical spacing (the `.wrap` shorthand had overridden `section` padding), hero text/orbit legibility, reveal readability, and "board review" → WORK category guessing.

## Verification
- Final PR check `51800092218`: **success** — debug + R8 release assemble, 19/19 JVM tests pass, API 34 x86_64 emulator `DEBUG LAUNCH OK`, `RELEASE LAUNCH OK`, `SMOKE PASS`, no `FATAL EXCEPTION`, `BROWSER CONSOLE CLEAN`.
- GitHub Pages deployment `51801289066`: **success**, serving the new site at https://cooreo.github.io/meridian/.
- Diagnostics and crash history on issue #5.

## Release state / constraints respected
- `app/release/` untouched: `meridian-v4.apk` (19,296,053 B, versionCode 4 / 4.0, SHA-256 `d9cb8ee915bf6e473e7a7ed28d60e2bd24eb4d247a0c34b598dbb4d8c28db34c`), cert SHA-256 `b403a5cab6e4c59db237171cd2b480a4035f12aee22d5ab5b578d2550a60354d`, 0 unresolved DEX refs; `latest.json` matches v4.
- No signing key was generated or committed (`app/keys/` absent). The next signed APK requires restoring the existing key from offline backup and running `scripts/release.sh 5 5.0`; do not reuse a newly generated key or overwrite v4.

## Known limits
- TTS timing: cached WAV onset is 40–90 ms in design; real device playback latency was not measured.
- Device captures come from an Android 14 x86_64 emulator (dark mode, 1080 × 2160), not physical hardware; light theme, landscape/tablet, large font and reduced-motion combinations were verified by code and unit tests rather than exhaustive device sweeps.
- Site animations use GSAP from jsDelivr; when the CDN is unavailable, CSS/JS fallbacks keep navigation and demos functional.
