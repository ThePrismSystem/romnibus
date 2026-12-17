package io.github.theprismsystem.romnibus.shell

import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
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
        lifecycleScope.launch {
            combine(app.screens.screens(), modes) { screens, (mode, swapped) ->
                Placement(
                    ScreenAssignment.assign(screens, mode, swapped),
                    ScreenAssignment.assign(screens, ScreenMode.AUTO, swapped = false).panels != null,
                )
            }.distinctUntilChanged().collect {
                placed.value = it
                shell.twoScreens.value = it.twoScreens
            }
        }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { placed.filterNotNull().collect(::place) } }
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

    /** Moves this activity to the display [placement] gives it, or closes it when there's none. */
    protected abstract fun place(placement: Placement)

    @Composable
    protected abstract fun Screen()

    /** Starts this activity afresh on [display], in a task of its own, and closes this one. */
    protected fun moveTo(display: Int) {
        val intent =
            Intent(this, javaClass).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK,
            )
        finishAndRemoveTask()
        startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle())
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
                if (down) app.shell.key(button)
                true
            }
            else -> pad(event, button, down)
        }
    }

    /** Handles a controller key when nothing is open over the library: here, every key goes to the view. */
    protected open fun pad(
        event: KeyEvent,
        button: PadButton,
        down: Boolean,
    ): Boolean {
        app.libraryView.send(if (down) ViewInput.Press(button) else ViewInput.Release(button))
        return true
    }

    /** Hands [event] on to the window's views, and so to Compose, as an ordinary activity would. */
    protected fun toCompose(event: KeyEvent): Boolean = passOn(event)

    private companion object {
        const val JOB_READ_MILLIS = 1_000L
    }
}
