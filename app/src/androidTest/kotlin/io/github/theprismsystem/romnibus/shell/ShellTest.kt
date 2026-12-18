package io.github.theprismsystem.romnibus.shell

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.KeyEvent
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.theprismsystem.romnibus.DemoLibrary
import io.github.theprismsystem.romnibus.LibraryScans
import io.github.theprismsystem.romnibus.MainActivity
import io.github.theprismsystem.romnibus.PanelActivity
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.awaitWindowFocus
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.library.LibraryRoot
import io.github.theprismsystem.romnibus.core.library.LibraryScanner
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.ScreenInfo
import io.github.theprismsystem.romnibus.core.view.ScreenMode
import io.github.theprismsystem.romnibus.core.view.ViewInput
import io.github.theprismsystem.romnibus.saveCapture
import io.github.theprismsystem.romnibus.shell.MenuAction
import io.github.theprismsystem.romnibus.shell.Overlay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class ShellTest {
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
    private var root: LibraryRoot? = null

    @Before
    fun setUp() {
        app.rootsOffered = true
        app.shell.close()
        resetView()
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
        resetView()
        app.shell.unreachable.value = emptySet()
        app.screens = DisplayScreens(app)
        app.resumeAsked = true
        root?.let { DemoLibrary.clear(app, it) }
        shell("settings put system font_scale 1.0")
    }

    @Test
    fun thePanelsOpenOnTheSmallScreen() {
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
    }

    @Test
    fun openedOnTheSmallScreenTheTableMovesToTheLargeOne() {
        launchMain(small)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        assertEquals(1, activities<PanelActivity>().size)
    }

    @Test
    fun aTableTheSystemMovesToTheSmallScreenGoesBack() {
        // Opened on the small screen, the table starts itself again on the large one, so its intent names that display.
        launchMain(small)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        val table = activities<MainActivity>().single()
        // As the AYN menu does, Android moves the table's task to the small screen and starts the table again there.
        shell("am display move-stack ${table.taskId} $small")
        await("the table to start again") { activities<MainActivity>().none { it === table } }
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        assertEquals(emptySet(), app.shell.unreachable.value)
    }

    @Test
    fun theControllerMovesBetweenTheTableAndThePanels() {
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        val main = activities<MainActivity>().single()
        val panel = activities<PanelActivity>().single()
        awaitWindowFocus(main)
        press(main, KeyEvent.KEYCODE_BUTTON_X)
        await("the panels to have the keys") {
            hasFocus(panel) && app.libraryView.screen.value.area == InputArea.PANEL
        }
        press(panel, KeyEvent.KEYCODE_BUTTON_B)
        await("the table to have the keys") { hasFocus(main) && app.libraryView.screen.value.area == InputArea.TABLE }
    }

    @Test
    fun aPanelScreenStillClosingAsTheTableOpensIsReplacedOnceItCloses() {
        // The panel screen a closed table took with it can stop only after a new table has placed itself.
        app.shell.panelsOn.value = small
        launchMain(Display.DEFAULT_DISPLAY)
        await("the table") { activities<MainActivity>(Stage.RESUMED).isNotEmpty() }
        instrumentation.waitForIdleSync()
        assertEquals(emptyList(), activities<PanelActivity>())
        app.shell.panelsOn.value = null
        app.shell.panelsClosed.tryEmit(Unit)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
    }

    @Test
    fun swappingMovesTheTableToTheSmallScreen() {
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        app.libraryView.send(ViewInput.SwapScreens)
        awaitPlaced(table = small, panels = Display.DEFAULT_DISPLAY)
        assertEquals(emptySet(), app.shell.unreachable.value)
    }

    @Test
    fun aSwapLeavesThePanelsInViewAndTheKeysWithTheTable() {
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        app.libraryView.send(ViewInput.SwapScreens)
        awaitPlaced(table = small, panels = Display.DEFAULT_DISPLAY)
        // Handing the keys back to the table mustn't bring the launcher up over the panels on the other display.
        await("the panels in view and the keys with the table") {
            activities<PanelActivity>(Stage.RESUMED).map(::displayOf) == listOf(Display.DEFAULT_DISPLAY) &&
                activities<MainActivity>().singleOrNull()?.let(::hasFocus) == true
        }
    }

    @Test
    fun aCoveredPanelScreenStillMovesWithASwap() {
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        // Another app over the panel screen, as when the user opens a browser there to copy a key.
        app.startActivity(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            ActivityOptions.makeBasic().setLaunchDisplayId(small).toBundle(),
        )
        try {
            await("the panel screen covered") { activities<PanelActivity>(Stage.STOPPED).isNotEmpty() }
            app.libraryView.send(ViewInput.SwapScreens)
            awaitPlaced(table = small, panels = Display.DEFAULT_DISPLAY)
            assertEquals(emptySet(), app.shell.unreachable.value)
        } finally {
            shell("am force-stop com.android.settings")
        }
    }

    @Test
    fun oneScreenModePutsThePanelsBesideTheTable() {
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        app.libraryView.send(ViewInput.SetScreens(ScreenMode.ONE))
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = null)
        compose.onNodeWithTag(SIDE_PANEL).assertIsDisplayed()
    }

    @Test
    fun losingTheSecondDisplayFoldsThePanelsIn() {
        root = DemoLibrary.seed(app)
        val screens = FakeScreens(runBlocking { DisplayScreens(app).screens().first() })
        app.screens = screens
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        app.libraryView.send(ViewInput.Search("a"))
        await("the search to apply") { app.libraryView.screen.value.rows.size > 2 }
        val chosen =
            app.libraryView.screen.value.rows[1]
                .fileId
        app.libraryView.send(ViewInput.FocusRow(chosen))
        await("the row to take focus") { app.libraryView.screen.value.state.focused == chosen }
        capture("library", "two-screens-table")
        capture("panels", "two-screens-panels")
        screens.current.value = screens.current.value.filter { it.id != small }
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = null)
        compose.onNodeWithTag(SIDE_PANEL).assertIsDisplayed()
        capture("library", "one-screen")
        assertEquals("a", app.libraryView.screen.value.state.search)
        assertEquals(chosen, app.libraryView.screen.value.state.focused)
    }

    @Test
    fun fontScaleTwoOnOneScreenUsesABottomSheet() {
        root = DemoLibrary.seed(app)
        shell("settings put system font_scale 2.0")
        app.libraryView.send(ViewInput.SetScreens(ScreenMode.ONE))
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = null)
        compose.waitUntil(
            TIMEOUT_MILLIS,
        ) { compose.onAllNodes(hasTag(BOTTOM_SHEET)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(SIDE_PANEL).assertDoesNotExist()
        capture("library", "one-screen-font-scale-2")
    }

    @Test
    fun backAtTheTableKeepsTheJobRunning() {
        root = DemoLibrary.seed(app)
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        val id = runBlocking { LibraryScans(app).scan() }
        val main = activities<MainActivity>().single()
        instrumentation.runOnMainSync { main.onBackPressedDispatcher.onBackPressed() }
        // Back moves the table behind other apps; it doesn't close it, and the job goes on.
        await("the table to go to the back") { activities<MainActivity>(Stage.STOPPED) == listOf(main) }
        assertEquals(false, app.journal.job(id)?.state in setOf(JobState.PAUSED, JobState.FAILED))
        awaitState(id, JobState.DONE)
    }

    @Test
    fun theControllerDrivesTheTableAfterThePanelsOpen() {
        root = DemoLibrary.seed(app)
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        await("the rows") { app.libraryView.screen.value.rows.size > 2 }
        val main = activities<MainActivity>().single()
        awaitWindowFocus(main)
        val before = app.libraryView.screen.value.state.focused
        // A key sent just as the focus moves can be dropped on the way, so it's sent until one arrives.
        await("the table's cursor to move") {
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            app.libraryView.screen.value.state.focused != before
        }
    }

    @Test
    fun closingTheTableClosesThePanels() {
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        val main = activities<MainActivity>().single()
        instrumentation.runOnMainSync { main.finishAndRemoveTask() }
        await("the panels to close") { activities<PanelActivity>().isEmpty() }
    }

    @Test
    fun aDisplayThatRefusesTheAppLeavesThePanelsBesideTheTable() {
        val large = runBlocking { DisplayScreens(app).screens().first() }.single { it.isDefault }
        app.screens = FakeScreens(listOf(large, large.copy(id = REFUSING, widthPx = 1240, isDefault = false)))
        launchMain(Display.DEFAULT_DISPLAY)
        await("the panels beside the table") {
            compose.onAllNodes(hasTag(SIDE_PANEL)).fetchSemanticsNodes().isNotEmpty()
        }
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = null)
    }

    @Test
    fun sleepLeavesThePanelsWhereTheyAre() {
        val screens = FakeScreens(runBlocking { DisplayScreens(app).screens().first() })
        app.screens = screens
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        val panel = activities<PanelActivity>().single()
        val awake = screens.current.value
        screens.current.value = awake.map { it.copy(isOn = false) }
        instrumentation.waitForIdleSync()
        assertEquals(false, panel.isFinishing)
        screens.current.value = awake
        instrumentation.waitForIdleSync()
        assertEquals(listOf(panel), activities<PanelActivity>())
    }

    @Test
    fun aButtonReleasedUnderTheMenuIsReleasedInTheTable() {
        root = DemoLibrary.seed(app)
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        await("the rows") { app.libraryView.screen.value.rows.size > 2 }
        val main = activities<MainActivity>().single()
        // The keys act where the window last given focus is, which is the table once the panel screen hands it back.
        awaitWindowFocus(main)
        val first =
            app.libraryView.screen.value.rows[0]
                .fileId
        app.libraryView.send(ViewInput.FocusRow(first))
        await("the first row to take focus") { app.libraryView.screen.value.state.focused == first }
        key(main, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A)
        await("the row to be selected") { app.libraryView.screen.value.state.selected.size == 1 }
        press(main, KeyEvent.KEYCODE_BUTTON_SELECT)
        await("the actions menu to open") { app.shell.overlay.value is Overlay.Actions }
        key(main, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A)
        press(main, KeyEvent.KEYCODE_BUTTON_B)
        await("the actions menu to close") { app.shell.overlay.value == null }
        press(main, KeyEvent.KEYCODE_DPAD_DOWN)
        press(main, KeyEvent.KEYCODE_DPAD_DOWN)
        val third =
            app.libraryView.screen.value.rows[2]
                .fileId
        await("the cursor to reach the third row") { app.libraryView.screen.value.state.focused == third }
        // A still held would have selected every row the cursor passed.
        assertEquals(setOf(first), app.libraryView.screen.value.state.selected)
    }

    @Test
    fun theResumePromptListsJobsLeftRunning() {
        root = DemoLibrary.seed(app)
        val id = leftRunning()
        launchMain(Display.DEFAULT_DISPLAY)
        compose.waitUntil(
            TIMEOUT_MILLIS,
        ) { compose.onAllNodes(hasTag(RESUME_PROMPT)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText(SCAN_NAME) and hasClickAction()).assertIsDisplayed()
        compose.onNodeWithTag(RESUME_PROMPT).assert(hasAnyAncestor(hasTestTag(TABLE)))
        capture("library", "resume-prompt")
        assertEquals(JobState.RUNNING, app.journal.job(id)?.state)
        compose.onNode(hasText(CONTINUE) and hasClickAction()).performClick()
        awaitState(id, JobState.DONE)
    }

    @Test
    fun pausingInThePromptKeepsTheJobPaused() {
        root = DemoLibrary.seed(app)
        val id = leftRunning()
        launchMain(Display.DEFAULT_DISPLAY)
        compose.waitUntil(
            TIMEOUT_MILLIS,
        ) { compose.onAllNodes(hasTag(RESUME_PROMPT)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText(SCAN_NAME) and hasClickAction()).performClick()
        compose.onNode(hasText(CONTINUE) and hasClickAction()).performClick()
        await("the prompt to close") { app.shell.overlay.value == null }
        awaitState(id, JobState.PAUSED)
        app.engine.resume(id)
        app.jobRunner.start(onIdle = {})
        awaitState(id, JobState.DONE)
    }

    @Test
    fun theActionsMenuWorksWithButtons() {
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        val main = activities<MainActivity>().single()
        awaitWindowFocus(main)
        press(main, KeyEvent.KEYCODE_BUTTON_SELECT)
        await("the actions menu to open") { app.shell.overlay.value is Overlay.Actions }
        // The menu opens on the screen with the keys, so it's found even when the other screen isn't really there.
        compose.onNode(hasTag("actions-menu") and hasAnyAncestor(hasTag("library"))).assertIsDisplayed()
        compose.onNode(hasTag("actions-menu") and hasAnyAncestor(hasTag("panels"))).assertDoesNotExist()
        capture("library", "actions-menu")
        repeat(app.shell.actions().indexOf(MenuAction.ONE_SCREEN)) { press(main, KeyEvent.KEYCODE_DPAD_DOWN) }
        press(main, KeyEvent.KEYCODE_BUTTON_A)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = null)
        assertEquals(null, app.shell.overlay.value)
    }

    @Test
    fun withThePanelsHiddenTheActionsMenuTakesTheirColumn() {
        launchMain(Display.DEFAULT_DISPLAY)
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = small)
        app.libraryView.send(ViewInput.SetScreens(ScreenMode.ONE))
        awaitPlaced(table = Display.DEFAULT_DISPLAY, panels = null)
        app.libraryView.send(ViewInput.HidePanel(true))
        await("the panels to hide") { app.libraryView.screen.value.state.panelHidden }
        press(activities<MainActivity>().single(), KeyEvent.KEYCODE_BUTTON_SELECT)
        await("the actions menu to open") { app.shell.overlay.value is Overlay.Actions }
        compose.waitForIdle()
        val table = compose.onNodeWithTag(TABLE).fetchSemanticsNode().boundsInRoot
        val menu = compose.onNodeWithTag("actions-menu").fetchSemanticsNode().boundsInRoot
        assertEquals(table.top, menu.top, 1f)
        assertEquals(table.bottom, menu.bottom, 1f)
        capture("library", "actions-menu-one-screen")
    }

    /** Sends one [action] of [code] to [activity], as a controller would while its window has the keys. */
    private fun key(
        activity: Activity,
        action: Int,
        code: Int,
    ) = instrumentation.runOnMainSync { activity.window.decorView.dispatchKeyEvent(KeyEvent(action, code)) }

    /** Presses and releases [code] in [activity], as a controller would while its window has the keys. */
    private fun press(
        activity: Activity,
        code: Int,
    ) = instrumentation.runOnMainSync {
        activity.window.decorView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.window.decorView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** Saves the node tagged [tag] for the visual check, named for the edition on screen. */
    private fun capture(
        tag: String,
        name: String,
    ) {
        compose.waitForIdle()
        val night =
            app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        compose.onNodeWithTag(tag).saveCapture("$name-${if (night) "night" else "day"}")
    }

    /** Puts the shared view back on both screens, unswapped, with the panels shown and no search. */
    private fun resetView() {
        await("the view to load") { app.libraryView.screen.value.loaded }
        if (app.libraryView.screen.value.state.swapped) app.libraryView.send(ViewInput.SwapScreens)
        app.libraryView.send(ViewInput.SetScreens(ScreenMode.AUTO))
        app.libraryView.send(ViewInput.HidePanel(false))
        app.libraryView.send(ViewInput.Search(""))
        await("the view to reset") {
            app.libraryView.screen.value.state.let {
                !it.swapped && it.screens == ScreenMode.AUTO && !it.panelHidden && it.search.isEmpty()
            }
        }
    }

    /** Leaves a scan running at its first step, as a kill does, in a process that hasn't asked about it yet. */
    private fun leftRunning(): JobId {
        val id = app.engine.enqueue("scan", BatchId.random(), LibraryScanner(app.storage, app.library).plan())
        app.journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
        app.journal.startStep(id, 0)
        app.resumeAsked = false
        return id
    }

    private fun launchMain(display: Int) {
        val intent = Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle())
    }

    private fun awaitPlaced(
        table: Int,
        panels: Int?,
    ) {
        val tables = { activities<MainActivity>(Stage.RESUMED).map(::displayOf) }
        val panelScreens = { activities<PanelActivity>().map(::displayOf) }
        try {
            await("the table on $table and the panels on $panels") {
                tables() == listOf(table) && panelScreens() == listOfNotNull(panels)
            }
        } catch (timedOut: IllegalStateException) {
            // Where things are says which way placement went wrong.
            throw IllegalStateException(
                "${timedOut.message}: tables on ${tables()}, panels on ${panelScreens()}, panelsOn " +
                    "${app.shell.panelsOn.value}, unreachable ${app.shell.unreachable.value}",
                timedOut,
            )
        }
    }

    private fun awaitState(
        id: JobId,
        state: JobState,
    ) = await("the job to be $state") { app.journal.job(id)?.state == state }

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

    private fun hasFocus(activity: Activity): Boolean {
        var focused = false
        instrumentation.runOnMainSync { focused = activity.hasWindowFocus() }
        return focused
    }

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
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use {
            it.readBytes()
        }
    }

    private fun hasTag(tag: String) = hasTestTag(tag)

    private class FakeScreens(
        initial: List<ScreenInfo>,
    ) : ScreenSource {
        val current = MutableStateFlow(initial)

        override fun screens(): Flow<List<ScreenInfo>> = current
    }

    private companion object {
        const val TIMEOUT_MILLIS = 30_000L

        // A display id no display has, so Android refuses to start an activity on it.
        const val REFUSING = 4242
        const val POLL_MILLIS = 100L
        const val SIDE_PANEL = "side-panel"
        const val TABLE = "table"
        const val BOTTOM_SHEET = "bottom-sheet"
        const val RESUME_PROMPT = "resume-prompt"
        const val SCAN_NAME = "Scan the library"
        const val CONTINUE = "Continue"
        val LIVE = arrayOf(Stage.RESUMED, Stage.PAUSED, Stage.STARTED, Stage.STOPPED)
    }
}
