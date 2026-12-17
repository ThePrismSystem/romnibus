---
# romnibus-u9sf
title: Data pack DATs never replace imported ones
status: todo
type: task
priority: normal
created_at: 2026-12-17T10:33:04Z
updated_at: 2026-12-17T12:13:46Z
parent: romnibus-1owa
---

DatStore.import replaces any DAT with the same header name, whatever its source. libretro-database DATs share header names with the official No-Intro and Redump DATs, so installing or updating a data pack would silently replace a DAT the user imported. A DATA_PACK import should leave an IMPORTED DAT of the same name alone.

Lands with Task 3 of docs/superpowers/plans/2026-12-17-data-packs.md (romnibus-im7g).
