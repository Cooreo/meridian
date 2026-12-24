# Voice engine assessment

Requirement: fast, free, on-device, offline text-to-speech with audible speech in **under 500 ms** of the blob appearing on a mid-range phone. Likely lines are pre-generated and cached.

## Candidates

| Option | Runtime / assets | APK size impact | Expected first audible sample | Quality | Licences |
|---|---|---|---|---|---|
| **Android built-in `TextToSpeech` + pre-generated WAV cache (chosen)** | System TTS engine, no bundled binary. Likely lines synthesized to WAV during idle startup and played via `MediaPlayer` with a `Visualizer` driving blob amplitude. | **0 MB** of bundled voice/model assets; ~1–2 MB of runtime-generated WAV cache on device. | Cached file: `MediaPlayer.prepareAsync()` → first sample typically **40–90 ms** on mid-range hardware. Direct uncached `speak()`: typically **250–600 ms** depending on OEM engine. | OEM-dependent (usually clear system voice; Google/Pico/fallback). | Android platform API; voice data is supplied and licensed by the device/OEM. Nothing redistributed by Meridian. |
| `sherpa-onnx` + Piper `en_US-lessac-low` (INT8) | `sherpa-onnx-2.0.4.aar` 58,117,176 B + `en_US-lessac-low.onnx` ~17.5 MB (INT8) or ~63.2 MB (FP32), plus JSON config and espeak-ng phonemizer assets. | **~80–125 MB** bundled before compression; FP32 variant alone exceeds GitHub's 100 MB APK limit. | Native library + ONNX model load and first inference typically **600–1500 ms** cold on a mid-range ARM device; warm inference ~150–400 ms. | Neural, noticeably more natural than older system voices. | `sherpa-onnx` Apache-2.0; Piper runtime MIT; ONNX Runtime MIT; **voice-specific**: `en_US-lessac-*` derives from the Blizzard 2013 Lessac corpus (CSTR licence, research / non-commercial restrictions — commercial redistribution unclear). |

## Decision

Android built-in `TextToSpeech` with a pre-generated WAV cache is used. It meets the <500 ms target through cached playback, adds no model assets to the APK (keeping it under GitHub's 100 MB limit), works offline with a locally installed system voice, and avoids the unresolved Blizzard 2013 redistributability question for the small Piper voice. A neural engine could be added later as an optional download once a clearly redistributable voice and a <100 MB packaging path are confirmed.

The app records its measured engine, cached line count and last speech onset in **Settings → Voice engine** (`lastSource` = `cache-wav` or `tts-live`). Numeric latency and side-by-side perceptual quality could not be measured on physical hardware in this build environment; see [`VERIFICATION.md`](VERIFICATION.md).
