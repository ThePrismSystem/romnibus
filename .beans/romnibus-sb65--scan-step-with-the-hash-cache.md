---
# romnibus-sb65
title: Scan step with the hash cache
status: todo
type: task
priority: normal
created_at: 2026-12-17T14:59:54Z
updated_at: 2026-12-17T15:24:10Z
parent: romnibus-nqf7
blocked_by:
    - romnibus-fw28
    - romnibus-ei3w
    - romnibus-rdq0
---

Plan: docs/superpowers/plans/2026-12-17-scanning.md, Task 4.

- [ ] ScanFolderStep and IdentifyStep specs, refused by FileSteps and PackSteps, routed by RoutingSteps
- [ ] HashPlan modes and fingerprints
- [ ] ScanSteps: cache, moved files, sheets and tracks, prune only after a complete walk
- [ ] Kill-and-restart test of a scan job

- [ ] A sheet's track files are TRACK rows of its disc, not separate games (moved here from romnibus-rdq0)
