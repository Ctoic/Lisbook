# 02 — UI/UX Design | Lisbook

Status: revised green palette accepted by the user; high-fidelity functional web prototypes implemented on the design branch. Browser and usability validation pending.
Dependency: Phase 1 security baseline must pass CI and merge before this design is integrated.

## 02.01 Product definition

Lisbook is a personal, local-first reading and listening workspace. The primary job is to open authorized audio files and listen comfortably without an account or upload. The secondary job is to discover book metadata. Later releases may add personal library persistence, reading, notes and learning tools. Never represent these future capabilities as implemented.

Design principles: quiet editorial design, fast loading on limited networks, accessible controls, privacy by default, truthful availability states. No advertising, tracking, external font dependency or unverified media.

## 02.02 Information architecture

- Home: start listening, discover the catalogue; explain local privacy.
- Catalogue: search, genre filter, results count, metadata and unavailable recording state.
- Local player: import audio, choose chapter, seek, pause/play, speed, previous/next, error and empty states.
- Help: supported formats, privacy, no persistence, troubleshooting.
- Future only: My Library, reader, annotations, learning mode, preferences, offline app shell. Do not expose as active links until implemented.

Mobile: simple header and compact navigation; player controls reachable by thumb. Desktop: spacious content, two-column player at widths >= 900px. Do not imply file persistence or continuous playback between pages.

## 02.03 Core journeys and wireframes

### Home (desktop)
```
+---------------------------------------------------+
| LISBOOK              Catalogue  Player  Help      |
|                                                   |
| Listen. Learn. Explore.     [Abstract book motif] |
| A private space for your audiobooks.             |
| [Open local player] [Browse catalogue]           |
|                                                   |
| Local audio | Browse books | Privacy first       |
+---------------------------------------------------+
```

### Catalogue (mobile)
```
+-------------------------+
| Lisbook     Menu        |
| Catalogue               |
| [Search title/author]   |
| [Genre: All       v]    |
| 11 books                |
| +---------------------+ |
| | Title / Author      | |
| | Genre / Description | |
| | Metadata only       | |
| +---------------------+ |
| ...                     |
+-------------------------+
```

### Local player (desktop)
```
+---------------------------------------------------+
| LISBOOK                  Catalogue  Player  Help  |
| Local player                                      |
| [Choose files]                                    |
| +---------------------+ +-----------------------+ |
| | Track / status      | | Playlist / chapter    | |
| | Native audio player | | [Chapter selector]    | |
| | [Prev] [Next]       | | Local-only notice     | |
| | [Speed]             | |                       | |
| +---------------------+ +-----------------------+ |
+---------------------------------------------------+
```

### Local player (mobile)
```
+-------------------------+
| Lisbook     Menu        |
| Local player            |
| [Choose audio files]    |
| Track name / status     |
| [Native audio controls] |
| [Previous] [Next]       |
| Speed [1x v]            |
| Chapter [Select v]      |
| Local-only notice       |
+-------------------------+
```

## 02.04 Design system direction

Working concept: **Quiet Knowledge** — premium editorial dark theme, warm off-white text and a more saturated leaf-green accent. This is a proposal, not a finalized brand identity.

| Token | Proposed value |
| --- | --- |
| Canvas | #101513 |
| Surface | #19211D |
| Elevated | #222D27 |
| Primary text | #F3F5EE |
| Secondary text | #B8C5BC |
| Accent | #8FD14F |
| Accent strong | #7CC13D |
| Accent soft | #22341D |
| Accent ink | #10200C |
| Border | #75897B |
| Error | #FFB4AB |
| Focus | #B8EE7A |
| Font | system-ui, sans-serif |
| Type scale | 12 / 14 / 16 / 20 / 24 / 32 / 48 px |
| Spacing | 4 / 8 / 12 / 16 / 24 / 32 / 48 / 64 px |
| Radius | 8 / 12 / 20 px |

Validate contrast against WCAG 2.2 AA (4.5:1 regular text, 3:1 large text and relevant UI boundaries). Minimum interaction target design goal 44x44 CSS pixels. Visible keyboard focus, labels, status regions, reduced-motion respect. No remote artwork; use original CSS geometry or verified local assets.

## 02.05 Component inventory

Navigation/header, primary and secondary buttons, labelled search, genre filter, book metadata card, availability indicator, empty/error state, audio import, native playback, chapter selector, playback speed, local privacy notice, footer. Define default, hover, focus, disabled and error states. Do not replace accessible native audio controls before dedicated testing.

## 02.06 Acceptance criteria

- All Phase 1 security and browser checks remain green.
- No external runtime calls, inline scripts, unverified images or weakened CSP.
- Home, catalogue and player have coherent visual hierarchy; usable from 320px wide.
- Catalogue accurately signals metadata-only status; no fake ratings, cover or download.
- Keyboard operation and visible focus; labels and announcements for dynamic status.
- Desktop, tablet and mobile screenshot review; manual usability walkthrough and contrast check.
- Proposed light theme, persistent library, custom player, offline caching and AI are later scope unless specifically approved.

## Phase 2 work packages

- 02.01 Product definition and scope (drafted)
- 02.02 Navigation and user journeys (drafted)
- 02.03 Low-fidelity wireframes (drafted)
- 02.04 Visual direction and design tokens (proposed)
- 02.05 High-fidelity screens and component states (implemented as functional prototypes)
- 02.06 Responsive implementation and accessibility validation (pending)
- 02.07 Review and handoff to Phase 3 (pending)

## Revised palette contrast review

| Foreground | Background | Contrast |
| --- | --- | --- |
| accent | canvas | 10.01:1 |
| accent | surface | 8.93:1 |
| accent | elevated | 7.74:1 |
| accent | soft | 7.23:1 |
| ink | accent | 9.24:1 |
| ink | strong | 7.74:1 |
| focus | elevated | 10.56:1 |
| text | surface | 14.97:1 |
| muted | elevated | 7.98:1 |
| border | elevated | 3.82:1 |

Thresholds: 4.5:1 normal text; 3:1 control boundaries and focus. These sampled pairs pass; full accessibility audit pending.

## High-fidelity prototype

Home, catalogue and local player use shared CSS tokens, original geometric book motifs and native audio controls. No cover art, remote fonts, inline styles, analytics or third-party runtime dependency. The catalogue shows only metadata. The player keeps session-local files, with no persistence yet. Mobile stacks the layout; desktop separates playback from the file queue. No mock features or ratings. Component states include active navigation, empty search, focus, hover, disabled and reduced motion.

## Browser review evidence

The browser suite captures actual Home, Catalogue and Player screenshots at 1280 and 360 CSS px, checks keyboard focus and active navigation, and retains JPEGs as CI artifacts. Synthetic test data only. Final visual review and physical-device testing are separate from automated pass status.

## Visual review iteration

Six rendered screenshots were inspected (desktop and mobile). The approved palette and editorial layout were retained. The mobile import control was moved before the playback panel in reading and tab order; desktop retains a two-column arrangement. Numeric title motifs now retain the complete numeric title. Regression assertions added for both changes. Physical device and full assistive technology testing remain outside this gate.
