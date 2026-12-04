# ADR-001 — Tauri desktop and user-owned local library

Date: 2026-12-04
Status: Accepted for development. Not a production release approval.

## Decision
Select Tauri 2 and Rust for desktop Lisbook, initially Windows. Reuse the existing web interface and retain IndexedDB as a browser-only storage adapter. Electron is not a production dependency. Android remains a separate platform feasibility track using scoped Storage Access Framework permissions; the Java SAF POC does not prove Tauri Android integration.

## Evidence
Research PR #5, head 54d081ed7fac057288479da59bac7cdd9989cfb2.
Workflow https://github.com/YakeDev/Lisbook/actions/runs/47301845393: all five jobs successful (Electron, Tauri, browser migration, Android SAF, comparative Windows). Same Windows runner, 10,001 synthetic files, one warm-up per engine and five alternating measured runs, identical result sets. CLI startup and JSON output included, not GUI or media decoding performance.

| Metric | Node / Electron candidate | Rust / Tauri candidate |
| --- | ---: | ---: |
| Scan samples (seconds) | 3.2977, 3.3460, 3.3371, 3.3456, 3.3154 | 1.7611, 1.7308, 1.7182, 1.6580, 1.6708 |
| Median (seconds) | 3.3371 | 1.7182 |
| Uncompressed portable distribution (bytes) | 374490883 | 9052672 |

Rust scan median 48.5% lower; Electron distribution about 41.4 times Tauri distribution. Tauri depends on system WebView2; runtime prerequisites and installed disk footprint are not equivalent. No independently verified RAM/CPU/startup comparison is available. Benchmark artifact 15825530700, portable artifact 15824721418, Android artifact 15823763464.
Project owner reports practical tests all OK on 2026-12-04 and explicitly approves validation. Specific device results and raw measurements were not supplied; no invented codec or platform results.

## Consequences and boundaries
Three user-facing modes: managed folder (explicit choice, create missing standard folders, copy with verification), referenced folders (read-only scan; no relocation), browser storage (IndexedDB with quota warnings). Temporary playback remains available. SQLite is the proposed desktop metadata/index store; media bytes remain user-owned filesystem files. Use relative paths per root, stable IDs, explicit availability status, no broad filesystem permission, no silent deletion. Preserve original media; metadata backup independent of rebuildable index. Offline-first after installation; no mandatory account, cloud, or network service.

## Implementation gate
04.00 architecture decision accepted. Research branch retained as evidence, not merged into production. PR #4 browser library retained for integration through a storage interface rather than as sole backend.

04.01: Tauri production shell, locked dependencies and narrowly scoped native commands.
04.02: onboarding and managed/referenced/browser storage choices; root initialization without overwrite.
04.03: SQLite schema, migration, incremental scanning and safe watcher reconciliation.
04.04: native media access and resume; codec matrix, bounded-memory streaming, root unavailable/reconnect.
04.05: collections, favorites, history, bookmarks and notes.
04.06: PDF/EPUB reader security review, offline app shell, portability and backups.
04.07: device tests, security audit and release gate.

Before any public release: verify native GUI playback and codecs, actual device/drive behavior, race-safe path containment and permissions, signed builds, locked dependency audits, storage recovery, real offline operation and accessibility. Browser export research cap 32 MiB/file is not production target. POC checks and owner acceptance do not waive these requirements.
