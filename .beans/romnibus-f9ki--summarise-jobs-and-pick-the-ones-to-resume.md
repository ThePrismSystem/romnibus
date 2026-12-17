---
# romnibus-f9ki
title: Summarise jobs and pick the ones to resume
status: completed
type: task
priority: normal
created_at: 2026-12-17T17:05:12Z
updated_at: 2026-12-17T17:19:54Z
parent: romnibus-cmen
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 6.

- [x] JobsView
- [x] JobEngine.retry

## Summary of Changes

Adds `JobsView`, which reads the journal for the Jobs panel, the running job's strip and the resume prompt: open jobs oldest first then the five most recently finished, each with its done and total steps and its failed step's error; the count of jobs not done; the running or oldest queued job; and the jobs a new process finds queued or left running. Paused jobs aren't asked about. Adds `JobEngine.retry`, which puts a failed job back in the queue from the step that failed.
