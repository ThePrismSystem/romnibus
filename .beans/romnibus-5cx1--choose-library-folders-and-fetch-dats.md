---
# romnibus-5cx1
title: Choose library folders and fetch DATs
status: completed
type: task
priority: normal
created_at: 2026-12-17T21:40:59Z
updated_at: 2026-12-17T23:32:27Z
parent: romnibus-9bah
---

Plan: docs/superpowers/plans/2026-12-17-app-shell.md, Task 9.

- [x] Refuse overlapping roots and skip scans of removed roots
- [x] Roots screen: first-run access, folder browser, roots list
- [x] Data pack check from the actions menu, ending with a scan
- [x] Visual check

## Summary of Changes

A library with no folders opens on the Library folders screen, which offers all-files access (Android's settings page, then a folder browser over every storage volume) or the system folder picker. The screen lists each folder with its volume, asks before removing one and gives back its picker grant, and after an add offers a scan and the data pack check. Library roots refuse a folder inside another or holding one, and a scan step whose root was removed writes nothing, even when the root goes mid-scan. The actions menu gains Library folders and Check for a newer data pack, which lists the DATs the newest pack has for the library's platforms; installing one ends with a scan. RootOverlapTest, RootsPagesTest and the store and scan tests cover the rules on the JVM, and RootsTest drives the screen on the device against TestDocumentsProvider.
