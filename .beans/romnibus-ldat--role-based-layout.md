---
# romnibus-ldat
title: Role-based layout
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T22:31:16Z
parent: romnibus-q7vc
---

Library table on the large screen; details, 1G1R explanation, filter builder and job queue on the small one, as a second activity started with `setLaunchDisplayId`. A button swaps the screens.

## Summary of Changes

The table and the panels take their displays by screen role: the table the larger, the panels the other, and either one moves itself when it starts on the wrong display (app shell plan, Task 8).
