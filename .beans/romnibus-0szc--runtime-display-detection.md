---
# romnibus-0szc
title: Runtime display detection
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T17:24:03Z
parent: romnibus-q7vc
---

Assign the top and bottom roles by display size at run time, never by display id. Handles the AYANEO Pocket DS mapping and devices such as the Odin 2 that report a display they don't have.

## Summary of Changes

Screens are assigned at run time by size: the largest usable display takes the table and the next the panels, whichever one Android calls the default, and a display that's off, private or too small isn't used. The app follows displays as they come and go. Reading whether a reported display really exists, as on the Odin 2, needs hardware; until then "Use one screen" covers it.
