---
# romnibus-tylx
title: Draw the library table and its panels
status: completed
type: task
priority: normal
created_at: 2026-12-17T23:56:39Z
updated_at: 2026-12-18T01:09:37Z
parent: romnibus-gylh
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 10.

- [x] Table: band, headers, rows, letter index, footer
- [x] Labels for remarks, columns, filters, hints and jobs
- [x] Details, Filter and Jobs panels
- [x] Refresh after scans and data packs
- [x] Visual check

## Summary of Changes

The library table is drawn: the band with the platform badges, counts and selection count; column headers laid out by `Columns.layout` for the width and font scale; 48 dp rows that grow with their text, the focused row on the highlighter, selected rows marked with a filled square; the letter index; and a footer with the game number. The list opens at the saved first row and reports where it settles. The Details panel shows the focused file (file, library folder, size, format, match, CRC32, SHA-1, remark and a disc sheet's tracks), the Filter panel has search, quick filters with counts, sort keys and columns, and the Jobs panel shows each job with its progress and Pause, Resume or Retry. The library reads itself again when a scan or data pack install finishes. Labels live in a JVM-tested `Labels.kt`. `LibraryScreenTest` covers the table and panels on the device, in day and night, and at font scale 2.

Also fixed: the table opened panels on the old display after a swap (a panel closed by placement announced it before the table's own placement caught up), which could shut the second display out for the rest of the process.
