# Phase 08 — Update Management & Distribution

Status: implementation in progress, not a release approval. Initial scope is read-only stable release discovery, not a binary updater.

## 08.01 Distribution architecture

Public repository YakeDev/Lisbook → tested exact commit → authorized signed builds → GitHub release tagged vMAJOR.MINOR.PATCH. Web deploys independently to its HTTPS host. No paid update server needed for discovery. Drafts and pre-releases must not appear in the stable channel. A separate RC/test channel, if added, must be explicit.

Native settings check only https://api.github.com/repos/YakeDev/Lisbook/releases/latest, HTTPS, bounded response (256 KiB), redirects disabled. Strict numeric stable tag comparison handles stable vs installed RC and excludes equal/older versions. Opening the fixed official releases page is a separate explicit action. Release metadata is not proof of artifact authenticity or availability. No external URLs received from release JSON are opened. Checks are opt-in on settings opening; no background polling or telemetry.

## 08.02 Windows

Implemented: installed version, native read-only release check through existing bounded system curl transport, fixed release page command. Tauri capabilities explicitly list the three new commands. No general-purpose URL opener or shell permission.

Pending: migrate compatible NSIS packaging to official Tauri updater artifacts (see https://v2.tauri.app/plugin/updater/), pin updater dependency and regenerate Cargo.lock in controlled CI, configure trusted updater public key, securely provision matching private signing key, verify signed update and reject invalid signature. Tauri updater signature is distinct from Authenticode. Both are release gates; existing NSIS install/uninstall and data-preservation behavior must be retested.

## 08.03 Android

Implemented: Settings version, bounded fixed HTTPS release lookup, optional settings-open check, browser action. No APK installation permission requested. No downloading APK or auto-installation.

Pending: signed APK metadata with versionCode, package id and SHA-256; bounded download to private storage; verify signed APK against installed app certificate and expected package id, versionCode and digest; use explicit OS package installer consent, with protected content URI and narrowly scoped install permission only if required. Preserve org.lisbook.mobile and authorized signing identity. If distributing through Google Play use its supported update flow instead. Never require uninstall to bypass signature mismatch. See https://developer.android.com/studio/publish/app-signing.

## 08.04 Web

Implemented: existing service worker registration update check from settings and controller-change notification. No forced page reload; user chooses to refresh. Initial activation is not labeled a new version. Existing worker still activates automatically; the page does not automatically reload. This is a cache change detector, not a complete waiting-worker/atomic-update protocol. Production deployment and actual old-to-new cache test pending.

## 08.05–08.09 Gates

- UI: common French settings section; physical Android/Windows/Web acceptance pending.
- Signing: release identity, protected CI secrets and certificate fingerprints required. No private key in repository or chat.
- Publication: build exact stable tag; signed binaries and checksums; GitHub release metadata and Tauri signed updater manifest generated only after verification; verify release visibility and hosted assets. No stable release published by this change.
- Upgrade tests: equal/older/RC/draft version handling, network failure, invalid signature, cancellation, insufficient storage, preservation of library/notes/progress on actual devices.
- Documentation: user and maintainer guides, release acceptance checklist and changelog updated.

Regression work: Android instrumentation previously crashed after navigation accessibility label changes; old English selectors updated to French and diagnostic logcat added. This is a plausible cause, not a confirmed runtime diagnosis until CI passes. Native comparison tests and Web update-center checks added. Latest exact-commit results pending.
