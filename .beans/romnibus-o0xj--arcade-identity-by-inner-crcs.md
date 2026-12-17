---
# romnibus-o0xj
title: Arcade identity by inner CRCs
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T11:35:56Z
parent: romnibus-5zua
---

Match zip entry CRCs to the folder's target emulator DAT and mark sets incomplete for that emulator.

## Summary of Changes

Arcade zips are matched to their sets by inner CRC32 and size, with set status, misnamed sets, dependencies and DAT choice (Task 8 of the identification plan).
