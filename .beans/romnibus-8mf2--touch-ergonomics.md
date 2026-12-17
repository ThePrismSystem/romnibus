---
# romnibus-8mf2
title: Touch ergonomics
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T18:43:45Z
parent: romnibus-q7vc
---

Large chips, segmented Any/All toggles and no drag-to-nest on the touch screen.

## Summary of Changes

Facet chips draw a 32 dp face inside a 48 dp touch target, as do buttons, and the letter index takes a 48 dp drag area (app shell plan, Task 7). The segmented Any/All toggles and the rule against drag-to-nest belong to the filter UI, so they moved to romnibus-uezy.
