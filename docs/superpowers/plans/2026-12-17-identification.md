# Identification implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tell what every ROM file is: parse its name, hash it (inside zip and 7z too, with header rules and N64 byte order), match it against DATs stored in SQLite, flag files in the wrong folder, identify arcade sets, disc track sets and CHDs.

**Architecture:** Everything lives in `core` as plain Kotlin with no Android dependency. Hashing streams through fixed buffers, so a 4 GB disc image costs no more memory than a 4 KB ROM. DATs are parsed as streams into SQLite tables with hash indexes, so a 300,000-ROM arcade DAT never sits in memory. The scanner (a later plan) calls `FileHasher` per file and `Identifier` per hashed file; this plan stops at those two entry points.

**Tech Stack:** Kotlin 2.4.21, SQLDelight 2.4.1, kotlinx.serialization 1.13.0, JUnit 4, and new: Apache Commons Compress 1.28.0 (Apache-2.0), XZ for Java 1.13 (0BSD), zstd-jni 1.6.0-2 (BSD-2-Clause).

**Spec:** `docs/superpowers/specs/2026-12-16-romnibus-design.md` (Architecture, Persistence, Platform map, Features > Library and identification).

The Library milestone is four plans, written one at a time, each after the one before it merges:

1. Identification (this plan): name parsing, hashing, archives, DATs, identification, misfiles, arcade, discs and CHD headers.
2. Platform map and data packs: the full platform map (frontend folder names, emulator formats, every ES-DE system), the data pack format, DAT packs from libretro-database and their update workflow.
3. Scanning and the library database: roots across volumes, platform discovery, skip lists, the incremental hash cache, the persistent library and same-hardware pools.
4. App shell and library view: storage access setup, display roles, controller input, both layouts, button hints, the resume prompt, saved UI state and the library table, built from `DESIGN.md`.

The RetroAchievements hash index (bean `romnibus-ndf9`) needs the RetroAchievements API client and the user's key, so it moves to the Curation milestone's Metadata epic.

Much of this plan ports rom-collection-manager's `crates/core` (Rust). Where a step says "port", the Rust file named is the reference for behaviour the tests here don't pin, and the tests in this plan, which carry the Rust tests over, are the specification. Paths below shorten `core/src/main/kotlin/io/github/theprismsystem/romnibus/core` to `K/` and `core/src/test/kotlin/io/github/theprismsystem/romnibus/core` to `T/`.

Each task has a task bean (named in the task) under the feature it builds, and blockers between them follow the Interfaces blocks, so `beans list --ready` shows which tasks can start. Mark the task bean in progress when you start, check off its work as it lands, and complete it with a summary of changes. Complete a feature bean when its last task completes. Commit bean files with the task.

## Global Constraints

- `core` never depends on Android and may only use the Java APIs Android 10 (API 29) has; Animal Sniffer checks this in `lint`.
- Every dependency is GPLv3-compatible. This plan adds Commons Compress (Apache-2.0) with its commons-io, commons-lang3 and commons-codec dependencies (Apache-2.0), XZ for Java (0BSD) and zstd-jni (BSD-2-Clause). The app uses zstd-jni's AAR, which carries arm64-v8a and x86_64 libraries, in place of the JVM jar.
- Hashes are lowercase hex strings. CRC32 is always 8 hex digits, zero-padded (`09097b2b`). Sizes and offsets are `Long`.
- Hashing reads through a fixed buffer (`Hashing.BUFFER_SIZE`, 64 KiB). Nothing reads a whole file or archive entry into memory.
- XML parsing never loads an external DTD or entity: the parser's `EntityResolver` returns an empty source for every request.
- The database schema saved as `core/src/main/sqldelight/databases/1.db` never changes. New tables come with a migration in `core/src/main/sqldelight/migrations/` that `verifyMigrations` checks. No `2.db` is saved until a release.
- No `@Suppress` for a lint, ktlint or detekt rule. Fix the code, or change the shared config with a comment giving the reason.
- Kover fails a module under 80% of lines. Codecov fails a pull request whose changed lines are under 90% covered.
- Tests first: write the failing test, watch it fail for the expected reason, then write the code.
- Tests generate their bytes. Never ROMs, BIOS files or keys. DAT excerpts (names, sizes and hashes, no ROM data) are allowed as fixtures.
- All prose (comments, docs, commit messages, PR descriptions) goes through the humanizer skill.
- One branch and one pull request per task, Conventional Commits of 72 characters or fewer, merged with a merge commit once every required check is SUCCESS or SKIPPED. No mention of AI tools and no emojis in commits or PRs.

## Review Focus

1. A Logiqx DAT whose `DOCTYPE` points at `http://www.logiqx.com/Dats/datafile.dtd`, which every No-Intro and Redump XML DAT has. Parsing must never touch the network: the app works offline, and a parser that fetches the DTD sends a request to an outside server for every DAT it reads. Test: `DatParserTest.aDoctypeIsNeverFetched` (Task 4).
2. Files over 2 GiB: PlayStation 2 and Wii images run to 4.7 GB, and Int arithmetic on sizes or offsets breaks silently past 2^31. Test: `RomHasherTest.hashesAStreamLongerThanIntMaxValue` (Task 2).
3. Archives that are truncated, corrupt or deleted between listing and hashing, as on a card that was pulled or a sync still in progress. The file gets an error and the scan goes on. Tests: `FileHasherTest.aTruncatedZipBecomesAnErrorNotAnException` and `FileHasherTest.aFileDeletedBeforeHashingBecomesAnError` (Task 3).
4. One hash in several games or several DATs (a dual-mode Game Boy cart sits in both Game Boy DATs; two revisions can share a ROM). The result is deterministic: the platform's own DAT first, then the first game in DAT order. Tests: `DatStoreTest.aHashInTwoGamesResolvesToTheFirstInDatOrder` (Task 5), `IdentifierTest.ownDatWinsOverAnotherPlatformsDat` (Task 7).
5. Old zips whose entry names are CP437 without the UTF-8 flag, which GoodTools-era sets are full of. Names read correctly instead of turning into replacement characters, on the JVM and on Android. Tests: `FileHasherTest.zipNamesWithoutTheUtf8FlagReadAsCp437` (Task 3), `ArchiveOnDeviceTest.zipNamesWithoutTheUtf8FlagReadAsCp437` (Task 3).

---

### Task 1: Name parser

Bean: `romnibus-k3d0`, under the Name parser feature (`romnibus-s3pu`). Branch: `feat/name-parser`. Port of `crates/core/src/names/` (`mod.rs`, `parse.rs`, `normalize.rs`).

**Files:**

- Create: `K/names/Region.kt`, `K/names/ParsedName.kt`, `K/names/NameParser.kt`, `K/names/Titles.kt`
- Test: `T/names/NameParserTest.kt`, `T/names/TitlesTest.kt`

**Interfaces:**

- Produces:
  - `@JvmInline value class Region(val label: String)` with companion constants `USA`, `WORLD`, `EUROPE`, `UK`, `AUSTRALIA`, `CANADA`, `JAPAN`, `KOREA`, `ASIA`, `BRAZIL`, `CHINA`, `FRANCE`, `GERMANY`, `SPAIN`, `ITALY`, `NETHERLANDS`, `SWEDEN` (labels as in the Rust `Region::label`). Any other region is `Region("<label>")`.
  - `enum class NameStyle { NO_INTRO, GOOD_TOOLS, NDS_RELEASE, BARE }`
  - `data class DumpFlags(verified, bad, overdump, pirate, hacked, trained, fixed, alternate, proto, beta, demo, sample, kiosk, unlicensed, publicDomain: Boolean = false)`
  - `data class ParsedName(title: String, regions: List<Region>, languages: List<String>, revision: List<Int>?, revisionLabel: String?, flags: DumpFlags, style: NameStyle, translation: String?, isHack: Boolean, switchTitleId: String?, switchVersion: Long?, extraTags: List<String>)`
  - `fun parseName(fileName: String): ParsedName`
  - `fun normalizeTitle(title: String): String`
  - `fun defaultLanguages(regions: List<Region>): List<String>`

