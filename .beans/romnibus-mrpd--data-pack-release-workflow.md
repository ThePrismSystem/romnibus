---
# romnibus-mrpd
title: Data pack release workflow
status: in-progress
type: task
priority: normal
created_at: 2026-12-17T12:13:33Z
updated_at: 2026-12-17T14:02:41Z
parent: romnibus-1owa
blocked_by:
    - romnibus-ruox
---

Task 6 of docs/superpowers/plans/2026-12-17-data-packs.md. A weekly workflow and scripts/data-pack.sh that fetch libretro-database, build a pack, and release it under a data- tag when any DAT changed.

- [x] bats tests for changed and release
- [x] scripts/data-pack.sh and .github/workflows/data-pack.yml
- [ ] A dry run of the workflow after merging
