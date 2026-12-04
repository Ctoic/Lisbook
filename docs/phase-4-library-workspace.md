# Phase 4.02–4.07 — Workspace increment
Status: implementation in progress; not release-ready.
- 04.02: explicit native folder picker, managed structure, referenced roots and browser IndexedDB option. Copy manually then scan. No silent moves/deletes. Native automatic import UI and removable-volume identity remain pending.
- 04.03: SQLite database in app-data directory, transactional snapshot reconciliation, stable IDs by root/path, missing entries retained, natural sort in UI. Full traversal and manual rescans only; incremental optimization, watcher and rename reconciliation pending.
- 04.04: ID-only media protocol, allowlisted audio/video MIME, 2 MiB bounded read, local resume. Native decoder/Range behavior, 416 responses and codec matrix need device tests. No raw absolute paths from renderer. Race-safe handles and removable drive identity remain security gates.
- 04.05: favorite, collection label, notes and timestamp insertion. No listening-time analytics or dedicated bookmarks table.
- 04.06: JSON metadata export/restore (matching existing root+path only), PDF/EPUB indexed but integrated readers not built; backup media separately. Native restore requires confirmation and is transactional. No checksum/authentication of backup file yet. Native frontend bundled for offline; web offline shell pending.
- 04.07: existing browser regression tests, native library tests, security/asset audit and Windows build CI. Dependency lock refresh, advisory audit, GUI/device tests, security review and release gate remain mandatory.
Source browser library is adapted from draft PR #4, not merged. This branch is stacked on PR #7.
