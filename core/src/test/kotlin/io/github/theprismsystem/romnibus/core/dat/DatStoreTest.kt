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
    private val store = DatStore(openDatabase(driver), clock)

    @After
    fun close() = driver.close()

    private fun fixture(name: String): InputStream = checkNotNull(javaClass.getResourceAsStream("/dat/$name"))

    private fun importText(
        text: String,
        source: DatSource = DatSource.IMPORTED,
    ) = store.import(text.byteInputStream(), source)

    private fun importSnes() = fixture("snes_small.dat").use { store.import(it, DatSource.DATA_PACK) }

    private fun clrMamePro(
        version: String,
        vararg games: Pair<String, String>,
    ) = """clrmamepro ( name "Test" version "$version" )""" +
        games.joinToString("") { (game, crc) -> """ game ( name "$game" rom ( name "$game.bin" size 16 crc $crc ) )""" }

    @Test
    fun importStoresGamesAndRoms() {
        val info = importSnes()
        assertEquals(DatInfo(SNES, "2026.11.14", DatSource.DATA_PACK, clock.millis(), 13), info)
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
        assertEquals(listOf(DatInfo("Test", "2", DatSource.IMPORTED, clock.millis(), 1)), store.dats())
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
        assertFailsWith<IOException> { store.import(failing, DatSource.IMPORTED) }
        assertEquals("1", store.dats().single().version)
        assertEquals("Old Game", store.findRoms(RomQuery(crc32 = "00000001", size = 16)).single().gameName)
        assertTrue(store.findRoms(RomQuery(crc32 = "00000064", size = 16)).isEmpty())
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
    fun gameByTitleUsesTheNormalizedTitle() {
        importSnes()
        val key = normalizeTitle(parseName("Super Mario World (U) [!].smc").title)
        // Several games share the key; the first in DAT order wins.
        assertEquals("Super Mario World (Europe)", store.gameByTitle(SNES, key))
        assertNull(store.gameByTitle(SNES, "no such game"))
        assertNull(store.gameByTitle("No such DAT", key))
    }

    @Test
    fun anEmptyTitleKeyFindsNothing() {
        importText(clrMamePro("1", "(Unknown)" to "00000001"))
        assertNull(store.gameByTitle("Test", ""))
    }

    @Test
    fun aHashInTwoGamesResolvesToTheFirstInDatOrder() {
        importText(clrMamePro("1", "Game (Rev 1)" to "0000abcd", "Game (Rev 2)" to "0000abcd"))
        val hits = store.findRoms(RomQuery(crc32 = "0000abcd", size = 16))
        assertEquals(listOf("Game (Rev 1)", "Game (Rev 2)"), hits.map { it.gameName })
    }

    private companion object {
        const val SNES = "Nintendo - Super Nintendo Entertainment System"
        const val SHA1 = "0123456789abcdef0123456789abcdef01234567"
    }
}
