---
# romnibus-lzkk
title: Pinned clone lists
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:35Z
updated_at: 2026-12-18T15:03:51Z
parent: romnibus-5hl0
---

Retool's BSD-3 clone lists pinned to a commit and updated as a data pack.

## Work left

- [x] Clone lists and edition tables in the data pack (1G1R engine plan, Task 2)
- [x] Install Retool's data from a pack (1G1R engine plan, Task 3)

## Summary of Changes

The weekly data pack carries Retool's clone lists, language metadata, edition tables and license, each parsed before it ships. The app installs them with the pack, keeps one file per version, and reads them through readers that never fail on a bad file.
