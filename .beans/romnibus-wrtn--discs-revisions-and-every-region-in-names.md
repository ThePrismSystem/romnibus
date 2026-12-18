---
# romnibus-wrtn
title: Discs, revisions and every region in names
status: completed
type: task
created_at: 2026-12-18T15:09:12Z
updated_at: 2026-12-18T15:09:12Z
parent: romnibus-ws4s
---

Plan: docs/superpowers/plans/2026-12-17-1g1r-engine.md, Task 4.

- [x] Tests for discs, revision keys, TOSEC versions, Alt tags, Retool regions and 3DS title ids
- [x] Revision type and parser changes
- [x] Checks pass

## Summary of Changes

Names now give a comparable Revision with one key per revision tag: Rev, v and Version, Build, ring codes such as RE125, dates, and a TOSEC version at the end of the title, which comes off the title. Disc tags in English, Spanish, French and Polish give the disc number and count, written as digits, letters A to H or Roman numerals. (Alt) tags mark alternates, every region in Retool's default order parses as a region, and titleId and titleVersion replace the Switch-only fields and also read 3DS ids.
