---
# romnibus-qgvh
title: Disc identification against Redump
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T16:10:10Z
parent: romnibus-5zua
---

Hash CUE/BIN and GDI track sets as one game.

- [x] Identify each disc sheet in the library from its tracks' hashes (scanning plan, Task 5)

## Summary of Changes

Disc identification against Redump was built in the identification plan, and the scanning plan put it to use. Scans read each cue or GDI sheet in any common encoding, link its tracks to it, and identify the sheet from its tracks' hashes against the platform's DAT, falling back to its name. A track found in more than one game, such as a silent audio track, doesn't decide the disc.
