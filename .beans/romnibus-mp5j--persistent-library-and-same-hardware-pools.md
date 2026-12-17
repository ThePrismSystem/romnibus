---
# romnibus-mp5j
title: Persistent library and same-hardware pools
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T16:10:18Z
parent: romnibus-714e
---

The library in SQLite, with pools such as `tg16` with `pcengine` and `snes` with `sfc`.

## Note from the identification plan

Misfile targets from the identifier name a pool's home folder (`Platforms.forDat`), such as snes. The scanner maps each target to the folder the user actually has in that pool, as the desktop's `resolve_pools` does, so a SNES dump found in ngpc points at sfc when sfc is the populated folder.

## Summary of Changes

The library lives in SQLite (roots, scans, folder scans, files and identities), built in the library database task. Same-hardware pools are resolved by `LibraryPools`, so a misfile points at the pool folder the user actually has, as the note above asks.
