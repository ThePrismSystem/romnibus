---
# romnibus-r827
title: Foundation
status: completed
type: milestone
priority: normal
created_at: 2026-12-17T01:14:48Z
updated_at: 2026-12-17T07:37:18Z
---

Repository standard and checks, the Gradle modules, persistence, the job engine and journal, and both storage backends. Plan: docs/superpowers/plans/2026-12-16-foundation.md.

## Summary of Changes

Foundation is complete: the repository standard and CI, the core and app modules, the storage interface with path and SAF backends, the job journal and engine with idempotent file steps, kill-and-restart tests, and the foreground job service, merged as PRs #3 to #9, with the review's two deferred minors fixed in #12.
