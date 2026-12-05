# Phase 06 — Adaptive Design & Premium Experience
Status: 06.01 foundation implemented; CI and device acceptance required. Base RC23 c16f365 (green Web, Android, Windows). Work remains isolated in a stacked PR; no functional branch merge.

## Intent and source
User references: Litverse (editorial catalogue, compact controls, two-page reading) and PodStream (workspace, contextual details and persistent audio bar). Adopt composition, not their brands, proprietary artwork, ratings or subscriptions. Keep local-first and genuine provider covers.

## Design rules / cognitive ergonomics
- Gestalt proximity and common region: 4–8 within a control, 12–16 related elements, 24–32 between sections; whitespace before borders. Similarity: consistent roles, icon sizes, selected states; figure-ground: covers and reading surface dominate. Alignment and continuity: consistent grid, left aligned metadata.
- Hick–Hyman: one primary action per decision, advanced options disclosed on demand; avoid arbitrary hard limits. Fitts: 48 dp native and 48 CSS px common controls, spacing; keyboard focus and labels. Jakob: familiar navigation, no invented controls. Miller: meaningful grouping, not a mandatory seven-item limit. Von Restorff: accent for action and selected state. Norman: signifiers, mapping, feedback, constraints, conceptual model, discoverability; preserve explicit download success and failure.
- Color: dark green neutral surfaces, accent lime for active/primary, dark ink on accent; red for errors with wording; never rely on color alone. Text contrast >=4.5:1 normal, >=3:1 large and relevant control boundaries; WCAG 2.2 AA target, not certification. Reader light/dark/sepia independent. 60–30–10 is an optional composition heuristic, not a fixed requirement.
- Layout: 320–599 compact bottom nav; 600–999 medium rail; >=1000 desktop expanded sidebar; >=1100 book detail split; native rail when available width >=600dp AND height >=400dp. Width based on current window, not device name. Full reader retains dedicated layout. Breakpoints are product decisions.
- Motion: 160–220 ms for non-essential state changes, reduced-motion respected. No motion that delays actions.
- Accessibility: visible focus, labels on icon-only targets, clear error/empty/loading states, font scaling, no horizontal page overflow, logical keyboard order. Verify physical device and screen reader manually.

## Delivery sequence
06.01 tokens, adaptive shell, home, catalogue split details, grids and responsive review (this PR).
06.02 editorial catalogue with context panel retaining search results, consistent library filters, collections, recent items and real covers; no synthetic ratings.
06.03 shared audio workspace, cross-page persistent Web/desktop player lifecycle, download queue and offline labels; native parity.
06.04 immersive PDF/EPUB: true double page and horizontal pagination, accessible contextual annotation and reader typography; retain RC23 persistence.
06.05 settings, notebook, favorites and collections parity, light/dark UI preferences.
06.06 QA: screenshot review at 320/360/599/600/768/999/1000/1280/1440, landscape/portrait, font scaling, TalkBack, keyboard, WCAG audit, real provider audio, offline PDF/EPUB and saved notes, Windows installer and Web deployment. No release until regression and real device acceptance.

References: https://www.nngroup.com/articles/principles-visual-design/ ; https://www.nngroup.com/articles/gestalt-proximity/ ; https://www.nngroup.com/articles/common-region/ ; https://www.w3.org/TR/WCAG22/ ; https://developer.android.com/develop/ui/views/layout/build-responsive-navigation ; Donald Norman, The Design of Everyday Things (revised edition).

RC24 labels all platform candidates consistently. Additional visual regression captures cover the actual book detail at 360/768/1440, checking the split or stacked geometry. Native instrumentation checks both width and height thresholds; physical rail orientation still requires hands-on testing.

## 06.02 RC25 — Editorial catalogue and personal shelf
Implemented: contextual results retained on wide Web/Windows views, keyboard return focus, full-card catalogue targets, page-local title/author sorting, square audio and portrait document covers, filters for favorites/imports/downloads/in-progress, local editable collections, real audio resume from existing player history, native card density and 48dp filter targets. Web saved PDFs/EPUB remain in the existing document view; unified cross-format library and Web ebook provider integration are not claimed. Android catalogue still navigates to its detail screen. Validation: existing reader/audio regression plus contextual layout and focus checks. No release or merge until CI and device acceptance.

## 06.03–06.04 — audio and immersive reader candidate
Audio: real local covers, explicit play/pause, visible chapter queue, online sequential playback and seek/speed, exact downloaded chapter routing, compact native artwork. Web separate-tab listening is explicit; uninterrupted same-tab cross-page playback still requires a persistent application shell and is not claimed. Android uses its existing service. Reader: optional PDF spread with active first page and selectable next-page preview, EPUB horizontal column flow (wide screens may show two columns), contextual annotation shortcut, local horizontal resume. Notes remain anchored to the existing section model; second PDF page must be activated before annotation. Existing EPUB sanitizer retained. These changes are shared Web/Windows/Android reader assets, pending CI and physical review. Not a claim of full EPUB layout fidelity, OCR, or fully paginated semantic page numbers.

## 06.05 — Personal Knowledge Workspace RC27
Shared Web/Windows saved audio and PDF/EPUB shelf: format and collection filters, local document favorites, recent document resume from home, preserving existing IndexedDB records on reimport. Android native shelf: editable local collections and collection filter for linked media/downloads; existing favorites retained. Shared reader: annotation themes, tag filtering, counts, Markdown tags and opening locally saved source from notebook. Core Web/Windows shell dark/light/system appearance with local preferences; Android native chrome remains dark, EPUB theme remains independent. Desktop indexed folder library still separate; no cross-device synchronization, no full unified history for every native file, no backup restore of shared annotations claimed. CI and physical tests required.
