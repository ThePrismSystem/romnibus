package io.github.theprismsystem.romnibus.core.dat

import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DatParserTest {
    private class Collected : DatSink {
        var header: DatHeader? = null
        val games = mutableListOf<DatGame>()

        override fun header(header: DatHeader) {
            check(this.header == null && games.isEmpty()) { "header must come once, before any game" }
            this.header = header
        }

        override fun game(game: DatGame) {
            checkNotNull(header) { "a game came before the header" }
            games += game
        }
    }

    private fun parseText(text: String) = Collected().also { DatParser.parse(text.byteInputStream(), it) }

    private fun parse(fixture: String) =
        Collected().also { sink ->
            checkNotNull(javaClass.getResourceAsStream("/dat/$fixture")).use { DatParser.parse(it, sink) }
        }

    private fun Collected.game(name: String) = games.single { it.name == name }

    @Test
    fun clrMameProParsesGamesRomsAndRegion() {
        val dat = parse("snes_small.dat")
        assertEquals("Nintendo - Super Nintendo Entertainment System", dat.header?.name)
        assertNotNull(dat.header?.version)
        val smw = dat.game("Super Mario World (USA)")
        assertEquals("USA", smw.region)
        assertEquals(1, smw.roms.size)
        assertEquals(
            DatRom(
                "Super Mario World (USA).sfc",
                524288,
                "b19ed489",
                "cdd3c8c37322978ca8669b34bc89c804",
                "6b47bb75d16514b6a476aa0c73a683a2a4c18765",
            ),
            smw.roms[0],
        )
    }

    @Test
    fun logiqxCategoryIsRead() {
        val dat =
            parseText(
                """<?xml version="1.0"?><datafile><header><name>N</name></header>
                <game name="Game (USA) (Demo)"><category>Demos</category><rom name="a" size="1" crc="00000001"/></game>
                <game name="Other (USA)"><rom name="b" size="1" crc="00000002"/></game></datafile>""",
            )
        assertEquals("Demos", dat.game("Game (USA) (Demo)").category)
        assertNull(dat.game("Other (USA)").category)
    }

    @Test
    fun clrMameProCategoryIsRead() {
        val dat =
            parseText(
                "clrmamepro (\n\tname \"N\"\n)\n\ngame (\n\tname \"Game (USA)\"\n\tcategory \"Applications\"\n" +
                    "\trom ( name \"a\" size 1 crc 00000001 )\n)\n",
            )
        val game = dat.game("Game (USA)")
        assertEquals("Applications", game.category)
        assertNull(game.fields["category"])
    }

    @Test
    fun clrMameProKeepsArbitraryFields() {
        val g = parse("franchise_small.dat").games[0]
        assertEquals("ActRaiser", g.fields["franchise"])
        assertEquals("ActRaiser (Europe)", g.fields["comment"])
        assertEquals("09097b2b", g.roms[0].crc32)
        assertEquals(0, g.roms[0].size)
    }

    @Test
    fun logiqxParsesCloneofRomofAndBios() {
        val dat = parse("fbneo_small.xml")
        assertEquals("FinalBurn Neo - Arcade Games", dat.header?.name)
        val j = dat.game("ddtodj")
        assertEquals("ddtod", j.cloneof)
        assertEquals("ddtod", j.romof)
        assertTrue(j.description!!.contains("Dungeons & Dragons"))
        assertTrue(j.roms.any { it.merge != null })
        assertTrue(dat.game("neogeo").isBios)
        val aof = dat.game("aof")
        assertEquals("neogeo", aof.romof)
        assertNull(aof.cloneof)
        assertNotNull(aof.year)
        assertNotNull(aof.manufacturer)
    }

    @Test
    fun mameXmlGameElements() {
        val dat = parse("mame2003_small.xml")
        assertEquals(DatHeader("MAME", "0.78"), dat.header)
        assertEquals(4, dat.games.size)
        val u = dat.game("ffightu")
        assertEquals("ffight", u.cloneof)
        assertTrue(u.roms.all { it.sha1 != null || it.crc32 == null })
        assertTrue(dat.game("neogeo").isBios)
    }

    @Test
    fun mameMachineElementsAreAccepted() {
        val dat =
            parseText(
                """<?xml version="1.0"?><mame build="0.270">""" +
                    """<machine name="pacman" cloneof="puckman" romof="puckman">""" +
                    "<description>Pac-Man (Midway)</description><year>1980</year><manufacturer>Namco</manufacturer>" +
                    """<rom name="pacman.6e" size="4096" crc="c1e6ab10" """ +
                    """sha1="e87e059c5be45753f7e9f33dff851f16d6751181"/>""" +
                    """</machine><machine name="z80" isdevice="yes"><description>Z80</description></machine></mame>""",
            )
        assertEquals(DatHeader("MAME", "0.270"), dat.header)
        assertEquals("pacman", dat.games[0].name)
        assertEquals("c1e6ab10", dat.games[0].roms[0].crc32)
        assertTrue(dat.games[1].isDevice)
    }

    @Test
    fun aRunnableNoDeviceIsNotABios() {
        val dat =
            parseText(
                """<?xml version="1.0"?><mame><machine name="qsound_hle" isdevice="yes" runnable="no">""" +
                    """<description>QSound</description>""" +
                    """<rom name="dl-1425.bin" size="8192" crc="d6cf5ef5"/></machine>""" +
                    """<machine name="neogeo" runnable="no"><description>Neo-Geo</description></machine></mame>""",
            )
        assertEquals("", dat.header?.name)
        assertTrue(dat.games[0].isDevice)
        assertFalse(dat.games[0].isBios)
        assertTrue(dat.games[1].isBios)
    }

    @Test
    fun aDoctypeIsNeverFetched() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            server.soTimeout = 1
            val dtd = "http://127.0.0.1:${server.localPort}/datafile.dtd"
            val dat =
                parseText(
                    """<?xml version="1.0"?>""" +
                        """<!DOCTYPE datafile PUBLIC "-//Logiqx//DTD ROM Management Datafile//EN" "$dtd">""" +
                        "<datafile><header><name>Nintendo - Game Boy</name><version>20261201</version></header>" +
                        """<game name="Tetris (World)"><description>Tetris (World)</description>""" +
                        """<rom name="Tetris (World).gb" size="32768" crc="46df91ad"/></game></datafile>""",
                )
            assertEquals(DatHeader("Nintendo - Game Boy", "20261201"), dat.header)
            assertEquals(
                "46df91ad",
                dat.games
                    .single()
                    .roms
                    .single()
                    .crc32,
            )
            assertFailsWith<SocketTimeoutException> { server.accept() }
        }
    }

    @Test
    fun anExternalEntityReadsAsEmpty() {
        val secret = Files.createTempFile("secret", ".txt").also { Files.writeString(it, "SECRET") }
        try {
            val dat =
                parseText(
                    """<?xml version="1.0"?><!DOCTYPE datafile [<!ENTITY leak SYSTEM "${secret.toUri()}">]>""" +
                        """<datafile><header><name>X</name></header>""" +
                        """<game name="G"><description>a&leak;b</description>""" +
                        "</game></datafile>",
                )
            assertEquals("ab", dat.games.single().description)
        } finally {
            Files.delete(secret)
        }
    }

    @Test
    fun entityExpansionIsAFormatError() {
        val entities =
            (1..9).joinToString("") { level ->
                """<!ENTITY l$level "${"&l${level - 1};".repeat(10)}">"""
            }
        assertFailsWith<DatFormatException> {
            parseText(
                """<?xml version="1.0"?><!DOCTYPE datafile [<!ENTITY l0 "lol">$entities]>""" +
                    """<datafile><game name="G"><description>&l9;</description></game></datafile>""",
            )
        }
    }

    @Test
    fun elementTextHasALimit() {
        assertFailsWith<DatFormatException> {
            parseText(
                """<?xml version="1.0"?><datafile><game name="G"><description>${"a".repeat(70_000)}</description>""" +
                    "</game></datafile>",
            )
        }
    }

    @Test
    fun aTruncatedClrMameProDatIsAFormatError() {
        assertFailsWith<DatFormatException> { parseText("""clrmamepro ( name "X" ) game ( name "G" rom ( name "g""") }
        assertFailsWith<DatFormatException> { parseText("""clrmamepro ( name "X" ) game ( name "G"""") }
        assertFailsWith<DatFormatException> { parseText("""clrmamepro ( name "X" ) game ( name "G" rom ( size 1 )""") }
    }

    @Test
    fun clrMameProWithBomAndCrlfParses() {
        val dat =
            parseText(
                "\uFEFFclrmamepro (\r\n\tname \"Sega - Mega Drive - Genesis\"\r\n)\r\n\r\n" +
                    "game (\r\n\tname \"Sonic (World)\"\r\n" +
                    "\trom ( name \"Sonic (World).md\" size 524288 crc F9394E97 )\r\n)\r\n",
            )
        assertEquals("Sega - Mega Drive - Genesis", dat.header?.name)
        assertEquals(
            DatRom("Sonic (World).md", 524288, "f9394e97", null, null),
            dat.game("Sonic (World)").roms.single(),
        )
    }

    @Test
    fun aRomWithBadHexGetsNoHash() {
        val rom =
            parseText("""clrmamepro ( name "X" ) game ( name "G" rom ( name "g" size 1 crc zzzz sha1 not-hex ) )""")
                .games
                .single()
                .roms
                .single()
        assertNull(rom.crc32)
        assertNull(rom.sha1)
    }

    @Test
    fun aShortCrcIsPaddedToEightDigits() =
        assertEquals(
            "0000abcd",
            parseText(
                """clrmamepro ( name "X" ) game ( name "G" rom ( name "g" size 1 crc ABCD ) )""",
            ).games[0].roms[0].crc32,
        )

    @Test
    fun aResourceIsABios() =
        assertTrue(
            parseText(
                """clrmamepro ( name "X" ) resource ( name "neogeo" rom ( name "a" size 1 crc 1 ) )""",
            ).games[0].isBios,
        )

    @Test
    fun aStrayParenthesisIsAFormatError() {
        assertFailsWith<DatFormatException> { parseText("""clrmamepro ( name "X" ) game ( name "G" ( rom ) )""") }
    }

    @Test
    fun brokenXmlIsAFormatError() {
        assertFailsWith<DatFormatException> {
            parseText(
                """<?xml version="1.0"?><datafile><game name="G"></datafile>""",
            )
        }
    }

    @Test
    fun wordsWithoutAValueAreSkipped() {
        val dat = parseText("""stray clrmamepro ( name "X" ) game ( name "G" rom ( name "g" size 1 crc 1 ) orphan )""")
        assertEquals("X", dat.header?.name)
        assertEquals(1, dat.game("G").roms.size)
    }

    @Test
    fun emptyInputHasAnEmptyHeaderAndNoGames() {
        for (text in listOf("", " \r\n\t")) {
            val dat = parseText(text)
            assertEquals(DatHeader("", null), dat.header)
            assertTrue(dat.games.isEmpty())
        }
    }

    @Test
    fun oddClrMameProIsTolerated() {
        val dat =
            parseText(
                """) emulator ( name "e" ) clrmamepro ( version "1" )""" +
                    """ game ( name "G" rom ( name "g" size 1 crc 1 md5 "" ) ) trailing""",
            )
        assertEquals(DatHeader("", "1"), dat.header)
        assertNull(
            dat
                .game("G")
                .roms
                .single()
                .md5,
        )
    }

    @Test
    fun oddXmlIsTolerated() {
        val dat =
            parseText(
                """<?xml version="1.0"?><datafile><header><name>X</name></header>""" +
                    """<rom name="stray" size="1" crc="1"/><game><version>2</version>""" +
                    """<description>D</description><rom size="2"/></game></datafile>""",
            )
        assertEquals(DatHeader("X", null), dat.header)
        val game = dat.games.single()
        assertEquals("", game.name)
        assertEquals(DatRom("", 2, null, null, null), game.roms.single())
    }
}
