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

## 10.03 — Approved visual reference, landscape shell (first increment)
Owner approved visual concept on 5 Dec 2026. Implemented width-dependent labelled rail, persistent settings destination, full-width native audio dock across rail and main column, compact search entry, resume cards, real cached LibriVox discovery and contextual panel backed by actual history/downloads. Portrait keeps its mobile layout. Context pane appears only at >=640dp remaining content width; narrow landscape uses compact rail. Mockup account, notification and recommendation controls are not implemented because there is no account or recommendation backend. Search opens existing Discover. Context lists saved chapters, links to provider chapter catalogue for online content. Double-page EPUB, independently scrolling detail panel and complete streaming queue remain pending; no claim of visual or physical acceptance. CI previous Android runtime failed because emulator adb device went offline; not a demonstrated app error.

## 10.04 — Landscape EPUB spread (initial implementation)
Reading page count and navigation now derive from measured column width; two-column spreads when >=560 CSS px of actual reading area fits in landscape, otherwise one column. Shared reader works across platform shells; CSS preserves the existing text DOM and annotations. Regression test rotates an Android reader mock between portrait and landscape and turns spreads in both directions. Physical rendering, exact text-anchor restoration during reflow, and contextual notes/settings panel still require acceptance. The contextual home pane is excluded from the width calculation for resume-card side-by-side placement.

## Sticky native headers
Fixed toolbar outside scrolling content for Home, Discover, Library, Settings, Downloads, Ebook catalogue and Player, preserving native safe insets and responsive width. Only body scrolls; existing reader web toolbar is separate. Instrumentation verifies real scrolling with unchanged toolbar position at two widths. Detailed catalogue book summary and reader contextual panel remain separate refinements. Physical validation pending.

## Reader and auxiliary navigation refinement
Settings, Downloads and Ebook catalogue use shared native navigation and subscribe to the existing service-backed dock while visible. Full Player landscape uses cover/title at left, downloaded chapters at right and fixed transport below the scrolling body. Shared dock balances metadata and options around centered transport. Existing stream playback remains supported; complete online queue and independently scrolling fixed book summary are still pending. No physical validation claimed.

## Shared document reader refinements
Settings moves into the reading layout; wide landscape uses a sticky right pane and smaller screens use a dismissible overlay. Settings, notes and contents/search are mutually exclusive. PDF fit-page height subtracts measured toolbars/footer and defaults to fit-page on Android when no preference exists. Width changes trigger PDF refit. Tests cover panel placement and return to portrait. PDF rotation and full native immersive-shell synchronization remain pending; native audio continues while reading via MainActivity.

## Immersive shell and rotation
Android reader focus requests only two fixed same-origin main-frame routes, intercepted from the current packaged reader page. Navigation and dock visibility are suppressed without stopping AudioService; Back restores both. No general JavaScript/native bridge was added. PDF rotation is session-local and uses PDF.js viewport rotation for both canvases and text layers. Full native player uses separate book and chapter scroll panes in landscape. Tests added for PDF rotation with annotation overlays; physical immersive/rotation and complete streaming queue remain unvalidated. Catalogue detail independent scrolling is still pending.

## Catalogue detail scroll separation
Landscape book details at >=600dp remaining content width move into a dedicated weighted pane with independently scrolling cover/metadata and chapter list. Download status, loading and cancellation move with the detail pane; compact layouts preserve their original single scroll. Existing twelve-item chapter paging remains, with icon navigation. Corrected PDF rotation regression expectations to match the 300x150 landscape fixture. CI and A9 acceptance pending; online chapter queue still not integrated.

## Native chapter queue candidate
Provider chapters are retained in a bounded process-local cache and activated for the selected book by AudioService. Both player and dock use stable chapter numbers rather than redirected stream URLs. Chapter selection prefers an existing download and otherwise resolves a validated archive.org HTTPS MP3 off the UI thread. Stale selections are rejected after stop/new open; prior audio continues if resolution fails. Queue is not persisted across process death and end-of-chapter autoplay is not implemented. A direct file or unknown catalogue retains downloaded-only fallback. Physical streaming acceptance pending.

## Queue resilience
Last active provider inventory is persisted locally and revalidated on restoration; book identity, URL allowlist, count, duplicate IDs and size bounds enforced. Stable chapter numbers persist with history. Automatic advance uses the same background resolver as explicit selection; cancellation generation prevents stale callbacks after stop/pause/new open, and completed playback clears its progress. Instrumentation uses two real offline audio fixtures for previous/next and automatic advance, plus malformed queue cases. Network playback and timer/foreground behavior still require actual device acceptance.
