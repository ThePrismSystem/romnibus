---
# romnibus-kz24
title: Provider ids, DATs and official DAT names
status: completed
type: task
priority: normal
created_at: 2026-12-17T11:07:38Z
updated_at: 2026-12-17T13:22:54Z
parent: romnibus-d4oa
blocked_by:
    - romnibus-geis
---

What the identification plan's platform map (Task 6) left for the platform map plan:

- [x] IGDB, RetroAchievements, ScreenScraper and LaunchBox ids for the nine new disc platforms
- [x] Clone list names for platforms that lack them

Task 2 of docs/superpowers/plans/2026-12-17-data-packs.md covers the provider ids, DATs and clone lists. RomM slugs and every ES-DE system come with Task 1 (romnibus-geis); the frontend folder names and emulator formats moved to romnibus-azub under the Next tier, since the design puts them in Next.

- [x] Official No-Intro and Redump DAT names where they differ from libretro's (dat_aliases), read by Platforms.forDat and Identifier, so an official DAT a user imports for tg16, pcengine, the Atari handhelds and consoles, the Neo Geo Pocket, Mega CD, PC Engine CD or 3DO is used (from the identification plan's final review)

## Summary of Changes

The new systems and the nine disc platforms from the identification plan now carry IGDB, RetroAchievements and LaunchBox ids from RomM's tables by RomM slug and ScreenScraper ids from ES-DE's table, without overwriting existing values. 58 new systems get a libretro DAT and 36 a Retool clone list. dat_aliases records the official No-Intro or Redump name where it differs from libretro's, and Platforms.forDat and Identifier treat a DAT under either name as the platform's own, so an official DAT the user imports is used. Platforms that share a DAT share a pool.
