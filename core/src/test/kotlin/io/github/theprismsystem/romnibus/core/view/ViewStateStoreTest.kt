package io.github.theprismsystem.romnibus.core.view

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import org.junit.After
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals

class ViewStateStoreTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val db = openDatabase(driver)
    private val store = ViewStateStore(db)

    @After
    fun close() = driver.close()

    private val everyField =
        ViewState(
            platform = "snes",
            panel = Panel.FILTER,
            sort = listOf(SortKey(Column.SIZE, descending = true)),
            hidden = setOf(Column.LANGUAGE),
            quick = setOf(QuickFilter.MISFILED),
            search = "zelda",
            selected = setOf(3, 5),
            focused = 5,
            firstVisible = 2,
            swapped = true,
            screens = ScreenMode.ONE,
            buttons = ButtonLayout.STANDARD,
            panelHidden = true,
        )

    private fun stored() = db.viewQueries.viewState().executeAsOne()

    private fun write(json: String) = db.viewQueries.saveViewState(json)

    @Test
    fun aSavedStateLoadsBackTheSame() {
        store.save(everyField)
        assertEquals(everyField, store.load())
    }

    @Test
    fun noSavedStateGivesTheDefaults() = assertEquals(ViewState(), store.load())

    @Test
    fun unreadableJsonGivesTheDefaults() {
        write("{\"platform\":")
        assertEquals(ViewState(), store.load())
        write("{\"panel\":\"nowhere\"}")
        assertEquals(ViewState(), store.load())
    }

    @Test
    fun anUnknownFieldIsIgnored() {
        write("{\"platform\":\"gba\",\"later\":true}")
        assertEquals(ViewState(platform = "gba"), store.load())
    }

    @Test
    fun theJsonFormatIsPinned() {
        store.save(everyField)
        assertEquals(
            "{\"platform\":\"snes\",\"panel\":\"filter\",\"sort\":[{\"column\":\"size\",\"descending\":true}]," +
                "\"hidden\":[\"language\"],\"quick\":[\"misfiled\"],\"search\":\"zelda\",\"selected\":[3,5]," +
                "\"focused\":5,\"firstVisible\":2,\"swapped\":true,\"screens\":\"one\",\"buttons\":\"standard\"," +
                "\"panelHidden\":true}",
            stored(),
        )
        store.save(ViewState())
        assertEquals("{}", stored())
    }
}
