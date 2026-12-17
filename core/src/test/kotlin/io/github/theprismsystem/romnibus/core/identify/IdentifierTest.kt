package io.github.theprismsystem.romnibus.core.identify

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.importText
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.AltHashes
import io.github.theprismsystem.romnibus.core.hash.AltKind
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.HashedFile
import io.github.theprismsystem.romnibus.core.hash.Hashes
import io.github.theprismsystem.romnibus.core.hash.HeaderRule
import io.github.theprismsystem.romnibus.core.hash.containerOf
import io.github.theprismsystem.romnibus.core.platform.Platforms
import org.junit.After
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IdentifierTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val dats = DatStore(openDatabase(driver), TestClock())
    private val identifier = Identifier(dats)

    @After
    fun close() = driver.close()

    private fun import(vararg texts: String) = texts.forEach { dats.importText(it, DatSource.IMPORTED) }

    private fun identify(
        folder: String,
        file: HashedFile,
    ) = identifier.identify(file, checkNotNull(Platforms.all[folder]))

    private fun entry(
        name: String,
        size: Long,
        crc: String,
        cgbFlag: Int? = null,
    ) = EntryHash(name, size, crc, cgbFlag = cgbFlag)

    private fun file(
        name: String,
        vararg entries: EntryHash,
    ) = HashedFile(name, containerOf(name), entries.toList(), null)

    @Test
    fun hashMatchSetsCanonicalNames() {
        import(SNES)
        val id = identify("snes", file("smw.sfc", entry("smw.sfc", 1024, "11111111")))
        assertEquals(
            Identity(MatchKind.HASH, "Super Mario World (USA)", "Super Mario World (USA).sfc", exactContent = true),
            id,
        )
    }

    @Test
    fun headeredMatchIsNotExactContent() {
        import(SNES)
        val headerless = AltKind.Headerless(HeaderRule.COPIER_512)
        val alt = AltHashes(headerless, 1024, Hashes("11111111", "0".repeat(32), "0".repeat(40)))
        val name = "Super Mario World (U) [!].smc"
        val id = identify("snes", file(name, EntryHash(name, 1536, "deadbeef", alt = alt)))
        assertEquals(MatchKind.HASH, id.kind)
        assertEquals("Super Mario World (USA)", id.datGame)
        assertFalse(id.exactContent)
        assertEquals(headerless, id.altKind)
    }

    @Test
    fun nameFallbackForAGoodToolsName() {
        import(SNES)
        val name = "Super Mario World (U) [T+Fre].smc"
        val id = identify("snes", file(name, entry(name, 1024, "0bad0bad")))
        assertEquals(MatchKind.NAME, id.kind)
        assertTrue(checkNotNull(id.datGame).startsWith("Super Mario World ("))
        assertFalse(id.exactContent)
    }

    @Test
    fun nameFallbackUsesTheInnerZipName() {
        import(SNES)
        val id = identify("snes", file("smw.zip", entry("Super Mario World (E).smc", 1024, "0bad0bad")))
        assertEquals(MatchKind.NAME, id.kind)
    }

    @Test
    fun bareUnmatchedIsUnknown() {
        import(SNES)
        assertEquals(Identity(), identify("snes", file("My Homebrew.sfc", entry("x", 1024, "0bad0bad"))))
    }

    @Test
    fun ngcInNeogeoIsMisfiledToNgpc() {
        val id = identify("neogeo", file("sonicpa.zip", entry("sonic.ngc", 2048, "0bad0bad")))
        assertEquals(Misfile("ngpc", MisfileReason.EXCLUSIVE_EXTENSION), id.misfile)
    }

    @Test
    fun rawGbcExtensionInGbIsMisfiled() {
        import(GB)
        val id = identify("gb", file("Homebrew.gbc", entry("Homebrew.gbc", 4096, "0bad0bad")))
        assertEquals(Misfile("gbc", MisfileReason.EXCLUSIVE_EXTENSION), id.misfile)
    }

    @Test
    fun poolExtensionIsNotMisfiled() {
        assertNull(identify("pcengine", file("Bonk.pce", entry("Bonk.pce", 1024, "00000001"))).misfile)
    }

    @Test
    fun hashInAnotherPlatformsDatIsMisfiled() {
        import(SNES, NGPC)
        val id = identify("snes", file("sonic.bin", entry("sonic.bin", 2048, "33333333")))
        assertEquals(MatchKind.HASH, id.kind)
        assertEquals("Sonic the Hedgehog - Pocket Adventure (World)", id.datGame)
        assertEquals(Misfile("ngpc", MisfileReason.OTHER_PLATFORM_DAT), id.misfile)
    }

    @Test
    fun gbcOnlyCartInGbIsMisfiled() {
        import(GB, GBC)
        for ((name, crc) in listOf("crystal.gb" to "44444444", "hack.gb" to "0bad0bad")) {
            val id = identify("gb", file(name, entry(name, 4096, crc, cgbFlag = 0xC0)))
            assertEquals(Misfile("gbc", MisfileReason.GBC_ONLY), id.misfile, name)
        }
    }

    @Test
    fun dualModeCartInGbIsNotMisfiled() {
        import(GB, GBC)
        val id = identify("gb", file("gold.gb", entry("gold.gb", 4096, "55555555", cgbFlag = 0x80)))
        assertEquals(MatchKind.HASH, id.kind)
        assertEquals("Pokemon - Gold Version (USA, Europe)", id.datGame)
        assertNull(id.misfile)
    }

    @Test
    fun aHashMatchOutranksTheExtension() {
        import(GB, GBC)
        // A mono Game Boy dump named .gbc: the GB DAT says it's in the right folder, whatever its extension.
        val tetris = file("Tetris (World).gbc", entry("Tetris (World).gbc", 4096, "66666666", cgbFlag = 0x00))
        assertNull(identify("gb", tetris).misfile)
        assertEquals(Misfile("gb", MisfileReason.OTHER_PLATFORM_DAT), identify("gbc", tetris).misfile)
        val gold = file("Pokemon - Gold Version (USA, Europe).gbc", entry("g.gbc", 4096, "55555555", cgbFlag = 0x80))
        assertNull(identify("gb", gold).misfile)
    }

    @Test
    fun dualModeCartFromTheGbDatStaysInGbc() {
        val gbWithYellow =
            GB.removeSuffix("\n") +
                """ game ( name "Pokemon - Yellow Version (USA, Europe)" rom ( name "y.gb" size 4096 crc 77777777 ) )"""
        import(GBC, gbWithYellow)
        val yellow = identify("gbc", file("Pokemon Yellow.gbc", entry("y.gbc", 4096, "77777777", cgbFlag = 0x80)))
        assertEquals("Pokemon - Yellow Version (USA, Europe)", yellow.datGame)
        assertNull(yellow.misfile)
        val tetris = identify("gbc", file("Tetris.gb", entry("t.gb", 4096, "66666666", cgbFlag = 0x00)))
        assertEquals(Misfile("gb", MisfileReason.OTHER_PLATFORM_DAT), tetris.misfile)
    }

    @Test
    fun aHitInADatWithNoFolderIsSkipped() {
        import(
            """clrmamepro ( name "Homebrew Collection" ) """ +
                """game ( name "Demo" rom ( name "d.sfc" size 1024 crc 11111111 ) )""",
        )
        assertEquals(Identity(), identify("snes", file("smw.sfc", entry("smw.sfc", 1024, "11111111"))))
    }

    @Test
    fun aFileThatCouldNotBeReadIsUnknown() {
        val unreadable = HashedFile("Broken.zip", containerOf("Broken.zip"), emptyList(), "Unexpected end of archive")
        assertEquals(MatchKind.UNKNOWN, identify("snes", unreadable).kind)
    }

    @Test
    fun entriesWithoutAnExtensionAreSkipped() {
        val id =
            identify(
                "neogeo",
                file("sonicpa.zip", entry("README", 10, "00000001"), entry("sonic.ngc", 2048, "0bad0bad")),
            )
        assertEquals(Misfile("ngpc", MisfileReason.EXCLUSIVE_EXTENSION), id.misfile)
    }

    @Test
    fun aDvdChdMatchesItsImageByRawSha1() {
        val raw = "5a".repeat(20)
        import(
            """clrmamepro ( name "Sony - PlayStation 2" ) """ +
                """game ( name "Game (USA)" rom ( name "Game (USA).iso" size 4700000000 crc 1234abcd sha1 $raw ) )""",
        )
        val chd =
            HashedFile(
                "Game (USA).chd",
                Container.CHD,
                listOf(EntryHash("Game (USA).chd", 4_700_000_000, null, sha1 = raw)),
                null,
            )
        val id = identify("ps2", chd)
        assertEquals(MatchKind.HASH, id.kind)
        assertEquals("Game (USA)", id.datGame)
        // The DAT describes the ISO the CHD was made from, not the CHD's own bytes.
        assertFalse(id.exactContent)
        assertNull(id.misfile)
    }

    @Test
    fun aCdChdFallsBackToItsName() {
        // A CD CHD's raw SHA-1 covers its frames with subcode, so only the name can find the game.
        import(
            """clrmamepro ( name "Sony - PlayStation" ) """ +
                """game ( name "Game (USA)" rom ( name "Game (USA).bin" size 2352 crc 1234abcd sha1 ${"7b".repeat(
                    20,
                )} ) )""",
        )
        val chd =
            HashedFile(
                "Game (USA).chd",
                Container.CHD,
                listOf(EntryHash("Game (USA).chd", 2352, null, sha1 = "5a".repeat(20))),
                null,
            )
        val id = identify("psx", chd)
        assertEquals(MatchKind.NAME, id.kind)
        assertEquals("Game (USA)", id.datGame)
    }

    @Test
    fun aNameMatchKeepsRegionAndDisc() {
        // Every disc and region of a game shares one title, so only the whole name tells them apart.
        val discs =
            listOf("Europe", "USA").flatMap { region ->
                (1..3).map { disc ->
                    val name = "Final Fantasy VII ($region) (Disc $disc)"
                    """game ( name "$name" rom ( name "$name.bin" size 2352 crc ${"%08x".format(disc)} ) )"""
                }
            }
        import("""clrmamepro ( name "Sony - PlayStation" ) ${discs.joinToString(" ")}""")
        val chd =
            HashedFile(
                "Final Fantasy VII (USA) (Disc 2).chd",
                Container.CHD,
                listOf(EntryHash("Final Fantasy VII (USA) (Disc 2).chd", 2352, null, sha1 = "5a".repeat(20))),
                null,
            )
        assertEquals("Final Fantasy VII (USA) (Disc 2)", identify("psx", chd).datGame)
    }

    @Test
    fun switchIsUnhashed() {
        val id = identify("switch", file("Some Game [0100ABCD12340000][v0].nsp"))
        assertEquals(MatchKind.UNHASHED, id.kind)
        assertNull(id.misfile)
    }

    @Test
    fun aDiscWithoutHashesIsUnhashed() = assertEquals(MatchKind.UNHASHED, identify("psp", file("Game (USA).iso")).kind)

    @Test
    fun anOfficialDatIsThePlatformsOwn() {
        import(
            """clrmamepro ( name "NEC - PC Engine - TurboGrafx-16" ) """ +
                """game ( name "Bonk's Adventure (USA)" """ +
                """rom ( name "Bonk's Adventure (USA).pce" size 1024 crc 33333333 ) )""",
        )
        val id = identify("pcengine", file("bonk.pce", entry("bonk.pce", 1024, "33333333")))
        assertEquals(MatchKind.HASH, id.kind)
        assertEquals("Bonk's Adventure (USA)", id.datGame)
        assertNull(id.misfile)
    }

    @Test
    fun anOfficialDatImportedAfterThePackTakesOver() {
        val rom = """rom ( name "Bonk's Adventure (USA).pce" size 1024 crc 33333333 )"""
        dats.importText(
            """clrmamepro ( name "NEC - PC Engine - TurboGrafx 16" ) game ( name "Pack Name (USA)" $rom )""",
            DatSource.DATA_PACK,
        )
        import("""clrmamepro ( name "NEC - PC Engine - TurboGrafx-16" ) game ( name "Bonk's Adventure (USA)" $rom )""")
        val id = identify("pcengine", file("bonk.pce", entry("bonk.pce", 1024, "33333333")))
        assertEquals("Bonk's Adventure (USA)", id.datGame)
    }

    @Test
    fun theNameFallbackReadsAnOfficialDat() {
        import(
            """clrmamepro ( name "Panasonic - 3DO Interactive Multiplayer" ) """ +
                """game ( name "Gex (USA)" rom ( name "Gex (USA).bin" size 2352 crc 44444444 ) )""",
        )
        val chd =
            HashedFile(
                "Gex (USA).chd",
                Container.CHD,
                listOf(EntryHash("Gex (USA).chd", 2352, null, sha1 = "5a".repeat(20))),
                null,
            )
        val id = identify("3do", chd)
        assertEquals(MatchKind.NAME, id.kind)
        assertEquals("Gex (USA)", id.datGame)
    }

    @Test
    fun ownDatWinsOverAnotherPlatformsDat() {
        // The other DAT comes first in DAT order, so only the own-DAT rule can pick SNES.
        import(
            """clrmamepro ( name "SNK - Neo Geo Pocket Color" ) """ +
                """game ( name "Clash" rom ( name "c.ngc" size 1024 crc 11111111 ) )""",
            SNES,
        )
        val id = identify("snes", file("smw.sfc", entry("smw.sfc", 1024, "11111111")))
        assertEquals(MatchKind.HASH, id.kind)
        assertEquals("Super Mario World (USA)", id.datGame)
        assertNull(id.misfile)
    }

    private companion object {
        const val SNES =
            """clrmamepro ( name "Nintendo - Super Nintendo Entertainment System" )
  game ( name "Super Mario World (USA)" region "USA" rom ( name "Super Mario World (USA).sfc" size 1024 crc 11111111 ) )
  game ( name "Super Mario World (Europe)" region "Europe" rom ( name "Super Mario World (Europe).sfc" size 1024 crc 22222222 ) )
"""
        const val NGPC =
            """clrmamepro ( name "SNK - Neo Geo Pocket Color" )
  game ( name "Sonic the Hedgehog - Pocket Adventure (World)" rom ( name "Sonic the Hedgehog - Pocket Adventure (World).ngc" size 2048 crc 33333333 ) )
"""
        const val GBC =
            """clrmamepro ( name "Nintendo - Game Boy Color" )
  game ( name "Pokemon - Crystal Version (USA, Europe)" rom ( name "Pokemon - Crystal Version (USA, Europe).gbc" size 4096 crc 44444444 ) )
  game ( name "Pokemon - Gold Version (USA, Europe)" rom ( name "Pokemon - Gold Version (USA, Europe).gbc" size 4096 crc 55555555 ) )
"""
        const val GB =
            """clrmamepro ( name "Nintendo - Game Boy" )
  game ( name "Tetris (World)" rom ( name "Tetris (World).gb" size 4096 crc 66666666 ) )
"""
    }
}
