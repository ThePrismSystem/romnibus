---
# romnibus-vi2z
title: Job engine
status: completed
type: epic
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T03:25:16Z
parent: romnibus-r827
---

Every long or file-changing action runs as a journaled job whose steps are idempotent, so the app resumes after Android kills it. Design: Architecture > Jobs.

## Summary of Changes

The job engine epic's one feature, the resumable job queue, is done.
