# Romnibus design

Date: 2026-12-16. Status: approved 2026-12-16. Research: [`docs/research/2026-12-16-feature-research.md`](../../research/2026-12-16-feature-research.md).

## Intent

Romnibus is an Android app that manages a ROM collection on the device it's played on. It identifies every file against DATs, keeps one copy per game by rules the user sets (1G1R), filters and ranks games by review scores and curated lists, converts files to the formats the user's emulators read, and decrypts 3DS games. Every change is previewed first, and every operation picks up where it stopped if Android kills the app.

It's built first for the AYN Thor, a dual-screen Android handheld, and works on single-screen Android devices with a controller or touch. The audience is Thor owners in general. Setting up a Thor already takes technical knowledge, and frontends such as Cocoon and iiSU already ask users for API keys, so Romnibus can ask for the same.

No Android app does DAT-based dedupe, 1G1R or score-based curation today. Mimir identifies, converts and patches on the device but doesn't dedupe or curate. cia3ds-android decrypts 3DS games but ships Nintendo's keys inside the app. A Thor owner who wants a verified, trimmed, compressed library still needs a PC and several tools.

Romnibus also replaces the maintainer's Windows app, rom-collection-manager. Its design (2026-12-05) is the starting point for identification, grouping, scoring, lists and the quarantine-and-undo model. Windows, macOS and Linux versions of Romnibus come later, so the code is laid out for that port now.

## Goals

1. Identify every ROM in one or more library roots (internal storage, SD card, USB) by hash against No-Intro, Redump and arcade DATs, including disc images and compressed containers.
2. Configurable 1G1R: a rule per category (keep, demote, drop, only), reorderable region, language and tie-break priorities, presets, overrides per game, system or library, and an explanation for every pick.
3. Filtering on any field, with facets and AND/OR rule groups, saved as smart collections.
4. Critic, user and popularity scores and Top/Gem/Classic flags from more sources than the desktop app used, including Wikipedia review data and the full Racketboy series.
5. Compression for every format that can be compressed, and conversion between formats, matched to the emulator the user runs.
6. 3DS decryption on the device, with keys the user imports.
7. Libraries organized into ES-DE folders by default, or RomM folders, with ES-DE gamelists, m3u playlists and media names kept consistent through every rename and move.
8. Every operation idempotent and resumable. Reopening the app after Android kills it, or after the user closes it, continues the work without redoing finished steps or leaving partial files.
9. Both Thor screens used well, with no way for a controller user to get stuck on a screen they can't navigate, and the full app usable on one screen.
10. A core with no Android dependencies, so a Compose Desktop app can follow.

## Non-goals

- Launching games or acting as a frontend. A test launch through ES-DE's find rules is in the backlog.
- Artwork and video scraping. ES-DE and Cocoon already scrape. Romnibus keeps media file names in step when it renames ROMs.
- Save sync, which Syncthing and RomM already handle.
- Acting as a RomM client or server. Romnibus can write RomM's folder layout.
- Google Play. Releases go out on GitHub and through Obtainium.
- Building the desktop app. Only the architecture accounts for it.
- Shipping or downloading ROMs, BIOS files or console keys.

## Anti-goals

Any of these is a failure even if the feature otherwise works.

- A file is deleted that the user didn't choose to delete, or deleted without a preview.
- A partial or unverified file appears where a frontend or emulator can see it.
- After the app is killed mid-operation, reopening it redoes finished work, loses track of a file, or restarts a job without telling the user.
- Console keys or seeds are bundled, keys are downloaded, or either is written to logs or included in diagnostics.
- ROM contents leave the device. Only hashes, sizes and names go to metadata services.
- The UI blocks during a scan, scrape or conversion.
- A controller user ends up with focus on a screen they can't navigate.
- A 1G1R pick can't be explained, or a rescan or data update silently undoes a choice the user made.
- A GPL-incompatible dependency ships in the app.

## Constraints

