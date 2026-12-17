---
# romnibus-ruox
title: Data pack builder
status: todo
type: task
priority: normal
created_at: 2026-12-17T12:13:32Z
updated_at: 2026-12-17T12:13:47Z
parent: romnibus-1owa
blocked_by:
    - romnibus-01ef
    - romnibus-kz24
---

Task 5 of docs/superpowers/plans/2026-12-17-data-packs.md. A tools JVM module that builds a pack from a libretro-database checkout: one xz asset per DAT a platform names, the arcade DATs under their emulator's name, and manifest.json.

- [ ] tools module wired into the check scripts and coverage upload
- [ ] DataPackBuilder and main, with tests on a generated libretro tree
- [ ] A real local build, with counts and sizes in the PR
