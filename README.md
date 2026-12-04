# Lisbook

A local-first audiobook player and metadata catalogue. Original project by Najam Ali Abbas and community contributors: [Ctoic/Lisbook](https://github.com/Ctoic/Lisbook). This fork is maintained by YakeDev. See [LICENSE](LICENSE).

## Phase 1 safety baseline

- Local file playback and chapter navigation, variable playback speed.
- Searchable metadata catalogue (11 entries); no bundled audio or artwork.
- No runtime third-party libraries, analytics, remote APIs, accounts or upload service.
- AI, scanner, social functions and legacy contact forms are intentionally unavailable.
- The original UI and media remain in historical commits; this temporary shell is not the final UI/UX design.

## Run locally

```sh
python3 -m http.server 8000 --bind 127.0.0.1
```

Open http://127.0.0.1:8000. Use the local player with your authorized files. Browser format support varies. No persistence or PWA cache is implemented.

## Checks

```sh
python3 scripts/audit.py
node --check player.js
node --check explore.js
python3 -m pip install -r requirements-test.txt
python3 -m playwright install chromium
python3 scripts/browser_test.py
```

Tests use synthetic WAV audio and desktop/tablet/mobile viewports; they do not use copyrighted recordings or credentials. Netlify-compatible response headers are supplied in `_headers`; other hosting providers require equivalent configuration. Verify headers on the actual deployment.

See [SECURITY.md](SECURITY.md), [MEDIA_RIGHTS.md](MEDIA_RIGHTS.md), [DEPENDENCY_AUDIT.md](DEPENDENCY_AUDIT.md).

### Audio engine (Phase 3)
Local queue editing, optional local resume, playback speed, bounded seek, sleep timer, panel-focused J/K/L shortcuts and supported system media controls. No file bytes are saved or uploaded. Re-select files to resume. Timers and background media depend on browser/OS behavior.

## Desktop development (Windows, Phase 4.01)
Tauri 2 / Rust is the accepted architecture (see [ADR-001](docs/adr/001-tauri-local-first.md)). The desktop app embeds exactly the existing web frontend; no Electron, server, account, or external runtime assets. Windows requires WebView2, Python, Rust and the MSVC build tools for source builds.
```powershell
python scripts/desktop_audit.py
cd desktop/src-tauri
cargo build --release
.\target\release\lisbook.exe
```
This is a development foundation, not a signed release. The first CI build resolves and records Cargo.lock for review; subsequent builds must use the checked-in lock. No general filesystem or shell access is granted. Persistent managed and referenced libraries will be implemented in 04.02+; temporary playback still works via the existing file selector subject to WebView codec support. The browser library work remains in PR #4.

## Local-first workspace (Phase 4)
The desktop workspace provides managed or referenced folders, explicit verified import to Inbox, SQLite indexing and local metadata. Browser storage remains optional and stores local audio copies subject to quota. The web workspace offers opt-in offline application caching on supported secure origins. PDF and EPUB have initial integrated desktop readers (PDF page rendering and EPUB plain text, with size/format limits), plus an explicit system-viewer fallback. Native reader tests and dependency audits remain pending. See [phase 4 workspace](docs/phase-4-library-workspace.md) for limits and release gates.

### Windows release candidate
CI builds a per-user NSIS installer for Windows x64, requiring an installed Microsoft Edge WebView2 Runtime. The build is unsigned and experimental; do not bypass OS security. Uninstall removes only application files and shortcuts, never the library or app-data database. See the release checklist before distributing.
### Web and Android RC
Build the public asset allowlist with `npm ci --prefix desktop --ignore-scripts --omit=optional` then `node scripts/build_web.cjs`. Serve `web-dist/` over HTTPS. Vercel build settings are in vercel.json. Browser/mobile readers open local files without uploads; PWA offline cache opt-in. Android APK uses an embedded WebView, no internet permission; see mobile/README.md. Mobile linked-folder indexing and background playback are not in this increment.
