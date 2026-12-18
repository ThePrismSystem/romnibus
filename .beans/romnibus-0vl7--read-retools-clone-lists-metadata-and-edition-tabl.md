---
# romnibus-0vl7
title: Read Retool's clone lists, metadata and edition tables
status: completed
type: task
priority: normal
created_at: 2026-12-18T14:13:58Z
updated_at: 2026-12-18T14:21:37Z
parent: romnibus-lzkk
---

Plan 2026-12-17-1g1r-engine, Task 1: CloneList, RetoolMetadata and EditionRules readers in core.

- [x] Tests for the three readers
- [x] Readers
- [x] Checks pass

## Summary of Changes

CloneList, RetoolMetadata and EditionRules read Retool's JSON in core. A clone list matches by full name, short title, then regex, and applies its filters (regions, languages, a regex on the full name, and region order) to the group, priority, categories and English-friendly flag. EditionRules reads the budget, modern, promoted and demoted tag lists and the language each region implies. Anything that doesn't read throws RetoolFormatException.
