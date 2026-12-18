---
# romnibus-wl2s
title: Clone lists and edition tables in the data pack
status: completed
type: task
priority: normal
created_at: 2026-12-18T14:37:36Z
updated_at: 2026-12-18T14:41:25Z
parent: romnibus-lzkk
---

Plan: docs/superpowers/plans/2026-12-17-1g1r-engine.md, Task 2.

The weekly data pack also carries Retool's clone lists, language metadata, edition tables and license, each parsed before it ships.

- [x] Tests for the builder, the build command and the script
- [x] Builder, flags, script steps and workflow
- [x] A pack built from the live sources lists nothing missing
- [x] Checks pass

## Summary of Changes

The data pack builder takes a retool-clonelists-metadata checkout beside libretro-database. For each platform-map `retool` name it packs the clone list and the metadata file (Redump for a disc platform when both exist, else No-Intro), then the internal config and the license, each parsed before it ships so a broken file fails the weekly build. The manifest credits Retool as a second source under BSD-3-Clause. `data-pack.sh` gains `fetch-retool`, `release` takes both commits and credits both sources, and the workflow fetches both. A build from the live sources packed 85 DATs, 59 clone lists, 59 metadata files, the config and the license, with nothing missing.
