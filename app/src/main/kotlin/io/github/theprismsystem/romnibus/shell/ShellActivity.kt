package io.github.theprismsystem.romnibus.shell

import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.ScreenAssignment
import io.github.theprismsystem.romnibus.core.view.ScreenMode
import io.github.theprismsystem.romnibus.core.view.ScreenRoles
import io.github.theprismsystem.romnibus.core.view.ViewInput
import io.github.theprismsystem.romnibus.ui.RomnibusTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the roles put the screens, and whether a second display is there to use at all. */
@DeviceOnly
data class Placement(
    val roles: ScreenRoles,
    val twoScreens: Boolean,
)

/**
 * The table's activity and the panel screen's, which share the library view. Each works out the screen roles from the
 * displays and the saved view state, and puts itself on its display; and each sends controller keys to the view,
 * dropping Android's repeats of every button but the D-pad.
 */
@DeviceOnly
abstract class ShellActivity : ComponentActivity() {
    protected val app: RomnibusApp get() = application as RomnibusApp

    /** Where this window's keys act when it has focus. */
    protected abstract val area: InputArea

    private val placed = MutableStateFlow<Placement?>(null)
    protected val placement: StateFlow<Placement?> = placed

    protected val displayId: Int get() = ContextCompat.getDisplayOrDefault(this).displayId

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shell = app.shell
        val modes =
            app.libraryView.screen
                .filter { it.loaded }
                .map { it.state.screens to it.state.swapped }
                .distinctUntilChanged()
        // Android started this activity away from the display it was sent to, so that display isn't used again. Started
        // again after Android moved its task, as the AYN menu does, it keeps the intent that named the old display.
        val target = intent.getIntExtra(EXTRA_DISPLAY, NO_DISPLAY)
        if (savedInstanceState == null && target != NO_DISPLAY && target != displayId) {
            shell.unreachable.update { it + target }
        }
        // Asleep, every display is off; placing then would close the panels and open them again on waking, and
        // opening them takes the keys. So placement waits while the default display is off.
        val awake = app.screens.screens().filter { screens -> screens.any { it.isDefault && it.isOn } }
        lifecycleScope.launch {
            combine(awake, modes, shell.unreachable) { screens, (mode, swapped), refused ->
                val usable = screens.filter { it.id !in refused }.ifEmpty { screens }
                Placement(
                    ScreenAssignment.assign(usable, mode, swapped),
                    ScreenAssignment.assign(usable, ScreenMode.AUTO, swapped = false).panels != null,
                )
            }.distinctUntilChanged().collect {
                placed.value = it
                shell.twoScreens.value = it.twoScreens
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(placesWhile) {
                merge(placed.filterNotNull(), shell.panelsClosed.mapNotNull { placed.value })
                    .collect { if (!isFinishing) place(it) }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    shell.readJobs()
                    delay(JOB_READ_MILLIS)
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(
                Lifecycle.State.STARTED,
            ) { shell.leave.collect { moveTaskToBack(true) } }
        }
        onBackPressedDispatcher.addCallback(this) { back() }
        setContent { RomnibusTheme { Screen() } }
        // Controller keys are taken where the window hands keys to the activity, before any view sees them.
        val activity = window.callback
        window.callback =
            object : Window.Callback by activity {
                override fun dispatchKeyEvent(event: KeyEvent): Boolean = key(event) ?: activity.dispatchKeyEvent(event)
            }
        passOn = activity::dispatchKeyEvent
    }

    private var passOn: (KeyEvent) -> Boolean = { false }

    /** The least lifecycle state in which this activity follows placement. Moving starts an activity, so it waits. */
    protected open val placesWhile = Lifecycle.State.STARTED

    /** Moves this activity to the display [placement] gives it, or closes it when there's none. */
    protected abstract fun place(placement: Placement)

    @Composable
    protected abstract fun Screen()

    /** Whether this activity is closing to start again on another display. */
    protected var moving = false
        private set

    /**
     * Starts [intent] on [display] and says whether Android let it. A display that refuses, such as one just removed,
     * isn't used again in this process.
     */
    protected fun launchOn(
        intent: Intent,
        display: Int,
    ): Boolean =
        try {
            startActivity(
                intent.putExtra(EXTRA_DISPLAY, display),
                ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle(),
            )
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Display $display refused Romnibus", e)
            app.shell.unreachable.update { it + display }
            false
        }

    /** Starts this activity afresh on [display], in a task of its own, then closes this one if that worked. */
    protected fun moveTo(display: Int) {
        val intent =
            Intent(this, javaClass).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK,
            )
        if (launchOn(intent, display)) {
            moving = true
            finishAndRemoveTask()
        }
    }

    /** System Back acts as B on this screen: it closes the open overlay, or else goes to the view. */
    private fun back() {
        if (!app.shell.key(PadButton.B)) {
            app.libraryView.send(ViewInput.Area(area))
            app.libraryView.send(ViewInput.Press(PadButton.B))
            app.libraryView.send(ViewInput.Release(PadButton.B))
        }
    }

    // The hints follow the screen the user last used.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) app.libraryView.send(ViewInput.Area(area))
    }

    /** Handles a controller key and says whether it was used, or gives null for any other key. */
    private fun key(event: KeyEvent): Boolean? {
        val button = padButtonOf(event.keyCode) ?: return null
        val down = event.action == KeyEvent.ACTION_DOWN
        return when {
            event.repeatCount > 0 && button !in REPEATING -> true
            app.shell.overlay.value != null -> {
                // A key let go under an overlay is let go in the view as well, so a held A doesn't stay held.
                if (down) app.shell.key(button) else app.libraryView.send(ViewInput.Release(button))
                true
            }
            else -> pad(event, button, down)
        }
    }

    /** Whether this window's D-pad and A work the panels' controls, as they do while the panels have the keys. */
    protected abstract val panelKeys: Boolean

    /**
     * Handles a controller key when nothing is open over the library. In the table every key goes to the view. In the
     * panels the shoulders, Select, Start and B act on the view, A presses the focused control and the D-pad moves
     * between controls; the controller keyboard takes every button while it's open.
     */
    private fun pad(
        event: KeyEvent,
        button: PadButton,
        down: Boolean,
    ): Boolean =
        when {
            !panelKeys || button in VIEW_KEYS || app.libraryView.screen.value.keyboard != null -> {
                app.libraryView.send(if (down) ViewInput.Press(button) else ViewInput.Release(button))
                true
            }
            button == PadButton.A ->
                toCompose(
                    KeyEvent(
                        event.downTime,
                        event.eventTime,
                        event.action,
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        event.repeatCount,
                        event.metaState,
                        event.deviceId,
                        event.scanCode,
                        event.flags,
                        event.source,
                    ),
                )
            else -> toCompose(event)
        }

    /** Hands [event] on to the window's views, and so to Compose, as an ordinary activity would. */
    private fun toCompose(event: KeyEvent): Boolean = passOn(event)

    private companion object {
        const val JOB_READ_MILLIS = 1_000L
        const val TAG = "Romnibus"
        const val EXTRA_DISPLAY = "io.github.theprismsystem.romnibus.DISPLAY"
        const val NO_DISPLAY = -1
        val VIEW_KEYS =
            setOf(
                PadButton.L1,
                PadButton.R1,
                PadButton.L2,
                PadButton.R2,
                PadButton.SELECT,
                PadButton.START,
                PadButton.B,
            )
    }
}
