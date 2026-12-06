# Lisbook

A local-first personal reading and listening library for Web/PWA, Windows and Android. Original project by Najam Ali Abbas and community contributors: [Ctoic/Lisbook](https://github.com/Ctoic/Lisbook). This fork is maintained by YakeDev under the [MIT license](LICENSE).

**Development status:** 1.0.0-rc.37, release stabilization. This branch is not a stable release. See [CHANGELOG](CHANGELOG.md), [user guide](docs/user-guide.md), [physical acceptance and signing checklist](docs/release-acceptance.md) and [release gates](docs/phase-06-adaptive-premium-experience.md#phase-07--release-stabilization-rc33-corrected).

## Features and platform differences

| Capability | Web/PWA | Windows | Android |
| --- | --- | --- | --- |
| Local audio, queue, speed, resume | Yes | Yes | Native playback service |
| LibriVox discovery, chapter playback and downloads | Online service / browser storage | Native catalogue / shared UI | Native catalogue / private downloads |
| Integrated PDF and EPUB reader | Yes | Yes | Bundled reader |
| Notes, highlights, bookmarks | Local | Local | Local reader |
| Offline application and media | Opt-in shell cache; saved files | Bundled app | Bundled app |
| Folder indexing | Browser imports | Managed / referenced roots, SQLite | Authorized SAF folders, SQLite |
| Adaptive navigation | Responsive | Responsive | Portrait bottom navigation, eligible landscape rail |

Actual codec, provider, storage and device support varies. Android landscape rail requires width >=720dp, height >=400dp and width > height. PDF and EPUB support is bounded (32 MiB PDF, 64 MiB EPUB in the shared reader); DRM, OCR and full EPUB rendering fidelity are not supported. Seamless same-tab audio across Web/Windows routes is not implemented. No cross-device sync or user account is provided.

## Try a candidate

Use [GitHub Actions](https://github.com/YakeDev/Lisbook/actions) and select successful workflows for the **same commit**. Candidate artifacts expire after 14 days. Web artifacts are not proof of a live deployment. Windows x64 requires Microsoft Edge WebView2 and is currently unsigned; Android API 26+ debug APKs are for testing, not public distribution. Do not bypass OS security warnings. See the [user guide](docs/user-guide.md).

## Build and test

Web assets (Node.js/npm required):

```sh
npm ci --prefix desktop --ignore-scripts --omit=optional
node scripts/build_web.cjs
python3 -m http.server 8000 --bind 127.0.0.1 --directory web-dist
```

Open http://127.0.0.1:8000 for local UI/offline-file testing. The static server does not implement the Vercel catalogue or audio relay functions; use the configured serverless deployment for these features. HTTPS is required for production. Vercel configuration is in vercel.json.

Windows source build (Windows, Rust, MSVC, WebView2, Python and Node.js):

```powershell
npm ci --prefix desktop --ignore-scripts --omit=optional
python scripts/desktop_audit.py
cd desktop/src-tauri
cargo test --locked
cargo build --release --locked
.\target\release\lisbook.exe
```

Windows installer build and smoke tests are defined in [desktop CI](.github/workflows/desktop.yml). Android build and signing instructions are in [mobile/README.md](mobile/README.md).

Web checks (after building assets):

```sh
node scripts/test_catalogue.mjs
npm audit --prefix desktop --omit=dev --audit-level=high
python3 -m pip install -r requirements-test.txt
python3 -m playwright install chromium
python3 scripts/web_reader_test.py
python3 scripts/responsive_review.py
```

CI also runs native Windows playback/reader and installer smoke checks, Android emulator instrumentation and Rust dependency audit. Automated checks do not replace physical-device acceptance.

## Privacy, security and licensing

Local media, notes and progress remain on the device; optional discovery and streaming make network requests. Browser storage is not a permanent backup. LibriVox recordings and source artwork have their own rights; check your jurisdiction. See [SECURITY.md](SECURITY.md), [MEDIA_RIGHTS.md](MEDIA_RIGHTS.md), [DEPENDENCY_AUDIT.md](DEPENDENCY_AUDIT.md).

## Updates

The current development branch adds stable release discovery in Windows and Android settings, with optional checks on opening settings. Web settings can check the registered offline worker and offer an explicit reload. Explicit verified native download and installer handoff are implemented, with signature-compatible installed versions required. Windows uses existing NSIS/Authenticode; Android requires OS consent. Web waits for user activation. Production signing and exact-commit validation remain pending. See [update management architecture](docs/phase-08-update-management.md).

## Architecture and history

- [Tauri local-first architecture](docs/adr/001-tauri-local-first.md)
- [Phase 4 workspace (historical increments)](docs/phase-4-library-workspace.md)
- [Content discovery (historical increments)](docs/content-discovery.md)
- [Adaptive design and release stabilization](docs/phase-06-adaptive-premium-experience.md)
