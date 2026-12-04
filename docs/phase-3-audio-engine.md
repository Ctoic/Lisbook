# Phase 3 — Audio engine

Status: preparation; integration depends on the successful Phase 2 gate.

## Objective
Make listening to authorized local audio files reliable and comfortable, preserving the approved Quiet Knowledge UI, strict CSP and no runtime third-party dependencies. No accounts, uploads, external services or unlicensed media.

## Work packages
- 03.01 Playback state and transport: explicit idle/loading/ready/playing/paused/ended/error states, skip backward/forward, safe seeking, stable speed, elapsed and total duration. Preserve native accessible controls.
- 03.02 Queue management: deterministic import order, chapter navigation, reorder/remove/clear, robust handling of unsupported formats, long filenames and replacing files. Revoke temporary object URLs when no longer needed.
- 03.03 Resume: persist playback position and speed locally using minimal metadata; ask user to reselect files after reload until persistent library is implemented. Avoid claiming durable file access; handle collisions and storage failures.
- 03.04 Listening comfort: sleep timer, keyboard shortcuts (not while editing inputs), media session integration where supported, appropriate reduced motion.
- 03.05 Tests: deterministic synthetic WAV fixtures, playback/seek boundaries, queue, speed, resume, errors, keyboard, mobile/tablet/desktop, no external requests, strict CSP unchanged. Document codec and platform limitations. Physical-device testing before public release.

## Boundaries
No PDF/EPUB reader, permanent media library, transcription, AI, sync or Android packaging in this phase. Those belong to later phases. Existing catalogue remains metadata only. Audio selection must remain explicit and local.

## Acceptance
Each feature needs regression coverage, clear empty/error states and accurate user-facing copy. CI on the exact reviewed head must pass before merging. No production release implied.

## Initial implementation
03.01 first slice: explicit playback state display, elapsed/total time, bounded rewind 15s and forward 30s, native controls preserved, regression checks on synthetic WAV. Validation pending. Queue editing, resume and comfort features remain pending.
