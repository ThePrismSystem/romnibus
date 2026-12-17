---
# romnibus-u9sf
title: Data pack DATs never replace imported ones
status: completed
type: task
priority: normal
created_at: 2026-12-17T10:33:04Z
updated_at: 2026-12-17T13:17:26Z
parent: romnibus-1owa
---

DatStore.import replaces any DAT with the same header name, whatever its source. libretro-database DATs share header names with the official No-Intro and Redump DATs, so installing or updating a data pack would silently replace a DAT the user imported. A DATA_PACK import should leave an IMPORTED DAT of the same name alone.

Lands with Task 3 of docs/superpowers/plans/2026-12-17-data-packs.md (romnibus-im7g).

The identification plan's final review found that libretro and the official DATs share names for most platforms but not all (tg16, pcengine, atari2600, atari7800, atarilynx, ngp, ngpc, segacd, pcenginecd, 3do). Task 4 of the data packs plan also keeps a pack DAT out when the user imported the official DAT under its own name.

## Summary of Changes

A DATA_PACK import whose name an active IMPORTED DAT holds stops at the header and returns ImportResult.KeptImported, and any pack import of that name staged earlier is dropped. An IMPORTED import still replaces a DATA_PACK DAT of the same name.
