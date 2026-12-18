---
# romnibus-qwy5
title: Group releases into games
status: completed
type: task
priority: normal
created_at: 2026-12-18T15:50:28Z
updated_at: 2026-12-18T16:24:45Z
parent: romnibus-ambm
---

Plan: docs/superpowers/plans/2026-12-17-1g1r-engine.md, Task 6.

- [x] Title ids for Switch and 3DS updates and DLC
- [x] Disc catalog from the platform's DATs
- [x] Grouper: content, keys, variants, title-id attachments, release sets, companions
- [x] Checks pass

## Summary of Changes

Grouper sorts a pool's releases into games. Releases with the same content or key share a game, keyed by title id, arcade parent, file (for files that matched nothing), or the clone-list group or title. Hacks and translations join their game as variants that never compete, Switch and 3DS updates and DLC attach to their base game by title id, and playlists and game folders follow the set their name matches. Within a game, a release's parts (discs, disks, sides and named discs such as a program disk) form one set, which lists the copies of each part, and a set is complete when no numbered disc is missing by the DAT's disc catalog, or from 1 when the catalog has none. Groups come out the same whatever the input order.

TitleIds reads Switch and 3DS ids, DatDiscCatalog reads disc numbers from the platform's DATs, and names gain withoutPartTags and partOf. DatStore's first-game-by-title lookup became gamesByTitle.
