# RC18 integration gate

- Phase 4 workspace (PR #8) and Web/Android (PR #9) are ancestors of the RC18 head 6fedbb1. Their fixes for FFmpeg-independent fixtures and NSIS provisioning are already included.
- Consolidate the full tested product via PR #10 against main; keep the old branch refs until the integration PR is validated and merged. Do not merge earlier versions separately.
- PR #4 (smart library) and #5 (research) have independent commits; compare and review separately, without deleting or overwriting them.
- Android builds retry only explicit HTTP 429 failures, up to twice, and still fail on all other build errors. Cache remains disabled. No tests are skipped.
- Require green Android build/runtime, browser, Windows build/installer and security checks for the integrated head before merging. Physical testing is separate.
