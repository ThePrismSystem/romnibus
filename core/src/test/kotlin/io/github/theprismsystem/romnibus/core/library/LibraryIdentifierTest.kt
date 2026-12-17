package io.github.theprismsystem.romnibus.core.library

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.importText
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.containerOf
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.identify.Misfile
import io.github.theprismsystem.romnibus.core.identify.MisfileReason
import io.github.theprismsystem.romnibus.core.platform.Platforms
import io.github.theprismsystem.romnibus.core.storage.Ref
import org.junit.After
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LibraryIdentifierTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val db = openDatabase(driver)
    private val dats = DatStore(db, TestClock())
    private val library = LibraryStore(db, TestClock())
    private val identifier = LibraryIdentifier(library, dats)
    private val root by lazy { library.roots.add(Ref("/roms"), "primary") }

    @After
    fun close() = driver.close()

    private fun import(vararg texts: String) = texts.forEach { dats.importText(it, DatSource.IMPORTED) }

    private fun save(
        folder: String,
        relPath: String,
        vararg entries: EntryHash,
        kind: FileKind = FileKind.ROM,
    ): Long =
        library.files.save(
            FileRecord(
                root.id,
                folder,
                checkNotNull(Platforms.forFolder(folder)).folder,
                relPath,
                Ref("/roms/$folder/$relPath"),
                1,
                1,
                null,
                kind,
                containerOf(relPath),
                "-",
                entries.toList(),
                null,
            ),
            1,
        )

    private fun identity(id: Long) = assertNotNull(library.identities.get(id))

    @Test
    fun aRomIsIdentifiedByHash() {
        import(SNES)
        val id = save("snes", "smw.sfc", EntryHash("smw.sfc", 1024, "11111111"))
        identifier.identifyAll()
        assertEquals(MatchKind.HASH, identity(id).kind)
        assertEquals("Super Mario World (USA)", identity(id).datGame)
    }

    @Test
    fun anArcadeFolderUsesItsInstalledArcadeDat() {
        import(FBNEO)
        val id = save("fbneo", "sf2.zip", EntryHash("sf2.bin", 16, "aaaaaaaa"))
        identifier.identifyAll()
        assertEquals(MatchKind.ARCADE, identity(id).kind)
        assertEquals("sf2", identity(id).arcade?.set)
    }

    @Test
    fun anArcadeFolderUsesTheInstalledDatThatRunsMostOfItsSets() {
        import(MAME_2003_PLUS, FBNEO)
        val id = save("mame", "sf2.zip", EntryHash("sf2.bin", 16, "aaaaaaaa"))
        identifier.identifyAll()
        assertEquals("sf2", identity(id).arcade?.set)
    }

    @Test
    fun aBiosInTwoArcadeFoldersIsNotAnOverlap() {
        import(FBNEO_BIOS)
        val neogeo = save("neogeo", "neogeo.zip", EntryHash("sp-s2.sp1", 16, "bbbbbbbb"))
        val fbneo = save("fbneo", "neogeo.zip", EntryHash("sp-s2.sp1", 16, "bbbbbbbb"))
        identifier.identifyAll()
        assertEquals(true, identity(neogeo).arcade?.isBios)
        assertNull(identity(neogeo).misfile)
        assertNull(identity(fbneo).misfile)
    }

    @Test
    fun aSetInTwoArcadeFoldersIsAnOverlap() {
        import(FBNEO, MAME)
        val fbneo = save("fbneo", "sf2.zip", EntryHash("sf2.bin", 16, "aaaaaaaa"))
        val mame = save("mame", "sf2.zip", EntryHash("sf2.bin", 16, "aaaaaaaa"))
        identifier.identifyAll()
        assertEquals(Misfile("mame", MisfileReason.ARCADE_OVERLAP), identity(fbneo).misfile)
        assertEquals(Misfile("fbneo", MisfileReason.ARCADE_OVERLAP), identity(mame).misfile)
    }

    @Test
    fun aDiscIsIdentifiedFromItsTracks() {
        import(PSX)
        val sheet = save("psx", "Game.cue", EntryHash("Game.cue", 300, "0000c0e5"), kind = FileKind.DISC_SHEET)
        for ((i, crc) in listOf("bbbbbbbb", "cccccccc").withIndex()) {
            val name = "Game (Track ${i + 1}).bin"
            library.files.setDisc(save("psx", name, EntryHash(name, 2352, crc)), sheet)
        }
        identifier.identifyAll()
        assertEquals(MatchKind.HASH, identity(sheet).kind)
        assertEquals("Game (USA)", identity(sheet).datGame)
        assertEquals(true, identity(sheet).disc?.complete)
    }

    @Test
    fun aDiscWithoutHashHitsFallsBackToItsName() {
        import(PSX)
        val sheet =
            save("psx", "Game (USA).cue", EntryHash("Game (USA).cue", 9, "01010101"), kind = FileKind.DISC_SHEET)
        identifier.identifyAll()
        assertEquals(MatchKind.NAME, identity(sheet).kind)
        assertEquals("Game (USA)", identity(sheet).datGame)
        assertNull(identity(sheet).disc)
    }

    @Test
    fun aDiscThatMatchesNothingIsUnknownNotUnhashed() {
        import(PSX)
        val sheet = save("psx", "Mystery.cue", EntryHash("Mystery.cue", 9, "01010101"), kind = FileKind.DISC_SHEET)
        library.files.setDisc(save("psx", "Mystery.bin", EntryHash("Mystery.bin", 2352, "dddddddd")), sheet)
        identifier.identifyAll()
        assertEquals(MatchKind.UNKNOWN, identity(sheet).kind)
    }

    @Test
    fun aMisfilePointsAtTheFolderTheUserHas() {
        import(SNES, NGPC)
        save("sfc", "other.sfc", EntryHash("other.sfc", 1024, "77777777"))
        val id = save("ngpc", "smw.ngc", EntryHash("smw.ngc", 1024, "11111111"))
        identifier.identifyAll()
        assertEquals(Misfile("sfc", MisfileReason.OTHER_PLATFORM_DAT), identity(id).misfile)
    }

    @Test
    fun dualModeGbCartsAlsoInGbcAreMisfiled() {
        import(GB, GBC)
        val gb = save("gb", "gold.gb", EntryHash("gold.gb", 4096, "55555555", cgbFlag = DUAL))
        val gbc = save("gbc", "gold.gbc", EntryHash("gold.gbc", 4096, "55555555", cgbFlag = DUAL))
        identifier.identifyAll()
        assertEquals(Misfile("gbc", MisfileReason.CROSS_FOLDER_DUPLICATE), identity(gb).misfile)
        assertNull(identity(gbc).misfile)
    }

    @Test
    fun aNewDatChangesIdentitiesWithoutRehashing() {
        val id = save("snes", "smw.sfc", EntryHash("smw.sfc", 1024, "11111111"))
        identifier.identifyAll()
        assertEquals(MatchKind.UNKNOWN, identity(id).kind)
        import(SNES)
        identifier.identifyAll()
        assertEquals(MatchKind.HASH, identity(id).kind)
    }

    @Test
    fun tracksPlaylistsAndGameFoldersHaveNoIdentity() {
        val track = save("psx", "t.bin", EntryHash("t.bin", 1, "01010101"), kind = FileKind.TRACK)
        library.identities.set(track, Identity(MatchKind.NAME))
        val playlist = save("psx", "g.m3u", kind = FileKind.PLAYLIST)
        val folder = save("ps3", "G.ps3", kind = FileKind.GAME_FOLDER)
        identifier.identifyAll()
        for (id in listOf(track, playlist, folder)) assertNull(library.identities.get(id))
    }

    private companion object {
        const val DUAL = 0x80
        const val SNES =
            """clrmamepro ( name "Nintendo - Super Nintendo Entertainment System" )
  game ( name "Super Mario World (USA)" rom ( name "Super Mario World (USA).sfc" size 1024 crc 11111111 ) )
"""
        const val NGPC =
            """clrmamepro ( name "SNK - Neo Geo Pocket Color" )
  game ( name "Sonic (World)" rom ( name "Sonic (World).ngc" size 2048 crc 33333333 ) )
"""
        const val GB =
            """clrmamepro ( name "Nintendo - Game Boy" )
  game ( name "Tetris (World)" rom ( name "Tetris (World).gb" size 4096 crc 66666666 ) )
"""
        const val GBC =
            """clrmamepro ( name "Nintendo - Game Boy Color" )
  game ( name "Pokemon - Gold Version (USA, Europe)" rom ( name "Pokemon - Gold Version (USA, Europe).gbc" size 4096 crc 55555555 ) )
"""
        const val FBNEO =
            """clrmamepro ( name "FinalBurn Neo - Arcade Games" )
  game ( name "sf2" description "Street Fighter II" year "1991" manufacturer "Capcom" rom ( name "sf2.bin" size 16 crc aaaaaaaa ) )
"""
        const val MAME_2003_PLUS =
            """clrmamepro ( name "MAME 2003-Plus" )
  game ( name "oldset" description "Old" year "1990" manufacturer "X" rom ( name "o.bin" size 16 crc 11111111 ) )
"""
        const val FBNEO_BIOS =
            """clrmamepro ( name "FinalBurn Neo - Arcade Games" )
  resource ( name "neogeo" description "Neo Geo" rom ( name "sp-s2.sp1" size 16 crc bbbbbbbb ) )
"""
        const val MAME =
            """clrmamepro ( name "MAME" )
  game ( name "sf2" description "Street Fighter II" year "1991" manufacturer "Capcom" rom ( name "sf2.bin" size 16 crc aaaaaaaa ) )
"""
        const val PSX =
            """clrmamepro ( name "Sony - PlayStation" )
  game ( name "Game (USA)" rom ( name "Game (USA).cue" size 300 crc 0000c0e5 ) rom ( name "Game (USA) (Track 1).bin" size 2352 crc bbbbbbbb ) rom ( name "Game (USA) (Track 2).bin" size 2352 crc cccccccc ) )
"""
    }
}
