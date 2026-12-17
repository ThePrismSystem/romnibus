---
# romnibus-fuwb
title: One library view that outlives the app
status: completed
type: task
priority: normal
created_at: 2026-12-17T17:05:12Z
updated_at: 2026-12-17T17:57:37Z
parent: romnibus-xak4
blocked_by:
    - romnibus-azu4
    - romnibus-pufz
    - romnibus-red4
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 5.

- [x] LibraryView with saving and fallbacks

## Summary of Changes

Adds `LibraryView`, the one view both screens share. It loads the saved state, the tabs and the current tab's rows on a worker dispatcher, applies inputs in order there, and saves every change there too, skipping states a newer one has replaced. Rows load once per platform and on refresh. The controller grammar applies in the table; the shoulders switch platforms and panels with wrap-around in any area, and Select, Start and leaving go out as commands. Changing platform clears the selection. A saved platform, focus, selection or scroll position that no longer exists falls back to the first tab, the first row, nothing and the top.
