---
# romnibus-zkov
title: A keyboard for the controller
status: completed
type: task
priority: normal
created_at: 2026-12-17T17:05:13Z
updated_at: 2026-12-18T01:32:25Z
parent: romnibus-vjwj
blocked_by:
    - romnibus-j7si
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 11.

- [x] ControllerKeyboard in core
- [x] KeyboardSheet on the search field

## Summary of Changes

A keyboard for the controller: four rows of ten keys and a row of Space, Delete and Done, worked with the D-pad (wrapping at the edges), A to type, X to delete, Y for a space, Start for Done and B to cancel back to the search from before. The search follows each key. A on the search field opens it; touching the field still opens the system keyboard. It takes the panel screen's body, or docks under the table on one screen with compact keys and the footer hidden so a few rows stay in view. While it's open, both screens send every button to it and the hint bar shows its keys.
