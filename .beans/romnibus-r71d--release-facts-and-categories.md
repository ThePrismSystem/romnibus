---
# romnibus-r71d
title: Release facts and categories
status: completed
type: task
priority: normal
created_at: 2026-12-18T15:26:30Z
updated_at: 2026-12-18T15:46:36Z
parent: romnibus-9dnb
---

Plan: docs/superpowers/plans/2026-12-17-1g1r-engine.md, Task 5.

- [x] DAT categories read from Logiqx and clrmamepro DATs and stored
- [x] Candidates: each pool's files with their content keys and identities
- [x] Category table and Categories.of
- [x] Releases: full name, regions, languages, categories, edition, clone match, verified, name quality
- [x] Checks pass

## Summary of Changes

DAT games keep the category official Logiqx and clrmamepro DATs give them, in a new dat_game column. Candidates reads the library a pool at a time, leaving out tracks, with each file's content key (the largest entry's headerless or byte-swapped CRC and size) and identity. Categories.of turns dump codes, Retool's exclusion patterns, DAT and clone-list categories, arcade BIOS and bootleg sets, and the file's own hack and translation marks into 32 categories in five groups, and a release with no release or content category is a game. Releases turns a candidate into a Release with its full name, regions, languages, categories, edition, clone match, verified flag and name quality.

A DAT match's full name is the matched ROM's name without its track tag, since libretro's game names leave off tags such as (Unl), (Aftermarket) and (Alt). A file whose bytes matched a DAT entry takes its categories from that entry alone, so .hack games and stale GoodTools codes don't make it a hack or a bad dump.
