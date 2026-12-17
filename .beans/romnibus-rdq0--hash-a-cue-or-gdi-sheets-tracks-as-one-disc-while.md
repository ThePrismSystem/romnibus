---
# romnibus-rdq0
title: Hash a cue or GDI sheet's tracks as one disc while scanning
status: todo
type: task
priority: normal
created_at: 2026-12-17T11:53:39Z
updated_at: 2026-12-17T14:59:54Z
parent: romnibus-qgvh
---

The identification plan's DiscIdentifier matches a disc's tracks against a Redump DAT, and DiscSheets lists the files a sheet names. The scanner still has to read each .cue and .gdi, find the files it names beside it, hash them, and pass them to DiscIdentifier as one disc.

- [ ] Resolve FILE names that carry a folder or backslashes, and unquoted names with spaces
- [ ] Decide a sheet's text encoding (UTF-8, Latin-1, Shift-JIS)
- [ ] Track files a sheet names are part of its disc, not separate games
- [ ] A disc whose data track doesn't match shouldn't be decided by one shared silent track

Plan: docs/superpowers/plans/2026-12-17-scanning.md, Task 3.
