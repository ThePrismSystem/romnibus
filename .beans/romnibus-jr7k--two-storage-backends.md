---
# romnibus-jr7k
title: Two storage backends
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:33Z
updated_at: 2026-12-17T03:19:21Z
parent: romnibus-9ys5
---

Raw paths through java.nio when all-files access is granted, and SAF through `DocumentsContract` cursors as the fallback. Both pass one shared contract test suite.

## Summary of Changes

Both backends are in: `PathStorage` (core, JVM) and `SafStorage` (app, Storage Access Framework), behind `RoutingStorage`, and both pass the shared `StorageContract` suite.
