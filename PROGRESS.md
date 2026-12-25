# Overnight progress — Meridian

Branch: `arena/44c6fefa-meridian` (overnight branch; fixed name for this session).
Base: `90ce0a1` (main after PR #4 / v4).

## Decisions & constraints
- Never change `app.meridian.calendar`; never generate a new signing key; never commit secrets. `app/keys/meridian-release.jks` is absent from this workspace, so Stage 6 will NOT add a new APK to `app/release/` (debug APK only, as instructed). Existing `app/release/` remains untouched.
- Sandbox has no Android SDK, JDK, emulator, or access to Google/Maven hosts. GitHub Actions runners do have all of these. Decision: real Gradle build + GitHub Actions emulator workflow builds, installs, cold launches, reads logcat and captures genuine device screenshots.
- Keep `PROGRESS.md` as the live checklist; write decisions here as they are made.

## Stage 1 — Fix the launch crash — COMPLETE
- [x] Read README.md, docs/, scripts/, workflow and all app source.
- [x] Added Gradle 8.9 / AGP 8.7.3 / Kotlin 2.0.21 / Compose BOM 2024.10.01 project; JVM model tests (`ModelLogicTest`) + instrumentation launch test (`LaunchSmokeTest`).
- [x] Added `.github/workflows/android-ci.yml` + `scripts/emulator_smoke.sh`: installs API 34 x86_64 emulator image, grants KVM, boots AVD, installs debug + CI-debug-signed R8 release APKs, cold launches, captures logcat and screenshots.
- [x] Diagnostics published to issue #5 (`gh issue comment`).
- [x] **Root cause found:** `ui/BlobOverlay.kt` built `Brush.radialGradient(..., radius = base * 2.3f)` on first composition while `appear.value` Animatable started at `0f`, so `base = 0f` → `java.lang.IllegalArgumentException: ending radius must be > 0` in `android.graphics.RadialGradient.<init>`, killing `MainActivity` on every fresh launch (voice blob appears on launch). Confirmed in real emulator logcat stack (`BlobOverlay.kt:92`, both debug and release R8).
- [x] Fixed by clamping `base` and glow radius to `>= 1f` (`4535363`).
- [x] CI run `51744449091` **SUCCESS**: `DEBUG LAUNCH OK`, `RELEASE LAUNCH OK`, `SMOKE PASS`, no `FATAL EXCEPTION`, JVM unit tests pass. Home screen reached on both builds.

## Stage 2 — App redesign ("event horizon") — COMPLETE
- [x] Design tokens + bundled fonts (`ui/MeridianTheme.kt`, `res/font/*.ttf`, OFL licences in `docs/`): near-black `#08090C`, ivory `#F3EFE6`, amber `#E9A24B`, rare cool blue `#6D9EC7`; matching paper/ink light theme; Space Grotesk display, Inter body, JetBrains Mono tabular digits; `themeMode` (system/dark/light) and `compactOverride` motion.
- [x] Orbit home (`ui/OrbitView.kt`): five temporal depth rings, ambient halo, drifting luminous arcs, pinch zoom, double-tap reset, tap ripple, cluster counting for crowded sectors.
- [x] Filling bar (`ui/FillingBar.kt`): liquid gradient with glowing leading edge, 25/50/75% milestone ticks, tabular rolling countdown digits, expansion ramp within 24 h of an event, calm muted completion.
- [x] List (`ui/ListView.kt`): Today / This Week / Later grouping, collapsible Past, swipe left to complete / right to delete with snackbar undo.
- [x] Month (`ui/MonthView.kt`): swipeable months, heat-intensity dots for busy days, selected-day filling bars in a bottom sheet.
- [x] Editor (`ui/EventEditor.kt`): fast bottom sheet, quick date chips, ISO date and time pickers, category/importance/repeat/multi-reminder selectors, notes, templates, live preview.
- [x] Voice blob (`ui/BlobOverlay.kt`): audio-reactive fluid with envelope fallback, tap to dismiss, zero-radius guard retained.
- [x] Polish (`MainActivity.kt`, `ui/SettingsPanel.kt`, `res/`): onboarding with notification/exact-alarm prompts, empty states, search and category filters, detail sheet with pin/duplicate/share/undo, day sheet, cluster dialog, settings (address, theme, motion, voice diagnostics, export/import, in-app updates), near-black/amber adaptive icon, splash (`values-v31`), widget styling, edge-to-edge, haptics, predictive back.
- [x] Backwards compatibility: existing `EventStore` JSON, `SettingsStore` defaults and published v4 signing cert untouched.
- [x] CI run `51788883035` **SUCCESS**: debug + R8 release assemble, 19 JVM tests pass, API 34 emulator `DEBUG LAUNCH OK`, `RELEASE LAUNCH OK`, `SMOKE PASS`, no `FATAL EXCEPTION`.

## Stage 3 — Useful features (on-device) — COMPLETE
- [x] 1. Quick add from text (`model/QuickAddParser.kt`): "Dentist tomorrow 15:00", "Call mom in 2 hours", "Review at 4pm tomorrow", ISO dates, weekdays, next week/month/year, category guessing; preview before saving.
- [x] 2. Multiple reminders per event + notification snooze 10 m / 1 h (`reminders/ReminderScheduler.kt`, `SnoozeReceiver`).
- [x] 3. Pin one event to the main filling bar (`SettingsStore.pinnedEventId`, detail-sheet pin toggle).
- [x] 4. Event templates (`SettingsStore.templates`, JSON-backed) and duplicate event.
- [x] 5. Share event as a 1080×1350 countdown card image (`ui/ShareCard.kt`, `FileProvider` URI).

## Stage 4 — Spectacular website — COMPLETE
- [x] Interactive full-bleed orbit hero with huge Space Grotesk typography, hover/tap node labels and live NOW core; GSAP 3.12.5 pinned CDN + ScrollTrigger-driven pinned device mockup and scroll-filled bar; reduced-motion fallbacks.
- [x] Interactive lab: audio-reactive blob with Web Speech API line, 10 s → 10 y time slider driving the expanding filling bar and orbit, category highlight chips.
- [x] Download page: automatic newest-APK lookup (`latest.json` + GitHub contents API), version, size, SHA-256, install steps and v2 certificate verification snippet; kept 4 HTML pages.
- [x] Footer "Repository" links fixed to `https://github.com/Cooreo/meridian` on all pages; inline SVG favicon, OG/Twitter preview metadata, bundled OFL fonts staged by `pages.yml`.
- [x] Replaced stylized PIL mockups with genuine Android 14 emulator captures in `docs/assets/screens/device/`.

## Stage 5 — Quality loop — COMPLETE
- [x] `scripts/capture_screens.py` drives the real app via uiautomator (dark mode, 1080 × 2160, animations disabled for idle), seeds 5 events through Quick Add, and captures onboarding, voice blob, orbit, list, month, settings and editor.
- [x] `scripts/site_check.py` renders all 4 pages in headless Chrome at 360 px and 1440 px (`docs/assets/screens/web/`); **BROWSER CONSOLE CLEAN** across all 8 captures.
- [x] Two full screenshot passes inspected; fixed mobile nav overflow, section vertical spacing, hero legibility, reveal readability, quick-add WORK category guessing for "board review", and editor preview capture.
- [x] Final CI run `51798686858` **SUCCESS**: debug + R8 release build, 19 JVM tests, API 34 emulator `DEBUG LAUNCH OK`, `RELEASE LAUNCH OK`, `SMOKE PASS`, no `FATAL EXCEPTION`, browser console clean.

## Stage 6 — Publish
- [x] `app/release/` left untouched without the existing release key; published v4 APK and `latest.json` unchanged.
- [x] `MORNING.md` written with the final report.
- [x] Merged to `main` via PR #6 (PR check `51800092218` success) and confirmed GitHub Pages deployment `51801289066` success.
