---
# romnibus-mp5j
title: Persistent library and same-hardware pools
status: draft
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T10:46:42Z
parent: romnibus-714e
---

The library in SQLite, with pools such as `tg16` with `pcengine` and `snes` with `sfc`.

## Note from the identification plan

Misfile targets from the identifier name a pool's home folder (`Platforms.forDat`), such as snes. The scanner maps each target to the folder the user actually has in that pool, as the desktop's `resolve_pools` does, so a SNES dump found in ngpc points at sfc when sfc is the populated folder.
