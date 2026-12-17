---
# romnibus-8dk3
title: Focus-safe controller input
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T22:31:16Z
parent: romnibus-q7vc
---

Both windows handle the D-pad, so a controller always works on whichever screen holds focus. The bottom screen stays touch-first.

## Summary of Changes

Controller keys reach the shared view from whichever window has them, with repeats kept for the D-pad only; the table takes the keys back after the panel screen opens, and a key let go under an overlay is let go in the table too (app shell plan, Task 8).
