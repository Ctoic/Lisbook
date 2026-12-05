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
