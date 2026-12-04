# Security policy

Report security issues privately to the repository maintainer via GitHub's private vulnerability reporting if enabled. Do not post credentials in public issues.

The Phase 1 branch removes the exposed client-side Gemini credential and disables the integration. The credential owner must revoke it; removal from the latest tree does not remove Git history or upstream copies. Do not use or test the exposed key.

Authentication, contact and newsletter are prototypes, not production services. No credentials should be entered. Remaining legacy CDN dependencies and deployment security headers need separate review.