- Platform: Android 10 (API 29) or later, 64-bit only. The Thor runs Android 13. Release builds ship arm64-v8a; x86_64 is built for the emulator.
- License: GPLv3. Every bundled tool and library must be GPLv3-compatible. extract-xiso is out (four-clause BSD), and so is RPCS3-derived code (GPL-2.0-only) and any project without a license. Reused MIT code from Mimir and cia3ds-android keeps its notices. Because the app ships GPL executables, each release publishes the exact source and build scripts for them.
- Keys: users supply every console key (3DS AES keys, Switch `prod.keys`, later PS3 disc keys). The app never ships or downloads them. 3DS seeds are imported too, and can also be fetched from Nintendo's CDN when the user turns that on. The ctrtool that cia3ds-android vendors inserts built-in retail and dev keys through `addStaticAesKeys` in `KeyBag.cpp`, so Romnibus patches that out and reads only imported keys. makerom's `LoadKeysFromResources` path needs the same audit before it ships.
- Storage: all-files access gives raw paths and fast scans. Releases are sideloaded, so the app can ask for it. The Storage Access Framework (SAF) is the fallback, read through `DocumentsContract` cursors (one query per directory) and never through `DocumentFile` per file. SAF allows 512 persisted grants. Native tools need real file paths, so SAF inputs are staged to internal storage (about twice the file size free) or passed as `/proc/self/fd` paths when the tool reads one file in place. Moves between volumes are copy, verify, then delete.
- Native tools: Android 10 and later only run executables from the APK's native library directory, so tools ship as `lib*.so` executables with legacy packaging, as Mimir does. Python can't fork processes on Android, so nsz runs on a thread pool under Chaquopy.
- Background work: on targetSdk 35 and later, `dataSync` and `mediaProcessing` foreground services get 6 hours per 24. Android 12 and later don't let an app start a foreground service from the background. A job that hits the limit pauses and resumes when the user next opens the app.
- Dual screen: Android sends controller input to the display the user last touched, and no public API moves focus back. Which display is primary differs by device: the Thor's top screen is primary, and the AYANEO Pocket DS is the reverse. A `Presentation` can't use the built-in display before Android 16.
- Services: IGDB allows 4 requests a second and 8 at once. ScreenScraper sets per-user quotas and needs a developer ID. RetroAchievements is cached heavily.

## Approaches considered

| | Approach | Trade-off |
|---|---|---|
| A (chosen) | Kotlin: a plain Kotlin/JVM core, a Jetpack Compose Android app now, a Compose Desktop app later | One language and one set of quality gates. Mimir is built this way (`core`, `app` and `desktop` modules), so its MIT code drops in. Android-only parts sit behind interfaces. The cost is rewriting the desktop app's Rust logic in Kotlin; its tests and fixtures carry over as the specification. |
| B | Keep the desktop app's Rust core, call it from a Compose UI through UniFFI | Keeps tested code and opens the way to oxyROMon's Rust format crates. SAF and foreground services exist only in Kotlin, so file reads would cross the language boundary constantly. Nobody has built this core for Android, and every check and coverage gate would exist twice. |
| C | Tauri 2 on Android and desktop | The desktop app's current stack, with desktop builds for free. The second-screen activity, controller focus inside a WebView, SAF and background jobs would all need hand-written Kotlin plugins. |

The user picked A. Romnibus replaces the desktop app, so B's main advantage, one engine shared by two living apps, no longer applies, and the hard Android parts are Kotlin under every option.

## Architecture

### Modules

- `core`: a plain Kotlin/JVM library. The Android SDK isn't on its classpath, so it can't depend on Android by accident. It holds the domain model, name and DAT parsing, identification, grouping and 1G1R, the filter engine, scoring and list matching, the operation planner, the job engine and its journal, metadata provider clients, conversion planners and tool wrappers, and key handling.
- `app`: the Android app. Compose UI, plus Android implementations of the platform interfaces: storage backends, the foreground service, display detection, emulator detection, the native tool runner and app-private key storage.
- `desktop` (later): Compose Desktop, with desktop implementations of the same interfaces.
- `native/`: build scripts and pinned upstream revisions for chdman, dolphin-tool, Azahar's compression CLI, Project_CTR (ctrtool and makerom, patched) and maxcso. It produces Android `lib*.so` executables now and desktop binaries later. nsz runs under Chaquopy.
- `data/` and `scripts/data/`: the platform map and the build-time extractors for lists, scores and clone lists, which produce versioned data packs.

