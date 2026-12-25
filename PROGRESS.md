# Overnight progress — Meridian

Branch: `arena/44c6fefa-meridian` (overnight branch; fixed name for this session).
Base: `90ce0a1` (main after PR #4 / v4).

## Decisions & constraints
- Never change `app.meridian.calendar`; never generate a new signing key; never commit secrets. `app/keys/meridian-release.jks` is absent from this workspace, so Stage 6 will NOT add a new APK to `app/release/` (debug APK only, as instructed). Existing `app/release/` remains untouched.
- Sandbox has no Android SDK, JDK, emulator, or access to Google/Maven hosts. GitHub Actions runners do have all of these. Decision: add a real Gradle build plus a GitHub Actions emulator workflow to build, install, launch, read logcat, run instrumentation checks and capture genuine device screenshots.
- Keep `PROGRESS.md` as the live checklist; write decisions here as they are made.

## Stage 1 — Fix the launch crash
- [x] Read README.md, docs/, scripts/, workflow and all app source.
- [ ] Add Gradle project files (no build step existed; offline Python builder only) that compile the exact same sources with Compose/Material3 on CI.
- [ ] Add GitHub Actions emulator workflow: assembleDebug + assembleRelease, install, cold launch, logcat, screenshot, instrumentation smoke test.
- [ ] Run it, read the real crash cause (debug and release), fix root cause.
- [ ] Verify home screen renders without crashing (real screenshot + logcat).

## Stage 2 — App redesign ("event horizon")
- [ ] One design system: near-black/warm off-white/amber + rare cool blue; matching light theme; bundled display + body fonts; tabular countdown digits.
- [ ] Orbit home: glowing depth rings, smooth node motion, pinch zoom, animated node → detail transition, readable clusters.
- [ ] Filling bar: liquid gradient, glowing edge, milestone ticks, rolling countdown digits, calm completion.
- [ ] List: Today / This Week / Later groups; swipe to complete or delete with undo.
- [ ] Month: swipe between months, heat intensity for busy days, day bottom sheet.
- [ ] Editor: fast bottom sheet, quick date chips, category/importance pickers, live preview.
- [ ] Voice blob: richer audio-reactive fluid, dismissible by tap.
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
Create Gradle configuration and CI emulator workflow, then run Stage 1 launch test.
