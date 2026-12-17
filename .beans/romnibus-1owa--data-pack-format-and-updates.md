---
# romnibus-1owa
title: Data pack format and updates
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T14:51:54Z
parent: romnibus-b8pc
---

A versioned pack format, in-app download and update, and a scheduled workflow that rebuilds packs and releases them under their own tags. Packs hold only openly licensed data.

## Summary of Changes

Data packs are built from libretro-database by the tools module, published weekly as data- releases, and installed by the app as resumable download and import jobs. The format (manifest format 1) is in DataPackManifest. Imported DATs always win over pack DATs, under the pack's name or the official one.
