---
# romnibus-i98c
title: Identification and misfiles
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:24Z
updated_at: 2026-12-17T11:07:48Z
parent: romnibus-uhge
blocked_by:
    - romnibus-ueot
    - romnibus-f9nd
    - romnibus-ja9k
---

`Identifier` (own DAT, foreign DATs outside the pool, name fallback) and misfile detection; completes romnibus-44s3 too. Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 7.

## Summary of Changes

`Identifier` identifies a hashed file on a platform: Switch files are unhashed; otherwise the main entry's hashes, then its alternate hashes, are looked up, and a hit in the platform's own DAT wins over the first hit in a DAT whose folder is outside the pool. Without a hit, non-arcade files fall back to a title lookup by file name, then by the archive's main entry name. Misfile detection flags Color-only carts in gb, files whose hash belongs to another platform's DAT (with the gb/gbc exceptions), and, for files no DAT matched, extensions only another platform uses. `crossFolderGbDuplicates` and `arcadeOverlaps` flag files across folders.

Review fix: a hash match outranks the extension rule, so a verified mono Game Boy dump named .gbc no longer bounces between gb and gbc.
