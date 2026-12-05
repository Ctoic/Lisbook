# Phase 10 — Tablet Experience & Reading Refinement

Physical Samsung A9 feedback: landscape rail works but native audio dock is too limited, EPUB standard DTD declarations are rejected, and pagination/panel layout require further work.

## 10.01 Native dock
Use actual measured available width and landscape eligibility. Compact portrait layout retains title/chapter/times/play and progress. Expanded dock adds real artwork (existing restricted cover loader), +/-15/30 s, interactive seek, speed and sleep timer, downloaded previous/next chapters where available and access to the full player. Online chapter queue remains unavailable in the shared native service; controls are disabled when there is no downloaded queue. System volume remains controlled by Android. Android emulator and physical A9 validation pending.

## 10.02 EPUB
Strip only exact standard XHTML/NCX declarations before XML parsing; keep DTD expansion disabled and reject custom declarations/entities. Test legitimate legacy EPUBs and malicious internal subsets. Named entities that require a DTD, complex SVG and full HTML/CSS fidelity remain unsupported. Test on the actual book supplied by the owner; it has not been provided.

## Remaining
10.03 double-page pagination with correct logical page anchors, 10.04 reader panels/illustrations, 10.05 orientation/transitions, 10.06 physical acceptance. No stable release implied.

## Navigation settings correction
A dedicated settings destination is present at the bottom of the landscape rail and as the compact Réglages tab in portrait. It opens native SettingsActivity directly, including from the reader shell. Measure both navigation variants at constrained widths/heights in instrumentation. Physical Samsung A9 confirmation remains pending.
