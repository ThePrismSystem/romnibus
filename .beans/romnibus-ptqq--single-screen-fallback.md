---
# romnibus-ptqq
title: Single-screen fallback
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T22:31:16Z
parent: romnibus-q7vc
---

Bottom-screen panels become a side panel or bottom sheet when there's one display.

## Summary of Changes

On one screen the panels sit beside the table in a 405 dp column that can be hidden, or in a sheet under it at font scale 1.5 and in windows under 840 dp; losing the second display folds them in and keeps the view (app shell plan, Task 8).
