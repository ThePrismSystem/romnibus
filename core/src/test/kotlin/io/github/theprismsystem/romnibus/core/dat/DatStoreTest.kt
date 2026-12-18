package io.github.theprismsystem.romnibus.core.dat

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.names.normalizeTitle
import io.github.theprismsystem.romnibus.core.names.parseName
import org.junit.After
import java.io.IOException
import java.io.InputStream
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DatStoreTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val clock = TestClock()
    private val db = openDatabase(driver)
    private val store = DatStore(db, clock, chunkGames = CHUNK)

    @After
    fun close() = driver.close()

    private fun fixture(name: String): InputStream = checkNotNull(javaClass.getResourceAsStream("/dat/$name"))

    private fun importText(
        text: String,
        source: DatSource = DatSource.IMPORTED,
    ) = store.importText(text, source)

    private val snesBytes by lazy { fixture("snes_small.dat").use { it.readBytes() } }

    private fun importSnes() = (store.importBytes(snesBytes, DatSource.DATA_PACK) as ImportResult.Imported).info

    /** A DAT named [name] with [count] games, each holding one ROM whose CRC32 is its number plus [crcBase]. */
    private fun generated(
        count: Int,
        version: String = "1",
        name: String = "Big",
        crcBase: Int = 0,
    ): ByteArray =
        (
            """clrmamepro ( name "$name" version "$version" )""" +
                (0 until count).joinToString("") {
                    """ game ( name "Game $it" rom ( name "g$it.bin" size 16 crc ${"%08x".format(
                        it + crcBase,
                    )} ) )"""
                }
        ).toByteArray()

    /** A stream of [bytes] that fails once [limit] bytes have been read, as a pulled card or a kill would. */
    private fun failingAfter(
        bytes: ByteArray,
        limit: Int,
    ): InputStream =
        object : InputStream() {
            var position = 0

            override fun read(): Int {
                if (position == limit) throw IOException("card removed")
                return if (position < bytes.size) bytes[position++].toInt() and 0xff else -1
            }
        }

    private fun offsetOfGame(
        bytes: ByteArray,
        index: Int,
    ) = String(bytes).indexOf(""" game ( name "Game $index" """)

    private fun gameCount(name: String) =
        driver
            .executeQuery(null, "SELECT count(*) FROM dat_game WHERE name = '$name'", { cursor ->
                cursor.next()
                app.cash.sqldelight.db.QueryResult
                    .Value(cursor.getLong(0)!!)
            }, 0)
            .value

    private fun longOf(sql: String) =
        driver
            .executeQuery(null, sql, { cursor ->
                cursor.next()
                app.cash.sqldelight.db.QueryResult
                    .Value(cursor.getLong(0)!!)
            }, 0)
            .value

    private fun rowCount(table: String) =
        driver
            .executeQuery(null, "SELECT count(*) FROM $table", { cursor ->
                cursor.next()
                app.cash.sqldelight.db.QueryResult
                    .Value(cursor.getLong(0)!!)
            }, 0)
            .value

    private fun clrMamePro(
        version: String,
        vararg games: Pair<String, String>,
    ) = """clrmamepro ( name "Test" version "$version" )""" +
        games.joinToString("") { (game, crc) -> """ game ( name "$game" rom ( name "$game.bin" size 16 crc $crc ) )""" }

    @Test
    fun importStoresGamesAndRoms() {
        val info = importSnes()
        assertEquals(DatInfo(SNES, "2026.11.14", DatSource.DATA_PACK, clock.millis(), 13, sha256Of(snesBytes)), info)
        assertEquals(listOf(info), store.dats())
    }

    @Test
    fun findRomsMatchesRawThenRequiresSizeForCrc() {
        importSnes()
        val hit = store.findRoms(RomQuery(crc32 = "b19ed489", size = 524288)).single()
        assertEquals(SNES, hit.datName)
        assertEquals("Super Mario World (USA)", hit.gameName)
        assertEquals("Super Mario World (USA).sfc", hit.romName)
        assertTrue(store.findRoms(RomQuery(crc32 = "b19ed489", size = 1)).isEmpty())
        assertTrue(store.findRoms(RomQuery(crc32 = "b19ed489")).isEmpty())
    }

    @Test
    fun findRomsPrefersSha1() {
        importSnes()
        val hits =
            store.findRoms(
                RomQuery(sha1 = "6b47bb75d16514b6a476aa0c73a683a2a4c18765", crc32 = "00000000", size = 1),
            )
        assertEquals("Super Mario World (USA)", hits.single().gameName)
    }

    @Test
    fun md5IsTriedWhenSha1Misses() {
        importSnes()
        val hits = store.findRoms(RomQuery(sha1 = "0".repeat(40), md5 = "cdd3c8c37322978ca8669b34bc89c804"))
        assertEquals("Super Mario World (USA)", hits.single().gameName)
    }

    @Test
    fun eachDatKeepsItsOwnBestHashMatch() {
        // An FBNeo-style DAT lists only the CRC; another DAT lists the same ROM with its SHA-1.
        importText("""clrmamepro ( name "Own" ) game ( name "Own Game" rom ( name "a.bin" size 16 crc 0000abcd ) )""")
        importText(
            """clrmamepro ( name "Other" ) game ( name "Other Game" """ +
                """rom ( name "a.bin" size 16 crc 0000abcd sha1 $SHA1 ) )""",
        )
        val hits = store.findRoms(RomQuery(sha1 = SHA1, crc32 = "0000abcd", size = 16))
        assertEquals(listOf("Own" to "Own Game", "Other" to "Other Game"), hits.map { it.datName to it.gameName })
    }

    @Test
    fun withinADatTheBestHashWins() {
        importText(
            """clrmamepro ( name "D" ) game ( name "By SHA-1" rom ( name "a" size 16 crc 0000abcd sha1 $SHA1 ) )""" +
                """ game ( name "By CRC" rom ( name "b" size 16 crc 0000abcd ) )""",
        )
        val hits = store.findRoms(RomQuery(sha1 = SHA1, crc32 = "0000abcd", size = 16))
        assertEquals(listOf("By SHA-1"), hits.map { it.gameName })
    }

    @Test
    fun reimportReplacesThePreviousVersion() {
        importText(clrMamePro("1", "Old Game" to "00000001"))
        clock.advance(java.time.Duration.ofDays(1))
        val info = importText(clrMamePro("2", "New Game" to "00000002"))
        assertEquals(listOf(info), store.dats())
        assertEquals("2", info.version)
        assertEquals(info, store.dats().single())
        assertTrue(store.findRoms(RomQuery(crc32 = "00000001", size = 16)).isEmpty())
        assertEquals("New Game", store.findRoms(RomQuery(crc32 = "00000002", size = 16)).single().gameName)
    }

    @Test
    fun aFailedImportKeepsThePreviousVersion() {
        importText(clrMamePro("1", "Old Game" to "00000001"))
        val many = clrMamePro("2", *Array(500) { "Game $it" to "%08x".format(it + 100) }).toByteArray()
        val failing =
            object : InputStream() {
                var position = 0

                override fun read(): Int {
                    if (position == many.size / 2) throw IOException("card removed")
                    return many[position++].toInt()
                }
            }
        assertFailsWith<IOException> { store.import(failing, DatSource.IMPORTED, sha256Of(many)) }
        assertEquals("1", store.dats().single().version)
        assertEquals("Old Game", store.findRoms(RomQuery(crc32 = "00000001", size = 16)).single().gameName)
        assertTrue(store.findRoms(RomQuery(crc32 = "00000064", size = 16)).isEmpty())
    }

    @Test
    fun aKilledImportResumesWhereItStopped() {
        val bytes = generated(1_200)
        val sha256 = sha256Of(bytes)
        assertFailsWith<IOException> {
            store.import(
                failingAfter(bytes, offsetOfGame(bytes, 700)),
                DatSource.IMPORTED,
                sha256,
            )
        }
        assertNull(store.active("Big"))
        val firstGame = longOf("SELECT id FROM dat_game WHERE name = 'Game 0'")
        val result = store.import(bytes.inputStream(), DatSource.IMPORTED, sha256)
        assertEquals(1_200, (result as ImportResult.Imported).info.games)
        // The committed chunk was kept, not written again.
        assertEquals(firstGame, longOf("SELECT id FROM dat_game WHERE name = 'Game 0'"))
        assertEquals(1L, gameCount("Game 0"))
        assertEquals(1L, gameCount("Game 499"))
        assertEquals(1L, gameCount("Game 1199"))
        assertEquals(1_200L, rowCount("dat_game"))
    }

    @Test
    fun lookupsSeeThePreviousVersionUntilTheSwap() {
        importText(clrMamePro("1", "Old Game" to "0000000a"))
        val second = generated(CHUNK * 2, version = "2", name = "Test", crcBase = 0x1000)
        val failing = failingAfter(second, offsetOfGame(second, CHUNK + 10))
        assertFailsWith<IOException> { store.import(failing, DatSource.IMPORTED, sha256Of(second)) }
        assertEquals("Old Game", store.findRoms(RomQuery(crc32 = "0000000a", size = 16)).single().gameName)
        assertTrue(store.findRoms(RomQuery(crc32 = "00001000", size = 16)).isEmpty())
        assertEquals(listOf("1"), store.dats().map { it.version })
    }

    @Test
    fun anOfficialDatImportedLaterRetiresThePackDatUnderTheOtherName() {
        store.importText(clrMamePro("pack", "Pack Game" to "00000002"), DatSource.DATA_PACK, LIBRETRO_PCE)
        store.importText(clrMamePro("official", "Official Game" to "00000001"), DatSource.IMPORTED, OFFICIAL_PCE)
        assertNull(store.active(LIBRETRO_PCE))
        assertEquals(listOf(OFFICIAL_PCE), store.dats().map { it.name })
        assertEquals(0L, gameCount("Pack Game"))
    }

    @Test
    fun aPackDatStaysOutWhileAnOfficialDatHoldsTheOtherName() {
        store.importText(clrMamePro("official", "Official Game" to "00000001"), DatSource.IMPORTED, OFFICIAL_PCE)
        val pack = clrMamePro("pack", "Pack Game" to "00000002").toByteArray()
        assertEquals(
            ImportResult.KeptImported(LIBRETRO_PCE),
            store.importBytes(pack, DatSource.DATA_PACK, LIBRETRO_PCE),
        )
        assertEquals(listOf(OFFICIAL_PCE), store.dats().map { it.name })
    }

    @Test
    fun anImportedDatLeavesOtherPlatformsPackDatsAlone() {
        store.importText(clrMamePro("pack", "Pack Game" to "00000002"), DatSource.DATA_PACK, LIBRETRO_PCE)
        store.importText(
            clrMamePro("official", "Official Game" to "00000001"),
            DatSource.IMPORTED,
            "Nintendo - Game Boy",
        )
        assertEquals(DatSource.DATA_PACK, store.active(LIBRETRO_PCE)?.source)
    }

    @Test
    fun aDataPackDatNeverReplacesAnImportedOne() {
        importText(clrMamePro("official", "Official Game" to "00000001"))
        val pack = clrMamePro("pack", "Pack Game" to "00000002").toByteArray()
        assertEquals(ImportResult.KeptImported("Test"), store.importBytes(pack, DatSource.DATA_PACK))
        assertEquals(DatSource.IMPORTED, store.active("Test")?.source)
        assertEquals("official", store.active("Test")?.version)
        assertEquals(1L, rowCount("dat"))
    }

    @Test
    fun aKilledDataPackImportLeavesNothingOnceTheUserImports() {
        // A pack import killed partway, then the user imports the official DAT of that name.
        val pack = generated(1_200, name = "Test")
        assertFailsWith<IOException> {
            store.import(failingAfter(pack, offsetOfGame(pack, 700)), DatSource.DATA_PACK, sha256Of(pack))
        }
        importText(clrMamePro("official", "Official Game" to "00000001"))
        assertEquals(1L, rowCount("dat"))
        assertEquals(1L, rowCount("dat_game"))
        // A later pack import of those bytes is kept out and leaves nothing behind either.
        assertEquals(ImportResult.KeptImported("Test"), store.importBytes(pack, DatSource.DATA_PACK))
        assertEquals(1L, rowCount("dat"))
        assertEquals(1L, rowCount("dat_game"))
    }

    @Test
    fun anImportedDatReplacesADataPackOne() {
        importText(clrMamePro("pack", "Pack Game" to "00000002"), DatSource.DATA_PACK)
        importText(clrMamePro("official", "Official Game" to "00000001"))
        assertEquals(DatSource.IMPORTED, store.active("Test")?.source)
        assertTrue(store.findRoms(RomQuery(crc32 = "00000002", size = 16)).isEmpty())
    }

    @Test
    fun aNameOverrideReplacesTheHeaderName() {
        val xml = """<?xml version="1.0"?><mame><game name="m"><rom name="a" size="1" crc="00000001"/></game></mame>"""
        store.importText(xml, DatSource.DATA_PACK, name = "MAME 2003-Plus")
        assertEquals("m", store.gameByName("MAME 2003-Plus", "m")?.name)
    }

    @Test
    fun theCategoryIsStored() {
        val xml =
            """<?xml version="1.0"?><datafile><header><name>Official</name></header>
            <game name="Game (USA) (Demo)"><category>Demos</category><rom name="a" size="1" crc="00000001"/></game>
            <game name="Other (USA)"><rom name="b" size="1" crc="00000002"/></game></datafile>"""
        importText(xml)
        val demo = checkNotNull(store.gameByName("Official", "Game (USA) (Demo)"))
        assertEquals("Demos", demo.category)
        assertEquals("Demos", store.game(demo.id).category)
        assertNull(store.gameByName("Official", "Other (USA)")?.category)
    }

    @Test
    fun aReplacedDatLeavesNoRows() {
        importText(clrMamePro("1", "Old Game" to "00000001", "Older Game" to "00000003"))
        importText(clrMamePro("2", "New Game" to "00000002"))
        assertEquals(1L, rowCount("dat"))
        assertEquals(1L, rowCount("dat_game"))
        assertEquals(1L, rowCount("dat_rom"))
    }

    @Test
    fun theSameBytesTwiceKeepOneDat() {
        val text = clrMamePro("1", "Game" to "00000001")
        importText(text)
        importText(text)
        assertEquals(1, store.dats().size)
        assertEquals(1L, rowCount("dat_game"))
    }

    @Test
    fun removeDeletesGamesAndRoms() {
        importSnes()
        assertTrue(store.remove(SNES))
        assertTrue(store.dats().isEmpty())
        assertTrue(store.findRoms(RomQuery(crc32 = "b19ed489", size = 524288)).isEmpty())
        assertFalse(store.remove(SNES))
    }

    @Test
    fun aDatWithoutANameIsRefused() {
        assertFailsWith<IllegalArgumentException> {
            importText(
                """<?xml version="1.0"?><mame><machine name="m">""" +
                    """<rom name="a" size="1" crc="00000001"/></machine></mame>""",
            )
        }
        assertTrue(store.dats().isEmpty())
    }

    @Test
    fun gamesByTitleUseTheNormalizedTitle() {
        importSnes()
        val key = normalizeTitle(parseName("Super Mario World (U) [!].smc").title)
        val games = store.gamesByTitle(SNES, key)
        assertEquals("Super Mario World (Europe)", games.first())
        assertTrue(games.size > 1 && games.all { normalizeTitle(parseName(it).title) == key })
        assertTrue(store.gamesByTitle(SNES, "no such game").isEmpty())
        assertTrue(store.gamesByTitle("No such DAT", key).isEmpty())
    }

    @Test
    fun anEmptyTitleKeyFindsNothing() {
        importText(clrMamePro("1", "(Unknown)" to "00000001"))
        assertTrue(store.gamesByTitle("Test", "").isEmpty())
    }

    @Test
    fun aHashInTwoGamesResolvesToTheFirstInDatOrder() {
        importText(clrMamePro("1", "Game (Rev 1)" to "0000abcd", "Game (Rev 2)" to "0000abcd"))
        val hits = store.findRoms(RomQuery(crc32 = "0000abcd", size = 16))
        assertEquals(listOf("Game (Rev 1)", "Game (Rev 2)"), hits.map { it.gameName })
    }

    private companion object {
        const val LIBRETRO_PCE = "NEC - PC Engine - TurboGrafx 16"
        const val OFFICIAL_PCE = "NEC - PC Engine - TurboGrafx-16"
        const val CHUNK = 500

        const val SNES = "Nintendo - Super Nintendo Entertainment System"
        const val SHA1 = "0123456789abcdef0123456789abcdef01234567"
    }
}
