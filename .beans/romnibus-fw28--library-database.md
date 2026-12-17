---
# romnibus-fw28
title: Library database
status: completed
type: task
priority: normal
created_at: 2026-12-17T14:59:54Z
updated_at: 2026-12-17T15:10:12Z
parent: romnibus-mp5j
---

Plan: docs/superpowers/plans/2026-12-17-scanning.md, Task 1.

- [x] Library.sq and 1.sqm tables, with dependent rows deleted explicitly
- [x] LibraryStore: roots, scans, files, folder scans, identities, populated folders
- [x] Stored types made serializable, with the entries JSON pinned

## Summary of Changes

Adds the library tables (roots, scans, folder scans, files and identities) to the schema and the migration from version 1, and `LibraryStore` with four parts: roots, scan records, files and identities. Saving a file at a place that already has a row keeps the row's id, relocating keeps the id and identity, and finishing a complete folder walk deletes only that folder's unseen rows with their identities, turning a deleted sheet's tracks back into ROMs. Entry hashes and the arcade, disc and alternate-hash parts of an identity are stored as JSON, and the entries JSON is pinned in a test. `Identity` gains `disc`.
