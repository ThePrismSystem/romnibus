---
# romnibus-sb65
title: Scan step with the hash cache
status: completed
type: task
priority: normal
created_at: 2026-12-17T14:59:54Z
updated_at: 2026-12-17T15:58:25Z
parent: romnibus-nqf7
blocked_by:
    - romnibus-fw28
    - romnibus-ei3w
    - romnibus-rdq0
---

Plan: docs/superpowers/plans/2026-12-17-scanning.md, Task 4.

- [x] ScanFolderStep and IdentifyStep specs, refused by FileSteps and PackSteps, routed by RoutingSteps
- [x] HashPlan modes and fingerprints
- [x] ScanSteps: cache, moved files, sheets and tracks, prune only after a complete walk
- [x] Kill-and-restart test of a scan job

- [x] A sheet's track files are TRACK rows of its disc, not separate games (moved here from romnibus-rdq0)

## Summary of Changes

Adds the `scan_folder` and `identify_library` steps and `ScanSteps`, which runs them. A folder step walks one platform folder and keeps a file's stored hashes while its size, modification time and hash fingerprint are unchanged, so an unchanged rescan reads no file. A file moved or renamed outside the app keeps its row when its file key, size, time and a stored sample of its bytes match. Everything else is hashed by the mode `HashPlan` gives the platform. Disc sheets are read with `SheetResolver` and their tracks linked to them, and a track a sheet stops naming is unlinked. A root that can't be reached, before or after the walk, or a folder that can't be listed in full marks the walk incomplete. The scan's last step prunes only the rows that folders walked in full didn't see, so a file moved into a folder walked later still keeps its row. A kill-and-restart test kills a rescan at every storage call and database write.
