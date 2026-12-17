---
# romnibus-rdq0
title: Hash a cue or GDI sheet's tracks as one disc while scanning
status: completed
type: task
priority: normal
created_at: 2026-12-17T11:53:39Z
updated_at: 2026-12-17T15:24:10Z
parent: romnibus-qgvh
---

The identification plan's DiscIdentifier matches a disc's tracks against a Redump DAT, and DiscSheets lists the files a sheet names. The scanner still has to read each .cue and .gdi, find the files it names beside it, hash them, and pass them to DiscIdentifier as one disc.

- [x] Resolve FILE names that carry a folder or backslashes, and unquoted names with spaces
- [x] Decide a sheet's text encoding (UTF-8, Latin-1, Shift-JIS)
- Track files a sheet names are part of its disc, not separate games: moved to romnibus-sb65, where the scan links tracks to their sheet
- [x] A disc whose data track doesn't match shouldn't be decided by one shared silent track

Plan: docs/superpowers/plans/2026-12-17-scanning.md, Task 3.

## Summary of Changes

A cue sheet's unquoted FILE name may now hold spaces: it runs to the last word, the file type. `SheetResolver` reads a sheet as UTF-8 when it decodes strictly, and otherwise as whichever of windows-1252 and Shift_JIS names more files that exist, windows-1252 on a tie. It finds each named file beside the sheet or in a subfolder, treating backslashes as folder separators and matching names ignoring case, and refuses names that lead out with `..`. `DiscIdentifier` no longer counts a track found in more than one game when it picks the game, so a disc whose only match is a shared silent track gets no hash identity.
