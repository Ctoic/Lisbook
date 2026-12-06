# Phase 13.01 — Video Player Experience: technical audit and codec compatibility

Status: source audit complete; device/codec qualification pending. Baseline: main after PR #22 (RC40).

## Observed implementation
- Web: library.html, library.js and library-store.js implement audiobook and document storage; player.js targets an audio element. reader.html and reader.js already support temporary local HTML5 video playback; existing Chromium smoke tests cover VP8/WebM playback and seek. No dedicated Web video route or video library persistence was observed. workspace.html includes a video element, but workspace.js uses native Tauri invocation for local media.
- Windows: workspace.html/workspace.js already implement basic HTML video controls, native media selection, saved position, seek, pause and completion handling. desktop/src-tauri/src/library.rs classifies MP4/M4V, WebM and MKV, validates local media and serves bounded byte ranges; main.rs exposes the restricted lisbook-media protocol. Playback depends on WebView2 codecs. Existing WebView2 smoke includes VP8/WebM playback and seek. This is a starting point, not evidence of physical-device compatibility.
- Android: LibraryStore.java recognizes MP4/M4V, WebM, MKV and video MIME types; LibraryActivity.java lists videos but opens them through ACTION_VIEW with read-only URI grants after explicit consent. MainActivity file chooser accepts video MIME types. No integrated video player or native video resume path was established by this audit. Keep the external-player fallback.

## Proposed architecture
- Shared experience: use existing design tokens, Lucide icons, FR/EN catalogue, light/dark modes and adaptive layouts. Dedicated video screen with play/pause, seek, elapsed/duration, volume where applicable, speed, fullscreen and explicit exit. Retain the audio and document paths.
- Web: HTMLVideoElement, local File/Blob object URLs with cleanup, browser capability hint using canPlayType (not proof of decoding), explicit errors and storage quota handling. No server upload. Avoid autoplay.
- Windows: reuse the native media ID and restricted range protocol; adapt existing video element into dedicated player; WebView2 capability/error detection. Do not broaden filesystem IPC or CSP.
- Android: evaluate AndroidX Media3 ExoPlayer (native hardware decoder, lifecycle, SAF content URI, audio focus, subtitles); pin reviewed dependencies after POC; preserve external viewer fallback. Do not request broad storage permissions.
- One active playback owner: prevent competing audio/video sessions; do not implicitly resume audio after video without a defined policy. Respect Back, lifecycle, fullscreen and orientation; retain playback position.
- No bundled FFmpeg/VLC or codec extension in the initial scope; evaluate license, binaries, security updates, performance and distribution separately if needed.

## Codec qualification matrix (targets, not measured results)
| Container / video / audio | Priority | Expected path |
|---|---|---|
| MP4 / H.264 / AAC | P0 | Web, WebView2, Android Media3 |
| M4V / H.264 / AAC | P0 | Same; unprotected files only |
| WebM / VP8 or VP9 / Opus | P0 | Same; verify actual decoder |
| MKV / H.264 / AAC | P1 | Android Media3, Windows/Web conditional |
| MP4 / HEVC / AAC | P1 | Conditional on device decoder and OS/browser |
| WebM or MP4 / AV1 | P1 | Conditional on decoder, profile and resources |
| AVI, MOV, other combinations | P2 | Explicit unsupported/fallback unless qualified |

Extensions and MIME identify containers, not the actual audio/video codecs; test real decoded output, not only classification or canPlayType. DRM is out of scope.

## POC and gate
1. Generate short synthetic, rights-clear clips with visible moving frames and non-silent audio; record ffprobe metadata and hashes. Include invalid/truncated file and unsupported codec case.
2. For each P0 combination on each platform, require loaded metadata, rendered frames, playback progression, pause/resume, seek, end-of-file, reopening at saved position, and graceful failure. Verify audio/video mutual exclusion, no path escape, no broad permissions, URL cleanup, large-file range/seek and offline mode.
3. Browser tests in Chromium and Firefox; Windows actual WebView2 smoke/device test; Android API 26+ compatibility and API 35 AOSP automated runtime, plus phone and tablet portrait/landscape physical acceptance. Emulator success alone does not certify hardware decoding.
4. Record supported/unsupported/untested per codec and platform. Do not claim a codec is supported until tested. CI regressions for existing audio, EPUB, PDF, language and theme must remain green.
5. Phase 13.02: minimal cross-platform playback POC; then unified UX, library integration, resume/subtitles, and performance/physical acceptance. No release publication until validated.

## References
- Android Media3 supported formats: https://developer.android.com/media/media3/exoplayer/supported-formats
- MDN video codecs: https://developer.mozilla.org/en-US/docs/Web/Media/Guides/Formats/Video_codecs
- MDN canPlayType: https://developer.mozilla.org/en-US/docs/Web/API/HTMLMediaElement/canPlayType
- Microsoft Edge playback troubleshooting: https://learn.microsoft.com/en-us/troubleshoot/microsoft-edge/development/video-playback-issues

