---
# romnibus-7bcb
title: Rename to official names
status: draft
type: feature
priority: normal
created_at: 2026-12-17T01:16:36Z
updated_at: 2026-12-17T02:00:57Z
parent: romnibus-yaej
---

DAT names, rewriting the zip's inner entry, skipping collisions.

Note from Foundation: on case-insensitive volumes (exFAT and FAT SD cards), `Storage.child` finds `Game.zip` when asked for `game.zip`, so a case-only rename looks like a taken name. Re-casing needs two renames through a temp name.
