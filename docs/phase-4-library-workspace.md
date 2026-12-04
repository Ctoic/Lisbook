# Phase 4.02–4.07 — Workspace increment
Status: implementation in progress; not release-ready.
- 04.02: explicit native folder picker, managed structure, referenced roots and browser IndexedDB option. Copy manually then scan. No silent moves/deletes. Native automatic import UI and removable-volume identity remain pending.
- 04.03: SQLite database in app-data directory, transactional snapshot reconciliation, stable IDs by root/path, missing entries retained, natural sort in UI. Full traversal and manual rescans only; incremental optimization, watcher and rename reconciliation pending.
- 04.04: ID-only media protocol, allowlisted audio/video MIME, 2 MiB bounded read, local resume. Native decoder/Range behavior, 416 responses and codec matrix need device tests. No raw absolute paths from renderer. Race-safe handles and removable drive identity remain security gates.
- 04.05: favorite, collection label, notes and timestamp insertion. No listening-time analytics or dedicated bookmarks table.
- 04.06: JSON metadata export/restore (matching existing root+path only), PDF/EPUB indexed but integrated readers not built; backup media separately. Native restore requires confirmation and is transactional. No checksum/authentication of backup file yet. Native frontend bundled for offline; web offline shell pending.
- 04.07: existing browser regression tests, native library tests, security/asset audit and Windows build CI. Dependency lock refresh, advisory audit, GUI/device tests, security review and release gate remain mandatory.
Source browser library is adapted from draft PR #4, not merged. This branch is stacked on PR #7.

## Second increment
Managed Inbox import uses explicit native file selection, streaming copy and SHA-256 verification before no-overwrite publication. Requires hard-link-capable filesystem (e.g. NTFS); FAT/exFAT fallback remains pending. Original retained. Snapshot reconciliation now updates changed or missing rows only; opt-in 30-second visible-workspace polling, not a native watcher. Backup v2 includes a SHA-256 integrity checksum (not authentication). PDF/EPUB can be opened explicitly in the system default viewer; no embedded reader yet. Native commands remain ID-scoped. All added code requires CI and device verification.

Browser offline shell is opt-in through a service worker on a secure origin; only allowlisted application resources are cached, never user media. Browser tests now include offline navigation, catalogue loading and mock native setup/metadata UI. Mock boundary tests do not validate Tauri IPC. Desktop has its own embedded resources and does not register the service worker.

## Reader increment
Desktop integrated reader is implemented: PDF.js 6.5.438, locally packaged without external resources, page navigation and bounded canvas; 32 MiB PDF input limit. EPUB uses bounded Rust ZIP/XML parsing, no file extraction, no DTD, no markup rendering; plain-text chapters in OPF spine order, up to 64 MiB archive, 4 MiB individual XML entry, 1,000 chapters. Percent-encoded references, non-UTF8 or malformed XHTML, DRM, rich formatting, images, and some complex PDFs may require the system viewer. PDF parser dependencies and native IPC need full advisory audit and physical device validation. This increment is not a complete e-reader or a release.

CI corrections: SHA-256 0.11 output is converted byte-by-byte to hex; mocked browser bridge initialization is executed as an IIFE. Final CI pending. Native code is not yet release-ready.