---
# romnibus-883c
title: Disc identification
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:25Z
updated_at: 2026-12-17T11:53:39Z
parent: romnibus-qgvh
blocked_by:
    - romnibus-4nsn
---

CUE and GDI sheet parsing and `DiscIdentifier` matching track sets against Redump DATs. Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 9.

## Summary of Changes

`DiscSheets` lists the track files a cue sheet (FILE lines of any type, quoted or not, any case, with or without a byte order mark) or a GDI sheet names. `DiscIdentifier` matches a disc's tracks against a Redump DAT by SHA-1 or CRC32 and size: the game holding the most tracks wins, ties going to DAT order, and it reports tracks that game doesn't hold and whether every track of the game is there, pairing tracks with ROMs one to one so a byte-identical twin track isn't counted twice.
