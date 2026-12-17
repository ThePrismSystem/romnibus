---
# romnibus-g7b3
title: Assign the table and panel screens by size
status: completed
type: task
priority: normal
created_at: 2026-12-17T17:05:01Z
updated_at: 2026-12-17T17:24:03Z
parent: romnibus-0szc
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 1.

- [x] ScreenAssignment in core
- [x] DisplayScreens in the app, with an instrumented test

## Summary of Changes

Adds `ScreenAssignment`, which gives the table the largest usable display and the panels the next largest, by size and never by display id, so the Thor and the AYANEO Pocket DS both get the table on the large screen. A display is usable when it's on, not private and at least 320 dp on its short side; one-screen mode and swapping are part of the assignment. Adds `DisplayScreens` in the app, which reads Android's displays and reports them again whenever one is added, removed or changed, with instrumented tests on the two-display emulator.
