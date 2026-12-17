---
# romnibus-l1c3
title: DAT parsing
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:24Z
updated_at: 2026-12-17T09:35:26Z
parent: romnibus-4t3i
---

Streaming clrmamepro and Logiqx/MAME XML parsers that never fetch a DTD. Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 4.

## Summary of Changes

`DatParser` reads clrmamepro text DATs and Logiqx or MAME XML DATs as streams into a `DatSink` (header once, then each game), with `DatGame`, `DatRom` and `DatFormatException`. XML goes through SAX with every external entity, the web DTD included, reading as empty. Hex values are lowercased and checked; CRC32 is padded to 8 digits. The four DAT fixtures are copied from the desktop app with their closing tags repaired.

Review fixes: a clrmamepro DAT that ends inside a block or quoted value is a DatFormatException, element text is capped at 65,536 characters so entity expansion can't exhaust memory on older Android Expat, and a MAME list without a header is named "MAME" with its build as the version so each release replaces the last.
