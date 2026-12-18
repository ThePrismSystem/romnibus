---
# romnibus-xak4
title: Saved UI state
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-18T01:09:37Z
parent: romnibus-q7vc
---

Screen, platform, filters, selection and scroll position survive a kill, so a reopened app looks the way it did.

- [x] Restore the scroll position, focus and selection in the drawn table (app shell plan, Task 10)

## Summary of Changes

The drawn table opens at the saved first row with the saved focus, selection, search and platform; `LibraryScreenTest.aReopenedAppLooksTheSame` rebuilds the view from its store and compares.
