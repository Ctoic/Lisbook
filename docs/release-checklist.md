# Release gate — 1.0.0
No stable tag or publication until all required evidence is recorded.
- Exact head locked Cargo/npm build, npm/RustSec audits, browser and native tests pass.
- Native WebView2 WAV and WebM playback/seek, PDF canvas and EPUB chapter test pass. Actual Windows device: folder picker, offline launch, audio/MP4/M4B, real external drive removal/reconnect, actual PDF/EPUB corpus, backup/restore.
- File identity, rename, corruption, missing roots, no-overwrite import and permission controls tested. Cross-volume relocation and concurrent hostile filesystem mutation remain review items; disclose unsupported filesystem/features.
- NSIS installer/uninstaller test with checksums; Microsoft WebView2 prerequisite documented. Code signing and SmartScreen review require an authorized signing identity/certificate; never bypass.
- Confirm old exposed Gemini key revoked by owner, media rights, license notices and production hosting security headers.
- Merge reviewed PRs only on exact green heads. Create stable release/tag only after these gates are satisfied. RC artifacts are not stable releases.

CI-only native smoke uses a feature-gated test binary and temporary database, no CDP port. The production executable is rebuilt without the feature before packaging. Physical installed-binary playback remains a separate release gate.
