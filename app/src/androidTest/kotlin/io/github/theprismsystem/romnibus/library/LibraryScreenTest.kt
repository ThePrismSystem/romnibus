package io.github.theprismsystem.romnibus.library

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.Display
import android.view.KeyEvent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.toSize
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.theprismsystem.romnibus.DemoLibrary
import io.github.theprismsystem.romnibus.MainActivity
import io.github.theprismsystem.romnibus.PanelActivity
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.awaitWindowFocus
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.library.LibraryRoot
import io.github.theprismsystem.romnibus.core.library.LibraryScanner
import io.github.theprismsystem.romnibus.core.view.Column
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.KeyboardGrid
import io.github.theprismsystem.romnibus.core.view.LibraryRows
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.LibraryView
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.Panel
import io.github.theprismsystem.romnibus.core.view.ScreenMode
import io.github.theprismsystem.romnibus.core.view.ViewInput
import io.github.theprismsystem.romnibus.saveCapture
import io.github.theprismsystem.romnibus.shell.MenuAction
import io.github.theprismsystem.romnibus.shell.Overlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class LibraryScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ApplicationProvider.getApplicationContext<RomnibusApp>()
    private val small =
        app
            .getSystemService(DisplayManager::class.java)
            .displays
            .first { it.displayId != Display.DEFAULT_DISPLAY }
            .displayId
    private lateinit var root: LibraryRoot

    @Before
    fun setUp() {
        app.rootsOffered = true
        app.shell.close()
        closeKeyboard()
        root = DemoLibrary.seed(app)
        app.libraryView.send(ViewInput.SetScreens(ScreenMode.AUTO))
        app.libraryView.send(ViewInput.HidePanel(false))
        app.libraryView.send(ViewInput.Search(""))
        app.libraryView.send(ViewInput.ChoosePanel(Panel.DETAILS))
        Column.entries.filter { it in screen().state.hidden }.forEach {
            app.libraryView.send(ViewInput.ToggleColumn(it))
        }
        app.libraryView.send(ViewInput.ChoosePlatform(SNES))
        await("the SNES rows") { screen().tab?.pool == SNES && screen().rows.size == SNES_FILES }
    }

    // The view applies inputs on its own thread, which Compose's idling doesn't track, so each switch is awaited.
    private fun choosePanel(panel: Panel) {
        app.libraryView.send(ViewInput.ChoosePanel(panel))
        await("the $panel panel") { screen().state.panel == panel }
        compose.waitForIdle()
    }

    private fun awaitDetailsOf(title: String) =
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodes(hasTestTag("details-title") and hasText(title)).fetchSemanticsNodes().isNotEmpty()
        }

    // The keyboard lives in the view, not in a screen, so one a test leaves open would take the next test's keys.
    private fun closeKeyboard() {
        if (screen().keyboard != null) app.libraryView.send(ViewInput.Press(PadButton.B))
        await("the keyboard to close") { screen().keyboard == null }
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync {
            listOf(Stage.RESUMED, Stage.PAUSED, Stage.STARTED, Stage.STOPPED, Stage.CREATED)
                .flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }
                .forEach(Activity::finish)
        }
        await("every activity to close") { activities<Activity>().isEmpty() }
        app.shell.close()
        closeKeyboard()
        app.libraryView.send(ViewInput.Search(""))
        DemoLibrary.clear(app, root)
        shell("settings put system font_scale 1.0")
    }

    @Test
    fun showsTheSeededLibrary() {
        open()
        val tab = checkNotNull(screen().tab)
        compose.onNode(hasTestTag("band")).assert(hasAnyDescendant(hasText("${tab.files} files", substring = true)))
        screen().rows.take(FIRST_ROWS).forEach { row ->
            compose.onNode(hasTestTag("row-${row.fileId}")).assertIsDisplayed().assert(hasText(row.title))
        }
        compose.onNode(hasText("Game 1 of $SNES_FILES")).assertIsDisplayed()
        capture("library", "library")
        capture("panels", "details")
    }

    @Test
    fun dPadMovesTheHighlighter() {
        val main = open()
        val rows = screen().rows
        await("the first row in focus") { screen().state.focused == rows[0].fileId }
        compose.onNode(hasTestTag("row-${rows[0].fileId}")).assert(isFocused())
        press(main, KeyEvent.KEYCODE_DPAD_DOWN)
        await("the second row in focus") { screen().state.focused == rows[1].fileId }
        compose.onNode(hasTestTag("row-${rows[1].fileId}")).assert(isFocused())
        compose.onNode(hasTestTag("row-${rows[0].fileId}")).assert(!isFocused())
        compose.onNode(hasText("Game 2 of $SNES_FILES")).assertIsDisplayed()
        capture("library", "library-focus")
    }

    @Test
    fun aTogglesAndHoldingASelectsARange() {
        val main = open()
        val rows = screen().rows
        await("the first row in focus") { screen().state.focused == rows[0].fileId }
        key(main, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A)
        press(main, KeyEvent.KEYCODE_DPAD_DOWN)
        press(main, KeyEvent.KEYCODE_DPAD_DOWN)
        key(main, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A)
        await("three rows selected") { screen().state.selected == rows.take(3).map { it.fileId }.toSet() }
        rows.take(3).forEach { compose.onNode(hasTestTag("row-${it.fileId}")).assert(isSelected()) }
        compose.onNode(hasTestTag("row-${rows[3].fileId}")).assert(!isSelected())
        compose.onNode(hasTestTag("band")).assert(hasAnyDescendant(hasText("3 selected", substring = true)))
        capture("library", "library-selection")
        press(main, KeyEvent.KEYCODE_BUTTON_A)
        await("the third row cleared") { screen().state.selected.size == 2 }
        compose.onNode(hasTestTag("row-${rows[2].fileId}")).assert(!isSelected())
    }

    @Test
    fun l1AndR1SwitchPlatforms() {
        val main = open()
        val tabs = screen().tabs
        val at = tabs.indexOfFirst { it.pool == SNES }
        val next = tabs[(at + 1) % tabs.size]
        press(main, KeyEvent.KEYCODE_BUTTON_R1)
        await("the next platform") { screen().tab?.pool == next.pool && screen().rows.isNotEmpty() }
        compose.onNode(hasTestTag("band")).assert(hasAnyDescendant(hasText(next.label)))
        screen().rows.take(1).forEach { compose.onNode(hasTestTag("row-${it.fileId}")).assertIsDisplayed() }
        capture("library", "library-${next.pool}")
        press(main, KeyEvent.KEYCODE_BUTTON_L1)
        await("SNES again") { screen().tab?.pool == SNES }
        compose.onNode(hasTestTag("band")).assert(hasAnyDescendant(hasText(tabs[at].label)))
    }

    @Test
    fun searchNarrowsTheRows() {
        open()
        val rows = screen().rows
        choosePanel(Panel.FILTER)
        compose.onNode(hasTestTag("search")).performTextInput("golf")
        await("the search") { screen().state.search == "golf" && screen().rows.size < rows.size }
        val golf = screen().rows
        assertTrue(golf.isNotEmpty() && golf.all { "golf" in it.title.lowercase() })
        golf.forEach { compose.onNode(hasTestTag("row-${it.fileId}")).assertIsDisplayed() }
        compose.onNode(hasTestTag("row-${rows.first { "golf" !in it.title.lowercase() }.fileId}")).assertDoesNotExist()
        capture("library", "library-search")
        capture("panels", "filter")
    }

    @Test
    fun hidingAColumnRemovesIt() {
        open()
        compose.onNode(hasTestTag("header-${Column.REGION}")).assertIsDisplayed()
        choosePanel(Panel.FILTER)
        compose.onNode(hasTestTag("column-${Column.REGION}")).performScrollTo().performClick()
        await("Region hidden") { Column.REGION in screen().state.hidden }
        compose.onNode(hasTestTag("header-${Column.REGION}")).assertDoesNotExist()
        compose.onNode(hasTestTag("header-${Column.GAME}")).assertIsDisplayed()
        capture("library", "library-no-region")
        compose.onNode(hasTestTag("column-${Column.REGION}")).performScrollTo().performClick()
        await("Region shown") { Column.REGION !in screen().state.hidden }
        compose.onNode(hasTestTag("header-${Column.REGION}")).assertIsDisplayed()
    }

    @Test
    fun detailsFollowTheFocusedRow() {
        val main = open()
        val rows = screen().rows
        await("the first row in focus") { screen().state.focused == rows[0].fileId }
        awaitDetailsOf(rows[0].title)
        compose.onNode(hasTestTag("details")).assert(hasAnyDescendant(hasText(rows[0].relPath)))
        press(main, KeyEvent.KEYCODE_DPAD_DOWN)
        await("the second row in focus") { screen().state.focused == rows[1].fileId }
        awaitDetailsOf(rows[1].title)
        val unmatched = rows.first { !it.matched }
        app.libraryView.send(ViewInput.FocusRow(unmatched.fileId))
        awaitDetailsOf(unmatched.title)
        compose.onNode(hasTestTag("details")).assert(hasAnyDescendant(hasText("No DAT entry matches")))
        capture("panels", "details-unmatched")
    }

    @Test
    fun aFailedJobCanBeRetried() {
        // Queued, held and failed before the job service starts, so nothing runs it meanwhile.
        val id = app.engine.enqueue("scan", BatchId.random(), LibraryScanner(app.storage, app.library).plan())
        app.engine.pause(id)
        app.journal.failJob(id, 0, "The SD card was taken out")
        open()
        choosePanel(Panel.JOBS)
        compose.onNode(hasTestTag("job-$id")).assertIsDisplayed().assert(hasText("The SD card was taken out"))
        capture("panels", "jobs-failed")
        compose.onNode(hasTestTag("retry-$id")).performClick()
        await("the job back in the queue") { app.journal.job(id)?.state != JobState.FAILED }
        await("the job to finish") { app.journal.job(id)?.state == JobState.DONE }
    }

    @Test
    fun rowsStayTallEnoughAtFontScaleTwo() {
        shell("settings put system font_scale 2.0")
        open()
        compose.waitForIdle()
        val density = app.resources.displayMetrics.density
        val rows = compose.onAllNodes(tagged("row-")).fetchSemanticsNodes()
        assertTrue(rows.isNotEmpty())
        // The last row can be cut off by the bottom of the list, so its laid-out height is what's checked.
        rows.forEach { assertTrue(it.size.height / density >= ROW_DP, "a row ${it.size.height}px tall") }
        capture("library", "library-font-scale-2.0")
        // Semantics rebuild a title's text layout outside the real one, so whether a title is cut off is read from where
        // it sits: wholly inside its row.
        val bounds = { node: SemanticsNode -> Rect(node.positionInRoot, node.size.toSize()) }
        compose.onAllNodes(tagged("title-"), useUnmergedTree = true).fetchSemanticsNodes().forEach { title ->
            val id = title.config[SemanticsProperties.TestTag].removePrefix("title-")
            val row = bounds(rows.single { it.config[SemanticsProperties.TestTag] == "row-$id" })
            assertEquals(bounds(title), row.intersect(bounds(title)), "title $id cut off")
        }
    }

    @Test
    fun typingWithTheControllerFillsTheSearch() {
        val main = open()
        choosePanel(Panel.FILTER)
        compose.onNodeWithTag("search").performSemanticsAction(SemanticsActions.RequestFocus)
        val panel = activities<PanelActivity>().single()
        press(panel, KeyEvent.KEYCODE_BUTTON_A)
        await("the keyboard") { screen().keyboard != null }
        compose.onNodeWithTag("keyboard").assertIsDisplayed()
        // Down from "q" to "a", type it, then left twice to "l" and type that, all from the panel screen.
        listOf(
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_BUTTON_A,
        ).forEach { press(panel, it) }
        await("the search to read al") { screen().state.search == "al" }
        compose.onNodeWithTag("keyboard-text").assert(hasText("al"))
        capture("panels", "keyboard")
        capture("library", "keyboard-table")
        // The D-pad put the field in focus a while ago; that alone mustn't raise the system keyboard, on either display.
        assertFalse("mInputShown=true" in shellOutput("dumpsys input_method"), "the system keyboard opened on focus")
        press(main, KeyEvent.KEYCODE_BUTTON_START)
        await("the keyboard to close") { screen().keyboard == null }
        assertEquals("al", screen().state.search)
        assertTrue(screen().rows.isNotEmpty())
        assertTrue(screen().rows.all { "al" in it.title.lowercase() })
    }

    @Test
    fun theKeyboardDocksUnderTheTableOnOneScreen() {
        app.libraryView.send(ViewInput.SetScreens(ScreenMode.ONE))
        val main = open(panels = null)
        // On one screen every key goes to the table, so the actions menu opens the keyboard.
        press(main, KeyEvent.KEYCODE_BUTTON_SELECT)
        await("the actions menu") { app.shell.overlay.value is Overlay.Actions }
        repeat(app.shell.actions().indexOf(MenuAction.SEARCH)) { press(main, KeyEvent.KEYCODE_DPAD_DOWN) }
        press(main, KeyEvent.KEYCODE_BUTTON_A)
        await("the keyboard") { screen().keyboard != null }
        compose.onNodeWithTag("keyboard").assertIsDisplayed()
        press(main, KeyEvent.KEYCODE_BUTTON_Y)
        await("a space") { screen().state.search == " " }
        capture("library", "keyboard-one-screen")
        press(main, KeyEvent.KEYCODE_BUTTON_B)
        await("the keyboard to close") { screen().keyboard == null }
        assertEquals("", screen().state.search)
    }

    @Test
    fun theFocusedKeyStaysInViewAtFontScaleTwo() {
        shell("settings put system font_scale 2.0")
        open()
        // A job running under the panels takes their body's room too. Nothing runs it: the screens are open already.
        val id = app.engine.enqueue("scan", BatchId.random(), LibraryScanner(app.storage, app.library).plan())
        try {
            app.engine.pause(id)
            app.journal.moveJob(id, setOf(JobState.PAUSED), JobState.RUNNING)
            await("the running job's strip") {
                app.shell.jobs.value.current
                    ?.id == id
            }
            app.libraryView.send(ViewInput.OpenKeyboard)
            // Up twice from "q" reaches Space, and right twice Done, the key furthest down.
            listOf(
                PadButton.UP,
                PadButton.UP,
                PadButton.RIGHT,
                PadButton.RIGHT,
            ).forEach { app.libraryView.send(ViewInput.Press(it)) }
            await("Done in focus") {
                screen().keyboard?.let { it.row == KeyboardGrid.ROWS.lastIndex && it.column == 2 } ==
                    true
            }
            compose.waitForIdle()
            val done = compose.onNodeWithTag("key-done").fetchSemanticsNode()
            val panels = compose.onNodeWithTag("panels").fetchSemanticsNode().boundsInRoot
            assertEquals(done.size.height.toFloat(), done.boundsInRoot.height, 1f)
            assertTrue(done.boundsInRoot.bottom <= panels.bottom, "Done below the panel screen")
            capture("panels", "keyboard-font-scale-2.0")
        } finally {
            app.journal.failJob(id, 0, "Stopped by the test")
        }
    }

    @Test
    fun onOneScreenTheControllerWorksThePanelBesideTheTable() {
        app.libraryView.send(ViewInput.SetScreens(ScreenMode.ONE))
        val main = open(panels = null)
        choosePanel(Panel.FILTER)
        press(main, KeyEvent.KEYCODE_BUTTON_X)
        await("the panel to have the keys") { screen().area == InputArea.PANEL }
        val inPanel = isFocused() and hasAnyAncestor(hasTestTag("side-panel"))
        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(inPanel).fetchSemanticsNodes().isNotEmpty() }
        // The rows lie to the left; the D-pad stays in the panel while it has the keys.
        repeat(LEFT_PRESSES) { press(main, KeyEvent.KEYCODE_DPAD_LEFT) }
        compose.waitForIdle()
        compose.onNode(inPanel).assertExists()
        val focused = screen().state.focused
        press(main, KeyEvent.KEYCODE_BUTTON_B)
        await("the table to have the keys") { screen().area == InputArea.TABLE }
        press(main, KeyEvent.KEYCODE_DPAD_DOWN)
        await("the next row") { screen().state.focused != focused }
    }

    @Test
    fun onOneScreenTheSheetOpensWhenThePanelsHaveTheKeys() {
        shell("settings put system font_scale 2.0")
        app.libraryView.send(ViewInput.SetScreens(ScreenMode.ONE))
        val main = open(panels = null)
        compose.onNodeWithTag("bottom-sheet").assertIsDisplayed()
        compose.onNodeWithTag("details").assertDoesNotExist()
        press(main, KeyEvent.KEYCODE_BUTTON_X)
        val details = hasTestTag("details") and hasAnyAncestor(hasTestTag("bottom-sheet"))
        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(details).fetchSemanticsNodes().isNotEmpty() }
        capture("library", "bottom-sheet-open-font-scale-2.0")
        // The open sheet still leaves the focused row whole above it.
        val row = compose.onNodeWithTag("row-${screen().state.focused}").fetchSemanticsNode()
        assertEquals(row.size.height.toFloat(), row.boundsInRoot.height, 1f)
        press(main, KeyEvent.KEYCODE_BUTTON_B)
        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(hasTestTag("details")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun aReopenedAppLooksTheSame() {
        val main = open()
        await("the first row in focus") { screen().state.focused == screen().rows[0].fileId }
        repeat(SCROLLED_TO) { press(main, KeyEvent.KEYCODE_DPAD_DOWN) }
        press(main, KeyEvent.KEYCODE_BUTTON_A)
        // Every title a DAT names has a parenthesis; the two unmatched file names don't.
        app.libraryView.send(ViewInput.Search("("))
        await("the search") { screen().state.search == "(" }
        val kept = checkNotNull(screen().state.focused)
        compose.onNode(hasTestTag("table-rows")).performScrollToIndex(screen().rows.indexOfFirst { it.fileId == kept })
        await("the scroll to settle") { screen().state.firstVisible == kept }
        val saved = screen().state
        main.finishAndRemoveTask()
        await("the table to close") { activities<MainActivity>().isEmpty() && activities<PanelActivity>().isEmpty() }
        // A new view on the same store, as a process Android killed starts with. The screens open on it before it has
        // read anything, and restore what it reads.
        val original = app.libraryView
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        try {
            val rebuilt = LibraryView(LibraryRows(app.library), app.viewStore, scope)
            app.libraryView = rebuilt
            open()
            await("the rebuilt view") {
                rebuilt.screen.value.loaded &&
                    rebuilt.screen.value.rows
                        .isNotEmpty()
            }
            with(rebuilt.screen.value.state) {
                assertEquals(saved.platform, platform)
                assertEquals(saved.search, search)
                assertEquals(saved.selected, selected)
                assertEquals(saved.focused, focused)
                assertEquals(saved.firstVisible, firstVisible)
            }
            compose.waitForIdle()
            val list = compose.onNode(hasTestTag("table-rows")).fetchSemanticsNode().boundsInRoot
            val row = compose.onNode(hasTestTag("row-$kept"))
            assertEquals(list.top, row.fetchSemanticsNode().boundsInRoot.top, 1f)
            row.assert(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)).assertIsSelected()
            capture("library", "library-reopened")
        } finally {
            app.libraryView = original
            scope.cancel()
        }
    }

    /** Opens the table on the large screen and the panels on the small one, and gives the table's activity. */
    private fun open(panels: Int? = small): MainActivity {
        val intent = Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle())
        await("the table and the panels") {
            activities<MainActivity>(Stage.RESUMED).map(::displayOf) == listOf(Display.DEFAULT_DISPLAY) &&
                activities<PanelActivity>().map(::displayOf) == listOfNotNull(panels)
        }
        val main = activities<MainActivity>().single()
        awaitWindowFocus(main)
        compose.waitForIdle()
        return main
    }

    private fun screen(): LibraryScreen = app.libraryView.screen.value

    private fun tagged(prefix: String) =
        SemanticsMatcher("tag starts with $prefix") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
        }

    /** Sends one [action] of [code] to [activity], as a controller would while its window has the keys. */
    private fun key(
        activity: Activity,
        action: Int,
        code: Int,
    ) = instrumentation.runOnMainSync { activity.window.decorView.dispatchKeyEvent(KeyEvent(action, code)) }

    private fun press(
        activity: Activity,
        code: Int,
    ) {
        key(activity, KeyEvent.ACTION_DOWN, code)
        key(activity, KeyEvent.ACTION_UP, code)
    }

    /** Saves the node tagged [tag] for the visual check, named for the edition on screen. */
    private fun capture(
        tag: String,
        name: String,
    ) {
        compose.waitForIdle()
        val night =
            app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        compose.onNode(hasTestTag(tag)).saveCapture("$name-${if (night) "night" else "day"}")
    }

    private inline fun <reified T : Activity> activities(vararg stages: Stage = LIVE): List<T> {
        var found = emptyList<T>()
        instrumentation.runOnMainSync {
            found =
                stages
                    .flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }
                    .filterIsInstance<T>()
                    .filterNot { it.isFinishing }
        }
        return found
    }

    private fun displayOf(activity: Activity) = ContextCompat.getDisplayOrDefault(activity).displayId

    private fun await(
        what: String,
        condition: () -> Boolean,
    ) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (!condition()) {
            check(SystemClock.uptimeMillis() < deadline) { "timed out waiting for $what" }
            SystemClock.sleep(POLL_MILLIS)
        }
    }

    // Reading the output to its end waits for the command to finish.
    private fun shell(command: String) {
        shellOutput(command)
    }

    private fun shellOutput(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use {
            it.readBytes().decodeToString()
        }

    private companion object {
        const val SNES = "snes"

        // Ten USA titles, four Japanese ones in the sfc folder, and two files no DAT lists.
        const val SNES_FILES = 16
        const val FIRST_ROWS = 3
        const val SCROLLED_TO = 5
        const val ROW_DP = 48f
        const val TIMEOUT_MILLIS = 30_000L
        const val LEFT_PRESSES = 3
        const val POLL_MILLIS = 50L
        val LIVE = arrayOf(Stage.PRE_ON_CREATE, Stage.CREATED, Stage.STARTED, Stage.RESUMED, Stage.PAUSED)
    }
}
