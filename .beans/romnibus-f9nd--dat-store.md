---
# romnibus-f9nd
title: DAT store
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:24Z
updated_at: 2026-12-17T11:44:25Z
parent: romnibus-4t3i
blocked_by:
    - romnibus-k3d0
    - romnibus-l1c3
---

DAT tables in SQLite (migration 1.sqm) with hash and title indexes; import, list, remove and lookups. Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 5.

## Summary of Changes

`DatStore` keeps DATs, their games and their ROMs in SQLite (`dat`, `dat_game`, `dat_rom`, indexed by SHA-1, MD5, CRC32 with size, game name and title key). Migration `1.sqm` adds the tables to a version 1 database. `import` parses and stores a DAT in one transaction, replacing a DAT with the same name, so a failed import keeps the previous version. `findRoms` returns hits DAT by DAT, each DAT giving the hits of the best hash that matched in it. `gameByTitle` finds the first game with a normalized title, and an empty key finds none.

Follow-ups for the data pack plan: romnibus-im7g (import speed and the write lock) and romnibus-u9sf (data pack DATs never replace imported ones).
