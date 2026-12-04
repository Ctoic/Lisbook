# Security policy

Report security issues privately to the maintainer. Do not post credentials in public issues.

The client-side Gemini integration was removed. The credential owner must revoke the exposed key: old commits and upstream copies still contain it. Do not test or use that credential. No credential rotation or history rewriting was performed.

The runtime has no external dependencies or forms collecting credentials. Only catalogue JSON is fetched from the same origin. The local player uses blob URLs. CSP is provided via HTML metadata and deployment-specific `_headers` (including frame protection, nosniff and permissions policy). Verify actual HTTP headers before public release. Use HTTPS when deployed. No production authentication exists.

Static and browser checks cover the current tree, not the entire Git history, binary malware scanning or a full penetration test.
