package io.github.theprismsystem.romnibus.core.identify

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.dat.DatGame
import io.github.theprismsystem.romnibus.core.dat.DatHeader
import io.github.theprismsystem.romnibus.core.dat.DatParser
import io.github.theprismsystem.romnibus.core.dat.DatSink
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.importBytes
import io.github.theprismsystem.romnibus.core.dat.importText
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.HashedFile
import io.github.theprismsystem.romnibus.core.platform.ArcadeDatId
import io.github.theprismsystem.romnibus.core.platform.Platforms
import org.junit.After
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArcadeMatcherTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val dats = DatStore(openDatabase(driver), TestClock())

    /** The FBNeo fixture as parsed, to build archive entries from without going through the store. */
    private val fbneoGames =
        mutableMapOf<String, DatGame>().also { games ->
            fixture().use {
                DatParser.parse(
                    it,
                    object : DatSink {
                        override fun header(header: DatHeader) = Unit

                        override fun game(game: DatGame) {
                            games[game.name] = game
                        }
                    },
                )
            }
        }

    init {
        fixture().use { dats.importBytes(it.readBytes(), DatSource.IMPORTED) }
    }

    private val fbneo = ArcadeMatcher(dats, FBNEO)

    @After
    fun close() = driver.close()

    private fun fixture() = checkNotNull(javaClass.getResourceAsStream("/dat/fbneo_small.xml"))

    /** A zip's entries: every ROM of [set], or only the ones it doesn't share with its parent. */
    private fun entries(
        set: String,
        ownOnly: Boolean = false,
    ) = fbneoGames
        .getValue(
            set,
        ).roms
        .filter { !ownOnly || it.merge == null }
        .map { EntryHash(it.name, it.size, it.crc32) }

    private fun zip(
        stem: String,
        entries: List<EntryHash>,
    ) = HashedFile("$stem.zip", Container.ZIP, entries, null)

    private fun importXml(xml: String) = dats.importText(xml, DatSource.IMPORTED)

    @Test
    fun exactNameCompleteSet() {
        val match = checkNotNull(fbneo.match(entries("ffight"), "ffight"))
        assertEquals("ffight", match.set)
        assertEquals(SetStatus.Complete, match.status)
        assertFalse(match.misnamed)
        assertNull(match.parent)
        assertEquals("Final Fight (World, set 1)", match.description)
        assertEquals("1989", match.year)
        assertEquals("Capcom", match.manufacturer)
    }

    @Test
    fun descriptiveNameMatchedByCrc() {
        val match = checkNotNull(fbneo.match(entries("aof", ownOnly = true), "artoffighting1"))
        assertEquals("aof", match.set)
        assertTrue(match.misnamed)
        assertEquals(SetStatus.Complete, match.status)
        assertEquals("neogeo", match.romof)
    }

    @Test
    fun nameCaseIsIgnored() = assertFalse(checkNotNull(fbneo.match(entries("ffight"), "FFIGHT")).misnamed)

    @Test
    fun splitCloneNeedsParent() {
        val match = checkNotNull(fbneo.match(entries("ddtodj", ownOnly = true), "ddtodj"))
        assertEquals("ddtod", match.parent)
        assertEquals(SetStatus.SplitNeedsParent, match.status)
    }

    @Test
    fun nonMergedCloneIsComplete() = assertEquals(SetStatus.Complete, fbneo.match(entries("ddtodu"), "ddtodu")?.status)

    @Test
    fun parentZipIsNotMistakenForAClone() {
        val match = checkNotNull(fbneo.match(entries("ddtod"), "ddtod"))
        assertEquals("ddtod", match.set)
        assertEquals(SetStatus.Complete, match.status)
    }

    @Test
    fun incompleteReportsMissing() =
        assertEquals(SetStatus.Incomplete(2), fbneo.match(entries("ffight").dropLast(2), "ffight")?.status)

    @Test
    fun biosDetected() {
        val match = checkNotNull(fbneo.match(entries("neogeo"), "neogeo"))
        assertTrue(match.isBios)
        assertEquals(SetStatus.Complete, match.status)
        assertTrue(fbneo.isBios("neogeo"))
        assertFalse(fbneo.isBios("ffight"))
        assertFalse(fbneo.isBios("notaset"))
    }

    @Test
    fun unhashedZipMatchesBySetNameOnly() {
        assertEquals(SetStatus.Unknown, fbneo.match(emptyList(), "ffight")?.status)
        assertNull(fbneo.match(emptyList(), "notaset"))
    }

    @Test
    fun dependenciesIncludeParentAndBios() {
        importXml(
            """<?xml version="1.0"?><datafile><header><name>Inline</name></header>
<game name="neogeo" isbios="yes"><description>Neo Geo</description>
<rom name="sp-s2.sp1" size="16" crc="9036d879"/></game>
<game name="aof" romof="neogeo"><description>Art of Fighting</description>
<rom name="044-p1.p1" size="16" crc="ca9f7a6d"/>""" +
                """<rom name="sp-s2.sp1" merge="sp-s2.sp1" size="16" crc="9036d879"/></game>
<game name="aofx" cloneof="aof" romof="aof"><description>Art of Fighting (alt)</description>""" +
                """<rom name="044-p1x.p1" size="16" crc="12345678"/>""" +
                """<rom name="sp-s2.sp1" merge="sp-s2.sp1" size="16" crc="9036d879"/></game>
<game name="orphan" romof="missingbios"><rom name="o" size="16" crc="000000f1"/></game>
</datafile>""",
        )
        val inline = ArcadeMatcher(dats, "Inline")
        assertEquals(listOf("aof", "neogeo"), inline.dependencies("aofx"))
        assertEquals(listOf("neogeo"), inline.dependencies("aof"))
        assertEquals(emptyList(), inline.dependencies("neogeo"))
        assertEquals(emptyList(), fbneo.dependencies("ffight"))
        // A set the DAT doesn't have is still a dependency, with none of its own.
        assertEquals(listOf("missingbios"), inline.dependencies("orphan"))
    }

    @Test
    fun bestCoverageBreaksTiesInOrder() {
        importXml(
            """<?xml version="1.0"?><datafile><header><name>Ties</name></header>
<game name="big"><rom name="a" size="16" crc="000000a1"/><rom name="b" size="16" crc="000000b1"/></game>
<game name="p"><rom name="p1" size="16" crc="000000c1"/></game>
<game name="c" cloneof="p"><rom name="a" size="16" crc="000000a1"/></game>
<game name="first"><rom name="a" size="16" crc="000000a1"/></game>
<game name="second"><rom name="a" size="16" crc="000000a1"/></game>
</datafile>""",
        )
        val ties = ArcadeMatcher(dats, "Ties")
        val zip = listOf(EntryHash("a", 16, "000000a1"))
        // big misses a ROM and c is a clone, so first wins: the earliest complete parent in DAT order.
        val match = checkNotNull(ties.match(zip, "zz"))
        assertEquals("first", match.set)
        assertEquals("first", match.description)
        assertEquals("second", ties.match(zip, "second")?.set)
        // A missing ROM counts before the name.
        assertEquals("first", ties.match(zip, "big")?.set)
    }

    @Test
    fun romsWithoutACrcDontCount() {
        importXml(
            """<?xml version="1.0"?><datafile><header><name>Nodump</name></header>
<game name="g"><rom name="a" size="16" crc="000000a1"/><rom name="bad" size="16" status="nodump"/></game>
</datafile>""",
        )
        val zip = listOf(EntryHash("a", 16, "000000a1"), EntryHash("unhashed", 16, null))
        assertEquals(SetStatus.Complete, ArcadeMatcher(dats, "Nodump").match(zip, "g")?.status)
    }

    @Test
    fun chooseDatByCoverage() {
        importXml(
            """<?xml version="1.0"?><datafile><header><name>Other</name></header>
<game name="ffight"><description>Final Fight</description><rom name="a" size="16" crc="00000001"/></game>
<game name="aof"><description>Art of Fighting</description><rom name="b" size="16" crc="00000002"/></game>
</datafile>""",
        )
        val files =
            listOf(
                zip("ffight", entries("ffight")),
                zip("aof", entries("aof", ownOnly = true)),
                zip("notaset", emptyList()),
            )
        val candidates =
            listOf(ArcadeDatId.MAME_2003_PLUS to ArcadeMatcher(dats, "Other"), ArcadeDatId.FBNEO_ARCADE to fbneo)
        assertEquals(ArcadeDatId.FBNEO_ARCADE, chooseArcadeDat(files, candidates))
        assertNull(chooseArcadeDat(files, emptyList()))
    }

    @Test
    fun identifierReportsArcadeMatches() {
        val id = Identifier(dats).identify(zip("ffight", entries("ffight")), Platforms.all.getValue("fbneo"), fbneo)
        assertEquals(MatchKind.ARCADE, id.kind)
        assertEquals("ffight", id.datGame)
        assertEquals("ffight", id.arcade?.set)
        assertNull(
            Identifier(dats).identify(zip("ffight", entries("ffight")), Platforms.all.getValue("snes"), fbneo).arcade,
        )
        assertEquals(
            MatchKind.UNKNOWN,
            Identifier(dats).identify(zip("ffight", entries("ffight")), Platforms.all.getValue("fbneo")).kind,
        )
    }

    @Test
    fun anArcadeMatchReplacesAHashHit() {
        // ffight's largest ROM also sits in a Game Boy DAT, a hit that would flag the zip for gb.
        importXml(
            """<?xml version="1.0"?><datafile><header><name>Nintendo - Game Boy</name></header>
<game name="Lookalike (World)"><rom name="l.gb" size="524288" crc="c747696e"/></game></datafile>""",
        )
        val id = Identifier(dats).identify(zip("ffight", entries("ffight")), Platforms.all.getValue("fbneo"), fbneo)
        assertEquals(MatchKind.ARCADE, id.kind)
        assertEquals("ffight", id.datGame)
        assertNull(id.datRom)
        assertFalse(id.exactContent)
        assertNull(id.misfile)
    }

    @Test
    fun aSetHoldingItsBiosRomsIsNotTheBios() {
        // A fully non-merged Neo Geo zip carries the BIOS ROMs beside the game's own.
        for (stem in listOf("aof", "artoffighting")) {
            assertEquals("aof", fbneo.match(entries("aof"), stem)?.set, stem)
        }
    }

    @Test
    fun aMergedParentZipIsTheParent() {
        importXml(
            """<?xml version="1.0"?><datafile><header><name>Merged</name></header>
<game name="p"><rom name="p1" size="16" crc="000000a1"/><rom name="g1" size="16" crc="000000a2"/>""" +
                """<rom name="g2" size="16" crc="000000a3"/></game>
<game name="c" cloneof="p" romof="p">""" +
                """<rom name="c1" size="16" crc="000000b1"/><rom name="c2" size="16" crc="000000b2"/>""" +
                """<rom name="g1" merge="g1" size="16" crc="000000a2"/><rom name="g2" merge="g2" size="16" crc="000000a3"/></game>
</datafile>""",
        )
        // A merged set keeps the clone's ROMs in the parent's zip, so the clone has more ROMs present.
        val zip = listOf("000000a1", "000000a2", "000000a3", "000000b1", "000000b2").map { EntryHash(it, 16, it) }
        assertEquals("p", ArcadeMatcher(dats, "Merged").match(zip, "p")?.set)
    }

    @Test
    fun onlyAGamesOwnRomsMakeItACandidate() {
        // Every Neo Geo game lists the BIOS ROMs as merged; only the BIOS itself owns them.
        val neogeo = checkNotNull(dats.gameByName(FBNEO, "neogeo")).id
        assertEquals(listOf(neogeo), dats.gamesWithRom(FBNEO, "91b64be3", 131072))
    }

    @Test
    fun aChdIsNotMatchedAsASet() {
        // A MAME disk image sits beside its set and is named after it, but it has no CRC32 to match a ROM by.
        val chd =
            HashedFile(
                "ffight.chd",
                Container.CHD,
                listOf(EntryHash("ffight.chd", 1_000_000, null, sha1 = "5a".repeat(20))),
                null,
            )
        val id = Identifier(dats).identify(chd, Platforms.all.getValue("fbneo"), fbneo)
        assertNull(id.arcade)
        assertEquals(MatchKind.UNKNOWN, id.kind)
    }

    private companion object {
        const val FBNEO = "FinalBurn Neo - Arcade Games"
    }
}
