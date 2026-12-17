---
# romnibus-mzgh
title: App icon
status: completed
type: task
priority: normal
created_at: 2026-12-17T01:51:28Z
updated_at: 2026-12-17T07:26:37Z
parent: romnibus-h1cc
---

Design the launcher icon (adaptive, with a monochrome layer) through impeccable, add it to the app, and remove the MissingApplicationIcon exception from app/lint.xml.

## Summary of Changes

Adds the launcher icon as an adaptive icon with background, foreground and monochrome layers, all vector drawables on the 108dp grid with the artwork inside the 66dp safe circle. It is a timetable group in the app's own marks: a kept game above, the keeper on highlighter with its keep mark, and one copy hanging under it with the quarantine cross, in paper white and highlighter on ink. The monochrome layer cuts the keep mark and the keeper's line out of the band so themed icons read the same. The manifest sets icon and roundIcon, and the MissingApplicationIcon exception is gone from app/lint.xml.
