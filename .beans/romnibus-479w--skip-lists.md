---
# romnibus-479w
title: Skip lists
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T15:22:51Z
parent: romnibus-714e
---

Skip non-ROM folders and files, honour ES-DE's `noload.txt`, and ignore sync-tool temp and conflict files and Romnibus's own `.part` files.

## Summary of Changes

Done in the root walker task: `SkipRules` skips frontend, save and media folders, hidden files, Syncthing and Dropbox conflict and temp files, and Romnibus's own `.part` files, and `LibraryWalker` skips any folder holding ES-DE's `noload.txt`.
