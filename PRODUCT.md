# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Owners of the AYN Thor, a dual-screen Android handheld, and of other Android handhelds. They
already know their way around emulation: they've set up emulators, a frontend such as ES-DE,
Cocoon or iiSU, and the API keys those frontends ask for. They have a ROM collection on internal
storage, an SD card or a USB drive, often copied over in bulk, and they want it verified, down to
one copy per game, compressed into the formats their emulators read, and named and foldered so
their frontend finds everything.

They open Romnibus to curate files, not to pick something to play. A session is checking what got
identified, trimming a set with 1G1R, converting a platform, fixing names, or cleaning up originals
left behind. Scores and curated lists help them decide what to keep. Some sessions are long: a
first pass over a full set can mean hours of hashing and conversion, and the user puts the device
down while it works.

The maintainer is also a user, moving from their Windows app, rom-collection-manager, whose
identification, grouping, scoring and quarantine model Romnibus carries over.

## Product Purpose

Romnibus manages a ROM collection on the device it's played on. It identifies every file by hash
against No-Intro, Redump and arcade DATs, keeps one copy per game by rules the user sets, filters
and ranks games by review scores and curated lists, converts files to the formats the user's
emulators read, and decrypts 3DS games with keys the user imports. Every change is previewed
first, and every operation picks up where it stopped if Android kills the app.

It succeeds when a Thor owner can go from a raw dump of files to a verified, trimmed, compressed
library that their frontend reads, without a PC, and trusts that nothing was lost along the way.

## Positioning

No other Android app does DAT-based dedupe, 1G1R or score-based curation. Mimir identifies,
converts and patches on the device but doesn't dedupe or curate. RomM clients need a server, and
igir, RomVault, Retool and clrmamepro stay on the desktop. Romnibus pairs Retool-depth 1G1R and
curation with the desktop app's preview, quarantine and undo model, on the handheld itself.

## Operating Context

- The Thor has a 6-inch 1920x1080 top screen and a 3.92-inch 1240x1080 bottom screen, and runs
  Android 13. Android treats the top screen as primary on the Thor; the AYANEO Pocket DS reverses
  that. Other devices have one screen.
- The user holds the device and drives it with its built-in controller, touching either screen
  when that's quicker. Controller input goes to the screen touched last, and no public API moves it
  back. The Thor has an Xbox or Standard button layout setting.
- On two screens, the top screen holds the library table and, during a preview, each row's fate.
  The bottom screen holds details, the 1G1R explanation, the filter builder and the job queue, and
  a button swaps the two. On one screen, the bottom panels become a side panel or bottom sheet.
- Libraries live under ES-DE's folder layout by default, or RomM's. ES-DE, emulators, Syncthing
  and RetroArch read the same folders.
- Long jobs run in a foreground service. Android allows 6 hours of it per day and may kill the
  app; reopening it resumes the work.
- Keys are copied from a browser on the other screen into text fields, or sent from a phone or PC
  through a QR code and a short-lived form on the local network. The Thor has no camera.

## Capabilities and Constraints

- Identification against DATs from data packs, including disc images, CHD headers and compressed
  containers, across several library roots.
- 1G1R with a four-state rule (keep, demote, drop, only) per category, ordered region, language
  and tie-break priorities, presets, overrides, and an explanation for every pick.
- Facet filters and AND/OR rule cards, saved as smart collections.
- Critic, user and popularity scores and Top, Gem and Classic flags from data packs and metadata
  services.
- A preview of every file operation, with a fate per row: keep, rename, move, quarantine, convert
  or won't fix.
- Quarantine, chosen at first launch: removed files move to a per-volume quarantine folder whose
  batches can be undone or emptied. Without it, each operation has a "Delete originals" toggle,
  off by default.
- Compression and conversion (ZIP, CHD, RVZ, NSZ, ZCCI and their reverses), 3DS decryption, and
  cleanup of originals that already have a converted copy.
- Constraints: Android 10 or later, sideloaded from GitHub and Obtainium, all-files access with
  the Storage Access Framework as fallback, no telemetry. Console keys and seeds come from the
  user and are never bundled, downloaded or logged. ROM contents never leave the device.
- Terms the UI uses: DAT, 1G1R, keeper, fate, preview, quarantine, batch, job, data pack, preset,
  override, smart collection, library root.

## Brand Commitments

- The name is Romnibus.
- Voice: plain and exact. Text names the file, the count and the consequence, as in "Moves 312
  files to quarantine. 41.2 GB freed." No jokes and no hype. Every string goes through the
  humanizer rules the repository uses.
- The app is GPLv3, sends no telemetry, and never ships ROMs, BIOS files or console keys.
- No logo, icon or other visual assets exist yet.

## Evidence on Hand

- The design: `docs/superpowers/specs/2026-12-16-romnibus-design.md`.
- The feature research, with demand evidence from GitHub issues:
  `docs/research/2026-12-16-feature-research.md`.
- No users, screenshots, testimonials or benchmarks exist yet. On-device conversion speeds are
  unmeasured. Nothing may be invented in their place.

## Product Principles

1. Nothing changes without a preview, and nothing is deleted that the user didn't choose to delete.
2. Work outlives the app. Every job resumes after a kill, and its progress stays in view.
3. Every decision explains itself: why a copy was kept, why a file won't be fixed, what a job will
   do before it starts.
4. A controller never gets stuck. Both screens work with buttons alone, and the whole app works
   on one screen.
5. The user's files and keys stay theirs, on their device.

## Accessibility & Inclusion

- Colour-blind safe: fates and statuses never rely on colour alone; each also has a label or
  shape.
- Controller-only use: every action is reachable with buttons, with visible focus and button
  hints that match the device's layout setting.
- System font scaling: layouts, including the library table, hold up when the user raises
  Android's font size.
