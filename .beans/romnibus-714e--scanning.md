---
# romnibus-714e
title: Scanning
status: completed
type: epic
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T16:25:59Z
parent: romnibus-sw7t
---

Design: Features > Library and identification.

## Summary of Changes

The scanning plan (docs/superpowers/plans/2026-12-17-scanning.md) built the library database, the root walker with its skip lists, disc sheet resolution, folder scan steps with a hash cache that survives moves, library-wide identification with same-hardware pools, and scan jobs across roots. Every step resumes after a kill and deletes nothing it didn't fully see.