- [ ] **Step 1: Write the failing tests.** Every case from the Rust `tests/names.rs`:

```kotlin
// NameParserTest
@Test fun noIntroBasic() {
    val p = parseName("Super Mario World (USA).sfc")
    assertEquals("Super Mario World", p.title); assertEquals(listOf(Region.USA), p.regions)
    assertEquals(NameStyle.NO_INTRO, p.style); assertNull(p.revision)
}
@Test fun goodToolsVerified() // "Super Mario World (U) [!].smc": title, [USA], flags.verified, GOOD_TOOLS
@Test fun goodToolsVersion() // "Super Mario World (E) (V1.1) [!].smc": [EUROPE], revisionLabel "v1.1", revision [1, 1]
@Test fun noIntroLanguagesAndRevision() {
    val p = parseName("Super Mario World 2 - Yoshi's Island (Europe) (En,Fr,De) (Rev A).sfc")
    assertEquals("Super Mario World 2 - Yoshi's Island", p.title)
    assertEquals(listOf("En", "Fr", "De"), p.languages); assertEquals(listOf(1), p.revision)
    assertEquals(listOf(2), parseName("X (Japan) (Rev B).sfc").revision)
    assertEquals(listOf(0, 1), parseName("X (Japan) (Rev 0A).sfc").revision)
    assertEquals(listOf(1), parseName("X (Japan) (Rev 1).sfc").revision)
}
@Test fun noIntroExtraTags() // "Dragon Quest Monsters - Terry no Wonderland (Japan) (Rev A) (SGB Enhanced).gbc": [JAPAN], revision [1], extraTags has "SGB Enhanced"
@Test fun goodToolsTranslation() // "BS Zelda no Densetsu Remix (J) [T+Eng1.0_bumpus].smc": [JAPAN], translation "En", title "BS Zelda no Densetsu Remix"
@Test fun badDumpFlag() // "BS Zelda no Densetsu Map 2 - Dai-4-wa (Japan) [b].sfc": flags.bad
@Test fun ndsReleaseStyle() {
    val p = parseName("Chrono Trigger [b] (US)(M2) (3055).nds")
    assertEquals("Chrono Trigger", p.title); assertEquals(listOf(Region.USA), p.regions)
    assertTrue(p.flags.bad); assertEquals(NameStyle.NDS_RELEASE, p.style)
    val q = parseName("Animal Crossing - Wild World (v01) (US) (1479).nds")
    assertEquals(listOf(1), q.revision); assertEquals(NameStyle.NDS_RELEASE, q.style)
}
@Test fun unlicensedAndProto() // "Brush Roller (Asia) (Unl).nes": [ASIA], unlicensed; "Star Wars - Return of the Jedi - Ewok Adventure (USA) (Proto).a26": proto
@Test fun bareNames() // "Super Mario World Hack.smc": BARE, isHack; "Zelda.smc": title "Zelda", BARE, regions empty
@Test fun multiRegionGoodToolsCodes() {
    assertEquals(listOf(Region.USA, Region.EUROPE), parseName("Bust-A-Move Pocket (UE).zip").regions)
    val p = parseName("NeoGeo Cup '98 (JUE) [M][!].zip")
    assertEquals(listOf(Region.JAPAN, Region.USA, Region.EUROPE), p.regions); assertTrue(p.flags.verified)
    assertTrue(parseName("Columns by Thor (PD).zip").flags.publicDomain)
}
@Test fun sixLanguages() // "Lady Sia (USA) (En,Fr,De,Es,It,Nl).gba": 6 languages
@Test fun switchNames() {
    val p = parseName("Pokémon Pokopia [0400A3A01EE4C000][v655360].nup")
    assertEquals("Pokémon Pokopia", p.title); assertEquals("0400A3A01EE4C000", p.switchTitleId)
    assertEquals(655360L, p.switchVersion)
    val s = parseName("v-dave_the_diver_v65536.nsp")
    assertEquals(65536L, s.switchVersion); assertEquals("dave the diver", s.title)
}
// TitlesTest
@Test fun normalization() {
    assertEquals("legend of zelda a link to the past", normalizeTitle("Legend of Zelda, The - A Link to the Past"))
    assertEquals(normalizeTitle("Hoshi no Kirby Super Deluxe"), normalizeTitle("Hoshi no Kirby - Super Deluxe"))
    assertEquals(normalizeTitle("Addams Family, The"), normalizeTitle("The Addams Family"))
    assertEquals("pokemon", normalizeTitle("Pokémon")); assertEquals("kirbys avalanche", normalizeTitle("Kirby's Avalanche"))
}
@Test fun plusAndAmpersandReadAsAnd() {
    val and = normalizeTitle("Super Mario All-Stars and Super Mario World")
    assertEquals(and, normalizeTitle("Super Mario All-Stars + Super Mario World"))
    assertEquals(and, normalizeTitle("Super Mario All-Stars & Super Mario World"))
    assertEquals("thrust platinum", normalizeTitle("Thrust+ Platinum")); assertEquals("inv", normalizeTitle("INV+"))
}
@Test fun defaultLanguageByRegion() {
    assertEquals(listOf("En"), defaultLanguages(listOf(Region.USA)))
    assertEquals(listOf("Ja"), defaultLanguages(listOf(Region.JAPAN)))
    assertEquals(listOf("En"), defaultLanguages(listOf(Region.EUROPE)))
    assertEquals(listOf("De"), defaultLanguages(listOf(Region.GERMANY)))
    assertEquals(listOf("En", "Ja"), defaultLanguages(listOf(Region.USA, Region.JAPAN)))
}
```

Write the one-line cases out in full, with the assertions named in their comments.

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*.names.*'`. Expected: compilation fails on the missing types.
- [ ] **Step 3: Port the parser.** `normalizeTitle` folds with `java.text.Normalizer` (NFKD) and drops combining marks, as the Rust does with `unicode-normalization`. The regexes carry over to `kotlin.text.Regex` as written.
- [ ] **Step 4: Run the tests.** Same command. Expected: all pass. Then `scripts/check-android.sh lint` passes.
- [ ] **Step 5: Commit.** `feat(core): parse No-Intro, GoodTools and NDS release names`

### Task 2: Hashes, header rules and N64 byte order

Bean: `romnibus-eevf`, under Header rules and N64 byte order (`romnibus-s6l9`). Branch: `feat/rom-hashing`. Port of `crates/core/src/scan/hash.rs` and `headers.rs`, made streaming.

**Files:**

- Create: `K/hash/Hashes.kt`, `K/hash/HeaderRule.kt`, `K/hash/N64.kt`, `K/hash/EntryHash.kt`, `K/hash/RomHasher.kt`
- Test: `T/hash/HeaderRuleTest.kt`, `T/hash/N64Test.kt`, `T/hash/RomHasherTest.kt`

**Interfaces:**

- Consumes: `Hashing.BUFFER_SIZE` (`K/storage/Hashing.kt`).
- Produces:
  - `data class Hashes(val crc32: String, val md5: String, val sha1: String)`; `class MultiHasher { fun update(bytes: ByteArray, offset: Int, length: Int); fun finish(): Hashes }`
  - `enum class HeaderRule(val bytes: Int) { COPIER_512(512), INES(16), FWNES(16), A78(128), LYNX(64); fun headerLength(prefix: ByteArray, size: Long): Int? }`. Present when: `COPIER_512` `size % 1024 == 512`; `INES` prefix starts `NES\u001a`; `FWNES` starts `FDS\u001a`; `A78` bytes 1 to 9 are `ATARI7800`; `LYNX` starts `LYNX`. Returns `bytes` only when present and `size > bytes`.
  - `enum class N64Order { Z64, V64, N64 }`; `fun detectN64Order(prefix: ByteArray): N64Order?` (`80 37 12 40` Z64, `37 80 40 12` V64, `40 12 37 80` N64).
  - `sealed interface AltKind { data class Headerless(val rule: HeaderRule) : AltKind; data object N64Normalized : AltKind }`
  - `data class AltHashes(val kind: AltKind, val size: Long, val hashes: Hashes)`
  - `data class EntryHash(val name: String, val size: Long, val crc32: String?, val md5: String? = null, val sha1: String? = null, val alt: AltHashes? = null, val cgbFlag: Int? = null)`
  - `data class HashRules(val header: HeaderRule? = null, val n64: Boolean = false, val gb: Boolean = false) { val needsBytes: Boolean }` (true when any is set)
  - `object RomHasher { const val PREFIX_BYTES = 0x200; fun hash(name: String, input: InputStream, size: Long, rules: HashRules): EntryHash }`

