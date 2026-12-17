---
# romnibus-01ef
title: Data pack manifest
status: completed
type: task
priority: normal
created_at: 2026-12-17T12:13:32Z
updated_at: 2026-12-17T13:31:39Z
parent: romnibus-1owa
blocked_by:
    - romnibus-im7g
---

Task 4 of docs/superpowers/plans/2026-12-17-data-packs.md. The manifest format (format 1), parsing that refuses newer formats, and which pack files a library's folders still need.

- [x] Tests: round trip, unknown keys, newer format, malformed JSON, pending rules
- [x] DataPackManifest, PackSource, PackFile, DataPacks, DataPackException
- [x] ArcadeDatId.datName

## Summary of Changes

DataPackManifest (format 1), PackSource and PackFile describe a pack. DataPacks.parse ignores fields a newer pack adds, refuses a newer format with UnsupportedPackFormatException before reading the rest, and turns anything malformed into DataPackException. DataPacks.pending picks the DAT files a library's folders want, leaving out those already installed with the same bytes and those whose platform has a DAT the user imported, under any of its names. ArcadeDatId.datName gives each arcade DAT the name it's stored under.
