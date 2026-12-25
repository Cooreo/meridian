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

## Stage 2 — App redesign ("event horizon") — IN PROGRESS
- [x] Design tokens + bundled fonts: `MeridianTheme.kt` (near-black `#08090C`, ivory `#F3EFE6`, amber `#E9A24B`, rare cool blue `#6D9EC7`; matching paper/ink light theme; Space Grotesk display, Inter body, JetBrains Mono tabular digits; OFL licenses in `docs/`).
- [ ] Orbit home: glowing depth rings, smooth node motion, pinch zoom, animated node → detail transition, readable clusters.
- [ ] Filling bar: liquid gradient, glowing edge, milestone ticks, rolling countdown digits, calm completion.
- [ ] List: Today / This Week / Later groups; swipe to complete or delete with undo.
- [ ] Month: swipe between months, heat intensity for busy days, day bottom sheet.
- [ ] Editor: fast bottom sheet, quick date chips, category/importance pickers, live preview.
- [ ] Voice blob: richer audio-reactive fluid, dismissible by tap (with zero-radius guard retained).
- [ ] Polish: onboarding explaining permissions, empty states, settings, search, widget, adaptive/themed icon, splash screen, edge-to-edge, haptics, predictive back, tablet/landscape.
- [ ] Keep existing features and JSON/event backwards compatibility (add migrations only if needed).

## Stage 3 — Useful features (on-device)
- [ ] 1. Quick add from text ("Dentist tomorrow 15:00") with preview before saving.
- [ ] 2. Multiple reminders per event (already present) + snooze from notification.
- [ ] 3. Pin one event to the main filling bar.
- [ ] 4. Event templates and duplicate event.
- [ ] 5. Share event as a countdown card image.

## Stage 4 — Spectacular website
- [ ] Hero with live interactive orbit and huge typography; scroll-driven story (scroll fills bar, pinned phone mockup, depth/parallax); time slider; audio-reactive blob demo.
- [ ] Download page: version, size, SHA-256, install steps; keep 4 pages + automatic latest-APK lookup.
- [ ] Fix footer "Repository" link (currently `./README.md` → GitHub repo URL).
- [ ] Plain HTML/CSS/JS, pinned GSAP CDN, 360px→1440px, reduced motion, contrast, favicon, social preview.
- [ ] Replace stylized mockups with real device screenshots from Stage 5.

## Stage 5 — Quality loop
- [ ] Two full screenshot passes of every app screen and every web page at 360px and 1440px; inspect critically and fix.
- [ ] Feature matrix: README features, both themes, large font, reduced motion, empty/crowded data, rotation, restart.

## Stage 6 — Publish
- [ ] Only merge to main if build + tests pass, cold start clean, site has zero console errors.
- [ ] Leave `app/release/` untouched without the existing release key.
- [ ] Write `MORNING.md`.

## Next step
Implement Stage 2 UI redesign across OrbitView, FillingBar, ListView, MonthView, EventEditor, SettingsPanel, BlobOverlay, MainActivity and resources; verify with CI emulator screenshots.
