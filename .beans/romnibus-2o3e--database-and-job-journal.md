---
# romnibus-2o3e
title: Database and job journal
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T02:18:59Z
parent: romnibus-ad1z
blocked_by:
    - romnibus-jzg5
---

SQLDelight database in `core` with the job and step tables, and the `Journal` that reads and writes them. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 4.

## Summary of Changes

SQLDelight in `core` with the `job` and `step` tables (spec stored as JSON text), `openDatabase` with enum adapters, and `Journal`: plan in one transaction, read jobs oldest first by state, and start, finish, fail and reset steps. Schema version 1 is saved as `core/src/main/sqldelight/databases/1.db` and `verifyMigrations` checks every later change against it. Test support: `TestClock`, `fileDriver`, `Fault`, `SimulatedKill` and `FaultySqlDriver`.

Review fixes: job state changes are conditional (`moveJob` only moves a job from the states it names, so the engine can't overwrite a pause), a failed step and its job's failure are recorded in one transaction (`failJob`), CI's test step runs `verifySqlDelightMigration`, and `SavedSchemaTest` pins the hash of each saved schema so regenerating one fails the build.
