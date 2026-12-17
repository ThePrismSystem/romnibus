---
# romnibus-xuw3
title: Main and panel activities placed by role
status: completed
type: task
priority: normal
created_at: 2026-12-17T17:05:13Z
updated_at: 2026-12-17T22:31:16Z
parent: romnibus-ldat
blocked_by:
    - romnibus-g7b3
    - romnibus-fuwb
    - romnibus-f9ki
    - romnibus-yjvk
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 8.

- [x] Placement on one screen and two
- [x] Controller keys in both windows
- [x] Safe Back, actions menu, progress strip
- [x] Resume prompt
- [x] Visual check

## Summary of Changes

MainActivity puts the table on the larger display and opens PanelActivity on the other; either one started on the wrong display moves itself, and a display Android refuses is left out. Swapping, one screen and a lost display re-place both from the shared view; on one screen the panels sit in a 405 dp column or a bottom sheet at large font sizes. Controller keys reach the view from either window, the table takes the keys back after the panel screen opens, and Back at the table acts as B without touching jobs. The Shell holds the actions menu and the resume prompt, which lists unfinished jobs on a process's first open. ShellTest covers placement, keys, Back, the menu, the prompt, sleep and a closed table on the two-display emulator.
