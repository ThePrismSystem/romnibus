---
# romnibus-5i8e
title: SAF storage backend
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T03:33:54Z
parent: romnibus-jr7k
blocked_by:
    - romnibus-jece
    - romnibus-dsqz
---

`SafStorage` in `app`, run against the contract suite on the emulator through a debug-only documents provider. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 8.

## Summary of Changes

`SafStorage` implements `Storage` on document URIs with `DocumentsContract` (one child query per listing, never `DocumentFile`). It checks a name is free before create, rename and move, deletes a create the provider renamed to `name (1)`, refuses to delete a non-empty directory, treats a move to another root or without `FLAG_SUPPORTS_MOVE` as crossing volumes, writes with mode `wt` and syncs on close, and reports free space as unknown where the provider's roots can't be queried. `RoutingStorage` sends `content://` refs to it and paths to `PathStorage`; `RomnibusApp` uses it. `TestDocumentsProvider` (debug only, disabled until a test enables it) serves two roots, and `SafStorageTest` passes all 21 contract tests against it on the emulator.

Review fixes: names count as taken whatever their case or Unicode form, as on casefolded internal storage and FAT cards; a rename that only changes case goes through a temp name; a rename the provider would land under another name (`name (1)`, or with FAT-invalid characters rewritten) is undone and fails; a name listed twice and a listing the provider hasn't finished are errors; a sync failure other than a pipe's EINVAL fails the write. `TestDocumentsProvider` now behaves like ExternalStorageProvider on such storage, rejects ids outside its roots, and is disabled again after each test.
