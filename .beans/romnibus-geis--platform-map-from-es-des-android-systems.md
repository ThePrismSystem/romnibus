---
# romnibus-geis
title: Platform map from ES-DE's Android systems
status: completed
type: task
priority: normal
created_at: 2026-12-17T12:13:32Z
updated_at: 2026-12-17T12:41:07Z
parent: romnibus-d4oa
---

Task 1 of docs/superpowers/plans/2026-12-17-data-packs.md. Every system in ES-DE's Android es_systems.xml gets an entry with its full name, extensions and RomM slug; Platforms.forFolder finds a platform by ES-DE folder or RomM slug in any case; FolderLayout gives each layout's folder name.

- [x] Tests: ES-DE coverage, RomM slugs, names and extensions, forFolder, RomM layout, app folders
- [x] PlatformMap fields, APPS kind, FolderLayout, folderIn, forFolder
- [x] platforms.json filled from ES-DE and RomM, with _sources

## Summary of Changes

platforms.json now has all 195 systems in ES-DE's Android es_systems.xml plus switch2: 196 platforms. Each has ES-DE's full name and extensions, and the RomM slug where RomM has one (from its slug list and its ES-DE folder aliases; regional ES-DE folders take their base system's slug, atari800 is atari8bit). PlatformKind.APPS marks shortcut folders. Platforms.forFolder finds a platform by ES-DE folder or RomM slug in any case, and FolderLayout with folderIn gives a platform's folder in either layout. The tests check the map against name lists pinned to the ES-DE and RomM commits they came from.