- [ ] **Step 1: Write the failing tests.**

```kotlin
// HeaderRuleTest: the Rust cases, with prefix = the first bytes and size = the generated length
@Test fun copierHeaderDetectedBySize() // COPIER_512: size 1536 -> 512; size 2048 -> null
@Test fun inesAndFwnesMagic()          // INES "NES\u001a" + 8192 bytes, size 8208 -> 16; no magic -> null; FWNES "FDS\u001a", size 65516 -> 16
@Test fun a78AndLynxMagic()            // A78 "ATARI7800" at offset 1, size 4224 -> 128; LYNX, size 4160 -> 64
@Test fun aFileThatIsOnlyAHeaderHasNone() // INES magic, size 16 -> null
// N64Test
@Test fun n64Orders() // the three magics map to Z64, V64, N64; four zero bytes -> null
// RomHasherTest
@Test fun hashesMatchKnownVectors() {
    val e = RomHasher.hash("abc", "abc".byteInputStream(), 3, HashRules())
    assertEquals("352441c2", e.crc32); assertEquals("900150983cd24fb0d6963f7d28e17f72", e.md5)
    assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", e.sha1); assertNull(e.alt)
}
@Test fun copierHeaderedFileGetsHeaderlessHashes() // 512 zero bytes + 1024 generated bytes, rules(header = COPIER_512):
    // alt == AltHashes(Headerless(COPIER_512), 1024, hashes of the 1024 bytes alone)
@Test fun v64FileGetsZ64Hashes()           // 37 80 40 12 01 02 03 04 with n64: alt N64Normalized, hashes of 80 37 12 40 02 01 04 03
@Test fun littleEndianN64FileGetsZ64Hashes() // 40 12 37 80 01 02 03 04 with n64: hashes of 80 37 12 40 04 03 02 01
@Test fun z64FileHasNoAlt()
@Test fun byteSwapSurvivesReadsOfOddLengths() // the V64 case through a stream that returns at most 3 bytes per read: same alt hashes
@Test fun cgbFlagReadFromTheGameBoyHeader()   // 0x200 bytes, [0x143] = 0xC0, rules(gb = true): cgbFlag 0xC0; a 0x100-byte file: null
@Test fun hashesAStreamLongerThanIntMaxValue() // a generated stream of 2_147_483_649 zero bytes: size == 2_147_483_649L, no exception
```

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*.hash.*'`. Expected: compilation fails.
- [ ] **Step 3: Implement.** `RomHasher.hash` reads up to `PREFIX_BYTES` first (looping until full or end of stream), decides the header length, N64 order and CGB flag from that prefix and `size`, then feeds every byte to the main `MultiHasher`. The alt hasher gets the bytes from the header length onwards, or for V64 and N64 the bytes swapped in 2- and 4-byte groups. A group split across two reads is carried over to the next; trailing bytes that don't fill a group pass through unchanged, as in the Rust `as_chunks_mut`. The CGB flag is `prefix[0x143]` when `rules.gb` and `size > 0x150`. `MultiHasher` uses `java.util.zip.CRC32` and `MessageDigest` MD5 and SHA-1.
- [ ] **Step 4: Run the tests.** Expected: all pass.
- [ ] **Step 5: Commit.** `feat(core): hash ROMs with header rules and N64 byte order`

### Task 3: Archives and random-access reads

Bean: `romnibus-ueot`, under Archive formats (`romnibus-o3dc`). Branch: `feat/archive-hashing`. Port of `crates/core/src/scan/mod.rs` (`scan_one`, `scan_raw`) and `archive.rs`.

**Files:**

- Modify: `gradle/libs.versions.toml` (`commons-compress` 1.28.0, `xz` 1.13, `zstd-jni` 1.6.0-2), `core/build.gradle.kts`, `app/build.gradle.kts`, `app/proguard-rules.pro`
- Modify: `K/storage/Storage.kt`, `K/storage/PathStorage.kt`, `app/src/main/kotlin/io/github/theprismsystem/romnibus/storage/SafStorage.kt`
- Modify: `core/src/testFixtures/kotlin/io/github/theprismsystem/romnibus/core/storage/StorageContract.kt`
- Create: `K/hash/HashedFile.kt`, `K/hash/FileHasher.kt`, `core/src/testFixtures/kotlin/io/github/theprismsystem/romnibus/core/hash/ArchiveFixtures.kt`
- Test: `T/hash/FileHasherTest.kt`, `app/src/androidTest/kotlin/io/github/theprismsystem/romnibus/storage/ArchiveOnDeviceTest.kt`

**Interfaces:**

