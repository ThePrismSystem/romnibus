---
# romnibus-ruox
title: Data pack builder
status: completed
type: task
priority: normal
created_at: 2026-12-17T12:13:32Z
updated_at: 2026-12-17T13:41:39Z
parent: romnibus-1owa
blocked_by:
    - romnibus-01ef
    - romnibus-kz24
---

Task 5 of docs/superpowers/plans/2026-12-17-data-packs.md. A tools JVM module that builds a pack from a libretro-database checkout: one xz asset per DAT a platform names, the arcade DATs under their emulator's name, and manifest.json.

- [x] tools module wired into the check scripts and coverage upload
- [x] DataPackBuilder and main, with tests on a generated libretro tree
- [x] A real local build, with counts and sizes in the PR

## Summary of Changes

A new tools JVM module holds DataPackBuilder and a build-data-pack command. It parses every DAT in libretro-database's metadat/no-intro and metadat/redump, keeps the ones a platform names (Redump's copy for disc platforms when both folders have one), adds the arcade lists from fixed paths under their ArcadeDatId names, writes each as an xz asset, and writes manifest.json with the asset and content SHA-256s. The same input gives the same bytes. The tools module has the same lint and 80% coverage gates as core, and its coverage goes to Codecov under its own flag. A real build at libretro-database cfa9937 gave 85 DATs, 18.6 MB of assets and 185,712 games, with nothing missing.
