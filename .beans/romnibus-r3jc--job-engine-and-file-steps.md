---
# romnibus-r3jc
title: Job engine and file steps
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T02:55:05Z
parent: romnibus-ad1z
blocked_by:
    - romnibus-jece
    - romnibus-2o3e
---

`JobEngine`, the step handler contract, and handlers for verified copy, rename, same-volume move and delete. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 5.

## Summary of Changes

`StepSpec` (copy, rename, move, delete) stored as JSON with pinned field names, `StepExecutor` and `tempName`, `FileSteps` (idempotent, never replaces, copy verified by size and SHA-1 under a temp name, delete refuses a changed file), and `JobEngine` (enqueue, reconcile, run queued jobs oldest first, pause and resume, fail a job on its first failed step with the error kept). Test support: `Volumes` and `FaultyStorage`.

After Task 4's review the engine moves jobs only from the states it expects: a pause recorded as a job starts wins, and a failure is recorded with its step in one transaction.

Second review fixes: any error in a step (a spec that can't be read, a RuntimeException from storage) fails its job and the queue moves on, in runs and in reconcile; the engine checks for cancellation before each step; a delete that ends a move can name its copy, and refuses unless the copy is still in place; and copy, rename and move fail when storage puts the file under another name.
