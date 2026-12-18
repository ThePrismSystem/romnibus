@file:DeviceOnly

package io.github.theprismsystem.romnibus

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.jobs.JobService
import io.github.theprismsystem.romnibus.library.KeyboardSheet
import io.github.theprismsystem.romnibus.library.LibraryBand
import io.github.theprismsystem.romnibus.library.LibraryTable
import io.github.theprismsystem.romnibus.roots.RootRequest
import io.github.theprismsystem.romnibus.roots.RootsScreen
import io.github.theprismsystem.romnibus.shell.ActionsMenu
import io.github.theprismsystem.romnibus.shell.JobsNow
import io.github.theprismsystem.romnibus.shell.Overlay
import io.github.theprismsystem.romnibus.shell.PackPrompt
import io.github.theprismsystem.romnibus.shell.Panels
import io.github.theprismsystem.romnibus.shell.PanelsStyle
import io.github.theprismsystem.romnibus.shell.Placement
import io.github.theprismsystem.romnibus.shell.ResumePrompt
import io.github.theprismsystem.romnibus.shell.SIDE_WIDTH
import io.github.theprismsystem.romnibus.shell.ShellActivity
import io.github.theprismsystem.romnibus.shell.hintsFor
import io.github.theprismsystem.romnibus.ui.HintBar
import io.github.theprismsystem.romnibus.ui.timetable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** From this Android font size up, the panels beside the table fold into a sheet under it. */
private const val SHEET_FONT_SCALE = 1.5f

/** A window narrower than this has no room for the panel column beside the table. */
private val SIDE_MIN_WINDOW = 840.dp

// The rule between the table and the column beside it, as in the single-screen comp.
private val COLUMN_RULE = 1.dp

// How much of the window the bottom sheet takes while the panels have the keys.
private const val SHEET_OPEN = 0.6f

/**
 * The library table, on the larger display. It opens the panel screen on the other display when there is one, and
 * otherwise keeps the panels beside the table. The first time it starts in a process, it asks about jobs a closed
 * app left unfinished before the job service starts them.
 */
@DeviceOnly
class MainActivity : ShellActivity() {
    override val area = InputArea.TABLE

    // Beside the table, the panels share this window, and the D-pad and A work them while they have the keys.
    override val panelKeys
        get() = placement.value?.roles?.panels == null && app.libraryView.screen.value.area == InputArea.PANEL

