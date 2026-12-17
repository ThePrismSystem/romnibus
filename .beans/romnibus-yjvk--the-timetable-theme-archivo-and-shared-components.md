---
# romnibus-yjvk
title: The Timetable theme, Archivo and shared components
status: completed
type: task
priority: normal
created_at: 2026-12-17T17:05:12Z
updated_at: 2026-12-17T20:07:59Z
parent: romnibus-t037
blocked_by:
    - romnibus-pufz
    - romnibus-red4
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 7.

- [x] Archivo and the theme
- [x] Bands, keycaps, badges, hint bar, chips, buttons, progress, letter index
- [x] Visual check

## Summary of Changes

RomnibusTheme gives the day and night editions every DESIGN.md colour, with Archivo at widths 75, 80 and 85 and tabular figures. The shared components (top band, panel tabs, keycaps, platform badges, hint bar, facet chips, ink and outline buttons, progress strip, Failed mark, letter index) fit large fonts: the hint bar wraps, the letter index folds, and the top band fits its badges to the width. ComponentsTest checks their sizes, colours, targets and font-scale behaviour on the device, and BadgeWindowTest and LetterStripTest cover the logic in core.
