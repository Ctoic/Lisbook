# 04.01 — Desktop Foundation

Status: initial build and tests passed; resolved Cargo.lock captured and locked-build revalidation pending.
Decision: ADR-001. Research PR #5 is reference material, not production code.

## Layout
- desktop/src-tauri: Windows-first native shell, Rust, Tauri 2.13.0.
- scripts/prepare_desktop.py: explicit asset allowlist and deterministic hash manifest.
- scripts/desktop_audit.py: asset parity and permission baseline.
- .github/workflows/desktop.yml: security checks, native navigation tests, release-mode build and unsigned portable development artifact.
- Existing web root remains canonical UI; no duplicated UI or Node runtime in desktop.

## Security and release gates
No native IPC commands, shell, filesystem plugin, global Tauri API or broad capabilities in this increment. Navigation restricted to the bundled origin; no account, external web content or tracking. CSP retained, no remote assets. Cargo.lock captured from successful PR build 47315398050. Locked builds enforced; independent advisory review remains required. Windows GUI, native media, popup/navigation behavior and offline launch must be tested on an actual machine before distribution. No installer/signing/release yet. Android scope remains separate.
 
04.02 adds explicit root authorization and managed/reference choices; 04.03 adds SQLite and index. Do not enable general path operations or import user files before these controls exist.