    private val pickTree =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree -> tree?.let(app.roots::addTree) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The roots screen takes keys from either window, but only this one opens the picker and Android's settings.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.roots.requests.collect { request ->
                    when (request) {
                        RootRequest.PICK -> pickTree.launch(null)
                        RootRequest.SETTINGS ->
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) startActivity(app.rootAccess.settings())
                    }
                }
            }
        }
    }

    // Swiped from recents or closed some other way, the table takes the panel screen with it; a panel screen alone
    // can't be closed, since it's out of recents and Back doesn't close it.
    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing && !moving) app.shell.tableClosed.tryEmit(Unit)
    }

    override fun onStart() {
        super.onStart()
        app.shell.keys.tableOn = displayId
        lifecycleScope.launch {
            if (!app.resumeAsked && app.shell.overlay.value !is Overlay.Resume) {
                val left = withContext(Dispatchers.IO) { app.jobs.toResume() }
                if (left.isNotEmpty()) {
                    app.shell.show(Overlay.Resume(left))
                    return@launch
                }
                app.resumeAsked = true
            }
            if (app.resumeAsked) {
                JobService.startIfWork(this@MainActivity)
                app.roots.returned()
                offerRoots()
            }
        }
    }

    // A library with no folders opens on the roots screen, once a process.
    private suspend fun offerRoots() {
        if (app.rootsOffered) return
        app.rootsOffered = true
        val empty =
            withContext(Dispatchers.IO) {
                app.library.roots
                    .all()
                    .isEmpty()
            }
        if (empty && app.shell.overlay.value == null) app.roots.open()
    }

    override fun place(placement: Placement) {
        val panels = placement.roles.panels
        when {
            displayId != placement.roles.table -> moveTo(placement.roles.table)
            panels != null && app.shell.panelsOn.value != panels -> {
                app.shell.handBack = true
                launchOn(Intent(this, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), panels)
            }
        }
    }

    @Composable
    override fun Screen() {
        val placed by placement.collectAsState()
        val screen by app.libraryView.screen.collectAsState()
        val overlay by app.shell.overlay.collectAsState()
        val jobs by app.shell.jobs.collectAsState()
        val beside = placed?.roles?.panels == null
        val open = overlay
        if (open is Overlay.Roots) {
            RootsScreen(
                open,
                hintsFor(open, screen),
                screen.state.buttons,
                app.rootAccess::volumeName,
                app.roots::choose,
                onUse = { app.shell.key(PadButton.Y) },
            )
            return
        }
        Library(screen, overlay, jobs, beside)
    }

    /**
     * The band, the table and, beside it on one screen, the panels and the hint bar. While the panels beside the table
     * have the keys, the D-pad moves between their controls and stays there, and the sheet opens to show them.
     */
    @Composable
    private fun Library(
        screen: LibraryScreen,
        overlay: Overlay?,
        jobs: JobsNow,
        beside: Boolean,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().background(timetable.ground).testTag("library")) {
            val sheet = LocalDensity.current.fontScale >= SHEET_FONT_SCALE || maxWidth < SIDE_MIN_WINDOW
            val openSheet = maxHeight * SHEET_OPEN
            // While the panels beside the table have the keys, the D-pad moves between their controls and stays there.
            val panelKeys = beside && screen.area == InputArea.PANEL
            val panelFocus = remember { FocusRequester() }
            PanelFocus(panelKeys, panelFocus)
            val panels =
                Modifier
                    .focusRequester(panelFocus)
                    .focusProperties { onExit = { if (panelKeys) cancelFocusChange() } }
                    .focusGroup()
            Column(Modifier.fillMaxSize()) {
                LibraryBand(screen, app.libraryView::send)
                Row(Modifier.weight(1f)) {
                    // A docked keyboard or an open sheet takes the footer's room, so a row stays whole above it.
                    Table(screen, overlay, footer = !beside || (screen.keyboard == null && !(sheet && panelKeys)))
                    SideColumn(
                        screen,
                        jobs,
                        overlay,
                        beside,
                        side = beside && !sheet && !screen.state.panelHidden,
                        panels,
                    )
                }
                if (beside) {
                    UnderTable(screen, jobs, overlay, sheet, openSheet, panels)
                }
            }
        }
    }

    /**
     * Under the table on one screen: the docked keyboard while it's open, else the panels' sheet when they don't fit
     * beside the table, which opens to [openHeight] while the panels have the keys; then the hint bar. [modifier]
     * focuses the panels.
     */
    @Composable
    private fun UnderTable(
        screen: LibraryScreen,
        jobs: JobsNow,
        overlay: Overlay?,
        sheet: Boolean,
        openHeight: Dp,
        modifier: Modifier = Modifier,
    ) {
        val keyboard = screen.keyboard
        when {
            keyboard != null -> KeyboardSheet(keyboard, docked = true, Modifier.fillMaxWidth())
            sheet -> {
                val size = if (screen.area == InputArea.PANEL) modifier.height(openHeight) else modifier
                ShellPanels(screen, jobs, overlay, PanelsStyle.SHEET, size.fillMaxWidth().testTag("bottom-sheet"))
            }
        }
        HintBar(hintsFor(overlay, screen), screen.state.buttons)
    }

    /** Puts the controller's focus in the panels when they get the keys, and takes it out when the table gets them. */
    @Composable
    private fun PanelFocus(
        keys: Boolean,
        panels: FocusRequester,
    ) {
        val focus = LocalFocusManager.current
        LaunchedEffect(keys) { if (keys) panels.requestFocus() else focus.clearFocus() }
    }

    /** The table, which the resume prompt takes the place of until it's answered. */
    @Composable
    private fun RowScope.Table(
        screen: LibraryScreen,
        overlay: Overlay?,
        footer: Boolean,
    ) {
        Box(Modifier.weight(1f).fillMaxHeight().testTag("table")) {
            LibraryTable(screen, app.libraryView::send, Modifier.fillMaxSize(), footer)
            if (overlay is Overlay.Resume || overlay is Overlay.Pack) {
                Box(Modifier.fillMaxSize().background(timetable.ground), contentAlignment = Alignment.Center) {
                    when (overlay) {
                        is Overlay.Resume -> ResumePrompt(overlay, app.shell::toggle, app.shell::proceed)
                        is Overlay.Pack -> PackPrompt(overlay, onInstall = { app.shell.key(PadButton.A) })
                    }
                }
            }
        }
    }

    /**
     * The column beside the table: on one screen the panels, which [modifier] focuses, or the actions menu while
     * they're hidden. On two screens the menu opens on the screen with the keys, so it's here while the table has them.
     */
    @Composable
    private fun SideColumn(
        screen: LibraryScreen,
        jobs: JobsNow,
        overlay: Overlay?,
        beside: Boolean,
        side: Boolean,
        modifier: Modifier = Modifier,
    ) {
        val column = Modifier.width(SIDE_WIDTH).fillMaxHeight()
        val rule = Modifier.width(COLUMN_RULE).fillMaxHeight().background(timetable.rule)
        when {
            side -> {
                Box(rule)
                ShellPanels(screen, jobs, overlay, PanelsStyle.SIDE, modifier.then(column).testTag("side-panel"))
            }
            overlay is Overlay.Actions && (beside || screen.area == InputArea.TABLE) -> {
                Box(rule)
                ActionsMenu(app.shell.actions(), overlay.focus, app.shell::choose, column)
            }
        }
    }

    @Composable
    private fun ShellPanels(
        screen: LibraryScreen,
        jobs: JobsNow,
        overlay: Overlay?,
        style: PanelsStyle,
        modifier: Modifier,
    ) = Panels(
        screen,
        jobs,
        overlay,
        app.shell.actions(),
        style,
        app,
        send = app.libraryView::send,
        onAction = app.shell::choose,
        onJob = { id, action -> app.shell.act(id, action, this) },
        modifier = modifier,
    )
}
