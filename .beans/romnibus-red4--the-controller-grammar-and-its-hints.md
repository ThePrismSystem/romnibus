---
# romnibus-red4
title: The controller grammar and its hints
status: completed
type: task
priority: normal
created_at: 2026-12-17T17:05:12Z
updated_at: 2026-12-17T17:43:53Z
parent: romnibus-d6or
blocked_by:
    - romnibus-pufz
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 4.

- [x] PadInput
- [x] Hints and button labels

## Summary of Changes

Adds the controller grammar of the library table in core. `PadInput` moves focus by row with Up and Down and by letter with Left and Right; A toggles the focused row, and holding A while moving sets a range to the state A gave its first row, on top of the selection from before; Y marks or clears every row of the focused game; B clears the selection, else leaves. The shoulders, Select and Start give the shell's commands. `Hints` lists the hint bar for the table, a panel and the keyboard, with the primary action last, and names the printed button for either layout: Standard swaps A with B and X with Y.
