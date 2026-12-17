---
# romnibus-ja9k
title: Platform map in core
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:24Z
updated_at: 2026-12-17T10:47:50Z
parent: romnibus-d4oa
blocked_by:
    - romnibus-eevf
---

The desktop platform map plus the Redump disc platforms as `platforms.json` in `core`, loaded into `Platforms`. The full map (frontend folders, emulator formats, every ES-DE system) comes with the platform map plan. Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 6.

## Summary of Changes

`platforms.json` is bundled in core: the 42 desktop platforms with `nointro` renamed `dat`, Sega CD and PSP moved to disc platforms with Redump DAT names, and nine new disc platforms named as ES-DE names their folders. `PlatformMap` carries each folder's kind, DAT, provider ids, header rules, exclusive extensions and pool, and `Platforms` loads the map strictly (unknown fields and repeated folders fail) and finds a DAT's folder, preferring the pool's home.
