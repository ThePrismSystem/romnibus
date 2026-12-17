---
# romnibus-uhge
title: Hash-first DAT identification
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T11:07:48Z
parent: romnibus-5zua
---

CRC32 from zip headers, MD5 and SHA-1 only when needed, matched against No-Intro, Redump and arcade DATs.

## Summary of Changes

Files are identified hash-first against every imported DAT, with the platform's own DAT preferred and a name fallback (Task 7 of the identification plan).
