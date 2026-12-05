# Phase 08 — Update Management & Distribution

Status: implementation candidate, pending exact-commit CI, authorized production keys and physical acceptance.

## 08.01 Architecture
Public GitHub Releases provide stable tag and asset metadata. Web deploys separately. Only vMAJOR.MINOR.PATCH, non-draft, non-prerelease releases are eligible; compare version components numerically. Native lookup is fixed HTTPS, bounded to 256 KiB, no arbitrary URL from JSON. The APK/EXE asset names are fixed: Lisbook-android.apk and Lisbook-windows-x64-setup.exe. Require uploaded state, exact repository/tag/asset URL, bounded positive size up to 200 MiB and SHA-256 digest. Redirects only to release-assets.githubusercontent.com. Checks on settings opening are opt-in.

## 08.02 Windows
Windows uses the existing per-user NSIS installer rather than a Tauri plugin migration in this increment. This is an explicit architecture decision to keep the validated packaging and locked Rust dependencies. Download checks size, digest and PE header; Windows Authenticode must report Valid for the installed executable and downloaded installer, with identical signing certificate SHA-256 and installer FileVersion matching the stable tag. No private key in client. Uses fixed system PowerShell trust check without interpolating untrusted strings into script code, then explicit installer launch and app exit. Unsigned RCs cannot use this path; first trusted signed installation is required. Certificate rotation requires a manual trusted upgrade. No background install, download cancellation or progress percentage on Windows yet. Do not claim Tauri updater/minisign is integrated.

## 08.03 Android
Explicit confirmation, private bounded APK staging, SHA-256 and size verification, exact package name, versionName, strictly greater versionCode, identical nonempty installed/candidate signing certificate sets, then read-only content URI grant to OS installer. OS makes final package signature/install decision; user must approve install-from-this-source permission. Cancellation and failed staging clean up partial files. No silent installation. Debug-to-production signer mismatch is refused; do not uninstall to bypass it. Existing files may remain cached until system cleanup. Signer rotation is not supported automatically.

## 08.04 Web
New worker caches the complete allowlisted shell before waiting. Active worker uses its own cache first, no mixed network-first shell. Explicit activation request is rejected if another in-scope window is open; user closes other tabs, then refreshes. No forced page refresh in other tabs. Initial installation activates naturally. Cache cleanup is scoped to lisbook-shell-* and never touches IndexedDB/localStorage. Real Chromium test simulates old-to-new worker, multi-tab rejection, explicit reload and local data preservation. Production cache upgrade still requires testing.

## 08.05 Interface
French settings for version, stable channel, manual check, opt-in settings-open check, update confirmation and error states. Android provides transfer progress in MiB and cancellation; Windows has busy status and confirmation, Web has explicit refresh. Physical UI acceptance pending.

## 08.06 Signing
Authorized Android keystore and expected certificate SHA-256; Windows trusted code-signing identity and expected certificate SHA-256. The draft pipeline supports an approved exportable PFX only where the provider allows it; for hardware/cloud-backed signing adapt the signing step to that provider, never export protected keys. Authenticode signature and trusted timestamp for both EXE and NSIS. GitHub protected environments android-release, windows-release, release-publish must be configured by maintainer. No production keys are generated or available here. Never send secrets in chat.

## 08.07 Distribution
Manual stable-distribution.yml on main verifies version parity (Cargo, npm, Tauri, Gradle, NSIS, CI artifact naming), requires successful exact-SHA main Web/Android and desktop push workflows, builds signed native assets, verifies signatures, creates a draft with SHA256SUMS.txt. Existing tag/release not overwritten. promote-stable.yml separately requires exact source SHA, draft checksums and explicit physical acceptance assertion; configure required reviewers on release-publish before using. Publication is not triggered by branch pushes. Draft files must be tested before promoting. Stable version metadata not yet set; RC33 cannot pass stable gate. No stable release created.

## 08.08 Tests
Native version/asset/mirror checks; Android rejects missing signing certificates and unsafe paths. Web worker migration test. Existing Windows installer smoke extended with in-place reinstall marker, and Android emulator same-signer reinstall marker test. These are automated data-retention proxies, not an actual signed version-to-version upgrade. Exact signed candidate physical update, invalid certificate/digest, permission denial, insufficient storage, offline network and recovery scenarios remain mandatory. All new tests require CI evidence.

## 08.09 Documentation
See [release acceptance record](release-acceptance.md), [user guide](user-guide.md), [CHANGELOG](../CHANGELOG.md). Previous green revisions do not certify the new update code.

## 08.10 Supply-chain hardening
Added independent Ed25519 manifest signing/verification at draft and promotion gates, with public key provisioned separately from release assets. Binds repository, channel, stable version, exact source commit, APK/EXE and SBOM/checksum files. Tests generate ephemeral keys and reject tampering, wrong key, version or SHA mismatch. Pinned GitHub attest action generates build provenance and CycloneDX SBOM attestations in each native build job; promotion verifies repository, workflow and exact source digest. Lockfile inventory is conservative, not a complete binary SBOM. Production key is absent and workflows have not yet run. Native updaters do not verify the new manifest, and full TUF (root/targets/snapshot/timestamp roles, expiry, persistent rollback state and key rotation) is not implemented. No SLSA level is claimed. See security/README.md.

## 08.11 Native manifest verification and TUF repository groundwork
Windows uses pinned ed25519-compact verification; Android 13+ uses system Ed25519. Both require an embedded nonempty production public key and check exact signed manifest bytes, release version/repository, asset SHA-256 and length before download. Key is deliberately absent; no native installation until configured. Android API 26–32 retains manual release discovery only. RFC 8032 vector and tamper tests added. Python-TUF repository tooling creates standard root/targets/snapshot/timestamp metadata with distinct role keys, 2-of-3 root and targets thresholds, hash/length links, expiry and monotonically incremented metadata versions; offline verification uses official ngclient and persistent state. Promotion requires externally signed TUF metadata and pinned root. CI tests cover thresholds, rollback, expiry and modified targets. No production TUF metadata generated, root rotation/refresh hosting and native TUF client integration remain open. No SLSA claim. See security/README.md.

## 09.01 Stabilization
Android Ed25519 provider import failure addressed by pinned Tink pure-Java public signature verification; retains minSdk 26 with runtime tests pending. TUF repository tooling now supports dual-threshold root rotation and snapshot/timestamp renewal while preserving signed targets bytes, with reference-client regression cases. Native TUF and online metadata hosting/renewal scheduling remain release blockers.

## 09.02 Stabilization fixes
Windows smoke selectors updated for French workspace and a stable data-action selector without dropping playback/reader checks. Library dialogs and reader messages localized with regression test changes. Added opt-in scheduled TUF online renewal workflow (six-hour cadence) and temporary two-role config helper; requires externally provisioned protected environment, reviewed metadata branch and published stable assets. Production execution not yet validated. Native TUF and seamless same-tab playback remain pending.
