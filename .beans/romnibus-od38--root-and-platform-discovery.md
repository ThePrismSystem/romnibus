---
# romnibus-od38
title: Root and platform discovery
status: completed
type: feature
priority: normal
created_at: 2026-12-17T01:16:34Z
updated_at: 2026-12-17T16:25:59Z
parent: romnibus-714e
---

Discover platforms from ES-DE folders and `systeminfo.txt` under each root, and show only populated platforms.

- [x] Find platform folders by ES-DE or RomM name, and the extensions in each folder's `systeminfo.txt` (root walker task)
- [x] Plan a scan of every root's platform folders, skipping roots that can't be reached (scanning plan, Task 6)
- [x] Show only populated platforms: moved to the Library view epic (romnibus-14ec), since it's a screen

## Summary of Changes

The walker finds platform folders under each root by their ES-DE or RomM names and reads the extensions in each folder's `systeminfo.txt`. The scanner plans a step per platform folder and skips roots it can't list. `LibraryFiles.populated` gives the populated folders the library view will show.
