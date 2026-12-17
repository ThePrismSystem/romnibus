---
# romnibus-9bah
title: Storage access setup
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T23:32:27Z
parent: romnibus-q7vc
---

First launch asks for all-files access, with the SAF folder picker as the fallback, and lets the user add library roots.

## Summary of Changes

First launch opens the Library folders screen, with all-files access and a folder browser first and the system folder picker as the fallback; the screen stays in the actions menu for adding and removing folders later (app shell plan, Task 9). The SafStorage lookup speed-up (romnibus-19rz) moved to Organize and rename, where copy and rename steps need it.
