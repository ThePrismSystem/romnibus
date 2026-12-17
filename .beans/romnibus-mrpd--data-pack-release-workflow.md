---
# romnibus-mrpd
title: Data pack release workflow
status: completed
type: task
priority: normal
created_at: 2026-12-17T12:13:33Z
updated_at: 2026-12-17T14:51:48Z
parent: romnibus-1owa
blocked_by:
    - romnibus-ruox
---

Task 6 of docs/superpowers/plans/2026-12-17-data-packs.md. A weekly workflow and scripts/data-pack.sh that fetch libretro-database, build a pack, and release it under a data- tag when any DAT changed.

- [x] bats tests for changed and release
- [x] scripts/data-pack.sh and .github/workflows/data-pack.yml
- [x] A dry run of the workflow after merging

## Summary of Changes

scripts/data-pack.sh fetches libretro-database's DAT folders, decides whether the DATs changed since the newest published pack, and publishes a data-YYYY.MM.DD release (never marked latest) with notes crediting libretro-database under CC BY-SA 4.0. .github/workflows/data-pack.yml runs it every Monday: a read-only build job and a release job with contents: write that runs on the schedule or a manual run with publish. A build fails when any DAT the map names is missing. A dry run with publish off built a 19.1 MB pack and skipped the release.
