---
# romnibus-716v
title: Kill-and-restart tests
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T02:41:45Z
parent: romnibus-ad1z
blocked_by:
    - romnibus-r3jc
---

Kill the engine at every storage and journal operation, restart it on the same database and directories, and check the result matches an uninterrupted run. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 6.

## Summary of Changes

`KillRestartTest` runs the plan's three-job scenario (a move between volumes as copy and delete, a rename then move, an empty copy) and kills the engine at every storage call and journal write, then restarts it on the same database and folders. The tree matches an uninterrupted run, no `.part` file is left and every job is done, at all 57 kill points. A second kill during recovery also recovers: every pair passed once (16 minutes on disk), and the suite now samples the second kill at recovery operations 1 to 10 and every fifth after that. The tests run on tmpfs when there is one, which takes them from about 6 minutes to 14 seconds. No engine or step fix was needed.
