# Dependency audit — Phase 1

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
