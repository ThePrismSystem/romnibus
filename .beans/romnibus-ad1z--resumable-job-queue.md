---
# romnibus-ad1z
title: Resumable job queue
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T03:25:16Z
parent: romnibus-vi2z
---

Jobs are planned as steps and journaled before any file changes. Each step checks the file system first, writes to a temp name, verifies by hash and renames into place. On launch the engine reconciles the journal before resuming.

## Summary of Changes

Jobs are journaled in SQLite, run as idempotent steps by `JobEngine`, survive a kill at any operation (`KillRestartTest`), and run on Android in a foreground service that resumes queued work when the app opens.
