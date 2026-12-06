# Changelog

## 1.0.0-rc.39 — Android test prerelease

- Space out audio transport controls and remove borders around the player actions.
- Simplify audiobook details and chapter lists with separate play and download controls.
- Align the bottom navigation tabs and separate the mini-player from the tab bar.
- Verify larger navigation labels on narrow screens, chapter progression and offline playback.

## 1.0.0-rc.38 — Android test prerelease

- Bring reading and listening resume actions to the top of Home and streamline Library, Discover and Settings controls.
- Redesign the audio player and mini-player. Browse chapters in a dedicated screen and continue through downloaded chapters offline.
- Add separate PDF and EPUB toolbars for page navigation, zoom, rotation, typography, bookmarks and annotations.
- Resume saved imports from Home, return to the originating screen and retry an interrupted ebook catalogue request without losing its results.

## 1.0.0-rc.37 — Android test prerelease

- Refine the home, library, discovery and reading screens around clearer page titles and contextual actions.
- Load more books as readers scroll in the Android library and LibriVox catalogue.
- Return from book details to the same catalogue results, and from the Android reader to its source screen.
- Add a French file picker and clearer access to documents, notes and bookmarks.

## 1.0.0-rc.36 — Android test prerelease

- Group the installed version, selected channel and update status in Android Settings.
- Open the detected release on GitHub and announce update results to TalkBack.
- Discover versioned Android test prereleases in the opt-in Beta channel for manual installation.

## 1.0.0-rc.35 — First official beta candidate (not published)

- Dedicated protected beta promotion validates the exact draft, signed manifest, artifact digests and provenance without changing the stable latest release.
- Increased version identity for the first signed beta candidate after debug RC34 builds.
- Production signing credentials and physical acceptance remain required.


## 1.0.0-rc.34 — Candidate, not published

- Adaptive landscape navigation, fixed headers, contextual book details and centered audio transport.
- EPUB legacy XHTML support and responsive spreads; PDF fit, rotation and contextual settings.
- Native chapter queue, explicit selection, automatic advancement and validated last-book restoration.
- Optional stable/beta discovery on Android and Windows; beta installation remains gated.
- Regression coverage for rotation, layout, queue and playback. Candidate validation is pending; this entry is not a release announcement.


Changes are recorded by release candidate; entries describe implemented code, not proof of deployment or device acceptance. No stable 1.0.0 release has been published.

## Unreleased — stabilization of 1.0.0-rc.33

### Added — Native manifest and TUF groundwork
- Require independently pinned Ed25519 manifest before native installer download; Android API 33+ only for in-app installation.
- Standard python-tuf offline metadata preparation and reference-client verification, threshold/rollback/expiry/tamper regression tests, promotion gate.
- Production root keys and native TUF integration remain pending.

### Added — Supply-chain hardening
- Independent Ed25519 release manifest and negative tests; production root key must be provisioned.
- Per-platform CycloneDX dependency inventories and pinned build/SBOM attestations; verify source and workflow identity before draft and promotion.
- Full TUF and client-side manifest verification remain pending.

### Added — Phase 08 update implementation
- Native explicit verified APK/NSIS updates: fixed GitHub asset URL, SHA-256, size, stable version and installed signing identity; system installer consent on Android.
- Web waiting worker, explicit activation and multi-tab guard; real Chromium migration regression.
- Signed draft distribution and separate stable promotion workflows; exact version and CI gates.
- In-place Windows installer and same-signer Android reinstall data-marker checks. Production signing and physical signed upgrade remain open.

### Added — Phase 08 discovery
- Native stable release checks via a fixed HTTPS GitHub endpoint, explicit release-page action, installed version and optional settings-open checks.
- Web settings cache update check with user-controlled reload; no forced reload on worker activation.
- Native version comparison tests and Web update-center regression checks. No automatic installation, release signature verification or background launch check implemented yet.

### Fixed
- Align Android navigation accessibility labels and emulator assertions with French captions; capture diagnostic logcat on instrumentation failure.
- Localize Android folder-management and ebook discovery messages; use square audiobook artwork in native book detail, consistent with the shared audio layout.
- Harmonize Android native catalogue, player and accessibility labels in French; preserve internal playback-state identifiers.
- Add a separate-tab reader link to the streaming dock and remember the selected chapter position in the current browser session. Explicitly reselect the same chapter to resume; no autoplay on navigation.
- Reconstruct the desktop audit after a Python syntax error, preserving locked dependency checks.
- Replace catalogue download confirmation with an accessible application dialog; test cancel and confirm flows.
- Translate catalogue status messages and handle cover-download errors within transfer cleanup.
- Restore five crc32fast references in Cargo.lock corrupted by a version substitution; retain locked Rust builds.
- Match both PDF spread pages to the selected zoom mode; show format-specific reader settings.
- Translate visible catalogue filters and labels into French while retaining provider filter values.

### Verification
- Add physical-device acceptance matrix, authorized signing instructions and separate main integration/publication gates; no unverified PASS claims.
- Add exact application-package version and Android artifact version checks, plus CRC dependency-name regression guard.
- Prior reader/catalogue revision 5b97ad6 passed Web, Android build and Android runtime CI; Windows failed before native tests. Corrected revision requires its own successful checks.
- Stable publication requires physical-device acceptance, integration and exact-commit CI evidence.

## 1.0.0-rc.33
- Compact catalogue detail, chapter position and reader footer; local Lucide icons and native vector navigation/playback icons.
- Short viewport responsive coverage and shared interface polish.

## 1.0.0-rc.30–rc.32
- Integrated Android linked-document reading, landscape audio controls, cover thumbnails, pagination and orientation-aware navigation.
- Shared reader/player polish, local cover persistence and application-owned dialogs/menus.
- Compact catalogue actions and tablet landscape navigation rail.

## 1.0.0-rc.24–rc.29
- Adaptive layouts, editorial catalogue, local collections, reading workspace, theme preferences, annotation filtering and QA.
- Offline shell identity, text scaling and responsive regression coverage.

## Earlier candidates
- Native Windows Tauri foundation, folder indexing, local-first library, Web/PWA and Android packaging.
- Optional LibriVox discovery, playback and downloads; integrated PDF/EPUB reading and active reading tools.

See [detailed development history](docs/phase-06-adaptive-premium-experience.md) and [content discovery history](docs/content-discovery.md) for more context and limitations.
