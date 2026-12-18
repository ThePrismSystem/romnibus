@file:DeviceOnly

package io.github.theprismsystem.romnibus.shell

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.LibraryScans
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.pack.DataPackException
import io.github.theprismsystem.romnibus.core.pack.PackCheck
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.JobLine
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.ScreenMode
import io.github.theprismsystem.romnibus.core.view.ViewCommand
import io.github.theprismsystem.romnibus.core.view.ViewInput
import io.github.theprismsystem.romnibus.jobs.JobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What both screens share beyond the library view: the actions menu and the resume prompt, whichever window has the
 * keys, the job queue as last read, and where the panel screen is. It's the one place the view's commands are
 * collected, so a command acts once however many screens are open.
 */
@DeviceOnly
class Shell(
    private val app: RomnibusApp,
    private val scope: CoroutineScope,
) {
    private val opened = MutableStateFlow<Overlay?>(null)
    private val leaving = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val read = MutableStateFlow(JobsNow())

    val overlay: StateFlow<Overlay?> = opened.asStateFlow()

    /** Fires when the table asks to leave the app. */
    val leave: SharedFlow<Unit> = leaving.asSharedFlow()
    val jobs: StateFlow<JobsNow> = read.asStateFlow()

    /** Whether a second display can be used, so the menu offers swapping and the choice of one or two screens. */
    val twoScreens = MutableStateFlow(false)

    /** The display the panel screen is open on, or null. */
    val panelsOn = MutableStateFlow<Int?>(null)

    /** Hands the controller between the table and the panels. */
    val keys = ShellKeys(app, panelsOn)

    /** Displays Android wouldn't start Romnibus on, which placement leaves out for the rest of the process. */
    val unreachable = MutableStateFlow<Set<Int>>(emptySet())

    /**
     * Fires when the panel screen closes with the table, after it has cleared [panelsOn], so a table that placed itself
     * while the old panel screen was still closing opens a new one.
     */
    val panelsClosed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Fires when the table closes for good, so the panel screen doesn't outlive it. */
    val tableClosed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Set from when the table starts the panel screen until the panel screen hands the keys back. */
    @Volatile
    var handBack = false

    init {
        scope.launch(Dispatchers.Main) {
            app.libraryView.commands.collect { command ->
                when (command) {
                    ViewCommand.ACTIONS -> opened.value = Overlay.Actions()
                    ViewCommand.PRIMARY -> scope.launch(Dispatchers.Main) { LibraryScans(app).scan() }
                    ViewCommand.LEAVE -> leaving.tryEmit(Unit)
                    ViewCommand.PANELS -> keys.to(InputArea.PANEL)
                    ViewCommand.TABLE -> keys.to(InputArea.TABLE)
                    else -> Unit
                }
            }
        }
    }

    /** The actions the menu offers now, in order. */
    fun actions(): List<MenuAction> = menuActions(app.libraryView.screen.value.state, twoScreens.value)

    /** Gives a pressed [button] to the open overlay, and says whether one was open to take it. */
    fun key(button: PadButton): Boolean {
        when (val open = opened.value) {
            null -> return false
            is Overlay.Actions ->
                when (button) {
                    PadButton.UP, PadButton.DOWN ->
                        opened.value =
                            open.copy(focus = moved(open.focus, button, actions().size))
                    PadButton.A -> actions().getOrNull(open.focus)?.let(::choose)
                    PadButton.B, PadButton.SELECT -> close()
                    else -> Unit
                }
            is Overlay.Resume ->
                when (button) {
                    PadButton.UP, PadButton.DOWN ->
                        opened.value =
                            open.copy(focus = moved(open.focus, button, open.jobs.size))
                    PadButton.A -> open.jobs.getOrNull(open.focus)?.let { toggle(it.id) }
                    PadButton.START -> proceed()
                    else -> Unit
                }
            is Overlay.Roots -> app.roots.key(open, button)
            is Overlay.Pack ->
                when (button) {
                    PadButton.A ->
                        (open.state as? PackState.Found)?.let { found ->
                            close()
                            scope.launch(Dispatchers.Main) { app.dataPacks.install(found.check) }
                        }
                    PadButton.B -> close()
                    else -> Unit
                }
        }
        return true
    }

    fun choose(action: MenuAction) {
        close()
        val view = app.libraryView
        when (action) {
            MenuAction.SCAN -> scope.launch(Dispatchers.Main) { LibraryScans(app).scan() }
            MenuAction.SEARCH -> view.send(ViewInput.OpenKeyboard)
            MenuAction.LIBRARY_FOLDERS -> app.roots.open()
            MenuAction.DATA_PACK -> checkPack()
            MenuAction.SWAP -> view.send(ViewInput.SwapScreens)
            MenuAction.ONE_SCREEN -> view.send(ViewInput.SetScreens(ScreenMode.ONE))
            MenuAction.BOTH_SCREENS -> view.send(ViewInput.SetScreens(ScreenMode.AUTO))
            MenuAction.SHOW_PANELS -> view.send(ViewInput.HidePanel(false))
            MenuAction.XBOX -> view.send(ViewInput.SetButtons(ButtonLayout.STANDARD))
            MenuAction.STANDARD -> view.send(ViewInput.SetButtons(ButtonLayout.XBOX))
        }
    }

    fun close() {
        opened.value = null
    }

    /** Opens [overlay] over the library, in place of any other. */
    fun show(overlay: Overlay) {
        opened.value = overlay
    }

    /**
     * Checks the newest data pack against the platforms in the library's folders and shows what it found, or why it
     * couldn't be fetched. A result that comes after the prompt was closed is dropped.
     */
    fun checkPack() {
        val checking = Overlay.Pack(PackState.Checking)
        show(checking)
        scope.launch(Dispatchers.Main) {
            val state =
                try {
                    when (val check = app.dataPacks.checkLibrary()) {
                        is PackCheck.Available -> PackState.Found(check)
                        PackCheck.UpToDate -> PackState.UpToDate
                    }
                } catch (e: DataPackException) {
                    PackState.Failed(e.message.orEmpty())
                }
            if (opened.value == checking) show(Overlay.Pack(state))
        }
    }

    /** Marks the job [id] to stay paused, or unmarks it, and focuses it. */
    fun toggle(id: JobId) {
        val open = opened.value as? Overlay.Resume ?: return
        val paused = if (id in open.paused) open.paused - id else open.paused + id
        opened.value = open.copy(paused = paused, focus = open.jobs.indexOfFirst { it.id == id })
    }

    /** Closes the prompt, pauses the jobs marked, and starts the job service for the rest. */
    fun proceed() {
        val open = opened.value as? Overlay.Resume ?: return
        close()
        app.resumeAsked = true
        scope.launch(Dispatchers.Main) {
            withContext(Dispatchers.IO) { open.paused.forEach(app.engine::pause) }
            if (open.jobs.any { it.id !in open.paused }) {
                ContextCompat.startForegroundService(app, Intent(app, JobService::class.java))
            }
        }
    }

    // The jobs as last read, or null before the first read.
    private var lastLines: List<JobLine>? = null

    /** Reads the queue again, and the library too when a scan or a data pack install has finished since. */
    suspend fun readJobs() {
        val before = lastLines
        read.value = withContext(Dispatchers.IO) { JobsNow(app.jobs.lines(), app.jobs.current(), app.jobs.waiting()) }
        lastLines = read.value.lines
        if (finishedLibraryWork(before, read.value.lines)) app.libraryView.refresh()
    }

    /** Does [action] to job [id], starts the job service from [activity] for work it queued, and reads the queue. */
    fun act(
        id: JobId,
        action: JobAction,
        activity: ComponentActivity,
    ) {
        scope.launch(Dispatchers.Main) {
            withContext(Dispatchers.IO) {
                when (action) {
                    JobAction.PAUSE -> app.engine.pause(id)
                    JobAction.RESUME -> app.engine.resume(id)
                    JobAction.RETRY -> app.engine.retry(id)
                }
            }
            if (action != JobAction.PAUSE) JobService.startIfWork(activity)
            readJobs()
        }
    }
}