Screens are written in Compose using only APIs that Compose Multiplatform also offers, where that's practical, so the desktop app can reuse them. The Android-only second-display activity stays in `app`.

`core` defines the platform interfaces: storage (list, stat, open, temp file, atomic rename, move, delete, free space), tool runner (run a bundled tool, stream progress, cancel), key store, HTTP and clock. Unit tests use fakes. Integration tests use real temp directories.

### Persistence

One SQLite database holds the library, hash cache, groups and decisions, overrides, metadata cache, collections, settings and the job journal. It must work on Android and desktop JVM. Data packs are versioned files beside it. Keys are stored app-private, outside the database and excluded from backups, encrypted with the Android Keystore.

### Jobs: idempotent and resumable

Every long or file-changing action runs as a job in a persisted queue.

- A job is planned as a list of steps, and the plan is written to the journal before any file changes. Each step records the operation, its inputs (path or document id, size, hash), its expected output and its state: planned, running, done, failed or skipped.
- Each step checks the file system before it acts. If the expected output already exists with the expected hash, the step is done. If a temp file from an earlier attempt is there, the step deletes it and starts again.
- Writes go to a temp name on the target volume, get verified by hash or by converting back, and are then renamed into place. Removing or quarantining an original is its own step and runs only after the new file verifies.
- On launch, the engine reconciles the journal first. Steps left running are checked against the file system and finished, rolled back or retried. Orphaned temp files are removed. Then the app shows which jobs it's about to resume, with a pause option, and continues.
- Scans, hashing and scraping resume the same way. The hash cache is keyed by file identity, size and modification time, plus the content hash so a moved file keeps its entry. Scrape results carry a fetch date, and progress is saved per platform.
- UI state (screen, platform, filters, selection, scroll position) is saved, so a reopened app looks the way it did.
- The foreground service runs the queue while jobs remain. After the 6-hour limit or a kill, the journal holds the state and the app resumes on next open.
- Every job carries a batch id. Undo reverses a batch's renames and moves in either quarantine mode, and restores its removed files when quarantine is on.

The job engine is tested by killing it at every step boundary and in the middle of steps. After a restart, the result has to match an uninterrupted run, with no duplicate, missing or partial files.

### Platform map

A bundled table maps each platform to its ES-DE folder name, RomM slug, folder names used by Cocoon, iiSU, Daijishō, Beacon and Argosy, No-Intro or Redump DAT, Retool clone list, IGDB, RetroAchievements, ScreenScraper and LaunchBox ids, arcade DAT, header rules, same-hardware pools, and which formats each Android emulator accepts. It extends the desktop app's `platforms.json` and covers every system in ES-DE's Android `es_systems.xml`.

## Features

The scope of this design is every Core and Next row in the research report's feature tables, changed as described below. Later rows are the backlog. Core is the first public release; Next follows. Milestones and their order live in beans.

### Library and identification

Carried from the desktop design: hash-first identification against DATs (CRC32 from zip headers, MD5 and SHA-1 when needed), header rules and N64 byte order, the No-Intro/GoodTools/NDS name parser, misfile detection, arcade identity by inner CRCs, arcade dependency protection, the RetroAchievements hash index and same-hardware pools.

New in Core: several roots across volumes, disc identification against Redump with CUE/BIN and GDI tracks hashed as one unit, reading the original SHA-1 from CHD headers, zip with non-deflate methods, and DAT management. DATs come from libretro-database by default, bundled in a data pack and updated with it; users can also import official No-Intro and Redump packs. Next adds hashing inside RVZ, CSO, Z3DS and NSZ files, trimmed-dump matching, Switch title IDs read with the user's `prod.keys`, have/miss lists and fixdats, a library health check and a BIOS audit per emulator.

### 1G1R

The engine follows Retool's depth and adds ideas from oxyROMon, RomSieve and stage-select. Core includes:

- grouping that elects only among files the user owns;
- a four-state rule (keep, demote, drop, only) for each of 30-plus categories, including demos, prototypes, betas, unlicensed, pirates, BIOS, add-ons, homebrew and aftermarket;
- ordered region and language priorities, each usable as a priority only or as a filter;
- a tie-break order the user can rearrange, per system if they want;
- revisions compared within a region before regions compete;
- edition rules (budget releases, Virtual Console and Switch Online rereleases, enhanced versions) stored as data;
- newest or oldest revision preferred;
- multi-disc sets kept whole;
- presets;
- an explanation per pick: the deciding rule in one line, a full trace, "why not this one?", a confidence badge, and a flag when only a fallback tie-break decided;
- overrides at three scopes, matched by substring, full name or regex;
- Retool's BSD-3 clone lists pinned to a commit and updated as a data pack;
- Switch and 3DS grouped by title ID with updates and DLC attached and nothing removed by default.

One desktop rule changes: a fan translation no longer outranks its original. The original stays the keeper, and translations, hacks and patches attach to it as variants that can be promoted for play.

First launch offers the presets, with the desktop app's English-first chain as the default. The others are a PropeR-style every-region preset and regional presets. They're written as Romnibus settings, because Fresh1G1R and the PropeR repo carry no license.

Next adds re-checking overrides after data updates (applied, matches default, conflicting, stale), strict election with a wanted list, a hybrid mode that keeps everything from chosen regions, supersets and compilation modes, a RetroAchievements preference, arcade filters and 1G1R reports.

### Filtering and collections

Facets are the default: one row per field, values taken from the library, and Any, All or None per field. The advanced builder is a column of cards. Each card is an "all of" group, the cards are ORed together, and each card can hold one nested "any of" group, so nesting stops at two levels. Every field is filterable, including 1G1R role, category, dump status, verification, format, size, volume, misfiled, variants, list flags and scores. Operators cover equals, in, contains, regex, ranges, set or empty, and negation. The result count updates after every edit. One filter grammar drives smart collections, 1G1R overrides and post filters. Smart collections save the filter, sort and grouping as versioned JSON.

Next adds a two-way query string (`platform:snes,gba year:1990..1995 -category:demo`), saved filters on a quick menu, manual collections, favourites and hiding.

### Metadata, scores and lists

Carried: IGDB, Hasheous, RetroAchievements player counts, the offline LaunchBox, libretro and Progetto-SNAPS datasets, cached and rate-limited jobs, the Critic, User, Pop and combined Score columns, and Top/Gem/Classic flags.

New in Core: a Wikidata crosswalk from IGDB ids to Metacritic, OpenCritic, MobyGames, GameFAQs and Wikipedia ids; Metacritic, GameRankings and Famitsu scores extracted from Wikipedia's review infobox at build time; Racketboy hidden gems for PS1, PS2, Saturn, Dreamcast, GameCube and Xbox plus "Games That Defined" for 21 platforms; and Wikipedia's best-selling lists for the platforms the desktop app lacked. All of these ship in data packs with CC BY-SA attribution where needed. Data packs hold only openly licensed data. LaunchBox's `Metadata.zip` and the Progetto-SNAPS files have no stated license, so the app downloads them on the user's device, as the desktop app does.

Next adds ScreenScraper, Playmatch as an extra resolver, manual matching per game, locks that keep manual fields through rescans, RetroAchievements time-to-beat and finish rates, Famitsu perfect-score lists, rerelease membership as a Classic signal, computed hidden gems with the reason shown, wanted lists from curated lists, and list packs that update without an app release.

Credentials: each key or login has a plain text field, so users can copy keys from a browser on the other screen. A "Send from another device" option shows a QR code. Romnibus starts a small HTTP server on the local network while that screen is open; the QR code holds its address and a one-time token. The phone or PC that scans it gets a form for pasting keys and uploading key files. The server answers only on the Wi-Fi interface, accepts one submission per token, and stops when the screen closes or after ten minutes. It uses plain HTTP, since phone browsers would reject a self-signed certificate; the one-time token and the short window limit the exposure. Console keys arrive through the same two paths.

ScreenScraper needs a developer ID per app. The build reads a project developer ID from a CI secret when one exists, and users can enter their own.

### File operations and safety

First launch asks whether to use quarantine, and Settings can change the answer later.

- With quarantine on, removed files and replaced originals move to a quarantine folder outside every library root. Each volume gets its own `Romnibus Quarantine` folder, so moves are renames and never copies. The folder also stays out of any Syncthing folder. The Quarantine screen lists batches with their operation, date and size. Each batch can be undone, and one batch or all of them can be emptied, showing the space freed. Each batch folder holds a JSON manifest, so undo works even if the database is lost.
- With quarantine off, each operation's preview has a "Delete originals" toggle, off by default, as in Mimir. With the toggle off, a conversion leaves the original beside the new file, and a 1G1R apply hides the extra copies in the library without touching them. Deleting without quarantine can't be undone, and the confirmation says so.

