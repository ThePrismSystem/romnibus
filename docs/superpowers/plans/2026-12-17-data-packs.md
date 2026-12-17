# Platform map and data packs implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Map every system in ES-DE's Android `es_systems.xml` to its folder names and ids, and ship DATs from libretro-database as data packs: built and released by a weekly workflow, then downloaded, checked and imported by the app as resumable jobs.

**Architecture:** The platform map stays a bundled JSON file in `core`. A new `tools` JVM module builds a data pack from a libretro-database checkout: one xz-compressed asset per DAT and a `manifest.json` with SHA-256 hashes, released under a `data-` tag apart from app releases. In `core`, DAT imports run in chunks against a staging row and swap in with one short transaction, so a kill mid-import resumes and the job journal never waits long for the write lock. Two new job steps download an asset and import it; a routing executor sends each step to the executor that runs it.

**Tech Stack:** Kotlin 2.4.21, SQLDelight 2.4.1, kotlinx.serialization 1.13.0, XZ for Java 1.13, JUnit 4, the JDK's `com.sun.net.httpserver` in JVM tests, and new in `androidTest`: OkHttp MockWebServer (Apache-2.0).

**Spec:** `docs/superpowers/specs/2026-12-16-romnibus-design.md` (Platform map, Persistence, Jobs, Frontend integration, Distribution and upkeep, Constraints).

This is plan 2 of the Library milestone's four. Plan 1 (identification) is merged. Plan 3 (scanning and the library database) and plan 4 (app shell and library view) follow, each written after the one before it merges.

Folder names for Cocoon, iiSU, Daijishō, Beacon and Argosy, and the formats each Android emulator accepts, are Next features in the design (Frontend integration), so they move from bean `romnibus-kz24` to a new bean under the Next tier. Clone lists, edition rules and score extracts join the data pack with the Curation milestone that reads them; the manifest's `kind` field leaves room for them.

Paths below shorten `core/src/main/kotlin/io/github/theprismsystem/romnibus/core` to `K/`, `core/src/test/kotlin/io/github/theprismsystem/romnibus/core` to `T/`, `tools/src/main/kotlin/io/github/theprismsystem/romnibus/tools` to `TK/` and `tools/src/test/kotlin/io/github/theprismsystem/romnibus/tools` to `TT/`.

Each task has a task bean (named in the task) under the feature it builds, with blockers that follow the Interfaces blocks. Mark the bean in progress when you start, check off its work as it lands, and complete it with a summary of changes. Commit bean files with the task.

## Global Constraints

