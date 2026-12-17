---
# romnibus-e9rj
title: Multiple roots across volumes
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T16:25:59Z
parent: romnibus-714e
---

One library over internal storage, SD and USB, with the volume as a filterable field.

## Summary of Changes

Roots on internal storage, SD cards and USB drives make up one library: each root records its volume, and each scan walks every root it can reach while a root that's out keeps its rows. Filtering by volume moved to the Every field filterable feature (romnibus-ajfu), since it's a screen.
