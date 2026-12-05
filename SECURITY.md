# Security policy — RC33

Report security issues privately to the maintainer. Do not post credentials, private documents or exploit details in public issues.

## Current security model

Lisbook is local-first, with no account or production authentication. User files and reading notes are not uploaded by the reader. Optional discovery, streaming and downloads make network requests to the configured LibriVox/Internet Archive sources; Web also uses same-origin bounded serverless endpoints. This is not an anonymity guarantee.

- Web: content security policy, restricted source URLs, allowlisted packaged assets, content-addressed offline shell; HTTPS and actual deployment headers must be verified.
- Windows: Tauri capabilities scoped to the library window; ID-based native media access, authorized roots and locked Rust dependencies.
- Android: authorized SAF roots, app-private downloads, native foreground audio, signature-protected app broadcasts; no broad filesystem permission or general-purpose JavaScript native bridge.
- PDF.js and EPUB parsers process untrusted documents locally with size limits. These limits do not constitute a security proof.
- Candidate Windows binaries are unsigned; Android debug builds are test-only. Public release signing and device verification are separate gates.

## Historical credential incident

The client-side Gemini integration was removed. The credential owner must revoke the exposed key: old commits and upstream copies still contain it. Do not test or use that credential. No credential rotation or history rewriting was performed.

## Verification scope

CI performs dependency advisory checks, packaged asset/CSP checks, browser and native smoke tests. The corrected RC33 revision requires exact-commit CI confirmation. Static and automated checks are not a full penetration test, independent binary malware assessment, or review of all Git history. See [dependency audit](DEPENDENCY_AUDIT.md) and [release gates](docs/phase-06-adaptive-premium-experience.md).
