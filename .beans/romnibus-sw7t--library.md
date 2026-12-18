---
# romnibus-sw7t
title: Library
status: completed
type: milestone
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-18T05:07:15Z
blocked_by:
    - romnibus-r827
    - romnibus-9zb9
---

Scanning, the hash cache, the platform map, DAT identification, discs and CHD headers, plus the app shell on both screen layouts.

## Summary of Changes

The library is scanned across roots with a hash cache, identified against DATs from weekly data packs, and shown in the app shell on one screen or two, driven by the controller, with jobs that resume after Android closes the app.