Cleanup finds originals that already have a converted copy: `.cue`/`.bin` beside `.chd`, `.iso` beside `.rvz`, `.nsp` beside `.nsz`, `.cci` beside `.zcci`, and an encrypted 3DS file beside its decrypted copy. It pairs files by identified game rather than by name, so it also finds files converted by other tools. Before offering removal it checks that the converted file holds the same data, by the CHD header's SHA-1 or by converting back and hashing. Removal follows the quarantine setting.

Core also includes: a preview of every operation, with a colour-coded fate per row (keep, rename, move, quarantine, convert, won't fix); atomic writes; verification after every write; pre-flight checks for space, overwrites and targets outside the roots; verified moves between volumes; renaming to official DAT names; moving misfiled ROMs; and "Organize into ES-DE folders", with RomM's names as the alternative. Renames carry their side effects: ES-DE gamelists, `downloaded_media` file names, m3u, CUE and GDI references, and RetroArch playlist paths. A guard warns before renaming or re-casing a system folder, since that makes users re-grant every emulator's folder access.

Next adds reversible header stripping (stripped headers stored by hash) and sync-aware batching for libraries inside Syncthing folders.

### Compression and conversion

Every conversion runs as a job through the same preview and the quarantine-or-delete setting. Each output is converted back and checked against the DAT hash or the source bytes before the original is touched.

Core formats:

- Cartridge systems: ZIP by default, 7z where the core reads it. Arcade sets are never repacked.
- CD systems (PS1, Saturn, Sega CD, PC Engine CD, Dreamcast, 3DO, Neo Geo CD): CHD with `createcd`.
- PS2, PSP and PS3: CHD, with the mode chosen per emulator (`createdvd` for ARMSX2, `createcd` for NetherSX2), and PS3 `.dkey` files kept beside the image.
- GameCube and Wii: RVZ (zstd level 5, 128 KiB blocks, no scrubbing).
- 3DS: `.zcci` and `.zcia` from decrypted files.
- Switch: NSP to NSZ and XCI to XCZ in block mode with the user's `prod.keys`.
- Every conversion in reverse (CHD to CUE/BIN or ISO, RVZ to ISO, NSZ to NSP, ZCCI to CCI, ZIP to raw).

Emulator profiles pick the target format per platform from the emulators installed on the device. CUE/BIN and GDI sets are converted as one unit and their m3u files rewritten. Inputs are staged with a space budget and a reserve, and partial outputs are deleted on failure. "Convert this platform" runs the whole library through the preview and skips files already converted.

Next adds CSO and ZSO (CSO v1 for PPSSPP, ZSO for ARMSX2), Wii U WUD to WUX and WUA, and Xbox XISO through Mimir's Kotlin code.

Tools ship as bundled executables first: chdman, dolphin-tool, Azahar's compression CLI and maxcso, built from pinned sources, plus nsz under Chaquopy. In-process libraries can replace a tool later, one format at a time, once byte-for-byte comparison tests against the tool's output pass.

### Decryption

The key vault imports the user's 3DS AES key file or boot9 dump, seed database, and Switch `prod.keys` from a file or the QR form. It stores them app-private, keeps them out of logs and diagnostics, and never bundles or downloads keys.

Some 3DS games also need a per-title seed. Users import their own `seeddb.bin`. A setting, off by default, lets Romnibus fetch a missing seed from Nintendo's CDN by title ID, as cia3ds-android does; Romnibus never bundles seeds. With the setting off, a game whose seed is missing fails with a message naming the seed it needs.

3DS decryption turns CIA and `.3ds` games into decrypted `.cci`, and updates, DLC, system titles and DSiWare into decrypted `.cia`. It uses Project_CTR's ctrtool and makerom (MIT) compiled in process through JNI, with cia3ds-android's open NCCH-flags patcher and ARMv8 AES code, and with the built-in keys removed. Decrypt and compress run as one job: decrypt, verify, convert to `.zcci` or `.zcia`, then quarantine or delete the original. The library flags encrypted 3DS files and explains that Azahar won't run them.

Next adds reading Switch title IDs and versions with `prod.keys`, to group base games, updates and DLC. PS3 disc decryption is in the backlog.

### Patching (Next)

Romnibus applies IPS, UPS, BPS, xdelta, PPF, APS and EBP patches on the device, showing the base hash first and checking UPS and BPS checksums, including on zipped ROMs. Patches are stored beside the base game, and patched ROMs become variants, using RomM's per-game subfolder names (`hack`, `translation`, `patch`). Patches can also be laid out for RetroArch softpatching.

### Frontend integration

ES-DE's layout is the default and RomM's is the alternative. RomM reads ES-DE folder names as aliases, so an ES-DE library also works with a RomM server. RomM's own names matter mostly for Argosy, which defaults to them (`ngc` where ES-DE uses `gc`). Extras inside a game use RomM's subfolder names (`dlc`, `update`, `patch`, `hack`, `translation`, `demo`, `prototype`), which RomM reads. ES-DE's Atari 8-bit folder is the one known mismatch: RomM reads `atari800` as the Atari 800 only, so the RomM layout uses `atari8bit`.

Core: ES-DE consistency, meaning `systeminfo.txt` and the Android `es_systems.xml` extensions are read, and `<path>` entries are updated in `ES-DE/gamelists/<system>/gamelist.xml` (ES-DE on Android ignores gamelists inside ROM folders by default). Multi-disc games get `.m3u` playlists, with one folder per game where the chosen layout calls for it.

Next: RetroArch `.lpl` playlists, folder-name profiles for Cocoon, iiSU, Daijishō, Beacon and Argosy, export of collections as ES-DE custom collections, and an emulator compatibility guide (which formats each installed emulator accepts, which block launches from frontends, which need BIOS).

### Device export (Next)

Export profiles copy a filtered collection to another device or card in that device's layout (MinUI, Onion, ROCKNIX, spruce, muOS, Batocera, Analogue Pocket, MiSTer, ES-DE), using igir's token table. Exports can fill a size budget in score order, take first discs only, cap each platform, and include the BIOS files the exported platforms need.

### Dual-screen and controller use

On the Thor, the large top screen shows the library table and the fate column during previews. The small bottom screen shows details, the 1G1R explanation, the filter builder and the job queue, and a button swaps the two. The bottom screen is a second activity started with `setLaunchDisplayId`. Screens are assigned at run time by size and role, never by assuming display 0 is the top, which covers the AYANEO mapping and devices such as the Odin 2 that report a second display they don't have. On one screen, the bottom-screen panels become a side panel or bottom sheet.

The bottom screen is touch-first. Both windows handle the D-pad, so a controller always works on whichever screen holds focus. Selection with a controller: A toggles a row, holding A while moving selects a range, Y marks a group, Select opens actions, L1 and R1 switch platforms, and L2 and R2 switch bottom panels. Button hints are always visible and match the Thor's Xbox or Standard layout where the app can read the setting. Back never cancels or leaves a running job, and job progress stays visible.

The visual design comes from the design stage (see Process), which produces `PRODUCT.md` and `DESIGN.md`.

### Distribution and upkeep

Releases go to GitHub and Obtainium. Each release publishes the build scripts, patches and pinned sources of every bundled native tool. Data packs (DATs, clone lists, edition rules, lists and score extracts) are released separately under their own version tags and rebuilt by a scheduled workflow, so they update without an app release. Next adds an in-app updater that checks GitHub releases against the SHA-256 and signing key, and a one-tap debug log with keys removed. The app sends no telemetry.

## Quality gates

The repository follows `new-repo-templating`'s standard (`docs/standards.md`), scaffolded from its base, with Android checks written in the style of muninn's.

- Repository settings applied by `apply-settings.sh`: every change through a pull request, signed commits, merge commits only, required checks, CodeQL (`actions` and `java-kotlin`), Scorecard, secret scanning with push protection, Renovate with a 7-day minimum release age, and protected release tags.
- Base checks: gitleaks, zizmor, actionlint, typos, markdownlint and conventional-commits as required checks; lychee link checks run without being required.
- `scripts/check-android.sh`, one step per CI job, each a required check:
  - `lint`: ktlint, detekt with `maxIssues: 0` built on the defaults, and Android Lint with warnings as errors.
  - `test`: unit and integration tests for `core` and `app`, then Kover failing under 80% of lines per module, with reports uploaded to Codecov under a flag per module.
  - `instrumented`: tests on an Android emulator for both storage backends, resuming after a kill, the foreground service and the two-display layout, on an AVD with a 1920x1080 top screen and a 1240x1080 second display like muninn's.
  - `build`: debug and minified release APKs.
  - `native`: builds every bundled tool from its pinned source and runs a round-trip conversion of a small synthetic fixture through each one.
- `codecov/patch`: lines a pull request changes must be 90% covered.
- Tests are written first (red, green, refactor). Unit tests cover every branch and error path. Integration tests use real temp directories, real zip and 7z files and small synthetic disc images; they never use real ROMs. Provider clients are tested against recorded JSON fixtures, and live tests run only when credentials are set. The desktop app's Rust test cases (name parsing, header rules, DAT parsing, grouping, ranking, score maths, list matching) are ported to Kotlin as the specification for the rewritten logic. The job engine has the kill-and-restart tests described under Jobs.
- Kover excludes composables and drawing code, as muninn does. ViewModels and everything else with logic stay covered.
- `@Suppress` on a lint or detekt rule isn't allowed. The fix goes in the code, or in the shared config with a comment giving the reason.
- The repository never holds ROMs, BIOS files or keys.
- All prose in the repository (docs, comments, commit messages, PR descriptions) and all UI text goes through the humanizer skill. All visual and interface design goes through the impeccable skill.

## Process and tracking

1. This design is reviewed and approved.
2. The work is broken down in beans (`.beans/` in the repository) into milestones, epics, features and tasks.
3. A design stage uses the impeccable skill, with mockups published as artifacts, and produces `PRODUCT.md` and `DESIGN.md` before any UI is built.
4. An implementation plan is written per milestone before that milestone starts.

The proposed milestone order, for the beans breakdown to refine:

1. Foundation: scaffold from new-repo-templating, the Android checks and CI, the module skeleton, the job engine and journal, the storage backends.
2. Design: product and interface design through impeccable.
3. Library: scanning, the hash cache, the platform map, DAT identification, discs and CHD headers.
4. Curation: 1G1R, filters and collections, metadata, scores and lists.
5. File operations: previews, the quarantine model, rename, organize, misfiles, cleanup, ES-DE and m3u consistency.
6. Formats: the key vault, conversion and compression, 3DS decryption.
7. First public release: every Core feature complete on both screen layouts.
8. Next tier: patching, device export, the remaining metadata and list features, the remaining formats.
9. Desktop app.

## Calls made without asking

These follow from the user's decisions or the research but weren't asked directly. They're listed for review.

- Minimum Android 10 (API 29), 64-bit only, matching Mimir and ES-DE.
- All-files access on first launch, with SAF as the fallback.
- The QR form runs as a local web server on the device, because the Thor has no camera to scan with.
- One quarantine folder per volume, outside every library root and every Syncthing folder.
- The QR form uses plain HTTP on the local network, limited by a one-time token and a ten-minute window.
- With quarantine off, the "Delete originals" toggle defaults to off, and a 1G1R apply with the toggle off only hides the extra copies.
- The desktop app's English-first chain is the default 1G1R preset, and translations attach to their original as variants instead of outranking it.
- Bundled command-line tools first, with in-process libraries later behind byte-comparison tests.
- nsz runs under Chaquopy.
- Data packs ship separately from the app.
- A project ScreenScraper developer ID comes from a CI secret if the project gets one, with user-entered IDs as the fallback.
- An instrumented emulator job is a required check, and `@Suppress` for lint rules isn't allowed.
- No telemetry.

## Left to the builder

Libraries (HTTP client, SQLite wrapper, archive libraries), the database schema, whether shared UI gets its own module now or with the desktop app, score weights and hidden-gem thresholds, the data pack format and hosting details, the multi-disc folder layout that both ES-DE and RomM read, DAT versions per arcade folder, tool flags beyond those named above, the design of the kill-and-restart test harness, and release signing.