- `core` never depends on Android and may only use the Java APIs Android 10 (API 29) has; Animal Sniffer checks this in `lint`. `tools` runs only on the JVM in CI and has no API limit.
- Every dependency is GPLv3-compatible. This plan adds OkHttp MockWebServer (Apache-2.0) to the app's `androidTest` only.
- Data packs hold only openly licensed data. libretro-database is CC-BY-SA-4.0: every release names it, links the license, gives the source commit and says what changed (xz compression, and arcade DATs stored under their emulator's name).
- The app never sends ROM contents, hashes or file names when it checks for or downloads a pack. Requests carry a generic `User-Agent: Romnibus` and nothing about the user.
- Hashes are lowercase hex. SHA-256 is 64 hex digits.
- The database schema in `core/src/main/sqldelight/databases/1.db` never changes. Schema changes go in `core/src/main/sqldelight/migrations/1.sqm` (not yet released, so its `CREATE TABLE dat` may change) and in `Dats.sq`, which `verifyMigrations` checks against each other.
- Step specs are stored in the journal as JSON. The new `op` values and field names below are a format later releases must still read.
- No `@Suppress` for a lint, ktlint or detekt rule. Kover fails a module under 80% of lines; Codecov fails a pull request whose changed lines are under 90% covered.
- Tests first. Tests generate their bytes and DAT text; no real DAT files are committed, only the name lists the map tests check against (each with the commit it came from).
- All prose (comments, docs, commit messages, PR descriptions, release notes) goes through the humanizer skill.
- One branch and one pull request per task, Conventional Commits of 72 characters or fewer, merged with a merge commit once every check is SUCCESS or SKIPPED. No mention of AI tools and no emojis.

## Review Focus

1. The app is killed while it imports a MAME-sized DAT (about 300,000 ROMs). On restart the import picks up after the last committed chunk instead of starting over, lookups keep answering from the previous version until the new one swaps in, and no single transaction holds the write lock for more than one chunk. Tests: `DatStoreTest.aKilledImportResumesWhereItStopped`, `DatStoreTest.lookupsSeeThePreviousVersionUntilTheSwap` (Task 3), `DataPackKillRestartTest.everyKillPointRecovers` (Task 7).
2. A user imported the official No-Intro or Redump DAT for a platform, under the pack DAT's name or under an official name that differs from libretro's. Installing or updating the pack never replaces it or adds a second DAT beside it, identification uses it, and once the user removes it the next update installs the pack's. Tests: `DatStoreTest.aDataPackDatNeverReplacesAnImportedOne` (Task 3), `IdentifierTest.anOfficialDatIsThePlatformsOwn` (Task 2), `DataPacksTest.aDatTheUserImportedIsNotPending`, `DataPacksTest.anOfficialDatUnderItsOwnNameKeepsThePackDatOut` and `DataPacksTest.aRemovedImportedDatIsPendingAgain` (Task 4).
3. A download that stops halfway, a corrupted asset, or an asset that doesn't match the manifest. The step fails, nothing is imported, the partial file is removed, and running the job again starts clean. Tests: `PackStepsTest.aDownloadWithTheWrongHashFails`, `PackStepsTest.aShortDownloadFails`, `PackStepsTest.anInterruptedDownloadIsCleanedUp` (Task 7).
4. No network, GitHub's rate limit used up (60 requests an hour without a token), no data release yet, or a manifest newer than the app understands. Each is a typed error the UI can explain, and nothing in the database changes. Tests: `DataPackSourceTest.aRateLimitIsReported`, `DataPackSourceTest.noDataReleaseGivesNull`, `DataPackSourceTest.anUnreachableServerIsAnError` (Task 7), `DataPacksTest.aNewerFormatIsRefused` (Task 4).
5. Library folders named in another case (`SNES`), by RomM slug (`ngc`), or by an ES-DE regional folder (`snesna`). Each finds the right platform, and the RomM layout gives the RomM slug. Tests: `PlatformsTest.forFolderIgnoresCase`, `PlatformsTest.forFolderReadsRommSlugs`, `PlatformsTest.rommLayoutUsesRommSlugs` (Task 1).

---

### Task 1: Platform map from ES-DE's Android systems

Bean: new task under `romnibus-d4oa`, "Platform map from ES-DE's Android systems".

**Files:**

- Modify: `K/platform/PlatformMap.kt`, `K/platform/Platforms.kt`, `core/src/main/resources/platforms.json`
- Create: `core/src/test/resources/esde-android-systems.txt`, `core/src/test/resources/romm-slugs.txt`
- Test: `T/platform/PlatformsTest.kt`

**Interfaces:**

- Consumes: `PlatformMap`, `Platforms.all`, `Platforms.forDat` (identification plan, Task 6).
- Produces:
  - `PlatformMap.name: String` (ES-DE's full name), `PlatformMap.extensions: List<String>` (ES-DE's, lowercase with the dot, sorted, no duplicates), `PlatformMap.romm: String?` (RomM slug; null when RomM has none).
  - `PlatformKind.APPS` (`@SerialName("apps")`): folders of app and game shortcuts Romnibus leaves alone: `androidapps`, `androidgames`, `desktop`, `emulators`, `epic`, `kodi`, `lutris`, `steam`.
  - `enum class FolderLayout { ES_DE, ROMM }` and `fun PlatformMap.folderIn(layout: FolderLayout): String` (ROMM gives `romm ?: folder`).
  - `fun Platforms.forFolder(name: String): PlatformMap?`: the platform whose ES-DE folder equals `name` ignoring case; failing that, the platforms whose RomM slug equals it ignoring case, preferring the one whose folder equals its slug, then the first in file order; null otherwise.

Every system in ES-DE's Android list gets an entry, in the list's order, with `name`, `extensions` and `kind` taken from the list. Keep every value the 51 current entries have. `switch2` isn't in ES-DE's list yet and stays. RomM slugs come from RomM's `backend/utils/platform_slugs.py` (a system whose ES-DE name is a slug) and `PLATFORM_FS_ALIASES` in `platform_aliases.py`; ES-DE's regional folders that RomM doesn't name take their base system's slug (`snesna` gives `snes`, `saturnjp` gives `saturn`, `sega32xjp` and `sega32xna` give `sega32`, `neogeocdjp` gives `neo-geo-cd`), while `sfc` keeps RomM's own `sfam`; `atari800` gives `atari8bit`, because RomM reads `atari800` as the Atari 800 alone (design, Frontend integration). The test resources hold one name per line after a `#` line naming the source and commit: ES-DE `resources/systems/android/es_systems.xml` system names, and RomM's slug values.

- [ ] **Step 1: Write the failing tests** in `PlatformsTest`:
  - `everyEsDeAndroidSystemHasAPlatform`: every name in `esde-android-systems.txt` is a key of `Platforms.all`.
  - `rommSlugsAreRommPlatforms`: every non-null `romm` is a line of `romm-slugs.txt`.
  - `everyPlatformHasANameAndDottedExtensions`: `name` is not blank; every extension starts with `.`, equals its lowercase form, and the list is sorted with no duplicates.
  - `forFolderIgnoresCase`: `forFolder("SNES")?.folder == "snes"`, `forFolder("Gc")?.folder == "gc"`.
  - `forFolderReadsRommSlugs`: `forFolder("ngc")?.folder == "gc"`, `forFolder("atari8bit")?.folder == "atari800"`, `forFolder("genesis")?.folder == "genesis"`.
  - `forFolderOfAnUnknownNameIsNull`: `forFolder("not-a-system") == null`.
  - `rommLayoutUsesRommSlugs`: `folderIn(ROMM)` is `ngc` for `gc`, `atari8bit` for `atari800`, `snes` for `snesna`, `sfam` for `sfc`, `psx` for `psx`; `folderIn(ES_DE)` is the folder.
  - `appFoldersAreApps`: `androidapps`, `kodi` and `steam` have kind `APPS`.
- [ ] **Step 2: Run** `./gradlew -q :core:test --tests '*PlatformsTest'`. Expected: compile failure on `forFolder`, `FolderLayout`, `name`.
- [ ] **Step 3: Add the fields, `APPS`, `FolderLayout`, `folderIn` and `forFolder`, and fill `platforms.json`** from the two sources. Update `_sources` with an entry for each new field (source, file and commit or fetch date).
- [ ] **Step 4: Run** `./gradlew -q :core:test`. Expected: PASS, including every identification test that reads the map.
- [ ] **Step 5: Commit** `feat(core): map every ES-DE Android system with RomM slugs`.

### Task 2: Provider ids, DATs and official DAT names

Bean: `romnibus-kz24`, narrowed to these items; its frontend folder names and emulator formats move to a new feature bean under the Next tier milestone `romnibus-bec3`, "Frontend folder profiles and emulator formats".

**Files:**

- Modify: `core/src/main/resources/platforms.json`, `K/platform/PlatformMap.kt`, `K/platform/Platforms.kt`, `K/identify/Identifier.kt`
- Create: `core/src/test/resources/libretro-dats.txt`
- Test: `T/platform/PlatformsTest.kt`, `T/identify/IdentifierTest.kt`

**Interfaces:**

- Consumes: Task 1's map.
- Produces:
  - `igdb_platform`, `ra_console`, `ss_system`, `launchbox`, `dat` and `retool` for every system the sources cover, so Task 5 knows which DATs to pack.
  - `PlatformMap.datAliases: List<String>` (`@SerialName("dat_aliases")`): the official No-Intro or Redump header names of the platform's DAT where they differ from libretro's `dat`. `fun PlatformMap.ownsDat(name: String): Boolean` is true for `dat` and each alias.
  - `Platforms.forDat(name)` reads aliases too. `Identifier` treats a hit in any DAT the platform owns as its own, and the name fallback tries `dat` and then each alias.

Sources: IGDB and RetroAchievements ids from RomM's `backend/adapters/services/igdb.py` and `backend/handler/metadata/ra_handler.py` by RomM slug; ScreenScraper ids from ES-DE's `es-app/src/scrapers/ScreenScraper.cpp` table by ES-DE platform; LaunchBox names from RomM's LaunchBox platform table; `dat` from the header names of libretro-database's `metadat/no-intro` and `metadat/redump` DATs; `retool` from retool-clonelists-metadata's `clonelists/`. Where a source disagrees with one of the 51 existing values, keep the existing value, which was checked against the provider's API, and note the disagreement in `_sources`. A system the sources don't cover keeps the field unset. Official names come from Retool's clone list names, which follow the official DATs: for No-Intro, `tg16` and `pcengine` add `NEC - PC Engine - TurboGrafx-16`, `atari2600` `Atari - Atari 2600`, `atari7800` `Atari - Atari 7800`, `atarilynx` `Atari - Atari Lynx`, `ngp` `SNK - NeoGeo Pocket` and `ngpc` `SNK - NeoGeo Pocket Color`; for Redump, `segacd`, `megacd` and `megacdjp` add `Sega - Mega CD & Sega CD`, `pcenginecd` (and `tg-cd`) `NEC - PC Engine CD & TurboGrafx CD`, and `3do` `Panasonic - 3DO Interactive Multiplayer`, and disc platforms take their Redump clone list as `retool`. Without the aliases, an official DAT a user imports for these platforms is never used, because no platform owns its name. `libretro-dats.txt` lists the header names found in those two libretro folders, after a `#` line with the commit.

- [ ] **Step 1: Write the failing tests:**
  - `everyDatIsALibretroDatOrKnownOfficialOnly`: every `dat` is in `libretro-dats.txt` or in a set in the test of names only official No-Intro or Redump packs carry (start it empty; add a name only with a comment saying where its DAT comes from).
  - `aDatBelongsToOnePool`: two platforms with the same `dat` are in the same pool.
  - `newSystemsHaveTheirIds`: spot checks taken from the sources while filling, at least `pokemini`, `wonderswan`, `pcfx`, `3do` and `naomi` (their ids, and `dat` where libretro has one).
  - `forDatReadsOfficialNames`: `forDat("NEC - PC Engine - TurboGrafx-16")` is the pool home of `pcengine`, and `forDat("Sega - Mega CD & Sega CD")` is `segacd`'s.
  - `aliasesDifferFromTheDat`: no alias equals its platform's `dat`, and no alias is another pool's `dat` or alias.
  - `IdentifierTest.anOfficialDatIsThePlatformsOwn`: a DAT named `NEC - PC Engine - TurboGrafx-16` holding a ROM's CRC gives HASH with no misfile for that ROM in `pcengine`.
  - `IdentifierTest.theNameFallbackReadsAnOfficialDat`: with only the official 3DO DAT imported, a CHD named like one of its games gives NAME.
- [ ] **Step 2: Run** `./gradlew -q :core:test --tests '*PlatformsTest' --tests '*IdentifierTest'`. Expected: compile failure on `datAliases`.
- [ ] **Step 3: Add `datAliases` and `ownsDat`, use them in `forDat` and `Identifier`, and fill the fields** in `platforms.json` and `_sources`.
- [ ] **Step 4: Run** `./gradlew -q :core:test`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(core): add provider ids, DATs and official DAT names`.

### Task 3: Staged, resumable DAT imports

Bean: `romnibus-im7g`; `romnibus-u9sf` completes with it.

**Files:**

- Modify: `core/src/main/sqldelight/io/github/theprismsystem/romnibus/core/db/Dats.sq`, `core/src/main/sqldelight/migrations/1.sqm`, `K/dat/DatStore.kt`, every caller of `DatStore.import` in `core/src/test`
- Test: `T/dat/DatStoreTest.kt`, `T/db/MigrationTest.kt`

**Interfaces:**

- Consumes: `DatParser.parse(input, sink)`, `DatSource`.
- Produces:
  - `enum class DatState { STAGING, ACTIVE, RETIRED }` stored in `dat.state`; `dat.sha256 TEXT NOT NULL`; `dat.games_done INTEGER NOT NULL DEFAULT 0`. `dat.name` loses `UNIQUE`; a partial unique index `dat_active_name ON dat(name) WHERE state = 'ACTIVE'` keeps one active DAT per name.
  - `DatInfo` gains `sha256: String`.
  - `sealed interface ImportResult { data class Imported(val info: DatInfo); data class KeptImported(val name: String) }`
  - `fun DatStore.import(input: InputStream, source: DatSource, sha256: String, name: String? = null): ImportResult`. `sha256` is the SHA-256 of the DAT bytes as given; `name` replaces the header's name (arcade DATs from libretro need it: MAME 2003-Plus's XML has no name and MAME 2016's is plain `MAME`).
  - `fun DatStore.active(name: String): DatInfo?`
  - `fun DatStore.sweep()`
  - `DatStore(db, clock, chunkGames: Int = IMPORT_CHUNK_GAMES)`, `const val IMPORT_CHUNK_GAMES = 500`.

How an import runs: once the stored name is known (the override, or the header's), a `STAGING` row with the same name, SHA-256 and source is reused with its `games_done`; any other staging row of that name and source is deleted, and a new one inserted. Games are read into a buffer of `chunkGames` and written in one transaction per chunk that also sets `games_done`; on a reused row the first `games_done` games are skipped. When the stream ends, one transaction marks the active DAT of that name `RETIRED` and the staging row `ACTIVE`. Then `sweep()` deletes retired DATs' ROMs, games and rows, 5,000 rows per transaction, and runs again at the start of every import to finish a sweep a kill cut short. Every lookup query (`datId`, `dats`, `romsBySha1`, `romsByMd5`, `romsByCrc`, `gameByTitle`, `gameByName`, `gamesWithRom`) reads only `ACTIVE` DATs. A `DATA_PACK` import whose name an active `IMPORTED` DAT holds stops at the header, deletes its staging row and returns `KeptImported`; an `IMPORTED` import replaces a `DATA_PACK` one as before.

- [ ] **Step 1: Write the failing tests** in `DatStoreTest` (a test helper builds DAT text of N generated games, and `sha256Of(text)`):
  - `aKilledImportResumesWhereItStopped`: 1,200 games, `chunkGames = 500`; the first import reads a stream that throws `IOException` after the bytes of game 700, and throws; `active(name)` is null. The second import, with the whole stream, returns `Imported` with 1,200 games, and each game name appears once.
  - `lookupsSeeThePreviousVersionUntilTheSwap`: version 1 holds ROM A; a version 2 import holding ROM B fails after its first chunk; `findRoms` finds A and not B, and `dats()` lists version 1 only.
  - `aDataPackDatNeverReplacesAnImportedOne`: an `IMPORTED` DAT named X, then a `DATA_PACK` X returns `KeptImported("X")`; `active("X")?.source == IMPORTED`; no staging row remains.
  - `anImportedDatReplacesADataPackOne`.
  - `aNameOverrideReplacesTheHeaderName`: a MAME XML with no header name, imported with `name = "MAME 2003-Plus"`, is `active("MAME 2003-Plus")`.
  - `aReplacedDatLeavesNoRows`: after a second version swaps in, no `dat_game` or `dat_rom` row of the first remains.
  - `theSameBytesTwiceKeepOneDat`: importing identical bytes twice leaves one active DAT and one set of games.
  - Keep every existing `DatStoreTest` case passing with the new `import` signature.
- [ ] **Step 2: Run** `./gradlew -q :core:test --tests '*DatStoreTest'`. Expected: compile failure on `ImportResult` and the `sha256` parameter.
- [ ] **Step 3: Change `Dats.sq`, `1.sqm` and `DatStore`** as described.
- [ ] **Step 4: Run** `./gradlew -q :core:verifySqlDelightMigration :core:test`. Expected: PASS, including `MigrationTest` and `SavedSchemaTest`.
- [ ] **Step 5: Commit** `feat(core): import DATs in resumable chunks and keep imported DATs`.

### Task 4: Data pack manifest

Bean: new task under `romnibus-1owa`, "Data pack manifest".

**Files:**

- Create: `K/pack/DataPackManifest.kt`, `K/pack/DataPacks.kt`
- Modify: `K/platform/PlatformMap.kt` (`ArcadeDatId.datName`)
- Test: `T/pack/DataPacksTest.kt`

**Interfaces:**

- Consumes: `DatInfo` with `sha256` and `source` (Task 3), `Platforms.all` (Task 1), `PlatformMap.ownsDat` (Task 2).
- Produces:
  - `@Serializable data class DataPackManifest(val format: Int, val version: String, val sources: List<PackSource>, val files: List<PackFile>)`
  - `@Serializable data class PackSource(val id: String, val url: String, val commit: String, val license: String)`
  - `@Serializable data class PackFile(val kind: String, val asset: String, val name: String, val version: String? = null, val source: String, val path: String, val size: Long, val sha256: String, @SerialName("content_sha256") val contentSha256: String, val games: Long)`. `sha256` and `size` are the xz asset's; `contentSha256` is the DAT's own bytes; `name` is the name the DAT is stored under.
  - `object DataPacks { const val FORMAT = 1; const val DAT = "dat"; fun parse(text: String): DataPackManifest; fun encode(manifest: DataPackManifest): String; fun pending(manifest: DataPackManifest, installed: List<DatInfo>, folders: Collection<String>): List<PackFile> }`
  - `open class DataPackException(message: String, cause: Throwable? = null) : IOException`, `class UnsupportedPackFormatException(val format: Int) : DataPackException`.
  - `ArcadeDatId.datName: String`: `FBNEO_ARCADE` "FinalBurn Neo - Arcade Games", `MAME_CURRENT` "MAME", `MAME_2003_PLUS` "MAME 2003-Plus", `MAME_2010` "MAME 2010", `MAME_2016` "MAME 2016". `MAME` is what a user's own `mame -listxml` imports as; libretro has no current MAME DAT with the ROMs inside each set.

`parse` ignores unknown keys, so a newer pack that only adds fields still reads, and throws `UnsupportedPackFormatException` when `format > FORMAT`; malformed JSON throws `DataPackException`. `encode` writes pretty JSON in declaration order. `pending` keeps the files of kind `dat` that a folder in `folders` wants (a platform whose `dat` is the file's `name`, or an arcade platform whose `arcadeDats` include an id whose `datName` is it), that aren't installed (no active DAT with that name and `sha256 == contentSha256`), and for which no active `IMPORTED` DAT holds the file's name or another name of a platform that owns it, so an official DAT the user imported stays the only one for its platform; in manifest order.

- [ ] **Step 1: Write the failing tests** in `DataPacksTest`:
  - `aManifestRoundTrips`: `parse(encode(m)) == m`.
  - `unknownKeysAreIgnored`: a manifest with an extra top-level key and an extra file key parses.
  - `aNewerFormatIsRefused`: `format: 2` throws `UnsupportedPackFormatException` with `format == 2`.
  - `malformedJsonIsADataPackException`.
  - `onlyWantedFilesArePending`: with folders `["snes"]`, the SNES DAT is pending and the PlayStation DAT isn't.
  - `arcadeFoldersWantTheirArcadeDats`: with folders `["fbneo"]`, the file named `FinalBurn Neo - Arcade Games` is pending.
  - `anInstalledFileIsNotPending`: an active `DATA_PACK` DAT with the same name and SHA-256.
  - `aChangedFileIsPending`: same name, different SHA-256.
  - `aDatTheUserImportedIsNotPending`: an active `IMPORTED` DAT with that name.
  - `aRemovedImportedDatIsPendingAgain`: no DAT of that name installed.
  - `anOfficialDatUnderItsOwnNameKeepsThePackDatOut`: an active `IMPORTED` DAT named `NEC - PC Engine - TurboGrafx-16` keeps the pack's `NEC - PC Engine - TurboGrafx 16` from being pending for `pcengine`.
  - `otherKindsAreSkipped`: a file of kind `clone_list` is never pending.
- [ ] **Step 2: Run** `./gradlew -q :core:test --tests '*DataPacksTest'`. Expected: compile failure.
- [ ] **Step 3: Implement** `DataPackManifest.kt`, `DataPacks.kt` and `ArcadeDatId.datName`.
- [ ] **Step 4: Run** `./gradlew -q :core:test`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(core): add the data pack manifest and pending files`.

### Task 5: Data pack builder

Bean: new task under `romnibus-1owa`, "Data pack builder".

**Files:**

- Create: `tools/build.gradle.kts`, `TK/BuildDataPack.kt`, `TK/DataPackBuilder.kt`, `TT/DataPackBuilderTest.kt`, `TT/BuildDataPackTest.kt`
- Modify: `settings.gradle.kts` (`include(":tools")`), `scripts/check-android.sh` (`:tools:test :tools:koverVerify :tools:koverXmlReport` in `test`), `.github/workflows/android.yml` (upload `tools` coverage), `CLAUDE.md` (layout table)

**Interfaces:**

- Consumes: `DatParser`, `Platforms.all` (Tasks 1 and 2), `ArcadeDatId.datName`, `DataPacks.encode`, `PackFile`, `PackSource` (Task 4).
- Produces:
  - `class DataPackBuilder(private val libretro: Path, private val out: Path)` with `fun build(commit: String, version: String): BuildReport`; `data class BuildReport(val manifest: DataPackManifest, val missing: List<String>)`.
  - `fun main(args: Array<String>)` in `BuildDataPack.kt`: `--libretro <dir> --commit <sha> --version <v> --out <dir>`; prints a line `Missing:` and then each missing DAT name on a line of its own; exits 2 with a usage line on bad arguments.
  - Output in `out`: one `<asset>` per file and `manifest.json`.

`tools` applies the same plugins as `core` except SQLDelight and Animal Sniffer, plus `application` with `mainClass` `io.github.theprismsystem.romnibus.tools.BuildDataPackKt`, and depends on `:core`. The builder parses every `.dat` in `metadat/no-intro` and `metadat/redump` (each must parse; a failure is an error naming the file) and keeps those whose header name is some platform's `dat`; two files with the same kept name are an error. Arcade DATs come from fixed paths, stored under `datName`: `FBNEO_ARCADE` from `metadat/fbneo-split/FinalBurn Neo (ClrMame Pro XML, Arcade only).dat`, `MAME_2003_PLUS` from `metadat/mame/MAME 2003-Plus XML.xml`, `MAME_2010` from `metadat/mame/MAME 2010 XML.xml`, `MAME_2016` from `metadat/mame/MAME 2016 XML (Arcade Only).xml` (libretro's `MAME.dat` and `FBNeo - Arcade Games.dat` list whole zips, so they can't match the ROMs inside a set). Each kept file is written as xz (`LZMA2Options` preset 6) to an asset named from the stored name: lowercase, every run of characters outside `a-z0-9` replaced by one `-`, trimmed of `-`, then `.dat.xz`. `missing` lists platform `dat` names no file had, sorted. The manifest has one source, `libretro-database` with URL `https://github.com/libretro/libretro-database`, the commit and `CC-BY-SA-4.0`, and files sorted by asset, so the same input gives byte-identical output.

- [ ] **Step 1: Write the failing tests** in `DataPackBuilderTest`, each against a libretro tree the test writes to a temp directory:
  - `keepsDatsAPlatformNames`: no-intro holds a DAT named `Nintendo - Super Nintendo Entertainment System` and one named `Not A Platform`; the manifest lists the first only, asset `nintendo-super-nintendo-entertainment-system.dat.xz`.
  - `arcadeDatsTakeTheirEmulatorsName`: a MAME XML with no header name at the 2003-Plus path is listed as `MAME 2003-Plus`.
  - `assetsDecompressToTheDatAndMatchTheirHashes`: each asset's SHA-256 and size match the manifest, and it decompresses to bytes whose SHA-256 is `contentSha256`.
  - `missingDatsAreReported`: platforms whose `dat` the tree lacks are in `missing`, sorted.
  - `aDatThatFailsToParseIsAnError`: the message names the file.
  - `twoFilesWithOneNameIsAnError`.
  - `theSameInputGivesTheSameOutput`: two builds give byte-identical `manifest.json` files.
  - In `BuildDataPackTest`: `mainWritesThePack` and `badArgumentsPrintUsage`.
- [ ] **Step 2: Run** `./gradlew -q :tools:test`. Expected: compile failure (module and classes missing).
- [ ] **Step 3: Add the module and implement** the builder and `main`.
- [ ] **Step 4: Run** `scripts/check-android.sh lint` and `scripts/check-android.sh test`. Expected: both exit 0.
- [ ] **Step 5: Build a real pack locally** from a sparse clone of libretro-database (`metadat/no-intro`, `metadat/redump`, `metadat/mame`, `metadat/fbneo-split`) into the scratchpad, and record the file count, total asset size and missing names in the PR description.
- [ ] **Step 6: Commit** `feat(tools): build data packs from libretro-database`.

### Task 6: Weekly data pack release workflow

Bean: new task under `romnibus-1owa`, "Data pack release workflow".

**Files:**

- Create: `scripts/data-pack.sh`, `scripts/tests/data-pack.bats`, `.github/workflows/data-pack.yml`
- Modify: `CLAUDE.md` (scripts table)

**Interfaces:**

- Consumes: `:tools:run` (Task 5).
- Produces: GitHub releases tagged `data-YYYY.MM.DD` (`data-YYYY.MM.DD.N` from the second the same day), never marked latest, holding the assets and `manifest.json`.

`scripts/data-pack.sh` has three steps, like the check scripts: `fetch <dir>` makes a sparse, shallow clone of libretro-database's four folders and prints the commit; `changed <out>` downloads `manifest.json` from the newest `data-` release with `gh` and exits 0 when the sorted `content_sha256` list differs from `<out>/manifest.json`'s (or there's no release yet), 1 when it's the same; `release <out> <commit>` picks the next free tag, then runs `gh release create <tag> --latest=false --title "Data pack <version>"` with the assets and release notes that name libretro-database, link CC BY-SA 4.0, give the commit, and say the DATs were compressed with xz and the arcade DATs stored under their emulator's name. The workflow runs every Monday at 04:17 UTC and on `workflow_dispatch` with a boolean `publish` input (default false). A `build` job with `contents: read` fetches, builds with `./gradlew :tools:run --args=...` and uploads the output as an artifact; a `release` job with `contents: write`, which runs only on the schedule or with `publish`, downloads it and runs `changed` then `release`. Actions are pinned by SHA, checkouts set `persist-credentials: false`, and inputs reach scripts through `env`, never `${{ }}` inside `run`.

- [ ] **Step 1: Write the failing bats tests** in `scripts/tests/data-pack.bats`, with `gh` and `git` stubbed on `PATH`: `changed` is true with no release, true when a hash differs, false when the hashes match in another order; `release` picks `data-2026.12.21` when it's free and `data-2026.12.21.2` when it's taken, and passes `--latest=false`; an unknown step prints usage and exits 2.
- [ ] **Step 2: Run** `scripts/check-shell.sh test`. Expected: the new tests fail (script missing).
- [ ] **Step 3: Write** `scripts/data-pack.sh` and `.github/workflows/data-pack.yml`.
- [ ] **Step 4: Run** `scripts/check-shell.sh all` and `scripts/check-base.sh actionlint` and `scripts/check-base.sh zizmor`. Expected: all exit 0.
- [ ] **Step 5: Commit** `ci: build and release data packs every week`.
- [ ] **Step 6: After merging,** run the workflow once with `publish` false (`gh workflow run data-pack.yml`) and check that the build job passes. The schedule publishes the first pack.

### Task 7: Data pack client and install steps

Bean: new task under `romnibus-1owa`, "Download and install data packs".

**Files:**

- Create: `K/pack/Http.kt`, `K/pack/DataPackSource.kt`, `K/pack/PackSteps.kt`, `K/pack/DataPackInstaller.kt`, `K/jobs/RoutingSteps.kt`
- Modify: `K/jobs/StepSpec.kt`, `K/jobs/FileSteps.kt`
- Test: `T/pack/DataPackSourceTest.kt`, `T/pack/PackStepsTest.kt`, `T/pack/DataPackInstallerTest.kt`, `T/pack/DataPackKillRestartTest.kt`, `T/jobs/RoutingStepsTest.kt`, `T/jobs/StepSpecTest.kt`

**Interfaces:**

- Consumes: `DataPacks`, `PackFile` (Task 4), `DatStore.import`, `DatStore.active` (Task 3), `Storage`, `StepExecutor`, `tempName`, `JobEngine`, the test `Faults` harness.
- Produces:
  - `interface Http { fun get(url: String, headers: Map<String, String> = emptyMap()): HttpResponse }`, `class HttpResponse(val status: Int, val headers: Map<String, List<String>>, val body: InputStream) : Closeable`, `class UrlConnectionHttp(private val timeoutMillis: Int = 30_000) : Http` (follows redirects, sends `User-Agent: Romnibus`, header names lowercase in `headers`).
  - `class RateLimitedException(val resetEpochSeconds: Long?) : DataPackException`.
  - `data class PackRelease(val tag: String, val manifest: DataPackManifest, val assetUrls: Map<String, String>)`.
  - `class DataPackSource(private val http: Http, private val api: String = "https://api.github.com", private val repo: String = "ThePrismSystem/romnibus") { fun latest(): PackRelease? }`: lists releases (`per_page=30`), takes the first that isn't a draft or prerelease, has a `data-` tag and a `manifest.json` asset, and parses that manifest; null when there's none. 403 with `x-ratelimit-remaining: 0`, or 429, throws `RateLimitedException` with `x-ratelimit-reset`; any other status outside 200 to 299 throws `DataPackException` naming it; an `IOException` from `http` is wrapped in `DataPackException`.
  - `@SerialName("download") data class DownloadStep(val url: String, val size: Long, val sha256: String, val dir: Ref, val name: String) : StepSpec`
  - `@SerialName("import_dat") data class ImportDatStep(val dir: Ref, val name: String, val sha256: String, val datName: String, val source: DatSource) : StepSpec`, where `sha256` is the DAT's content SHA-256.
  - `class PackSteps(private val storage: Storage, private val http: Http, private val dats: DatStore) : StepExecutor`.
  - `class RoutingSteps(private val files: FileSteps, private val packs: PackSteps) : StepExecutor`.
  - `class DataPackInstaller(private val packsDir: Ref) { fun steps(release: PackRelease, files: List<PackFile>): List<StepSpec> }`: per file, `DownloadStep(assetUrls[asset], size, sha256, packsDir, "<contentSha256>.dat.xz")` then `ImportDatStep(packsDir, that name, contentSha256, file.name, DATA_PACK)`. A file whose asset has no URL throws `DataPackException`.

`PackSteps` runs the two pack steps and throws `IllegalArgumentException` for any other; `FileSteps` does the same for the pack steps, so every `when` over `StepSpec` stays exhaustive. A download is done when the file exists with the step's size and SHA-256. It streams into `tempName(context)` in `dir` while hashing, checks size and SHA-256 (a mismatch deletes the temp file and throws `VerificationException`), deletes a stale file under the target name, and renames the temp file to it; clean-up deletes the temp file. An import is done when `active(datName)` has the step's SHA-256, or the step is `DATA_PACK` and an `IMPORTED` DAT holds the name. It decompresses with `XZInputStream`, calls `import(input, source, sha256, datName)`, then deletes the downloaded file; clean-up does nothing, since the staging row is what lets the import resume.

- [ ] **Step 1: Write the failing tests.** Serve files from a `com.sun.net.httpserver.HttpServer` on `127.0.0.1` and port 0.
  - `DataPackSourceTest`: `findsTheNewestDataRelease` (skips an app release, a draft and a data release without a manifest), `noDataReleaseGivesNull`, `aRateLimitIsReported` (403 with `x-ratelimit-remaining: 0` and a reset time), `aServerErrorIsReported` (500), `anUnreachableServerIsAnError` (a closed port).
  - `UrlConnectionHttpTest`: `followsARedirect`, `sendsTheUserAgent`, `reportsAnErrorStatusWithItsBody`.
  - `PackStepsTest`: `aDownloadLandsUnderItsName`, `aDownloadWithTheWrongHashFails`, `aShortDownloadFails`, `anInterruptedDownloadIsCleanedUp`, `aStaleFileIsReplaced`, `anImportStoresTheDatAndDeletesTheDownload`, `anImportIsDoneWhenTheUserImportedTheDat`, `fileStepsAreRefused`.
  - `RoutingStepsTest`: `fileStepsGoToFileSteps`, `packStepsGoToPackSteps`; and `FileStepsTest.packStepsAreRefused`.
  - `StepSpecTest`: the two new specs round-trip with `op` values `download` and `import_dat`.
  - `DataPackInstallerTest`: `eachFileIsADownloadThenAnImport`, `aMissingAssetUrlIsAnError`.
  - `DataPackKillRestartTest.everyKillPointRecovers`: a job with two pack files under `FaultyStorage` and `FaultySqlDriver`, killed at every operation in turn, reconciled and run again, ends `DONE` with both DATs active once and no file left in `packsDir`.
- [ ] **Step 2: Run** `./gradlew -q :core:test --tests '*pack*' --tests '*RoutingSteps*' --tests '*StepSpecTest'`. Expected: compile failure.
- [ ] **Step 3: Implement** the classes.
- [ ] **Step 4: Run** `scripts/check-android.sh lint` and `./gradlew -q :core:test :core:koverVerify`. Expected: both pass.
- [ ] **Step 5: Commit** `feat(core): download and install data packs as resumable jobs`.

### Task 8: Data packs in the app

Bean: new task under `romnibus-1owa`, "Data pack jobs in the app".

**Files:**

- Modify: `app/src/main/AndroidManifest.xml`, `app/src/main/kotlin/io/github/theprismsystem/romnibus/RomnibusApp.kt`, `gradle/libs.versions.toml`, `app/build.gradle.kts`
- Create: `app/src/main/kotlin/io/github/theprismsystem/romnibus/DataPackUpdates.kt`, `app/src/debug/res/xml/network_security_config.xml`, `app/src/androidTest/kotlin/io/github/theprismsystem/romnibus/DataPackUpdatesTest.kt`

**Interfaces:**

- Consumes: `DataPackSource`, `DataPacks.pending`, `DataPackInstaller`, `PackSteps`, `RoutingSteps`, `UrlConnectionHttp` (Task 7), `DatStore` (Task 3).
- Produces: `class DataPackUpdates(private val app: RomnibusApp, private val source: DataPackSource)` with `suspend fun check(folders: Collection<String>): PackCheck` and `fun install(check: PackCheck.Available): JobId`; `sealed interface PackCheck { data object UpToDate; data class Available(val release: PackRelease, val files: List<PackFile>) }`. Plan 4's UI calls these; nothing calls them at startup yet.

The app gains `android.permission.INTERNET`. `RomnibusApp` builds `DatStore`, the packs directory (`noBackupFilesDir/packs`, a path ref), and `JobEngine(journal, RoutingSteps(FileSteps(storage), PackSteps(storage, UrlConnectionHttp(), dats)))`. `install` enqueues a job of kind `data-pack` and starts the job service as other jobs do. The debug build's network security config allows cleartext to `127.0.0.1` and `localhost` only, for the instrumented test; release builds keep Android's default.

- [ ] **Step 1: Write the failing instrumented test** `DataPackUpdatesTest.aPackInstallsOnTheDevice`: MockWebServer serves a releases list, a manifest and one xz DAT for `snes`; `check(listOf("snes"))` is `Available` with one file; after `install`, the job reaches `DONE` (polled, no sleeps) and `DatStore.active` has the DAT. Add `upToDateWhenNothingIsPending`.
- [ ] **Step 2: Run** `ANDROID_SERIAL=emulator-5610 scripts/check-android.sh instrumented` on the `romnibus-thor` emulator. Expected: compile failure.
- [ ] **Step 3: Implement** the permission, wiring, `DataPackUpdates` and the debug network config, and add MockWebServer to `androidTestImplementation`.
- [ ] **Step 4: Run** `scripts/check-android.sh all` and the instrumented step again. Expected: all pass.
- [ ] **Step 5: Commit** `feat(app): check for and install data packs`.
