---
# romnibus-ei3w
title: Walk roots for platform folders and ROMs
status: completed
type: task
priority: normal
created_at: 2026-12-17T14:59:54Z
updated_at: 2026-12-17T15:22:51Z
parent: romnibus-od38
---

Plan: docs/superpowers/plans/2026-12-17-scanning.md, Task 2.

- [x] Entry.fileKey from PathStorage, null from SafStorage, with contract and device tests
- [x] SystemInfo, SkipRules and LibraryWalker

## Summary of Changes

`Entry` gains `fileKey`: `PathStorage` fills it from the file's attributes (device and inode), and SAF leaves it null. A contract test checks that a key survives a rename, and an instrumented test checks that files on Android have one. `SystemInfo` reads the extensions ES-DE lists in `systeminfo.txt`, `SkipRules` names the folders and files a scan leaves alone, and `LibraryWalker` lists a root's platform folders and walks each one. A walk skips folders holding `noload.txt`, treats a folder named with a platform extension as one game, and records a folder it can't list as an error rather than stopping.
