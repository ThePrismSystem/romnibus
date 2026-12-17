---
# romnibus-o3dc
title: Archive formats
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T10:27:48Z
parent: romnibus-5zua
---

Zip with zstd and other non-deflate methods, and 7z decompressed to hash.

## Summary of Changes

Zip (deflate, zstd, bzip2) and 7z archives are hashed per entry through any storage backend; done in Task 3 of the identification plan.
