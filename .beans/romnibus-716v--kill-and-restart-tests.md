---
# romnibus-716v
title: Kill-and-restart tests
status: todo
type: task
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T01:16:47Z
parent: romnibus-ad1z
blocked_by:
    - romnibus-r3jc
---

Kill the engine at every storage and journal operation, restart it on the same database and directories, and check the result matches an uninterrupted run. Plan: docs/superpowers/plans/2026-12-16-foundation.md, Task 6.
