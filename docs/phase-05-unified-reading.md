# Phase 05 — Unified Reading Experience

Base: RC9 / e080f78. Isolated branch, no production merge until regression and device gates pass.

## 05.01 — Benchmark and design direction
- [Audiobook Dark UI, Akshita Mishra](https://dribbble.com/shots/16480728-Audiobook-Dark-UI): artwork-led discovery and clear player hierarchy.
- [Spokenly, Kevin Larrahondo](https://dribbble.com/shots/25259061-Spokenly-app-design-Search-Library-and-Narrator): two-column library, compact filters.
- [Audiobook Streaming, Aliaksandra Yasinskaya](https://dribbble.com/shots/23726375-Audiobook-Streaming-Mobile-App): saved collections and artwork-focused player.
- [Hedwig dashboard, Roman Lieli](https://dribbble.com/shots/27385892-Hedwig-Book-Reading-Audiobook-Dashboard): desktop side navigation, book grid, contextual details.
These are interaction/layout references, not assets to copy.

## 05.02 — Design rules
Retain Quiet Knowledge dark green tokens and Lisbook brand. Prefer artwork, concise labels, 48dp controls, clear selected states and contrast. Mobile discovery grid (two columns), detail header, compact chapters; desktop/web adaptive grid and contextual panel later. Missing artwork uses an explicit neutral audio fallback, never unrelated commercial artwork.

## 05.03 — First Android implementation
LibriVox API documentation: https://librivox.org/api/info (coverart=1; optional JPEG and thumbnail).
Use provider artwork only; validate HTTPS host and redirects; cap responses at 2 MiB, decoded dimensions and pixels; background loading, bounded cache; preserve available cover beside downloaded chapters; no network on offline library. Older downloads without cached artwork retain fallback. No requirement for artwork to download audio. Physical catalogue test still required.

## 05.04–05.10 — Next gates
- Home/Library/Discover responsive redesign; cover grid/list, recent playback, progress, filters, full player.
- Provider abstraction: LibriVox audio, Gutendex/Project Gutenberg EPUB (https://gutendex.com/ and https://www.gutenberg.org/help/file_formats.html); Standard Ebooks OPDS and Internet Archive public PDF as separate feasibility checks.
- Only download explicit freely available files; respect territorial rights and source limits; never bypass borrowing, logins or DRM. A LibriVox coverart_pdf is a CD insert, not the text of the book.
- Validate format signatures, limits, redirects and storage quotas; atomic files and metadata; offline reader integration, download cancellation/recovery, favorites and reading progress.
- Windows/web parity and screenshot review. Preserve RC9 data and verify upgrade signing, device playback, airplane mode, corrupt/missing covers, network failures.

## RC11 — Ebook catalogue and reader slice
Gutendex metadata search is public; Gutenberg download is an explicit handoff to its official book page, not automated scraping or deep-linking (https://www.gutenberg.org/policy/robot_access.html). Standard Ebooks full OPDS requires membership (https://standardebooks.org/feeds). Internet Archive search and fresh metadata checks accept only explicitly marked public-domain/CC0 texts without access flags; file format, filename, size and signature validated. PDF 32 MiB, EPUB 64 MiB, 512 MiB document quota. Downloaded files live in private app storage; reader uses a narrow same-origin local endpoint, no remote web bridge. Saved page/chapter index persists locally. Device and live provider testing required; ebook covers, resilient transfers, unified recent documents and desktop/web catalogue remain pending.

## RC12 — Listening and reading comfort
Native full-screen player via mini-player and playback notification. Cached source artwork, seek slider, playback speed (0.75–2x), 15/30/45/60-minute pause timer, compact mini-player, local recent audio position and recently opened downloaded documents. Timer is in-process, not a wake-up alarm; speed persisted; no automatic play on paused speed change. Document history records opening, not successful rendering; reader page persistence remains RC11. Online artwork is best effort. No claim of full web/desktop parity.

## RC13 — Reference mockup implementation
Three supplied 1056×1408 visual concepts: home, library, full audio player. Shared dark editorial palette, lime accent, compact branded header, hero with real cached provider covers, continuation panels, four shortcuts, horizontal discovery shelf, three-column library grid (four on tablet), list toggle, unified media/Offline/Favorites filters, alphabetical/recent sort, contextual actions, progress when known, player artwork and compact controls. French labels on the three reference screens and navigation. Actual files and rights only; empty states and neutral covers when unavailable. Reference images are raster concepts, not a measured design system; layout adapts to handset width and accessibility. Pixel-match review requires actual screenshots with populated library, real covers and correct app foreground; no claim of pixel-perfect equivalence until reviewed. Ebook cover extraction, fully unified document progress display, exact animations and other screens remain separate.

## RC14 — Cross-platform editorial extension
Android: branded Discover and ebook catalogue, responsive cover grids, book detail, dedicated completed-download view and Settings with local history clearing; transfers still controlled in source screens. Browser/Tauri: shared dark palette, desktop sidebar, tablet/phone layouts, home shelves from local library, list/grid controls, reader theme and text-size preferences, consistent catalogue/chapters/settings styling. Native Android covers remain provider-backed for audio; ebook and web covers still typographic fallbacks. Browser/Tauri catalogue transport is unchanged (Tauri currently offline only). No account, notification or sync features added. Screenshots at 360, 768 and 1440 CSS pixels are captured by Playwright; real Windows installer, actual tablet, macOS and visual comparison are separate gates.

## RC15 — Artwork and Windows packaging
Internet Archive document thumbnails via validated item IDs; separate bounded image cache, preservation alongside saved files when available, offline document cover use. Gutenberg remains a metadata catalogue with official-page handoff and no automated image hotlink. Web LibriVox requests provider artwork, validates domains, uses image-only CSP allowlist and neutral fallback. On audio download a best-effort bounded CORS artwork copy can be saved in IndexedDB; source restrictions may prevent it. Desktop home.js included in allowlist; desktop CSP permits local blob artwork only, Windows CI runs for phase-5 and installs fixed NSIS 3.12.0 if unavailable. Windows network catalogue still not implemented; document-local previews and centralized transfer management pending. No pixel-perfect or real device claims.

## RC16 — Physical-device feedback
Aligned four equal-height secondary player controls, single-line labels, source artwork identity persisted in recent audio and restored on resume; online player can fetch missing artwork. LibriVox extended catalogue results are shown only if at least one of the first two metadata MP3 URLs responds positively to a bounded HEAD probe; no claim all chapters are playable. Timeouts and archives without listed sections are conservatively omitted; raw pagination remains available. Web API follows same positive verification; no arbitrary proxy. Old unverified home catalogue cache is ignored. Ebook progress tint/labels polished. Regression tests cover empty/broken audio, successful probe and aligned player controls. PDF/EPUB passage highlights, quotes and anchored notes are not yet implemented; desktop document-level notes are separate.

## RC17 — Active Reading (first slice)
Shared reader: select an EPUB passage or extracted PDF text, choose one of four colors, save optional personal notes, bookmark a page/chapter, navigate current-document notes, delete and copy a local Markdown notebook. SHA-256 edition identity for imported files, downloaded Android documents and indexed desktop PDFs; indexed desktop EPUB uses library ID with exact-text anchor validation. All notes localStorage, capped at 300, no remote sync or modification of original files. Overlapping highlights rejected; PDF highlights on extracted text, not canvas; scanned pages need OCR later. Browser storage can be cleared, so export important notes. Reader progress restored for supported local documents. Offline regression coverage added for PDF text notes, EPUB highlight, bookmark and reopen. Physical device selection and Windows execution still separate verification.

## RC18 — Tablet field feedback and transfer diagnostics
Physical RC14 screenshots showed overly stretched buttons, landscape book headers and chapter rows. Center content at max 920dp on tablets; compact hero and empty-state actions; bounded cover sizing; two-column audiobook detail at >=840dp with 280dp summary and 24dp gutter; French filters use stable internal search values. Download failures now distinguish HTTP, timeout, DNS, TLS, invalid payload, and known storage failures; one retry on transient network/HTTP errors, size-based free-space preflight; no permission expansion or deletion of completed audio. Actual RC14 error cause unknown without device logs; source listing verified, MP3 transport not verified. Tablet screenshot and actual downloads still need validation. Whole-book download not implemented by the next-chapter button.
