---
# romnibus-azu4
title: Store the view state in the database
status: completed
type: task
priority: normal
created_at: 2026-12-17T17:05:12Z
updated_at: 2026-12-17T17:27:01Z
parent: romnibus-xak4
blocked_by:
    - romnibus-g7b3
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 2.

- [x] ViewState and its pinned JSON
- [x] ViewStateStore and the view_state table

## Summary of Changes

Adds `ViewState`, which holds everything the library view needs to look the same after Android closes the app: platform, panel, sort, hidden columns, quick filters, search, selection, focus, scroll position, swapped screens, one-screen mode, button layout and whether the panel is hidden. `ViewStateStore` keeps it as one row of JSON in the new `view_state` table, written without defaults and read ignoring unknown keys; a missing row or JSON it can't read gives the defaults. The JSON format is pinned by a test.
