package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.platform.Platforms
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GrouperTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val curation by lazy { TestCuration(tmp.root.toPath()) }
    private val releases by lazy { Releases(curation.data) { _, _ -> null } }
    private var catalog: Map<String, Set<Int>> = emptyMap()
    private val grouper = Grouper { _, setName -> catalog[setName] }

    @After
    fun close() = curation.close()

    private fun clones() =
        curation.install(DataPacks.CLONE_LIST, "Nintendo - Super Nintendo Entertainment System", CLONES)

    private fun of(candidate: Candidate) = releases.of(candidate, Platforms.all.getValue(candidate.platform)) { 0 }

    /** A release of [file], matched to the DAT game [dat] when there is one, whose content has the CRC [crc]. */
    private fun release(
        file: String,
        dat: String? = null,
        crc: Int? = null,
        kind: MatchKind = if (dat == null) MatchKind.UNKNOWN else MatchKind.HASH,
        platform: String = "snes",
    ) = of(
        candidate(file, dat, platform = platform, kind = kind).copy(
            content =
                crc?.let {
                    ContentKey("%08x".format(it), 512)
                },
        ),
    )

    private fun disc(
        n: Int,
        name: String = "Final Fantasy VII (USA)",
    ) = release("$name (Disc $n).chd", "$name (Disc $n)", 100 + n, platform = "psx")

    private fun group(releases: List<Release>) = grouper.group(releases) { Platforms.all.getValue(it) }

    private fun group(vararg releases: Release) = group(releases.toList())

    private fun List<GameGroup>.of(release: Release) =
        single { g ->
            release in g.sets.flatMap { it.releases } ||
                release in g.variants ||
                g.updates.any { it.first == release } ||
                release in g.companions
        }

    @Test
    fun superMarioWorldVariantsFormOneGroup() {
        clones()
        val usa = release("Super Mario World (USA).sfc", "Super Mario World (USA)", 1)
        val goodTools = release("Super Mario World (U) [!].smc", "Super Mario World (USA)", 1)
        val group =
            group(
                usa,
                release("Super Mario World (Europe).sfc", "Super Mario World (Europe)", 2),
                release("Super Mario World (Europe) (Rev 1).sfc", "Super Mario World (Europe) (Rev 1)", 3),
                goodTools,
                release(
                    "Super Mario World - Super Mario Bros. 4 (Japan).sfc",
                    "Super Mario World - Super Mario Bros. 4 (Japan)",
                    5,
                ),
            ).single()
        assertEquals("Super Mario World", group.title)
        assertEquals("title:super mario world", group.key)
        assertEquals(Confidence.HASH, group.confidence)
        assertEquals(4, group.sets.size)
        assertEquals(listOf(goodTools, usa), group.sets.single { it.key == "super mario world (usa)" }.releases)
        assertTrue(group.sets.all { it.complete })
    }

    @Test
    fun kirbySuperStarGroupsAcrossNames() {
        clones()
        val group =
            group(
                release("Kirby Super Star (USA).sfc", "Kirby Super Star (USA)", 1),
                release("Hoshi no Kirby - Super Deluxe (Japan).sfc", "Hoshi no Kirby - Super Deluxe (Japan)", 2),
                release("Kirby's Fun Pak (Europe).sfc", "Kirby's Fun Pak (Europe)", 3),
            ).single()
        assertEquals("Kirby Super Star", group.title)
        assertEquals(3, group.sets.size)
    }

    @Test
    fun withoutACloneListTitlesStayApart() {
        val groups =
            group(
                release("Kirby Super Star (USA).sfc", "Kirby Super Star (USA)", 1),
                release("Kirby's Fun Pak (Europe).sfc", "Kirby's Fun Pak (Europe)", 3),
            )
        assertEquals(listOf("title:kirby super star", "title:kirbys fun pak"), groups.map { it.key })
    }

    @Test
    fun identicalBytesGroupEvenIfNamesDiffer() {
        clones()
        val zelda = "Legend of Zelda, The - A Link to the Past (USA)"
        val group = group(release("Zelda.smc", crc = 9), release("$zelda.sfc", zelda, 9)).single()
        assertEquals(Confidence.HASH, group.confidence)
        assertEquals("Legend of Zelda, The - A Link to the Past", group.title)
        assertEquals(2, group.sets.size)
    }

    @Test
    fun aNameMatchGivesNameConfidence() {
        clones()
        val usa = release("Super Mario World (USA).sfc", "Super Mario World (USA)", 1)
        val badDump = release("Super Mario World (U) [b1].smc", "Super Mario World (USA)", 6, MatchKind.NAME)
        val group = group(usa, badDump).single()
        assertEquals(Confidence.NAME, group.confidence)
        assertEquals(listOf(badDump, usa), group.sets.single().releases)
    }

    @Test
    fun compilationsStayApart() {
        clones()
        val compilation = "Super Mario All-Stars + Super Mario World (USA)"
        val groups =
            group(
                release("Super Mario World (USA).sfc", "Super Mario World (USA)", 1),
                release("$compilation.sfc", compilation, 2),
            )
        assertEquals(2, groups.size)
    }

    @Test
    fun bsTitlesStayApart() {
        clones()
        val bs = release("BS Zelda no Densetsu (Japan).bs", "BS Zelda no Densetsu (Japan)", 1)
        val japan = "Zelda no Densetsu - Kamigami no Triforce (Japan)"
        val usa = "Legend of Zelda, The - A Link to the Past (USA)"
        val groups = group(bs, release("$japan.sfc", japan, 2), release("$usa.sfc", usa, 3))
        assertEquals(2, groups.size)
        assertEquals(1, groups.of(bs).sets.size)
    }

    @Test
    fun arcadeGroupsByParent() {
        val ddtod = of(arcadeCandidate(arcadeMatch("Dungeons & Dragons: Tower of Doom (Euro 940412)", set = "ddtod")))
        val ddtodu =
            of(
                arcadeCandidate(
                    arcadeMatch("Dungeons & Dragons: Tower of Doom (USA 940125)", set = "ddtodu", parent = "ddtod"),
                ),
            )
        val ffight = of(arcadeCandidate(arcadeMatch("Final Fight (World, set 1)", set = "ffight")))
        val groups = group(ddtodu, ffight, ddtod)
        assertEquals(listOf("arcade:ddtod", "arcade:ffight"), groups.map { it.key })
        val dd = groups.first()
        assertEquals("Dungeons & Dragons: Tower of Doom", dd.title)
        assertEquals(2, dd.sets.size)
        assertEquals(Confidence.HASH, dd.confidence)
    }

    @Test
    fun unhashedTitlesGroupByName() {
        val group =
            group(
                release("Lumines (USA).iso", kind = MatchKind.UNHASHED, platform = "psp"),
                release("Lumines (Europe).cso", kind = MatchKind.UNHASHED, platform = "psp"),
            ).single()
        assertEquals("title:lumines", group.key)
        assertEquals(Confidence.NAME, group.confidence)
    }

    @Test
    fun emptyFilesDoNotGroupByContent() {
        val groups = group(release("Broken A.sfc"), release("Broken B.sfc"))
        assertEquals(listOf("file:snes/Broken A.sfc", "file:snes/Broken B.sfc"), groups.map { it.key })
        assertEquals(Confidence.UNKNOWN, groups.first().confidence)
    }

    @Test
    fun hacksAndTranslationsAttachAsVariants() {
        clones()
        val smw = release("Super Mario World (USA).sfc", "Super Mario World (USA)", 1)
        val hack = release("Super Mario World Hack.smc", crc = 7)
        val other = release("New Super Mario World.smc", crc = 8)
        val kirby = release("Hoshi no Kirby - Super Deluxe (Japan).sfc", "Hoshi no Kirby - Super Deluxe (Japan)", 2)
        val translation =
            release(
                "Hoshi no Kirby - Super Deluxe (J) [T+Eng1.0].smc",
                "Hoshi no Kirby - Super Deluxe (Japan)",
                4,
                MatchKind.NAME,
            )
        val groups = group(smw, hack, other, kirby, translation)
        assertEquals(3, groups.size)
        assertEquals(listOf(hack), groups.of(smw).variants)
        assertEquals(listOf(smw), groups.of(smw).sets.flatMap { it.releases })
        assertEquals(listOf(translation), groups.of(kirby).variants)
        assertEquals(Confidence.HASH, groups.of(kirby).confidence)
        assertEquals(listOf(other), groups.of(other).sets.flatMap { it.releases })
        assertEquals(Confidence.UNKNOWN, groups.of(other).confidence)
    }

    @Test
    fun aVariantWithoutItsGameStandsAlone() {
        val hack = release("Super Mario World (U) [h1].smc", crc = 7)
        val translation = release("Super Mario World (J) [T+Eng].smc", crc = 8)
        val group = group(hack, translation).single()
        assertEquals("title:super mario world", group.key)
        assertEquals("Super Mario World", group.title)
        assertEquals(emptyList(), group.sets)
        assertEquals(listOf(translation, hack), group.variants)
        assertEquals(Confidence.UNKNOWN, group.confidence)
    }

    @Test
    fun discsOfOneReleaseFormOneSet() {
        val discs = listOf(disc(3), disc(1), disc(2))
        val set = group(discs).single().sets.single()
        assertEquals("final fantasy vii (usa)", set.key)
        assertEquals(listOf(disc(1), disc(2), disc(3)).map { it.fullName }, set.releases.map { it.fullName })
        assertTrue(set.complete)
    }

    @Test
    fun aSetMissingADiscIsIncomplete() {
        catalog = mapOf("Final Fantasy VII (USA)" to setOf(1, 2, 3))
        assertFalse(
            group(disc(1), disc(2))
                .single()
                .sets
                .single()
                .complete,
        )
        assertTrue(
            group(disc(1), disc(2), disc(3))
                .single()
                .sets
                .single()
                .complete,
        )
    }

    @Test
    fun withoutACatalogDiscsMustRunFromOne() {
        fun complete(vararg discs: Int) =
            group(discs.map { disc(it) })
                .single()
                .sets
                .single()
                .complete
        assertTrue(complete(1, 2))
        assertFalse(complete(2, 3))
        assertFalse(complete(1, 3))
    }

    @Test
    fun partsOfOneReleaseAreNotCopies() {
        fun part(
            file: String,
            name: String,
            crc: Int,
        ) = of(
            candidate(file, "Mean 18 (Europe)", "Mean 18 (Europe) ($name).st", "atarist")
                .copy(content = ContentKey("%08x".format(crc), 512)),
        )
        val program = part("Mean 18 (Europe) (Program Disk).st", "Program Disk", 1)
        val programCopy = part("Mean 18 (Europe) (Program Disk).zip", "Program Disk", 1)
        val data = part("Mean 18 (Europe) (Data Disk).st", "Data Disk", 2)
        val set = group(program, programCopy, data).single().sets.single()
        assertEquals("mean 18 (europe)", set.key)
        assertEquals(listOf(listOf(data), listOf(program, programCopy)), set.parts)
        assertTrue(set.complete)
        val sides =
            (1..2).map {
                release("Game (Europe) (Side $it).d64", "Game (Europe) (Side $it)", 10 + it, platform = "c64")
            }
        assertEquals(
            sides.map { listOf(it) },
            group(sides)
                .single()
                .sets
                .single()
                .parts,
        )
    }

    @Test
    fun aPlaylistFollowsItsSet() {
        val discs = listOf(disc(1), disc(2))
        val playlist = of(candidate("Final Fantasy VII (USA).m3u", platform = "psx").copy(kind = FileKind.PLAYLIST))
        val folder = of(candidate("Final  Fantasy VII (USA).m3u", platform = "psx").copy(kind = FileKind.GAME_FOLDER))
        val orphan = of(candidate("Other Game (USA).m3u", platform = "psx").copy(kind = FileKind.PLAYLIST))
        val groups = group(discs + playlist + folder + orphan)
        assertEquals(2, groups.size)
        assertEquals(listOf(folder, playlist), groups.of(discs[0]).companions)
        val alone = groups.of(orphan)
        assertEquals("file:psx/Other Game (USA).m3u", alone.key)
        assertEquals(emptyList(), alone.sets)
        assertEquals(listOf(orphan), alone.companions)
    }

    @Test
    fun switchUpdatesAndDlcAttachToTheirBase() {
        fun switch(file: String) = release(file, kind = MatchKind.UNHASHED, platform = "switch")
        val base = switch("Game [0100ABCD12340000][v0].nsp")
        val update = switch("Game [0100ABCD12340800][v65536].nsp")
        val dlc = switch("Game - Extra [0100ABCD12341001][v0].nsp")
        val groups = group(dlc, update, base, switch("Other [0100ABCD56780000][v0].nsp"))
        assertEquals(listOf("title-id:0100ABCD12340000", "title-id:0100ABCD56780000"), groups.map { it.key })
        val game = groups.first()
        assertEquals("Game", game.title)
        assertEquals(listOf(base), game.sets.flatMap { it.releases })
        assertEquals(listOf(update to AttachmentKind.UPDATE, dlc to AttachmentKind.DLC), game.updates)
    }

    @Test
    fun aSwitchFileWithoutATitleIdIsItsOwnGame() {
        fun switch(file: String) = release(file, kind = MatchKind.UNHASHED, platform = "switch")
        val files =
            listOf("Pokemon Scarlet.nsp", "Pokemon Scarlet [DLC].nsp", "Pokemon Scarlet (Update 1.2.0).nsp")
                .map(::switch)
        val groups = group(files)
        assertEquals(files.map { "file:switch/${it.candidate.relPath}" }.sorted(), groups.map { it.key })
    }

    @Test
    fun aPartMatchedByTitleAloneStaysAPartOfItsRelease() {
        val first =
            of(
                candidate("Agony (USA) (Disk 1).adf", "Agony (USA)", "Agony (USA) (Disk 1).adf", "amiga")
                    .copy(content = ContentKey("00000001", 512)),
            )
        val rest =
            (2..3).map { of(candidate("Agony (USA) (Disk $it).adf", "Agony (Europe)", null, "amiga", MatchKind.NAME)) }
        val set = group(listOf(first) + rest).single().sets.single()
        assertEquals("agony (usa)", set.key)
        assertEquals((listOf(first) + rest).map { listOf(it) }, set.parts)
    }

    @Test
    fun aDemoDiscIsNotAPartOfItsGame() {
        val game = release("Doom (Europe).chd", "Doom (Europe)", 1, platform = "psx")
        val demo =
            release(
                "Doom (Europe) (One Level Demo Disc).chd",
                "Doom (Europe) (One Level Demo Disc)",
                2,
                platform = "psx",
            )
        assertTrue(Category.DEMO in demo.categories)
        val sets = group(game, demo).single().sets
        assertEquals(listOf(listOf(game), listOf(demo)), sets.map { it.releases })
    }

    @Test
    fun threeDsUpdatesAndDlcAttachToTheirBase() {
        val base = release("Game (USA) [0004000000ABCD00].cia", crc = 1, platform = "n3ds")
        val update = release("Game (USA) (Update) [0004000E00ABCD00].cia", crc = 2, platform = "n3ds")
        val dlc = release("Game (USA) (DLC) [0004008C00ABCD00].cia", crc = 3, platform = "n3ds")
        val game = group(base, update, dlc).single()
        assertEquals("title-id:0004000000ABCD00", game.key)
        assertEquals(listOf(base), game.sets.flatMap { it.releases })
        assertEquals(listOf(update to AttachmentKind.UPDATE, dlc to AttachmentKind.DLC), game.updates)
    }

    @Test
    fun groupsDoNotDependOnInputOrder() {
        clones()
        catalog = mapOf("Final Fantasy VII (USA)" to setOf(1, 2, 3))
        val zelda = "Legend of Zelda, The - A Link to the Past (USA)"
        val mix =
            listOf(
                release("Super Mario World (USA).sfc", "Super Mario World (USA)", 1),
                release("Super Mario World (U) [!].smc", "Super Mario World (USA)", 1),
                release("Super Mario World (Europe).sfc", "Super Mario World (Europe)", 2),
                release("Super Mario World (U) [b1].smc", "Super Mario World (USA)", 3, MatchKind.NAME),
                release("Super Mario World Hack.smc", crc = 4),
                release("Super Mario World (U) [h1].smc", crc = 5),
                release("Kirby Super Star (USA).sfc", "Kirby Super Star (USA)", 6),
                release("Kirby's Fun Pak (Europe).sfc", "Kirby's Fun Pak (Europe)", 7),
                release("Hoshi no Kirby - Super Deluxe (J) [T+Eng].smc", "Hoshi no Kirby - Super Deluxe (Japan)", 8),
                release("Zelda.smc", crc = 9),
                release("$zelda.sfc", zelda, 9),
                release("Same A.sfc", crc = 10),
                release("Same B.sfc", crc = 10),
                release("Broken.sfc"),
                release("New Super Mario World.smc", crc = 11),
                disc(1),
                disc(2),
                disc(1, "Final Fantasy VIII (USA)"),
                disc(3, "Final Fantasy VIII (USA)"),
                of(candidate("Final Fantasy VII (USA).m3u", platform = "psx").copy(kind = FileKind.PLAYLIST)),
                of(candidate("Orphan (USA).m3u", platform = "psx").copy(kind = FileKind.PLAYLIST)),
                release("Lumines (USA).iso", kind = MatchKind.UNHASHED, platform = "psp"),
                release("Lumines (Europe).cso", kind = MatchKind.UNHASHED, platform = "psp"),
                release("Game [0100ABCD12340000][v0].nsp", kind = MatchKind.UNHASHED, platform = "switch"),
                release("Game [0100ABCD12340800][v65536].nsp", kind = MatchKind.UNHASHED, platform = "switch"),
                release("Game [0100ABCD12341001][v0].nsp", kind = MatchKind.UNHASHED, platform = "switch"),
                of(arcadeCandidate(arcadeMatch("Final Fight (World, set 1)", set = "ffight"))),
                of(arcadeCandidate(arcadeMatch("Final Fight (USA, set 1)", set = "ffightu", parent = "ffight"))),
                of(arcadeCandidate(arcadeMatch("Final Fight (Japan)", set = "ffightj", parent = "ffight"))),
                release("Unknown Game (Japan).sfc", "Unknown Game (Japan)", 12),
            )
        val expected = group(mix)
        repeat(20) { seed -> assertEquals(expected, group(mix.shuffled(Random(seed))), "seed $seed") }
    }

    private companion object {
        const val CLONES =
            """{"variants": [
              {"group": "Super Mario World", "titles": [{"searchTerm": "Super Mario World", "priority": 2},
                {"searchTerm": "Super Mario World - Super Mario Bros. 4", "priority": 2}],
               "compilations": [{"searchTerm": "Super Mario All-Stars + Super Mario World", "priority": 1}]},
              {"group": "Kirby Super Star", "titles": [{"searchTerm": "Hoshi no Kirby - Super Deluxe"},
                {"searchTerm": "Kirby Super Star"}, {"searchTerm": "Kirby's Fun Pak"}]},
              {"group": "Legend of Zelda, The - A Link to the Past", "titles": [
                {"searchTerm": "Legend of Zelda, The - A Link to the Past"},
                {"searchTerm": "Zelda no Densetsu - Kamigami no Triforce"}]}]}"""
    }
}
