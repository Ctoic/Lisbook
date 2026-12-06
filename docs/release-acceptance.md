# Lisbook 1.0.0 — Release acceptance record

Status: OPEN. Do not mark PASS without evidence. A successful candidate build is not proof of a signed, deployed or physically validated stable release.

## 1. Build and integration

Candidate version: 1.0.0-rc.34 (working branch). Before acceptance, assign one immutable candidate commit, and ensure Android versionCode increases for a new distributed build. Record SHA, date, artifact names and SHA-256 checksums. Never replace an existing release with different bytes under the same version.

- [ ] Web tests, responsive checks, dependency audit and packaged asset integrity pass.
- [ ] Android build, APK permission/signature checks and emulator runtime tests pass.
- [ ] Windows locked native tests, WebView2 smoke, build, installer install/uninstall smoke, RustSec audit and desktop security pass.
- [ ] Review live-provider, Lighthouse and screenshots; verify actual production URL, TLS, headers and service worker update after deployment.
- [ ] Verify exact candidate vs main comparison, document limitations and resolve any critical issues.

Evidence available at review: commit f3b974af5c131ab15141bb6cd33e495dad143f5e passed both [Web/Android](https://github.com/YakeDev/Lisbook/actions/runs/47531789491) and [Desktop](https://github.com/YakeDev/Lisbook/actions/runs/47531789401) workflows. Later native and streaming changes are not covered by that result. The branch was 107 commits ahead of main, zero behind at commit 806f59d; PR #11 mergeable but draft. Do not merge an earlier green SHA as a substitute for latest acceptance.

## 2. Physical-device acceptance

Record device, OS/browser version, candidate SHA, date, tester, PASS/FAIL, observation, and evidence. Use authorized or synthetic media only. Run applicable checks on Windows x64, Web desktop/mobile, Android phone and tablet (portrait and landscape).

| Check | Windows | Web | Android phone | Android tablet |
| --- | --- | --- | --- | --- |
| Install/update; version matches; existing library retained | Pending | Pending | Pending | Pending |
| Navigation, focus, labels, 200% text where supported; no clipped actions | Pending | Pending | Pending | Pending |
| Open local MP3, seek, chapter, speed, resume | Pending | Pending | Pending | Pending |
| Browse LibriVox, play chapter, cancel/download, verify offline playback | Pending | Pending | Pending | Pending |
| Open PDF/EPUB, zoom, page turn, highlight, notes, reopen | Pending | Pending | Pending | Pending |
| Switch pages during audio; distinguish same-tab interruption from separate-tab playback | Pending | Pending | Native service | Native service |
| Rotate while playing/reading; notification and lock-screen controls | N/A | Pending mobile | Pending | Pending |
| Authorized folders, SD card/provider where applicable; unlink without deleting originals | Pending | N/A | Pending | Pending |
| Offline app restart, saved content, update and data recovery | Pending | Pending | Pending | Pending |
| Installation/signing verification | Pending | HTTPS | Pending | Pending |

Do not uninstall an existing debug APK merely to make a differently signed release install; private data can be lost. Back up original media and export notes before any migration. Test signature-compatible update and a separate clean installation on a disposable test device. Do not infer real-device PASS from emulator screenshots or video feedback.

## 3. Signing and distribution

Android: existing manually dispatched [Signed Android candidate](../.github/workflows/android-signed.yml) runs on main with protected environment android-release. The maintainer provisions the authorized existing keystore (or an approved new release identity with a documented migration) using protected secrets LISBOOK_KEYSTORE_BASE64, LISBOOK_STORE_PASSWORD, LISBOOK_KEY_ALIAS and LISBOOK_KEY_PASSWORD. Do not send keys/passwords in chat, source or issue. Keep backup offline. Verify APK with Android SDK apksigner verify --verbose --print-certs, compare expected certificate fingerprint, verify version and hashes. A debug-signed APK is not a public release.

Windows: current NSIS installer and exe are unsigned. Obtain an authorized code-signing identity through a supported signing provider (hardware/cloud or approved signing environment). Sign the production exe before packaging, then sign the final NSIS installer with the same approved identity and trusted timestamp. Verify both with Windows SDK SignTool verify /pa /all /v, review signer identity and timestamp, and test installation on a clean trusted Windows machine. Do not publish a self-signed or untrusted certificate as publicly trusted. Do not export protected private keys or weaken SmartScreen. No authorized signing identity or signed output has been verified here.

Web: HTTPS/TLS, secure origin and deployment integrity are the relevant controls; do not describe the PWA as having an APK/EXE signing certificate.

## 4. Merge and publication

- [ ] Physical acceptance recorded and blockers reviewed.
- [ ] Latest candidate exact-SHA CI green, including security checks.
- [ ] Confirm branch integration strategy: PR #11 is stacked on #10; compare ancestry of older PRs before integrating, never duplicate or silently discard work.
- [ ] Integrate code to main after candidate gate; main CI green. Main integration is distinct from publishing a stable tag.
- [ ] Prepare final version metadata and signed artifacts for the same final source commit; validate update/installation.
- [ ] Create annotated v1.0.0 tag and stable release only after release checks, with artifact checksums, signing status, release notes and limitations. Publish Web separately and verify production.
- [ ] Attach evidence links to release notes; record rollback procedure.

## Open limitations

Full French coverage of legacy and current pages is not yet independently verified. Native layout parity requires physical testing. Audio is continuous when the audio tab stays open; same-tab navigation unloads the document and is not seamless. Streaming position recovery is not equivalent to a persistent audio engine. Signed release assets and physical-device acceptance are not yet evidenced.

## 5. Update acceptance (Phase 08)
- [ ] Stable discovery: no release, newer/equal/older, RC excluded, HTTP errors and offline tested; no arbitrary URL or forced installer execution.
- [ ] Windows production signing identity plus Tauri updater public key and independently signed update artifact; verify invalid signature rejection and compatible upgrade.
- [ ] Android release key and monotonic versionCode; verify package identity, signer and downloaded hash before invoking the OS installer; consent and denial tested.
- [ ] Web worker change with no forced page reload; verify offline cache upgrade and preservation of IndexedDB.
- [ ] Physical upgrade from a signed previous build to the next signed build, including rollback/recovery and data retention. No PASS until evidence is available.

### Phase 08 implementation update
The native download paths now exist. Windows intentionally uses existing NSIS plus Authenticode same-signer verification instead of Tauri updater plugin in this increment; update the earlier Tauri-specific gate to require the implemented Authenticode path, or explicitly approve a future migration. Android stages verified APK and requests OS consent. The stable distribution workflow creates a draft only and a separate promotion workflow requires the exact draft source/checksums and explicit acceptance. Production secrets, signing provider, protected environment reviewers and physical version-to-version upgrade evidence remain unverified.

## RC34 mandatory regression matrix

Candidate builds are test artifacts, not a signed beta release. Record exact commit, device/OS, orientation, actual result and evidence for each case. No percentage or sign-off based only on code being committed. Any failure blocks promotion; unavailable physical devices remain pending.

| Scope | Required scenarios | Evidence |
|---|---|---|
| Adaptive UI | Phone portrait/landscape; A9 portrait/landscape; split screen; Windows resizes; system insets and keyboard; large font; sticky headers; settings/downloads navigation; no clipping or overlap | CI + physical screenshots |
| Audio | Local MP3/M4B/WAV; online stream; downloaded fallback; pause/resume; seek endpoints; speed; timer; queue first/middle/last; auto-next; rapid selection; stop while resolving; failed URL; network loss; focus loss; background; restart and restored position | Native instrumented fixtures + real-device tests |
| EPUB | Legacy XHTML, malformed XML/DTD, large chapters, illustrations, notes, page spreads, rotation, narrow panes, restored location, immersive exit | Chromium/native tests + actual books |
| PDF | Portrait/landscape source pages, fit width/page, rotation 0/90/180/270, notes/highlights, zoom limits, page navigation, panel changes, low viewport, immersive exit | Chromium/native tests + actual documents |
| Updates | Stable/RC ordering, draft rejection, equal/older versions, offline, malformed metadata, expired/rollback TUF metadata, invalid hash, signer mismatch, interrupted download, insufficient space, install/upgrade preserves library | Automated fixtures + signed upgrade acceptance |
| Release | Exact-commit CI all green, locked dependencies, signed binaries, pinned keys, TUF native install-path integration, protected renewal, backup/restore, owner physical acceptance | Release gate and owner sign-off |

Production signing keys and pinned trust roots are not provisioned here. Do not publish unsigned candidates as trusted updates. CI debug artifacts may have a different signing certificate from an installed APK; back up before any migration. Stable versionCode must exceed 34. No claims of exhaustive coverage: device/vendor, network and filesystem combinations require risk-based testing.

## RC34 build evidence and distribution pipeline correction

The candidate at `327a5f08bb9da61bcceb0a2f901e03b79a59c6dc` passed all eight reported GitHub Actions jobs: Web, Android build/runtime, Windows build, desktop security, Rust audit, and TUF interop on Windows/Linux. Artifacts: Android run 47557906076 artifact 15948348809; Web artifact 15948238510; Windows run 47557906029 artifact 15949340229. These are testing artifacts, not production-signed releases. Subsequent distribution-only changes upload both SBOMs with their native binaries and verify standalone inventory attestations before signing the manifest. Stable gate also requires TUF interop on the exact main commit; the interop workflow now triggers on main and phase-6 pushes. Manifest regression tests reject missing or substituted SBOMs. Production credentials, native TUF integration, beta installation, full continuous web playback, and physical acceptance are still open. The release gate must not be treated as physical sign-off.

## PDF annotation regression
A later CI run of the otherwise green RC34 intermittently lost the selection/editor during a deferred PDF geometry refit. Initial document setup no longer schedules a redundant refit; layout refits compare measured geometry and defer while text is selected or a note is being drafted. The regression test resizes the viewport with a typed unsaved note. Exact-commit validation remains required.

## Real Android upgrade regression gate

CI builds a disposable APK with a genuinely increased versionCode and the same local CI signing certificate, then a copy re-signed with a different disposable key. On an Android 15 emulator, the mismatched signer must fail, the legitimate upgrade must succeed while retaining a private data marker, and installing the older APK without downgrade permission must fail. Fixtures are never published or included in a distribution artifact. This tests Android package-manager behavior, not production signing, a complete library migration, or a physical device. Only mark PASS once the exact commit's runtime job succeeds.

The local maintainer helper `scripts/prepare_update_public_key.py` derives only the public trust-anchor files from an existing offline Ed25519 private PEM, refuses overwriting and rejects unreviewed key rotation. CI tests use ephemeral keys. The production identity ceremony remains an owner action; a blank anchor is an intentional fail-closed condition.

## First official signed beta candidate

RC35 is reserved as the first official beta candidate, distinct from previously distributed RC34 debug binaries. The protected beta promotion verifies the exact draft identity, signed manifest, checksums, provenance and asset inventory, then sets prerelease=true without updating the stable latest release. Approval requires testing the actual signed binaries. No official beta is published by this commit. The existing Android debug signing migration and physical acceptance remain unresolved; native TUF and uninterrupted same-tab Web audio are not complete.

## RC40 — Atomic Design, adaptive layout and branding candidate

Status: OPEN. RC40 (1.0.0-rc.40, Android versionCode 40) supersedes the previously published RC39 only after successful compatible signing and installation. The refactor baseline at `91b410c3f0fc5f5941ae27157ff5e991e229c6db` passed all eight jobs across [static/browser](https://github.com/YakeDev/Lisbook/actions/runs/47653425343), [Web/Android](https://github.com/YakeDev/Lisbook/actions/runs/47653425344) and [Windows/security](https://github.com/YakeDev/Lisbook/actions/runs/47653425354). These results do not establish exact RC40 CI. Vercel reported a build quota limit. Before integration and distribution: require exact RC40 green CI, record actual phone, A9 portrait/landscape, Windows and Web testing, verify live catalogue and cache updates, review generated captures, and verify the deployed origin. Existing production signing workflows remain restricted to main and protected environments. Do not install debug artifacts over signed RC39 or uninstall to bypass a signing conflict. Signed production artifacts and release promotion require their existing gates; no release or tag is created by this version bump.
