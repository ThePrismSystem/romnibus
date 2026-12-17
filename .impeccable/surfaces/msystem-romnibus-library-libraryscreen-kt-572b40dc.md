---
version: 1
slug: "msystem-romnibus-library-libraryscreen-kt-572b40dc"
primary_target: "app/src/main/kotlin/io/github/theprismsystem/romnibus/library/LibraryScreen.kt"
related_targets: []
---

# Library screen

## Scope

The library screen on both Thor screens: the library table on the top screen, and the Details, Filter and Jobs panels on the bottom screen. On one screen the panels become a side panel or bottom sheet. Visitor mode: operate.

## Audience and task

Thor owners curating files: checking identification, trimming with 1G1R, previewing fates, opening one game to see why a copy was kept, then applying. Collections run from tens of thousands of files on a first scan to a few thousand after 1G1R, so both ends must scan well with a controller.

## Constraints

Controller-only use, colour-blind-safe fates, system font scaling, Material structure underneath. It must not feel like a launcher, a raw spreadsheet, stock Material or a retro costume.

## Direction contract

THESIS: The library is set like a timetable: one line per game, its keeper in bold with the other copies as indented connections, and every fate a footnote mark keyed at the foot of the screen. It refuses the launcher grid and the raw spreadsheet.

OWN-WORLD: Day edition on white paper with black ink, a black shell band, highlighter yellow for focus and the deciding rule, a line colour per platform family on its badge only. Archivo on a strict ladder of sizes and widths, tabular figures throughout. Fate marks are shapes (circle keep, diamond rename, triangle move, cross quarantine, struck circle won't fix), solid when your rule decided and outlined when a fallback did. The night edition is the same idea on an ink ground.

STORY: The user sees every file's fate and the reason, scans thousands of rows without losing their place, opens one game to read the rule that decided, and applies knowing what will happen.

FIRST VIEWPORT: Top: black band with the platform title and counts, line badges between L1 and R1; the table with keepers bold, the focused game highlighted and opened into its connections with remarks; the fate key with counts at the foot. Bottom: black tab band (Details, Filter, Jobs between L2 and R2), the rule trace as a small timetable with the deciding step highlighted, job progress, then button hints with Apply on Start at the right end.

FORM: Timetable, candidate 3 of 7 on the ordered list, seed:3d7c38809db925c5. Signature interaction: opening a game unfolds its connections under the keeper like a service's stops, and the highlighter moves to the focused line; nothing else animates, and Remove animations makes both instant.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance

## Open decisions

The night edition's exact ground and how the highlighter reads on it; how the Filter panel's rule cards sit in the timetable grammar; the single-screen panel form.
