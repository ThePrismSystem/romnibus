---
# romnibus-kyrt
title: The 1G1R profile and its presets
status: completed
type: task
priority: normal
created_at: 2026-12-18T16:28:03Z
updated_at: 2026-12-18T16:36:12Z
parent: romnibus-5njo
---

Task 7 of docs/superpowers/plans/2026-12-17-1g1r-engine.md: the 1G1R profile (category rules, region and language lists as priorities or filters, tie-break criteria, revision and rerelease choices), its five presets and the store that keeps it.

- [x] Profile with its ranks, filters and digest
- [x] Presets: English first, every region, USA, Europe, Japan
- [x] ProfileStore and the curation_profile table
- [x] Checks pass

## Summary of Changes

Profile holds the user's 1G1R choices: a rule per category (keep, demote, drop or only), region and language lists that each rank releases or also filter them, the tie-break order with per-system orders, and the revision and rerelease preferences. It ranks a release's regions (unlisted ones at the "*" wildcard, else last) and languages (a bare language such as Zh covers its scripts), and filters them, where World counts as USA, Europe and Japan and a release of unknown region or language passes. Its digest is the SHA-256 of its JSON.

Presets gives English first (the desktop app's chain, the default), every region (PropeR's drops), USA, Europe and Japan. ProfileStore keeps the profile as JSON in the one-row curation_profile table and loads English first when nothing is saved.
