---
# romnibus-pufz
title: Rows, sort, filters and columns for the library table
status: completed
type: task
priority: normal
created_at: 2026-12-17T17:05:12Z
updated_at: 2026-12-17T17:38:53Z
parent: romnibus-gylh
blocked_by:
    - romnibus-azu4
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 3.

- [x] LibraryRows and remarks
- [x] LibraryTable sort, quick filters, search and letters
- [x] Columns and platform lines

## Summary of Changes

Adds the library table's model in core. `LibraryRows` reads a pool's files and identities in two queries and gives one row per ROM, disc sheet, playlist or game folder, with tracks adding their sizes to their sheet; titles come from the DAT, else the file name, and each row gets one remark by precedence. Platform tabs count games and files and follow the badge lines (handheld, Nintendo, Sega, PlayStation, other). `LibraryTable` sorts by any keys in order with the path breaking ties, keeps rows meeting any quick filter, searches titles and paths ignoring case and accents, and jumps between letters. `Columns` drops Language, Size and then Region or folds Remarks as the width and font scale require. The reads live in a new `LibraryReads`.