## Phase 13.02 — POC implementation
- Web/shared reader: reuse the existing local video element; compose a themed panel, Lucide close action and localized status with the shared design system. Release the blob URL on close/navigation and report decoder failure. Native browser transport controls remain for the POC.
- Windows: apply the shared video-stage styling to the existing restricted local-media path. Extend real WebView2 smoke assertions for video dimensions, frame decoding and cleanup. No new IPC permission.
- Android: add private VideoActivity based on AppearanceActivity, MobileUi and DesignTokens; use pinned Media3 1.6.1 with a progressive ContentDataSource (content URIs only) and explicit external-player fallback. Playback is user initiated, audio focus handled by Media3, pause on background and release on stop; preserve position during activity recreation. No additional storage permissions. Media3 dependency compatibility/security review and physical qualification are release gates.
- Tests: reuse the existing synthetic silent green VP8/WebM fixture to verify decoded frames and controls on all three platforms. The fixture proves video decode only, not an audio track or other codec support. Add non-silent moving MP4/H.264/AAC, M4V, WebM/Opus, invalid clips and multi-device tests before claiming full qualification. Durable library video resume, subtitles, fullscreen design and speed remain follow-up work.

## Phase 13.03–13.05 — Implementation candidate
- 13.03: shared video panel and playback options organism reuse ui-panel, ui-button, ui-field, spacing, radius and theme tokens. Android uses MobileUi, AppearanceActivity, translated controls and existing glyphs. Native HTML transport remains available rather than replacing it with inaccessible controls. The final physical visual review is pending.
- 13.04: separate IndexedDB video database for Web/Windows shared frontend, explicit local save/import, 30 files / 500 MB combined bound, reopen, search, video filter, favorites, collection edits and deletion. No server upload and no document/audio schema migration. Windows retains its native referenced/managed folder indexing and restricted media protocol. Android library opens indexed videos in the native player and offers an explicit temporary SAF file picker; no broad storage permission.
- 13.05: playback speed 0.5–2x, fullscreen panel on Web/Windows, local WebVTT sidecars (1 MiB maximum, object URL cleanup, no persistence); Android speed selection and embedded supported text tracks with Off, fullscreen and Back handling. Android external subtitle files and SRT conversion are not implemented. Browser/OS fullscreen and embedded tracks depend on capability. No release version change.
- Tests: add Chromium decoded frame, speed, VTT cue, fullscreen when supported, local save/reopen offline; Android correct accessibility action constant, real synthetic WebM playback/seek/fullscreen and Back; Windows WebView2 speed/reset. CI for the exact candidate remains the acceptance gate. Non-silent MP4/H.264/AAC and additional codec qualification, actual device tests, dependency security review, and persistent video history/resume remain outstanding.

## Phase 13.05.1–13.07 — transport, resume and stabilization candidate
- Shared transport: accessible Lucide play/pause toggle, +/-10 seconds, position slider, elapsed/duration, volume/mute, loop, speed, subtitle sidecar and fullscreen controls. Previous/next follow the ordered saved Web library or available indexed Windows videos and are hidden without neighbours. PiP is exposed only when the browser provides the relevant API. Keyboard shortcuts are scoped to the video panel and do not override focused controls.
- Android: reusable MobileUi controls, toggle, +/-10 seconds, mute and local player volume, repeat, speed, embedded subtitle selection and fullscreen; responsive side controls in landscape and scrollable controls in compact portrait. Fullscreen tap can hide/show controls and Back exits fullscreen first. No remote or ungranted media URI. Android PiP, external subtitles, playlist navigation and touch lock are not yet implemented.
- Web saved video resume: small bounded local metadata keyed by saved video UUID, not repeated Blob writes. Progress saves on pause, seek, close and throttled time updates; completion resets position. Library recent filter and resume label include videos; removal cleans metadata. Unsaved temporary videos do not receive durable history. Windows native folder video retains SQLite progress. Android stores capped progress keyed by SHA-256 of the content URI (not raw URI); activity recreation and reopening the same accessible URI restore position. This is position resume, not cross-device sync.
- Stabilization tests: real synthetic WebM decode and frame verification, transport seek, mute, repeat, local VTT, conditional fullscreen, offline library reopen/resume, Windows native persisted position and Android activity reopen. Existing audio and PDF/EPUB regressions remain in the CI suite. Exact-head CI must pass before merge. Physical device review, non-silent MP4/AAC and other codec qualification, advanced queue UI, temporal bookmarks, Android external subtitle/PiP and dependency upgrade/security review are remaining items; no production release is implied.
