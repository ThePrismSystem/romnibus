package io.github.theprismsystem.romnibus.core.view

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.library.LibraryFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import java.util.Collections
import java.util.Properties
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryViewTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val store = ViewStateStore(openDatabase(driver))
    private val source = FakeSource()

    @After
    fun close() = driver.close()

    // The view runs in backgroundScope, whose work advanceUntilIdle leaves alone; runCurrent runs it.
    private fun TestScope.view() = LibraryView(source, store, backgroundScope, StandardTestDispatcher(testScheduler))

    private fun LibraryView.sendAll(vararg inputs: ViewInput) = inputs.forEach(::send)

    private fun press(vararg buttons: PadButton) =
        buttons.flatMap { listOf(ViewInput.Press(it), ViewInput.Release(it)) }.toTypedArray()

    private fun LibraryView.titles() = screen.value.rows.map { it.title }

    @Test
    fun theFirstTabOpensWithItsRows() =
        runTest {
            val view = view()
            runCurrent()
            val screen = view.screen.value
            assertEquals("snes", screen.tab?.pool)
            assertEquals(listOf("snes", "gba", "psx"), screen.tabs.map { it.pool })
            assertEquals(listOf("Alpha (Europe)", "Alpha (USA)", "Bravo (USA)", "Charlie (Japan)"), view.titles())
            assertEquals(0, screen.focus)
            assertEquals(InputArea.TABLE, screen.area)
            assertEquals(Hints.of(InputArea.TABLE, hasSelection = false), screen.hints)
        }

    @Test
    fun rowsLoadOncePerPlatform() =
        runTest {
            val view = view()
            view.sendAll(
                *press(PadButton.DOWN, PadButton.DOWN, PadButton.UP),
                ViewInput.Search("a"),
                ViewInput.Search(""),
                ViewInput.ToggleQuick(QuickFilter.MATCHED),
            )
            runCurrent()
            assertEquals(1, source.rowCalls["snes"])
            assertEquals(1, source.platformCalls)
            assertEquals(1, view.screen.value.focus)
        }

    @Test
    fun workRunsOnTheGivenDispatcher() {
        val executor = Executors.newSingleThreadExecutor { Thread(it, WORK_THREAD) }
        val scope = CoroutineScope(SupervisorJob())
        try {
            val view = LibraryView(source, store, scope, executor.asCoroutineDispatcher())
            runBlocking {
                withTimeout(TIMEOUT_MILLIS) { view.screen.first { it.rows.isNotEmpty() } }
                view.send(ViewInput.Press(PadButton.R1))
                withTimeout(TIMEOUT_MILLIS) { view.screen.first { it.tab?.pool == "gba" } }
                withTimeout(TIMEOUT_MILLIS) { while (store.load().platform != "gba") yield() }
            }
            assertTrue(
                source.threads.isNotEmpty() && source.threads.all { it.startsWith(WORK_THREAD) },
                "${source.threads}",
            )
        } finally {
            scope.cancel()
            executor.shutdown()
        }
    }

    @Test
    fun theKeyboardSearchesAsTheUserTypes() =
        runTest {
            val view = view()
            view.send(ViewInput.OpenKeyboard)
            runCurrent()
            assertEquals(InputArea.KEYBOARD, view.screen.value.area)
            assertEquals(Hints.of(InputArea.KEYBOARD, hasSelection = false), view.screen.value.hints)
            // Down from "q" to "a" and type it, then left twice to "l" and type that.
            view.sendAll(*press(PadButton.DOWN, PadButton.A, PadButton.LEFT, PadButton.LEFT, PadButton.A))
            runCurrent()
            assertEquals(
                "al",
                view.screen.value.keyboard
                    ?.text,
            )
            assertEquals("al", view.screen.value.state.search)
            assertEquals(setOf("Alpha (USA)", "Alpha (Europe)"), view.titles().toSet())
            // A scan finishing while the user types leaves the keyboard open.
            view.refresh()
            runCurrent()
            assertEquals(
                "al",
                view.screen.value.keyboard
                    ?.text,
            )
            view.sendAll(*press(PadButton.START))
            runCurrent()
            assertNull(view.screen.value.keyboard)
            assertEquals(InputArea.TABLE, view.screen.value.area)
            assertEquals("al", view.screen.value.state.search)
        }

    @Test
    fun cancellingTheKeyboardRestoresTheSearch() =
        runTest {
            val view = view()
            view.sendAll(ViewInput.Search("bravo"), ViewInput.OpenKeyboard, *press(PadButton.X, PadButton.X))
            runCurrent()
            assertEquals("bra", view.screen.value.state.search)
            view.sendAll(*press(PadButton.B))
            runCurrent()
            assertNull(view.screen.value.keyboard)
            assertEquals("bravo", view.screen.value.state.search)
            assertEquals(listOf("Bravo (USA)"), view.titles())
        }

    @Test
    fun shouldersSwitchPlatformsAndPanelsWithWrapAround() =
        runTest {
            val view = view()

            fun after(button: PadButton): LibraryScreen {
                view.sendAll(*press(button))
                runCurrent()
                return view.screen.value
            }
            assertEquals("gba", after(PadButton.R1).tab?.pool)
            assertEquals("psx", after(PadButton.R1).tab?.pool)
            assertEquals("snes", after(PadButton.R1).tab?.pool)
            assertEquals("psx", after(PadButton.L1).tab?.pool)
            assertEquals(Panel.JOBS, after(PadButton.L2).state.panel)
            assertEquals(Panel.DETAILS, after(PadButton.R2).state.panel)
            assertEquals(Panel.FILTER, after(PadButton.R2).state.panel)
            view.send(ViewInput.Area(InputArea.PANEL))
            assertEquals("snes", after(PadButton.R1).tab?.pool)
            assertEquals(InputArea.PANEL, view.screen.value.area)
        }

    @Test
    fun switchingPlatformClearsTheSelection() =
        runTest {
            val view = view()
            view.sendAll(*press(PadButton.A, PadButton.DOWN))
            runCurrent()
            assertEquals(setOf(3L), view.screen.value.state.selected)
            assertEquals(1, view.screen.value.focus)
            view.sendAll(*press(PadButton.R1, PadButton.DOWN, PadButton.A, PadButton.L1))
            runCurrent()
            assertEquals(
                "snes",
                view.screen.value.tab
                    ?.pool,
            )
            assertEquals(emptySet(), view.screen.value.state.selected)
            assertEquals(0, view.screen.value.focus)
        }

    @Test
    fun searchAndQuickFiltersNarrowTheRows() =
        runTest {
            val view = view()
            view.sendAll(*press(PadButton.DOWN, PadButton.DOWN), ViewInput.Search("O"))
            runCurrent()
            assertEquals(listOf("Alpha (Europe)", "Bravo (USA)"), view.titles())
            assertEquals(1, view.screen.value.focus)
            view.sendAll(ViewInput.Search(""), ViewInput.ToggleQuick(QuickFilter.UNMATCHED))
            runCurrent()
            assertEquals(listOf("Charlie (Japan)"), view.titles())
            assertEquals(0, view.screen.value.focus)
            assertEquals(4L, view.screen.value.state.focused)
        }

    @Test
    fun menuButtonsBecomeCommands() =
        runTest {
            val view = view()
            val commands = mutableListOf<ViewCommand>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { view.commands.collect { commands += it } }
            view.sendAll(*press(PadButton.SELECT, PadButton.START, PadButton.X, PadButton.B))
            view.sendAll(ViewInput.Area(InputArea.PANEL), *press(PadButton.B, PadButton.A, PadButton.SELECT))
            runCurrent()
            assertEquals(
                listOf(
                    ViewCommand.ACTIONS,
                    ViewCommand.PRIMARY,
                    ViewCommand.PANELS,
                    ViewCommand.LEAVE,
                    ViewCommand.TABLE,
                    ViewCommand.ACTIONS,
                ),
                commands,
            )
            assertEquals(emptySet(), view.screen.value.state.selected)
        }

    @Test
    fun everyChangeIsSaved() =
        runTest {
            val view = view()
            view.sendAll(
                *press(PadButton.DOWN),
                ViewInput.SwapScreens,
                ViewInput.SetButtons(ButtonLayout.STANDARD),
                ViewInput.ChoosePanel(Panel.JOBS),
                ViewInput.HidePanel(true),
                ViewInput.SetScreens(ScreenMode.ONE),
                ViewInput.ToggleColumn(Column.SIZE),
                ViewInput.SetSort(listOf(SortKey(Column.SIZE, descending = true))),
                ViewInput.Scrolled(1),
            )
            runCurrent()
            val saved = store.load()
            assertEquals(view.screen.value.state, saved)
            assertEquals(
                ViewState(
                    platform = "snes",
                    panel = Panel.JOBS,
                    sort = listOf(SortKey(Column.SIZE, descending = true)),
                    hidden = setOf(Column.SIZE),
                    focused = 2,
                    firstVisible = 1,
                    swapped = true,
                    screens = ScreenMode.ONE,
                    buttons = ButtonLayout.STANDARD,
                    panelHidden = true,
                ),
                saved,
            )
            view.sendAll(ViewInput.ToggleColumn(Column.SIZE), ViewInput.FocusRow(4))
            runCurrent()
            assertEquals(emptySet(), store.load().hidden)
            assertEquals(4L, store.load().focused)
        }

    @Test
    fun aReopenedViewLooksTheSame() =
        runTest {
            val first = view()
            first.sendAll(
                ViewInput.ChoosePlatform("gba"),
                ViewInput.Search("e"),
                *press(PadButton.DOWN, PadButton.A),
                ViewInput.Scrolled(10),
            )
            runCurrent()
            val second = view()
            runCurrent()
            val screen = second.screen.value
            assertEquals("gba", screen.tab?.pool)
            assertEquals("e", screen.state.search)
            assertEquals(setOf(11L), screen.state.selected)
            assertEquals(1, screen.focus)
            assertEquals(10L, screen.state.firstVisible)
            assertEquals(first.screen.value.state, screen.state)
        }

    @Test
    fun aSavedStateNamingGoneThingsFallsBack() =
        runTest {
            store.save(ViewState(platform = "n64", selected = setOf(99), focused = 99, firstVisible = 98))
            val gone = view()
            runCurrent()
            assertEquals(
                "snes",
                gone.screen.value.tab
                    ?.pool,
            )
            assertEquals(emptySet(), gone.screen.value.state.selected)
            assertEquals(0, gone.screen.value.focus)
            assertNull(gone.screen.value.state.firstVisible)
            store.save(ViewState(platform = "gba", selected = setOf(10, 99), focused = 99, firstVisible = 99))
            val partly = view()
            runCurrent()
            assertEquals(
                "gba",
                partly.screen.value.tab
                    ?.pool,
            )
            assertEquals(setOf(10L), partly.screen.value.state.selected)
            assertEquals(0, partly.screen.value.focus)
            assertNull(partly.screen.value.state.firstVisible)
        }

    @Test
    fun refreshPicksUpNewRows() =
        runTest {
            val view = view()
            runCurrent()
            source.rows.getValue("snes") += row(5, "Aardvark (USA)")
            source.tabs += tab("n64")
            view.refresh()
            runCurrent()
            assertEquals("Aardvark (USA)", view.titles().first())
            assertEquals(1, view.screen.value.focus)
            assertTrue(
                view.screen.value.tabs
                    .any { it.pool == "n64" },
            )
            assertEquals(2, source.rowCalls["snes"])
        }

    @Test
    fun anEmptyLibraryOpensWithNothingToShow() =
        runTest {
            source.tabs.clear()
            val view = view()
            view.sendAll(
                *press(PadButton.R1, PadButton.DOWN, PadButton.A, PadButton.Y),
                ViewInput.ChoosePlatform("snes"),
            )
            runCurrent()
            val screen = view.screen.value
            assertNull(screen.tab)
            assertEquals(emptyList(), screen.rows)
            assertNull(screen.focus)
            assertNull(screen.state.platform)
            assertEquals(emptyMap(), source.rowCalls)
        }

    @Test
    fun theScreenSaysWhenItHasLoaded() =
        runTest {
            val view = view()
            assertEquals(false, view.screen.value.loaded)
            runCurrent()
            assertEquals(true, view.screen.value.loaded)
        }

    @Test
    fun quickFilterCountsCoverTheWholeTab() =
        runTest {
            val view = view()
            view.send(ViewInput.ToggleQuick(QuickFilter.MATCHED))
            runCurrent()
            val screen = view.screen.value
            assertEquals(3, screen.rows.size)
            assertEquals(
                mapOf(QuickFilter.MATCHED to 3, QuickFilter.UNMATCHED to 1, QuickFilter.MISFILED to 0),
                screen.counts,
            )
            assertEquals(screen.rows.map(LibraryTable::letterOf), screen.letters)
        }

    @Test
    fun aViewWhoseStateCantBeSavedKeepsWorking() =
        runTest {
            driver.execute(null, "DROP TABLE view_state", 0)
            val view = view()
            view.sendAll(*press(PadButton.DOWN))
            runCurrent()
            assertEquals(
                "snes",
                view.screen.value.tab
                    ?.pool,
            )
            assertEquals(1, view.screen.value.focus)
        }

    @Test
    fun rowsThatFailToLoadLeaveTheViewWhereItWas() =
        runTest {
            source.failing += "gba"
            val view = view()
            view.sendAll(*press(PadButton.R1, PadButton.DOWN))
            runCurrent()
            assertEquals(
                "snes",
                view.screen.value.tab
                    ?.pool,
            )
            assertEquals(1, view.screen.value.focus)
        }

    @Test
    fun aViewWhoseTabsCantBeReadOpensEmptyAndRecovers() =
        runTest {
            source.tabsFail = true
            val view = view()
            runCurrent()
            assertEquals(true, view.screen.value.loaded)
            assertEquals(emptyList(), view.screen.value.tabs)
            source.tabsFail = false
            view.refresh()
            runCurrent()
            assertEquals(
                "snes",
                view.screen.value.tab
                    ?.pool,
            )
        }

    private class FakeSource : RowSource {
        val tabs = mutableListOf(tab("snes"), tab("gba"), tab("psx"))
        val rows =
            mutableMapOf(
                "snes" to
                    mutableListOf(
                        row(1, "Bravo (USA)"),
                        row(2, "Alpha (USA)"),
                        row(3, "Alpha (Europe)"),
                        row(4, "Charlie (Japan)", matched = false),
                    ),
                "gba" to mutableListOf(row(10, "Delta (USA)"), row(11, "Echo (USA)")),
                "psx" to mutableListOf(row(20, "Foxtrot (USA)")),
            )
        var platformCalls = 0
        val failing = mutableSetOf<String>()
        var tabsFail = false
        val rowCalls = mutableMapOf<String, Int>()
        val threads: MutableList<String> = Collections.synchronizedList(mutableListOf())

        override fun platforms(): List<PlatformTab> {
            platformCalls++
            threads += Thread.currentThread().name
            check(!tabsFail) { "Can't read the platforms" }
            return tabs.toList()
        }

        override fun rows(pool: String): List<LibraryRow> {
            rowCalls.merge(pool, 1, Int::plus)
            check(pool !in failing) { "Can't read $pool" }
            threads += Thread.currentThread().name
            return rows[pool].orEmpty().toList()
        }

        override fun tracks(sheetId: Long): List<LibraryFile> = emptyList()
    }

    private companion object {
        const val WORK_THREAD = "romnibus-work"
        const val TIMEOUT_MILLIS = 10_000L

        fun tab(pool: String) = PlatformTab(pool, pool.uppercase(), PlatformLines.lineOf(pool), 1, 1)

        fun row(
            id: Long,
            title: String,
            matched: Boolean = true,
        ) = LibraryRow(
            fileId = id,
            rootId = 1,
            folder = "snes",
            relPath = "$title.sfc",
            kind = FileKind.ROM,
            container = Container.RAW,
            hashes = null,
            title = title,
            matched = matched,
            regions = emptyList(),
            languages = emptyList(),
            size = id,
            remark = null,
            identity = null,
        )
    }
}
