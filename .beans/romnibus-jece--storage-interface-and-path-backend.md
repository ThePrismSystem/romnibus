---
# romnibus-jece
title: Storage interface and path backend
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T02:00:57Z
parent: romnibus-jr7k
blocked_by:
    - romnibus-jzg5
---

`Storage`, `PathStorage` and the contract test suite in `core`'s test fixtures. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 3.

## Summary of Changes

`Storage` in `core` (dir-and-name mutations, `Ref`, `Entry` and the storage exceptions), `PathStorage` on java.nio with an injectable volume resolver, and `StorageContract` in `core`'s test fixtures: 19 tests covering listing, stat, exact-name lookup, round trips, refusing taken names, renames, moves within and across volumes, deletes, Unicode and punctuation in names, 255-byte names, volume ids and free space. detekt's function counts now ignore overrides and allow twelve functions in an interface.
