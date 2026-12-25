# Meridian

A formal, futuristic event horizon for Android. Built with Kotlin and Jetpack Compose (Material 3), Meridian keeps every event on your device and presents time as a single continuous progress toward what comes next.

- **Package:** `app.meridian.calendar` (permanent, unique applicationId)
- **Minimum Android:** 8.0 (API 26); target SDK 35
- **Distribution:** signed APK only, published in [`app/release/`](app/release/)
- **Website:** https://cooreo.github.io/meridian/

## Core ideas

- **Signature filling progress bar** — a full-width bar for the next event. The entire bar is the progress indicator from 0% at creation to 100% at the event instant (or from the previous occurrence for repeating events). Title, date and time remaining are drawn in both regions so they stay legible over filled and unfilled parts. Within the last 24 hours it smoothly expands into a larger panel with a live `h:m:s` countdown; at zero it shows a completed state, then hands over to the next event.
- **Orbit home** — "Now" at the centre, event nodes on five temporal rings (Today, This Week, This Month, This Year, Beyond) moving inward as dates approach. Node size reflects importance, colour reflects category, crowded sectors cluster.
- **List and Month** — chronological full-width filling bars with a separate past section, and a month grid marking busy and important days.
- **Voice assistant** — on a fresh open, an audio-reactive fluid blob speaks one short line with synchronized subtitles. It never blocks the app (tap to dismiss). Settings allow muting the voice (subtitles remain), disabling the visual, and changing the form of address (default `"Boss"`).
- **Exact reminders** — seconds-away reminders using `setExactAndAllowWhileIdle`, re-armed after reboot, time changes and package replacement, with high-importance notifications, notification snooze (10 m / 1 h) and subtle haptics.
- **Quick add from text** — "Dentist tomorrow 15:00", "Call mom in 2 hours", "Flight to Rome 2027-01-10 08:30": parsed on-device with a preview before saving.
- **Focus and sharing** — pin one event to the main filling bar, save event templates, duplicate an event, or share a 1080 × 1350 countdown card image.
- **Near-black / amber design** — bundled SIL OFL static fonts (Space Grotesk, Inter, JetBrains Mono), warm ivory on `#08090C`, restrained amber accent, matching paper light theme, reduced-motion and system font-size respect.
- **Home screen widget**, search, category filters, JSON backup export/import, onboarding, pinch-zoom orbit and swipe-to-complete/delete list with undo.
- **In-app updates** — checks the public GitHub contents API for `/app/release/` on launch and on demand. Numeric version comparison (`v10 > v2`), signature and package verification before offering install, no embedded tokens, silent failure offline or when rate-limited.

## Privacy

No accounts, analytics, ads or cloud sync. Events, settings and generated speech cache stay on the device. The only outbound request is the unauthenticated update check to the public GitHub contents API.

## Building and releasing

`scripts/release.sh <versionCode> <versionName>` builds, signs with the permanent release key, verifies applicationId, versionCode, APK size (<100 MB) and v2 signature, checks DEX completeness with `scripts/check_dex.py` and that the certificate matches `app/release/signing-cert.sha256`, names the file `meridian-v<code>.apk`, and places it in `app/release/`. It refuses to place a failing build.

The signing key and passwords are intentionally **not** in this repository. See [`docs/RELEASE_KEY.md`](docs/RELEASE_KEY.md) before publishing any build.

## Documentation

- [`docs/TTS.md`](docs/TTS.md) — TTS engine comparison, latency, size and licences
- [`docs/RELEASE_KEY.md`](docs/RELEASE_KEY.md) — signing key backup and anti-conflict policy
- [`docs/VERIFICATION.md`](docs/VERIFICATION.md) — verification record and environment limits

## Website

Published from this repository via GitHub Pages: https://cooreo.github.io/meridian/ (Home, Features, Design, Download; interactive blob, progress bar and orbit demos; newest APK resolved from `app/release/`).
