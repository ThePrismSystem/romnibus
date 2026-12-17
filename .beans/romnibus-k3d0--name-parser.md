---
# romnibus-k3d0
title: Name parser
status: completed
type: task
priority: normal
created_at: 2026-12-17T08:12:24Z
updated_at: 2026-12-17T09:01:21Z
parent: romnibus-s3pu
---

`parseName`, `normalizeTitle` and `defaultLanguages` in `core`, ported from the desktop app with its tests. Plan: docs/superpowers/plans/2026-12-17-identification.md, Task 1.

## Summary of Changes

`parseName` (No-Intro, GoodTools, NDS release, scene and bare names into title, regions, languages, revision key, dump flags, translation, hack, Switch title id and version), `normalizeTitle` (NFKD-folded lowercase words, articles and punctuation dropped, `&` and spaced `+` read as "and") and `defaultLanguages`, ported from the desktop app with all of its name tests plus cases for DAT names without an extension, lowercase bare names, scene names without a version and unknown translation codes.

Review fix: a name that starts with tags, such as `[BIOS] Game Boy Advance (World)`, takes its title from the text after them instead of getting an empty title.