- Consumes: `RomHasher`, `EntryHash`, `HashRules` (Task 2).
- Produces:
  - `Storage.openChannel(ref: Ref): SeekableByteChannel`. `PathStorage` uses `Files.newByteChannel(path, READ)`. `SafStorage` opens a `ParcelFileDescriptor` read-only and returns its `FileInputStream`'s channel, closing the descriptor when the channel closes.
  - `enum class Container { RAW, ZIP, SEVEN_ZIP }` with `fun containerOf(fileName: String): Container` (by extension, case-insensitive)
  - `enum class HashMode { FULL, CRC_ONLY, NONE }`
  - `data class HashedFile(val name: String, val container: Container, val entries: List<EntryHash>, val error: String?) { val mainEntry: EntryHash? }` (the largest entry, as the Rust `main_entry`)
  - `class FileHasher(private val storage: Storage) { fun hash(ref: Ref, name: String, rules: HashRules, mode: HashMode): HashedFile }`
  - `ArchiveFixtures` (test fixtures, shared with the app's instrumented tests): `fun zip(entries: List<Pair<String, ByteArray>>, method: Int = ZipEntry.DEFLATED, utf8Flag: Boolean = true): ByteArray` and `fun sevenZip(entries: List<Pair<String, ByteArray>>): ByteArray`. Methods other than stored and deflate are written compressed by the matching Commons Compress stream (zstd 93, bzip2 12) and added with `ZipArchiveOutputStream.addRawArchiveEntry`. `utf8Flag = false` writes names in CP437 without the language encoding flag.

Behaviour:

- `NONE`: no entries and the file isn't opened.
- `RAW`: `FULL` gives one `RomHasher` entry sized by `stat`; `CRC_ONLY` gives none, as arcade folders don't hash loose files.
- `ZIP`: opened with `ZipFile.builder().setSeekableByteChannel(...).setCharset("IBM437")`. Entries flagged UTF-8 still read as UTF-8. Directories are skipped. In `FULL` mode when `rules.needsBytes`, each entry goes through `RomHasher` on its decompressed stream. Otherwise each entry gets its size and CRC32 from the central directory, with no MD5 or SHA-1.
- `SEVEN_ZIP`: opened with `SevenZFile.builder().setSeekableByteChannel(...)`. An entry with a stored CRC takes it from the header unless `FULL` mode needs bytes; otherwise it's decompressed through `RomHasher`. In `CRC_ONLY` only size and CRC32 are kept.
- Any exception while reading (`NotFoundException`, `IOException`, a malformed archive) gives `entries = emptyList()` and `error` = the exception's message. `hash` never throws for a bad file.
- `app/build.gradle.kts`: `implementation(project(":core")) { exclude(group = "com.github.luben", module = "zstd-jni") }` and `implementation("com.github.luben:zstd-jni:1.6.0-2@aar")` (through the version catalog), with a comment saying why. The AAR brings its own R8 keep rules for the JNI classes.
- `app/proguard-rules.pro`: release builds run R8, which fails on classes Commons Compress references from optional dependencies the app leaves out (Brotli and ASM). Add a `-dontwarn` line for each package R8 lists in `app/build/outputs/mapping/release/missing_rules.txt`, and no others, under a comment naming the optional dependency.

- [ ] **Step 1: Write the failing tests.**

```kotlin
// StorageContract (runs on PathStorage on the JVM and SafStorage on the device)
@Test fun channelReadsFromAnyPosition() // write bytes 0..99, open a channel, size() == 100, position(50), read 10 -> bytes 50..59
// FileHasherTest (PathStorage in a temp directory)
@Test fun rawFileInFullModeHashesItsBytes()
@Test fun rawFileInCrcOnlyModeHasNoEntries()
@Test fun noneModeNeverOpensTheFile() // a Storage wrapper that fails openRead and openChannel: entries empty, error null
@Test fun zipEntriesTakeTheirCrcFromTheCentralDirectory() // deflated entry: crc32 and size set, md5 and sha1 null
@Test fun zipEntriesAreDecompressedWhenThePlatformNeedsBytes() // copier-headered entry, rules(header = COPIER_512): alt hashes present
@Test fun zstdZipEntryIsRead() // method 93, rules(header = COPIER_512): sha1 equals the SHA-1 of the bytes
@Test fun bzip2ZipEntryIsRead() // method 12, same check
@Test fun sevenZipEntriesUseTheirStoredCrc() // CRC_ONLY: crc32 set, sha1 null
@Test fun sevenZipIsDecompressedWhenThePlatformNeedsBytes()
@Test fun directoriesInArchivesAreSkipped()
@Test fun mainEntryIsTheLargest()
@Test fun aTruncatedZipBecomesAnErrorNotAnException() // a zip cut to half its length: entries empty, error set
@Test fun aFileDeletedBeforeHashingBecomesAnError()
@Test fun zipNamesWithoutTheUtf8FlagReadAsCp437() // entry "Pokémon (USA).gb" written with utf8Flag = false reads back as "Pokémon (USA).gb"
// ArchiveOnDeviceTest (instrumented, SafStorage on TestDocumentsProvider)
@Test fun zstdZipHashesOnTheDevice() // proves the AAR's native library loads
@Test fun sevenZipHashesOnTheDevice()
@Test fun zipNamesWithoutTheUtf8FlagReadAsCp437() // proves IBM437 exists in Android's charsets
```

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*FileHasherTest' --tests '*PathStorageTest'`. Expected: compilation fails on `openChannel`, `FileHasher` and `ArchiveFixtures`.
- [ ] **Step 3: Add the dependencies and `openChannel`, then implement `FileHasher`.** `core` takes `commons-compress`, `xz` and `zstd-jni` as `implementation`. Commons Compress declares the last two optional, so they must be named here.
- [ ] **Step 4: Run the JVM tests, the release build and the instrumented tests.** `./gradlew :core:test` passes; `scripts/check-android.sh build` passes with minification; `ANDROID_SERIAL=emulator-5610 scripts/check-android.sh instrumented` passes on `romnibus-thor`, including `SafStorageTest`'s new contract case.
- [ ] **Step 5: Commit.** `feat(core): hash files inside zip and 7z archives`

### Task 4: DAT parsing

Bean: `romnibus-l1c3`, under DAT management (`romnibus-4t3i`). Branch: `feat/dat-parsing`. Port of `crates/core/src/dat/` (`mod.rs`, `clrmamepro.rs`, `logiqx.rs`).

**Files:**

- Create: `K/dat/Dat.kt`, `K/dat/DatParser.kt`, `K/dat/ClrMameProReader.kt`, `K/dat/LogiqxReader.kt`
- Create: `core/src/test/resources/dat/snes_small.dat`, `fbneo_small.xml`, `mame2003_small.xml`, `franchise_small.dat`, copied from rom-collection-manager's `crates/core/tests/fixtures/dat/`
- Test: `T/dat/DatParserTest.kt`

**Interfaces:**

- Produces:
  - `data class DatHeader(val name: String, val version: String?)`
  - `data class DatRom(val name: String, val size: Long, val crc32: String?, val md5: String?, val sha1: String?, val merge: String? = null)`
  - `data class DatGame(val name: String, val description: String? = null, val cloneof: String? = null, val romof: String? = null, val isBios: Boolean = false, val isDevice: Boolean = false, val year: String? = null, val manufacturer: String? = null, val region: String? = null, val fields: Map<String, String> = emptyMap(), val roms: List<DatRom>)`
  - `interface DatSink { fun header(header: DatHeader); fun game(game: DatGame) }`. `header` is called once, before any `game`.
  - `object DatParser { fun parse(input: InputStream, sink: DatSink) }`. It skips a UTF-8 BOM and whitespace, then reads XML if the first character is `<` and clrmamepro text otherwise. XML goes through `SAXParserFactory` with namespace awareness off and an `EntityResolver` that returns `InputSource(StringReader(""))`. clrmamepro is read token by token from a `Reader`. Hex values are lowercased; a value that isn't hex becomes null; CRC32 is padded to 8 digits. XML games are `game` and `machine` elements; `isbios="yes"` and `runnable="no"` without `isdevice="yes"` mark a BIOS; `isdevice="yes"` marks a device. The XML header name comes from `header/name`; a MAME list without a header is named `MAME <build>` from the root element's `build` attribute; otherwise the name is empty.

- [ ] **Step 1: Write the failing tests.** The Rust `tests/dat.rs` cases, through a sink that collects:

```kotlin
@Test fun clrMameProParsesGamesRomsAndRegion() {
    val dat = parse("snes_small.dat")
    assertEquals("Nintendo - Super Nintendo Entertainment System", dat.header.name); assertNotNull(dat.header.version)
    val smw = dat.games.single { it.name == "Super Mario World (USA)" }
    assertEquals("USA", smw.region); assertEquals(1, smw.roms.size)
    assertEquals(DatRom("Super Mario World (USA).sfc", 524288, "b19ed489", "cdd3c8c37322978ca8669b34bc89c804",
        "6b47bb75d16514b6a476aa0c73a683a2a4c18765"), smw.roms[0])
}
@Test fun clrMameProKeepsArbitraryFields() // franchise_small.dat, first game: fields["franchise"] == "ActRaiser", fields["comment"] == "ActRaiser (Europe)", roms[0].crc32 == "09097b2b", size 0
@Test fun logiqxParsesCloneofRomofAndBios() // fbneo_small.xml: header name "FinalBurn Neo - Arcade Games"; ddtodj cloneof/romof "ddtod", description contains "Dungeons & Dragons", a rom with merge; neogeo isBios; aof romof "neogeo", cloneof null, year and manufacturer set
@Test fun mameXmlGameElements() // mame2003_small.xml: 4 games; ffightu cloneof "ffight"; every rom has sha1 or no crc; neogeo isBios
@Test fun mameMachineElementsAreAccepted() // games[0] "pacman" with roms[0].crc32 "c1e6ab10"; games[1] isDevice; header name "MAME 0.270", from:
    // <?xml version="1.0"?><mame build="0.270"><machine name="pacman" cloneof="puckman" romof="puckman"><description>Pac-Man (Midway)</description>
    // <year>1980</year><manufacturer>Namco</manufacturer><rom name="pacman.6e" size="4096" crc="c1e6ab10" sha1="e87e059c5be45753f7e9f33dff851f16d6751181"/>
    // </machine><machine name="z80" isdevice="yes"><description>Z80</description></machine></mame>
@Test fun aRunnableNoDeviceIsNotABios() // games[0] isDevice and not isBios; games[1] isBios, from:
    // <?xml version="1.0"?><mame><machine name="qsound_hle" isdevice="yes" runnable="no"><description>QSound</description>
    // <rom name="dl-1425.bin" size="8192" crc="d6cf5ef5"/></machine><machine name="neogeo" runnable="no"><description>Neo-Geo</description></machine></mame>
@Test fun aDoctypeIsNeverFetched() // a Logiqx DAT whose DOCTYPE system id is http://127.0.0.1:9/datafile.dtd parses without error
@Test fun clrMameProWithBomAndCrlfParses()
@Test fun aRomWithBadHexGetsNoHash() // crc "zzzz" and sha1 "not-hex" -> null
```

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*DatParserTest'`. Expected: compilation fails.
- [ ] **Step 3: Implement both readers.**
- [ ] **Step 4: Run the tests.** Expected: all pass.
- [ ] **Step 5: Commit.** `feat(core): parse clrmamepro, Logiqx and MAME DATs as streams`

### Task 5: DAT store

Bean: `romnibus-f9nd`, under DAT management (`romnibus-4t3i`). Branch: `feat/dat-store`. Port of `crates/core/src/dat/index.rs`, moved into SQLite.

**Files:**

- Create: `core/src/main/sqldelight/io/github/theprismsystem/romnibus/core/db/Dats.sq`, `core/src/main/sqldelight/migrations/1.sqm`, `K/dat/DatStore.kt`
- Modify: `K/db/Database.kt` (the `dat` table's `source` adapter)
- Test: `T/dat/DatStoreTest.kt`, `T/db/MigrationTest.kt`

**Interfaces:**

- Consumes: `DatParser`, `DatSink`, `DatGame`, `DatRom` (Task 4); `parseName`, `normalizeTitle` (Task 1); `openDatabase` (`K/db/Database.kt`).
- Produces:
  - Tables. `dat(id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE, version TEXT, source TEXT NOT NULL, imported_at INTEGER NOT NULL)`. `dat_game(id INTEGER PRIMARY KEY, dat_id INTEGER NOT NULL, name TEXT NOT NULL, title_key TEXT NOT NULL, description TEXT, cloneof TEXT, romof TEXT, is_bios INTEGER NOT NULL, is_device INTEGER NOT NULL, year TEXT, manufacturer TEXT, region TEXT)` with indexes on `(dat_id, name COLLATE NOCASE)` and `(dat_id, title_key)`. `dat_rom(id INTEGER PRIMARY KEY, game_id INTEGER NOT NULL, name TEXT NOT NULL, size INTEGER NOT NULL, crc32 TEXT, md5 TEXT, sha1 TEXT, merge TEXT)` with indexes on `sha1`, `md5`, `(crc32, size)` and `game_id`. Deletes are explicit, children first; nothing relies on foreign key cascades.
  - `enum class DatSource { DATA_PACK, IMPORTED }`
  - `data class DatInfo(val name: String, val version: String?, val source: DatSource, val importedAtMillis: Long, val games: Long)`
  - `data class RomQuery(val sha1: String? = null, val md5: String? = null, val crc32: String? = null, val size: Long? = null)`
  - `data class RomHit(val datName: String, val gameId: Long, val gameName: String, val romName: String)`
  - `class DatStore(private val db: RomnibusDatabase, private val clock: Clock)`:
    - `fun import(input: InputStream, source: DatSource): DatInfo`: one transaction. A DAT with an empty name throws `IllegalArgumentException` and stores nothing. On `header` it deletes any DAT with that name and inserts the new one, then inserts every game (with `title_key = normalizeTitle(parseName(name).title)`) and its ROMs. A failure rolls back, so the previous version stays.
    - `fun dats(): List<DatInfo>`
    - `fun remove(name: String): Boolean`
    - `fun findRoms(query: RomQuery): List<RomHit>`: hits DAT by DAT, each DAT giving the hits of the best hash that matched in it: SHA-1 when given; else MD5; else CRC32 and size together (a CRC without a size never matches). Hits come in DAT order: `dat.id`, then `dat_game.id`, then `dat_rom.id`.
    - `fun gameByTitle(datName: String, titleKey: String): String?`: the first game in DAT order.

- [ ] **Step 1: Write the failing tests.**

```kotlin
@Test fun importStoresGamesAndRoms() // snes_small.dat: dats() lists it with its version and game count
@Test fun findRomsMatchesRawThenRequiresSizeForCrc() // RomQuery(crc32 = "b19ed489", size = 524288) hits "Super Mario World (USA)"; size 1 misses; RomQuery(crc32 = "b19ed489") misses
@Test fun findRomsPrefersSha1() // RomQuery(sha1 = "6b47bb75d16514b6a476aa0c73a683a2a4c18765", crc32 = "00000000", size = 1) hits Super Mario World (USA)
@Test fun reimportReplacesThePreviousVersion() // import twice with different versions: one DAT, the second version
@Test fun aFailedImportKeepsThePreviousVersion() // a stream that throws halfway through the second import: the first version and its games remain
@Test fun removeDeletesGamesAndRoms()
@Test fun aDatWithoutANameIsRefused() // <mame> with no header and no build: IllegalArgumentException, dats() empty
@Test fun gameByTitleUsesTheNormalizedTitle() // gameByTitle(snes, normalizeTitle(parseName("Super Mario World (U) [!].smc").title)) == "Super Mario World (USA)"
@Test fun aHashInTwoGamesResolvesToTheFirstInDatOrder() // two games share a ROM: findRoms(...).first().gameName is the one listed first
// MigrationTest
@Test fun aVersionOneDatabaseGainsTheDatTables() // copy src/main/sqldelight/databases/1.db to a temp file, open it with a plain JdbcSqliteDriver (no schema, so nothing is created), RomnibusDatabase.Schema.migrate(driver, 1, Schema.version), then import snes_small.dat
```

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*DatStoreTest' --tests '*MigrationTest'`. Expected: compilation fails.
- [ ] **Step 3: Write `Dats.sq` and `1.sqm`, then `DatStore`.** `1.sqm` holds the same `CREATE TABLE` and `CREATE INDEX` statements as `Dats.sq`. `SavedSchemaTest` stays as it is.
- [ ] **Step 4: Run the tests, then the whole core check.** `./gradlew :core:check` passes, including `verifySqlDelightMigration`.
- [ ] **Step 5: Commit.** `feat(core): store DATs in SQLite with hash indexes`

### Task 6: Platform map in core

Bean: `romnibus-ja9k`, under Platform map (`romnibus-d4oa`), which stays open for the platform map plan. Branch: `feat/platform-map`. Port of `crates/core/src/platform/mapping.rs` and rom-collection-manager's `data/platforms.json`.

**Files:**

- Create: `core/src/main/resources/platforms.json`, `K/platform/PlatformMap.kt`, `K/platform/Platforms.kt`
- Modify: `K/hash/HeaderRule.kt` (`@Serializable`, JSON names `copier_512`, `ines`, `fwnes`, `a78`, `lynx`)
- Test: `T/platform/PlatformsTest.kt`

**Interfaces:**

- Consumes: `HeaderRule`, `HashRules` (Task 2).
- Produces:
  - `enum class PlatformKind { CARTRIDGE, DISC, ARCADE, SWITCH, OTHER }`, JSON `cartridge`, `disc`, `arcade`, `switch`, `other`
  - `enum class ArcadeDatId { FBNEO_ARCADE, MAME_CURRENT, MAME_2003_PLUS, MAME_2010, MAME_2016 }`, JSON `fbneo_arcade`, `mame_current`, `mame_2003_plus`, `mame_2010`, `mame_2016`
  - `@Serializable data class PlatformMap(folder: String, kind: PlatformKind, dat: String? = null, retool: String? = null, igdbPlatform: Int? = null, raConsole: Int? = null, ssSystem: Int? = null, launchbox: String? = null, headerRule: HeaderRule? = null, n64: Boolean = false, gb: Boolean = false, arcadeDats: List<ArcadeDatId> = emptyList(), exclusiveExts: List<String> = emptyList(), pool: String? = null)`, with snake_case JSON names. `val hashRules: HashRules` and `fun samePool(other: PlatformMap): Boolean` (same folder, or both in the same non-null pool).
  - `object Platforms { val all: Map<String, PlatformMap>; fun forDat(datName: String): String? }`. `forDat` returns the folder a DAT's files belong in: among platforms whose `dat` is that name, the one whose folder equals its pool, else the first folder alphabetically; null when no platform uses the DAT. The JSON is read with `ignoreUnknownKeys = false`, so a typo fails the load.
- `platforms.json`: the 42 desktop platforms with `nointro` renamed `dat` and enum values in snake case, and `_sources` kept with a `dat` entry for the Redump names. `segacd`, `megacd` and `megacdjp` become `disc` with `dat` `Sega - Mega-CD - Sega CD`; `psp` becomes `disc` with `Sony - PlayStation Portable`. New `disc` platforms, named as ES-DE names their folders: `psx` (`Sony - PlayStation`), `ps2` (`Sony - PlayStation 2`), `saturn` (`Sega - Saturn`), `dreamcast` (`Sega - Dreamcast`), `gc` (`Nintendo - GameCube`), `wii` (`Nintendo - Wii`), `pcenginecd` (`NEC - PC Engine CD - TurboGrafx-CD`), `neogeocd` (`SNK - Neo Geo CD`), `3do` (`The 3DO Company - 3DO`). These DAT names are the libretro-database `metadat/redump/` file names without `.dat`, which match each DAT's header name. Their provider ids stay empty until the platform map plan.

- [ ] **Step 1: Write the failing tests.**

```kotlin
@Test fun everyDesktopPlatformIsPresent() // the 42 desktop folders, from snes to switch2
@Test fun snesUsesTheCopierHeaderRule() // all["snes"]!!.hashRules == HashRules(header = HeaderRule.COPIER_512)
@Test fun n64AndGameBoyRules() // n64 -> HashRules(n64 = true); gb and gbc -> HashRules(gb = true)
@Test fun poolMembersShareAPool() // sfc and snesna samePool snes; gb and gbc don't
@Test fun forDatPrefersThePoolHome() // forDat("Nintendo - Super Nintendo Entertainment System") == "snes"; forDat("Nope") == null
@Test fun discPlatformsUseRedumpDats() // psx: DISC, "Sony - PlayStation"; segacd: DISC, "Sega - Mega-CD - Sega CD"
@Test fun foldersAreUnique()
```

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*PlatformsTest'`.
- [ ] **Step 3: Write the JSON and the loader.**
- [ ] **Step 4: Run the tests.** Expected: all pass.
- [ ] **Step 5: Commit.** `feat(core): add the platform map`

### Task 7: Identification and misfiles

Bean: `romnibus-i98c`, under Hash-first DAT identification (`romnibus-uhge`). It also completes Misfile detection (`romnibus-44s3`). Branch: `feat/identification`. Port of `crates/core/src/identify/mod.rs` and `misfile.rs`.

**Files:**

- Create: `K/identify/Identity.kt`, `K/identify/Identifier.kt`, `K/identify/Misfiles.kt`
- Test: `T/identify/IdentifierTest.kt`, `T/identify/MisfilesTest.kt`

**Interfaces:**

- Consumes: `HashedFile`, `Container`, `EntryHash`, `AltKind` (Tasks 2 and 3); `DatStore`, `RomQuery`, `RomHit` (Task 5); `Platforms`, `PlatformMap`, `PlatformKind` (Task 6); `parseName`, `normalizeTitle` (Task 1).
- Produces:
  - `enum class MatchKind { HASH, NAME, UNKNOWN, ARCADE, UNHASHED }`
  - `enum class MisfileReason { OTHER_PLATFORM_DAT, EXCLUSIVE_EXTENSION, GBC_ONLY, CROSS_FOLDER_DUPLICATE, ARCADE_OVERLAP }`; `data class Misfile(val targetFolder: String, val reason: MisfileReason)`
  - `data class Identity(val kind: MatchKind = MatchKind.UNKNOWN, val datGame: String? = null, val datRom: String? = null, val exactContent: Boolean = false, val altKind: AltKind? = null, val misfile: Misfile? = null)`
  - `class Identifier(private val dats: DatStore) { fun identify(file: HashedFile, platform: PlatformMap): Identity }`
  - `fun crossFolderGbDuplicates(gb: List<Triple<Long, HashedFile, Identity>>, gbc: List<Triple<Long, HashedFile, Identity>>): List<Pair<Long, Misfile>>`: a `gb` file whose main entry has CGB flag `0x80` and whose game key matches any `gbc` file's goes to `gbc` (`CROSS_FOLDER_DUPLICATE`). The game key is `normalizeTitle(parseName(identity.datGame ?: file.name).title)`, so regions don't count.
  - `fun arcadeOverlaps(setsByFolder: Map<String, List<Pair<Long, String>>>): List<Pair<Long, Misfile>>`: a set name (case-insensitive) found in two folders flags each file with the other folder, the first alphabetically (`ARCADE_OVERLAP`).

Rules, in order, as the Rust `identify_file`:

1. A `SWITCH` platform gives `UNHASHED`.
2. The main entry's hashes go to `findRoms`, then its alt hashes with the alt size. A hit in `platform.dat` wins. Otherwise the first hit in a foreign DAT counts: a DAT that `Platforms.forDat` maps to a folder outside the platform's pool. DATs that map to no folder are skipped. A hit gives `HASH`, with `exactContent` false when it came through the alt hashes.
3. With no hit on a platform that isn't `ARCADE`, the file name's title key, then (for archives) the main entry's name, is looked up with `gameByTitle` in the platform's DAT, which gives `NAME`. A file with no entries and no error is `UNHASHED`; anything else is `UNKNOWN`.
4. Misfile detection, as `misfile::detect`: a CGB-only cart (`0xC0`) in `gb` goes to `gbc` (`GBC_ONLY`). A foreign hit goes to its folder (`OTHER_PLATFORM_DAT`), except a `gbc` hit for a file in `gb`, and a dual-mode cart (`0x80`) in `gbc` that hit the `gb` DAT. Otherwise the first extension (the file's, or for an archive each entry's in order) that only platforms outside the pool own (`exclusiveExts`) goes to its owner: the pool home first, then the first alphabetically (`EXCLUSIVE_EXTENSION`).

- [ ] **Step 1: Write the failing tests.** The Rust `tests/identify.rs` cases. Each test imports only the DATs it names into an in-memory `DatStore` and takes its platform from `Platforms.all`. `entry(name, size, crc)` builds an `EntryHash` with only size and CRC32; `file(name, entries)` builds a `HashedFile` with `containerOf(name)` and no error.

```text
SNES: clrmamepro ( name "Nintendo - Super Nintendo Entertainment System" )
  game ( name "Super Mario World (USA)" region "USA" rom ( name "Super Mario World (USA).sfc" size 1024 crc 11111111 ) )
  game ( name "Super Mario World (Europe)" region "Europe" rom ( name "Super Mario World (Europe).sfc" size 1024 crc 22222222 ) )
NGPC: clrmamepro ( name "SNK - Neo Geo Pocket Color" )
  game ( name "Sonic the Hedgehog - Pocket Adventure (World)" rom ( name "Sonic the Hedgehog - Pocket Adventure (World).ngc" size 2048 crc 33333333 ) )
GBC: clrmamepro ( name "Nintendo - Game Boy Color" )
  game ( name "Pokemon - Crystal Version (USA, Europe)" rom ( name "Pokemon - Crystal Version (USA, Europe).gbc" size 4096 crc 44444444 ) )
  game ( name "Pokemon - Gold Version (USA, Europe)" rom ( name "Pokemon - Gold Version (USA, Europe).gbc" size 4096 crc 55555555 ) )
GB: clrmamepro ( name "Nintendo - Game Boy" )
  game ( name "Tetris (World)" rom ( name "Tetris (World).gb" size 4096 crc 66666666 ) )
```

```kotlin
// IdentifierTest (platform; DATs; file -> expected)
@Test fun hashMatchSetsCanonicalNames() // snes; SNES; "smw.sfc" [entry("smw.sfc", 1024, "11111111")]
    // -> HASH, datGame "Super Mario World (USA)", datRom "Super Mario World (USA).sfc", exactContent, altKind null, misfile null
@Test fun headeredMatchIsNotExactContent() // snes; SNES; "Super Mario World (U) [!].smc", size 1536, crc "deadbeef",
    // alt AltHashes(Headerless(COPIER_512), 1024, crc "11111111") -> HASH, exactContent false, altKind Headerless(COPIER_512)
@Test fun nameFallbackForAGoodToolsName() // snes; SNES; "Super Mario World (U) [T+Fre].smc", crc "0bad0bad"
    // -> NAME, datGame starts with "Super Mario World (", exactContent false
@Test fun nameFallbackUsesTheInnerZipName() // snes; SNES; "smw.zip" [entry("Super Mario World (E).smc", 1024, "0bad0bad")] -> NAME
@Test fun bareUnmatchedIsUnknown() // snes; SNES; "My Homebrew.sfc" [entry("x", 1024, "0bad0bad")] -> UNKNOWN, datGame null, misfile null
@Test fun ngcInNeogeoIsMisfiledToNgpc() // neogeo; none; "sonicpa.zip" [entry("sonic.ngc", 2048, "0bad0bad")] -> Misfile("ngpc", EXCLUSIVE_EXTENSION)
@Test fun rawGbcExtensionInGbIsMisfiled() // gb; GB; "Homebrew.gbc", no CGB flag -> Misfile("gbc", EXCLUSIVE_EXTENSION)
@Test fun poolExtensionIsNotMisfiled() // pcengine; none; "Bonk.pce" -> misfile null
@Test fun hashInAnotherPlatformsDatIsMisfiled() // snes; SNES, NGPC; "sonic.bin" [entry("sonic.bin", 2048, "33333333")]
    // -> HASH, datGame "Sonic the Hedgehog - Pocket Adventure (World)", Misfile("ngpc", OTHER_PLATFORM_DAT)
@Test fun gbcOnlyCartInGbIsMisfiled() // gb; GB, GBC; "crystal.gb" (4096, "44444444", CGB 0xC0) and "hack.gb" (4096, "0bad0bad", CGB 0xC0)
    // -> both Misfile("gbc", GBC_ONLY)
@Test fun dualModeCartInGbIsNotMisfiled() // gb; GB, GBC; "gold.gb" (4096, "55555555", CGB 0x80)
    // -> HASH, datGame "Pokemon - Gold Version (USA, Europe)", misfile null
@Test fun dualModeCartFromTheGbDatStaysInGbc() // gbc; GBC and a GB DAT that also holds
    // game "Pokemon - Yellow Version (USA, Europe)" rom ( name "y.gb" size 4096 crc 77777777 ):
    // "Pokemon Yellow.gbc" [y.gbc, 4096, "77777777", CGB 0x80] -> datGame "Pokemon - Yellow Version (USA, Europe)", misfile null;
    // "Tetris.gb" [t.gb, 4096, "66666666", CGB 0x00] -> Misfile("gb", OTHER_PLATFORM_DAT)
@Test fun switchIsUnhashed() // switch; none; "Some Game [0100ABCD12340000][v0].nsp", no entries -> UNHASHED, misfile null
@Test fun otherKindWithoutHashesIsUnhashed() // psp; none; "Game (USA).iso", no entries -> UNHASHED
@Test fun ownDatWinsOverAnotherPlatformsDat() // snes; SNES and an NGPC DAT that also lists size 1024 crc 11111111;
    // "smw.sfc" [entry("smw.sfc", 1024, "11111111")] -> HASH, datGame "Super Mario World (USA)", misfile null
// MisfilesTest
@Test fun dualModeAlsoInGbcIsACrossFolderDuplicate() // gb: (1, "gold.gb" CGB 0x80, datGame "Pokemon - Gold Version (USA, Europe)"),
    // (2, "Tetris (World).gb" CGB 0x00, datGame "Tetris (World)"); gbc: (3, CGB 0x80, datGame "Pokemon - Gold Version (Germany)"),
    // (4, "Tetris (World).gb" CGB 0x00, datGame "Tetris (World)") -> [(1, Misfile("gbc", CROSS_FOLDER_DUPLICATE))]
@Test fun arcadeOverlapIsFlaggedInBothFolders() // {"mame": [(1, "ffight"), (2, "aof")], "cps1": [(3, "FFIGHT")]}
    // -> sorted by id: [(1, Misfile("cps1", ARCADE_OVERLAP)), (3, Misfile("mame", ARCADE_OVERLAP))]
```

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*.identify.*'`.
- [ ] **Step 3: Port `identify_file` and the misfile functions.**
- [ ] **Step 4: Run the tests.** Expected: all pass.
- [ ] **Step 5: Commit.** `feat(core): identify files against DATs and flag misfiles`

### Task 8: Arcade identity

Bean: `romnibus-4nsn`, under Arcade identity by inner CRCs (`romnibus-o0xj`). Branch: `feat/arcade-identity`. Port of `crates/core/src/identify/arcade.rs`, with its index moved into `DatStore` queries.

**Files:**

- Create: `K/identify/ArcadeMatcher.kt`
- Modify: `Dats.sq` and `K/dat/DatStore.kt` (set lookups), `K/identify/Identity.kt` (adds `val arcade: ArcadeMatch? = null`), `K/identify/Identifier.kt`
- Test: `T/identify/ArcadeMatcherTest.kt`

**Interfaces:**

- Consumes: `DatStore` (Task 5), `Identifier`, `Identity` (Task 7), `ArcadeDatId` (Task 6), `EntryHash`, `HashedFile` (Tasks 2 and 3).
- Produces:
  - `DatStore` additions: `data class DatGameRow(val id: Long, val name: String, val description: String?, val cloneof: String?, val romof: String?, val isBios: Boolean, val year: String?, val manufacturer: String?)`; `fun gameByName(datName: String, name: String): DatGameRow?` (case-insensitive); `fun gamesWithRom(datName: String, crc32: String, size: Long): List<Long>` (DAT order); `fun roms(gameId: Long): List<DatRom>`; `fun game(gameId: Long): DatGameRow`
  - `sealed interface SetStatus { data object Complete; data object SplitNeedsParent; data class Incomplete(val missing: Int); data object Unknown }`
  - `data class ArcadeMatch(val set: String, val parent: String?, val romof: String?, val isBios: Boolean, val description: String, val year: String?, val manufacturer: String?, val status: SetStatus, val misnamed: Boolean)`
  - `class ArcadeMatcher(private val dats: DatStore, val datName: String) { fun match(entries: List<EntryHash>, fileStem: String): ArcadeMatch?; fun dependencies(set: String): List<String>; fun isBios(set: String): Boolean }`
  - `fun chooseArcadeDat(files: List<HashedFile>, candidates: List<Pair<ArcadeDatId, ArcadeMatcher>>): ArcadeDatId?`
  - `Identifier.identify(file: HashedFile, platform: PlatformMap, arcade: ArcadeMatcher? = null): Identity`: on an `ARCADE` platform with a matcher, a match gives `ARCADE` with `arcade` set and `datGame` = the set name.

- [ ] **Step 1: Write the failing tests.** The Rust `tests/arcade.rs` cases, with `fbneo_small.xml` (and the inline DATs) imported into a `DatStore`, and entries built from a set's ROMs (all of them, or only those without `merge`):

```kotlin
@Test fun exactNameCompleteSet() // ffight, all roms, stem "ffight": set ffight, Complete, not misnamed, parent null, description "Final Fight (World, set 1)", year "1989", manufacturer "Capcom"
@Test fun descriptiveNameMatchedByCrc() // aof own roms, stem "artoffighting1": set aof, misnamed, Complete, romof "neogeo"
@Test fun nameCaseIsIgnored() // ffight, stem "FFIGHT": not misnamed
@Test fun splitCloneNeedsParent() // ddtodj own roms: parent "ddtod", SplitNeedsParent
@Test fun nonMergedCloneIsComplete() // ddtodu, all roms: Complete
@Test fun parentZipIsNotMistakenForAClone() // ddtod, all roms: set ddtod, Complete
@Test fun incompleteReportsMissing() // ffight without its last two roms: Incomplete(2)
@Test fun biosDetected() // neogeo: isBios, Complete
@Test fun unhashedZipMatchesBySetNameOnly() // no entries, stem "ffight": Unknown; stem "notaset": null
@Test fun dependenciesIncludeParentAndBios() // inline DAT: aofx -> [aof, neogeo]; aof -> [neogeo]; neogeo -> []
@Test fun chooseDatByCoverage() // fbneo wins over the inline two-game DAT; no candidates -> null
@Test fun identifierReportsArcadeMatches() // Identifier on the fbneo platform with a matcher: ARCADE, arcade.set == "ffight"
```

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*ArcadeMatcherTest'`.
- [ ] **Step 3: Port `match_arcade`, `coverage`, `dependencies` and `choose_arcade_dat` onto the store queries.** BIOS ROMs don't count toward coverage, as in the Rust `bios_keys`.
- [ ] **Step 4: Run the tests.** Expected: all pass.
- [ ] **Step 5: Commit.** `feat(core): identify arcade sets by their inner CRCs`

### Task 9: Disc identification

Bean: `romnibus-883c`, under Disc identification against Redump (`romnibus-qgvh`). Branch: `feat/disc-identification`. New in Romnibus; no Rust to port.

**Files:**

- Create: `K/disc/DiscSheets.kt`, `K/disc/DiscIdentifier.kt`
- Test: `T/disc/DiscSheetsTest.kt`, `T/disc/DiscIdentifierTest.kt`

**Interfaces:**

- Consumes: `DatStore` with `findRoms`, `roms`, `game` (Tasks 5 and 8), `EntryHash` (Task 2).
- Produces:
  - `object DiscSheets { fun cueFiles(text: String): List<String>; fun gdiFiles(text: String): List<String> }`. A cue's files are its `FILE` lines (keyword case-insensitive, name quoted or not, any type such as `BINARY` or `WAVE`), in order. A GDI's are the fifth field of each track line after the count line, quoted or not.
  - `data class DiscMatch(val game: String, val complete: Boolean, val unmatchedTracks: List<String>)`
  - `class DiscIdentifier(private val dats: DatStore) { fun identify(tracks: List<EntryHash>, datName: String): DiscMatch? }`. Each track is looked up in `datName` by SHA-1, or by CRC32 and size. The game that holds the most tracks wins, ties going to DAT order, and null when no track matches. `unmatchedTracks` names the tracks that game doesn't hold. `complete` is true when nothing is unmatched and every ROM of the game that isn't a `.cue` or `.gdi` sheet matched a track.

- [ ] **Step 1: Write the failing tests.**

```kotlin
// DiscSheetsTest
@Test fun cueFilesListsEveryFileInOrder() // quoted names with spaces, an unquoted name, a WAVE file, CRLF endings, a lowercase "file"
@Test fun gdiFilesListsTracks() // "3\n1 0 4 2352 track01.bin 0\n2 600 0 2352 \"track 02.raw\" 0\n3 45000 4 2352 track03.bin 0"
// DiscIdentifierTest: generated track bytes; a Redump-style DAT with "Game (USA)" holding Track 01..03.bin and Game (USA).cue
@Test fun threeTracksMatchTheirGame() // complete, nothing unmatched
@Test fun aMissingTrackIsIncomplete()
@Test fun aTrackFromAnotherGameIsReported() // unmatchedTracks names it, complete false
@Test fun aSharedAudioTrackDoesNotDecideTheGame() // two games share an identical Track 02: the game holding Track 01 wins
@Test fun noMatchingTrackGivesNull()
```

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*.disc.*'`.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run the tests.** Expected: all pass.
- [ ] **Step 5: Commit.** `feat(core): identify CUE and GDI track sets against Redump`

### Task 10: CHD headers

Bean: `romnibus-8zdp`, under CHD header identification (`romnibus-h134`). Branch: `feat/chd-header`. New in Romnibus.

**Files:**

- Create: `K/disc/ChdHeader.kt`
- Modify: `K/hash/FileHasher.kt` (`Container.CHD`), `K/identify/Identifier.kt`
- Test: `T/disc/ChdHeaderTest.kt`, plus cases in `T/hash/FileHasherTest.kt` and `T/identify/IdentifierTest.kt`

**Interfaces:**

- Consumes: `FileHasher`, `Container`, `HashedFile` (Task 3), `Identifier` (Task 7).
- Produces:
  - `data class ChdHeader(val version: Int, val logicalBytes: Long, val rawSha1: String, val sha1: String?, val parentSha1: String?)`; `object ChdHeaders { fun read(input: InputStream): ChdHeader? }`, null when the tag isn't `MComprHD` or the header is short. All fields are big-endian. Offsets, from MAME's `chd.cpp`:
    - v3 (120 bytes): logical bytes at 28 (8 bytes), SHA-1 at 80 (raw data), parent SHA-1 at 100. `rawSha1` is the SHA-1 at 80 and `sha1` is null.
    - v4 (108 bytes): logical bytes at 28, SHA-1 at 48 (data and metadata), parent SHA-1 at 68, raw SHA-1 at 88.
    - v5 (124 bytes): logical bytes at 32, raw SHA-1 at 64, SHA-1 at 84, parent SHA-1 at 104.
    - The version is the 4 bytes at 12. A parent SHA-1 of all zeros is null.
  - `Container.CHD` for `.chd`. `FileHasher` reads only the header: one entry with `size = logicalBytes`, `sha1 = rawSha1` and no CRC32 or MD5. A file that isn't a CHD gets an error.
  - `Identifier`: a hit for a `CHD` file has `exactContent = false`, because the DAT describes the image the CHD was made from, not the CHD.
  - Only DVD and hard disk CHDs (`chdman createdvd`, `createhd`) match this way. A CD CHD (`createcd`) stores 2448-byte frames with subcode and padding, so its raw SHA-1 matches no Redump track and it falls back to its name; `romnibus-tn00` tracks identifying CD CHDs by hash.

- [ ] **Step 1: Write the failing tests.**

```kotlin
// ChdHeaderTest: headers built in the test with ByteBuffer (big-endian)
@Test fun readsAVersion5Header()
@Test fun readsAVersion4Header()
@Test fun version3UsesItsSha1AsTheRawSha1()
@Test fun aZeroParentIsNull()
@Test fun aFileWithoutTheTagIsNotAChd()
@Test fun aShortHeaderIsNotAChd()
// FileHasherTest
@Test fun chdReportsItsRawSha1AndLogicalSize()
// IdentifierTest
@Test fun aDvdChdMatchesItsImageByRawSha1() // one-ROM game whose SHA-1 is the CHD's raw SHA-1: HASH, exactContent false
```

- [ ] **Step 2: Run them and watch them fail.** `./gradlew :core:test --tests '*ChdHeaderTest' --tests '*FileHasherTest' --tests '*IdentifierTest'`.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run the tests, then all checks.** `scripts/check-android.sh all` and `scripts/check-shell.sh all` pass.
- [ ] **Step 5: Commit.** `feat(core): identify CHD files by the SHA-1 in their header`
