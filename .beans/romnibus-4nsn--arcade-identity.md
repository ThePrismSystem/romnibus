---
# romnibus-4nsn
title: Arcade identity
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:24Z
updated_at: 2026-12-17T11:35:56Z
parent: romnibus-o0xj
blocked_by:
    - romnibus-i98c
---

`ArcadeMatcher` on DAT store queries: set status, misnamed sets, dependencies and choosing the arcade DAT by coverage. Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 8.

## Summary of Changes

`ArcadeMatcher` identifies an arcade zip by the CRC32 and size of the ROMs inside, against one arcade DAT in the store: the candidate sets are those that own a ROM in the zip, ranked by the name matching with nothing missing, then by ROMs present. It reports the set, parent, BIOS flag, description and status (complete, split clone needing its parent, incomplete with a count, or unknown when only the name matched), and whether the zip is misnamed. `dependencies` lists the parent and BIOS sets a set needs, and `chooseArcadeDat` picks the DAT that runs the most of a folder's zips. `Identifier` tries the matcher first on arcade platforms. `DatStore` gained the game and ROM lookups it uses.

Review fixes: a non-merged zip that carries its BIOS ROMs is no longer taken for the BIOS, a merged parent zip is no longer taken for its larger clone, and candidates come only from ROMs a game owns, which cut a Neo Geo zip from about 3,000 queries to a handful.
