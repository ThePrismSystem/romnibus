---
# romnibus-44s3
title: Misfile detection
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T11:07:48Z
parent: romnibus-5zua
---

Flag a file whose hash matches another platform's DAT, whose extension belongs elsewhere, or a GB/GBC CGB flag mismatch.

## Summary of Changes

Misfiles are flagged by foreign DAT hits, Color-only carts in gb, exclusive extensions, cross-folder Game Boy duplicates and arcade sets in two folders (Task 7 of the identification plan).
