---
# romnibus-s3h7
title: Fix the app shell plan's final review findings
status: completed
type: bug
priority: normal
created_at: 2026-12-18T02:27:12Z
updated_at: 2026-12-18T03:03:47Z
parent: romnibus-sw7t
---

The whole-plan review of the app shell plan found one critical and three important problems.

- [ ] A table or panel screen that Android moves to another display marks its old display unreachable, so the table can stay on the small screen
- [ ] The actions menu draws on the panel screen even when the table has the keys, so on a second display that isn't really there, Use one screen can't be found
- [ ] The controller can't move between the table and the panels: on two screens only a touch reaches the panel screen and B there does nothing, and on one screen the side panel is touch-only and the bottom sheet never shows a panel
- [x] Removing a library folder leaves its games listed until a scan ends

## Summary of Changes

- A screen only marks its display unreachable when it was just started, not when Android starts it again after moving its task.
- X on the table gives the controller to the panels, and B there gives it back. On two screens the screen that's to have the keys is started again on its display; on one screen the keys move into the side panel, which keeps the D-pad inside it, and the bottom sheet opens to show the chosen panel. The table's hints gain X Panels.
- The table's hand-back after opening the panels uses the same start, because AppTask.moveToFront brought the launcher up over the default display, which hid the panels after a swap.
- The actions menu opens on the screen with the keys.
- Removing a library folder refreshes the table at once.
