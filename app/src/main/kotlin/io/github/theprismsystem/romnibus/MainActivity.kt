@file:DeviceOnly

package io.github.theprismsystem.romnibus

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.ViewInput
import io.github.theprismsystem.romnibus.jobs.JobService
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
import io.github.theprismsystem.romnibus.ui.TopBand
import io.github.theprismsystem.romnibus.ui.timetable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat

/** From this Android font size up, the panels beside the table fold into a sheet under it. */
private const val SHEET_FONT_SCALE = 1.5f

/** A window narrower than this has no room for the panel column beside the table. */
private val SIDE_MIN_WINDOW = 840.dp

// The rule between the table and the column beside it, as in the single-screen comp.
private val COLUMN_RULE = 1.dp

/**
 * The library table, on the larger display. It opens the panel screen on the other display when there is one, and
 * otherwise keeps the panels beside the table. The first time it starts in a process, it asks about jobs a closed
 * app left unfinished before the job service starts them.
 */
@DeviceOnly
class MainActivity : ShellActivity() {
    override val area = InputArea.TABLE

    private val pickTree =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree -> tree?.let(app.roots::addTree) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.shell.tableTask = taskId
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
        BoxWithConstraints(Modifier.fillMaxSize().background(timetable.ground).testTag("library")) {
            val sheet = LocalDensity.current.fontScale >= SHEET_FONT_SCALE || maxWidth < SIDE_MIN_WINDOW
            Column(Modifier.fillMaxSize()) {
                Band(screen)
                Row(Modifier.weight(1f)) {
                    Table(overlay)
                    if (beside) SideColumn(screen, jobs, overlay, side = !sheet && !screen.state.panelHidden)
                }
                if (beside && sheet) {
                    ShellPanels(
                        screen,
                        jobs,
                        overlay,
                        PanelsStyle.SHEET,
                        Modifier.fillMaxWidth().testTag("bottom-sheet"),
                    )
                }
                if (beside) HintBar(hintsFor(overlay, screen), screen.state.buttons)
            }
        }
    }

    /** The table, which the resume prompt takes the place of until it's answered. */
    @Composable
    private fun RowScope.Table(overlay: Overlay?) {
        Box(Modifier.weight(1f).fillMaxHeight().testTag("table")) {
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

    /** The column beside the table on one screen: the panels, or the actions menu while they're hidden. */
    @Composable
    private fun SideColumn(
        screen: LibraryScreen,
        jobs: JobsNow,
        overlay: Overlay?,
        side: Boolean,
    ) {
        val column = Modifier.width(SIDE_WIDTH).fillMaxHeight()
        val rule = Modifier.width(COLUMN_RULE).fillMaxHeight().background(timetable.rule)
        when {
            side -> {
                Box(rule)
                ShellPanels(screen, jobs, overlay, PanelsStyle.SIDE, column.testTag("side-panel"))
            }
            overlay is Overlay.Actions -> {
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
        send = app.libraryView::send,
        onAction = app.shell::choose,
        modifier = modifier,
    )

    @Composable
    private fun Band(screen: LibraryScreen) {
        val numbers = NumberFormat.getIntegerInstance()
        val tab = screen.tab
        TopBand(
            title = tab?.label ?: stringResource(R.string.app_name),
            counts =
                tab?.let {
                    stringResource(
                        R.string.games_in_files,
                        pluralStringResource(R.plurals.games, it.games, numbers.format(it.games)),
                        pluralStringResource(R.plurals.files, it.files, numbers.format(it.files)),
                    )
                } ?: "",
            tabs = screen.tabs,
            current = tab?.pool,
            onChoose = { app.libraryView.send(ViewInput.ChoosePlatform(it)) },
        )
    }
}
