---
# romnibus-57x8
title: Identify the library and resolve pools
status: completed
type: task
priority: normal
created_at: 2026-12-17T14:59:54Z
updated_at: 2026-12-17T16:10:18Z
parent: romnibus-mp5j
blocked_by:
    - romnibus-sb65
---

Plan: docs/superpowers/plans/2026-12-17-scanning.md, Task 5.

- [x] LibraryPools.home
- [x] LibraryIdentifier: ROMs, arcade folders, discs from their tracks, cross-folder misfiles
- [x] IdentifyStep in ScanSteps

## Summary of Changes

Adds `LibraryIdentifier`, which identifies every ROM and disc sheet in the library from stored hashes alone, so a new DAT re-identifies the library without reading a file. ROMs go through `Identifier`, with arcade folders matched against the first of their arcade DATs that's installed. A disc sheet is identified from its tracks against the platform's DAT in use, falling back to its name. Dual-mode GB carts also in a GBC folder and arcade sets in two folders of one root are flagged. `LibraryPools.home` points each misfile at the folder the user keeps that pool's games in: the one with the most files in the same root, then any root, else the ES-DE name. The scan's last step prunes, then identifies, then marks the scan identified. Identities are replaced all at once, so tracks, playlists and game folders have none.
