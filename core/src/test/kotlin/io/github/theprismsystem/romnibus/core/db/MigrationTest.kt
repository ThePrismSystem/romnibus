package io.github.theprismsystem.romnibus.core.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.ImportResult
import io.github.theprismsystem.romnibus.core.dat.importBytes
import io.github.theprismsystem.romnibus.core.library.LibraryStore
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.view.ViewState
import io.github.theprismsystem.romnibus.core.view.ViewStateStore
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class MigrationTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun aVersionOneDatabaseGainsTheDatTables() {
        val copy = File("src/main/sqldelight/databases/1.db").copyTo(tmp.root.resolve("journal.db"))
        // A plain driver, so nothing is created: the migration alone has to add the tables.
        JdbcSqliteDriver("jdbc:sqlite:${copy.path}").use { driver ->
            RomnibusDatabase.Schema.migrate(driver, 1, RomnibusDatabase.Schema.version)
            val store = DatStore(openDatabase(driver), TestClock())
            val info =
                checkNotNull(javaClass.getResourceAsStream("/dat/snes_small.dat")).use {
                    store.importBytes(it.readBytes(), DatSource.DATA_PACK)
                }
            assertEquals(13, (info as ImportResult.Imported).info.games)
        }
    }

    @Test
    fun aVersionOneDatabaseGainsTheLibraryTables() {
        val copy = File("src/main/sqldelight/databases/1.db").copyTo(tmp.root.resolve("library.db"))
        JdbcSqliteDriver("jdbc:sqlite:${copy.path}").use { driver ->
            RomnibusDatabase.Schema.migrate(driver, 1, RomnibusDatabase.Schema.version)
            val store = LibraryStore(openDatabase(driver), TestClock())
            val root = store.roots.add(Ref("/roms"), "primary")
            assertEquals(listOf(root), store.roots.all())
        }
    }

    @Test
    fun aVersionOneDatabaseGainsTheViewState() {
        val copy = File("src/main/sqldelight/databases/1.db").copyTo(tmp.root.resolve("view.db"))
        JdbcSqliteDriver("jdbc:sqlite:${copy.path}").use { driver ->
            RomnibusDatabase.Schema.migrate(driver, 1, RomnibusDatabase.Schema.version)
            val store = ViewStateStore(openDatabase(driver))
            store.save(ViewState(platform = "snes"))
            assertEquals(ViewState(platform = "snes"), store.load())
        }
    }
}
