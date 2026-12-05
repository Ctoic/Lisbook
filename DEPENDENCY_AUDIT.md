# Dependency audit — RC33

## Historical Phase 1 baseline

| Former runtime dependency | Disposition |
| --- | --- |
| Tailwind browser CDN | Removed; local CSS |
| Bootstrap / Bootstrap Icons / Font Awesome CDNs | Removed; native HTML and local CSS |
| Lucide / Typed.js CDNs | Removed; animations/icons not necessary for the safety baseline |
| Consentmanager and third-party map embeds | Removed; no tracking or map service in baseline |
| Marked.js | Removed in first Phase 1 commit |
| Gemini, remote upstream JSON and GitHub API fetches | Removed; local JSON only |
| Legacy empty npm lockfiles | Removed; no npm runtime dependencies |

The baseline runs without a package manager, third-party runtime scripts or remote fonts. Tests use Playwright 1.65.3, pinned separately in requirements-test.txt; this is a development-only dependency and its transitive dependencies are not an audited lockfile. GitHub checkout is pinned to a commit and runs with read-only permissions. This is not a guarantee of zero vulnerabilities.


## Current packaged dependencies and checks

- PDF.js: pinned in desktop/package.json and package-lock.json; packaged locally, with its license.
- Lucide: locally bundled subset of 0.468.0 with upstream license and Android vector adaptations; no icon CDN required.
- Windows: Tauri, Rust and native dependencies pinned via Cargo.toml/Cargo.lock; use cargo test/build --locked and cargo audit.
- Android: Gradle/SDK build configuration and native platform APIs; CI verifies APK signing and permissions and runs emulator tests.
- Web: npm audit --omit=dev --audit-level=high and browser regression checks in CI.

RC28 reported zero npm vulnerabilities and an unmaintained chrono advisory (RUSTSEC-2026-0543), as recorded in the phase history. This is historical evidence, not a fresh certification. RC33 initially failed locked compilation because a broad version substitution changed crc32fast into crc33fast. Five references were restored, and a regression guard checks the crate name and exact application version.

Review the advisory output for the exact release commit; do not describe a successful audit as proof of absence of vulnerabilities. Current release gates remain open.
