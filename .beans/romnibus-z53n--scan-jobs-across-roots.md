---
# romnibus-z53n
title: Scan jobs across roots
status: completed
type: task
priority: normal
created_at: 2026-12-17T14:59:54Z
updated_at: 2026-12-17T16:25:59Z
parent: romnibus-e9rj
blocked_by:
    - romnibus-57x8
---

Plan: docs/superpowers/plans/2026-12-17-scanning.md, Task 6.

- [x] LibraryScanner.plan
- [x] RomnibusApp wiring and LibraryScans
- [x] Instrumented scans of a path root and a document root

## Summary of Changes

Adds `LibraryScanner`, which starts a scan and plans its steps: one per platform folder of each root, on disk or only in the library so a deleted folder is pruned, then the identify step. A root that can't be listed, such as a card that's out or a revoked grant, gets no steps and keeps its rows. `LibraryScans` in the app adds roots on their volume and queues scans as jobs. A folder step now finds its folder by exact name, so a folder renamed only in case isn't walked twice. Instrumented tests scan a path root and a document root end to end.
