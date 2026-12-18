package io.github.theprismsystem.romnibus.core.curation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.importText
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.platform.Platforms
import org.junit.After
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiscCatalogTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val dats = DatStore(openDatabase(driver), TestClock())
    private val catalog = DatDiscCatalog(dats)
    private val psx = Platforms.all.getValue("psx")

    @After
    fun close() = driver.close()

    private fun import(
        name: String,
        vararg games: String,
    ) {
        val body =
            games.mapIndexed { i, game ->
                "game (\n\tname \"$game\"\n\trom ( name \"$game.bin\" size 1 crc %08x )\n)\n".format(i + 1)
            }
        dats.importText("clrmamepro (\n\tname \"$name\"\n)\n\n" + body.joinToString(""), DatSource.DATA_PACK, name)
    }

    @Test
    fun discNumbersOfASetComeFromTheDat() {
        import(
            "Sony - PlayStation",
            "Game (USA) (Disc 1)",
            "Game (USA) (Disc 2)",
            "Game (USA) (Disc 3)",
            "Game (Europe) (Disc 1)",
            "Game (USA) (Rev 1) (Disc 1)",
        )
        assertEquals(setOf(1, 2, 3), catalog.discs(psx, "Game (USA)"))
        assertEquals(setOf(1, 2, 3), catalog.discs(psx, "game (usa)"))
        assertEquals(setOf(1), catalog.discs(psx, "Game (USA) (Rev 1)"))
    }

    @Test
    fun aSetTheDatDoesNotHaveIsNull() {
        import("Sony - PlayStation", "Game (USA)", "Other (USA) (Disc 1)")
        import("Sega - Saturn", "Missing (USA) (Disc 1)", "Missing (USA) (Disc 2)")
        assertNull(catalog.discs(psx, "Game (USA)"))
        assertNull(catalog.discs(psx, "Missing (USA)"))
        assertNull(catalog.discs(Platforms.all.getValue("mame"), "Game (USA)"))
    }
}
