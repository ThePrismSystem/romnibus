package io.github.theprismsystem.romnibus

import android.app.ActivityManager
import android.os.Bundle
import android.view.KeyEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.shell.Panels
import io.github.theprismsystem.romnibus.shell.PanelsStyle
import io.github.theprismsystem.romnibus.shell.Placement
import io.github.theprismsystem.romnibus.shell.ShellActivity
import kotlinx.coroutines.launch

/**
 * The panel screen on the second display. Its manifest entry gives it a task of its own, launched once, and kept out
 * of recents. Back never closes it.
 */
@DeviceOnly
class PanelActivity : ShellActivity() {
    override val area = InputArea.PANEL

    // Covered by another app, this screen still closes when the panels go elsewhere: the table's launch of the new one
    // would otherwise land in this task.
    override val placesWhile = Lifecycle.State.CREATED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch { app.shell.tableClosed.collect { close(announce = true) } }
    }

    // Starting an activity gives its display the keys. The controller works the table, so once the table has opened
    // this screen, the table's task comes back to the front and takes them back.
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        if (!isTopResumedActivity || !app.shell.handBack) return
        app.shell.handBack = false
        val table = app.shell.tableTask
        getSystemService(
            ActivityManager::class.java,
        ).appTasks.firstOrNull { it.taskInfo?.taskId == table }?.moveToFront()
    }

    override fun onStart() {
        super.onStart()
        app.shell.panelsOn.value = displayId
    }

    override fun onStop() {
        super.onStop()
        if (app.shell.panelsOn.value == displayId) app.shell.panelsOn.value = null
    }

    // Sent to another display, this screen closes and the table opens it there: a panel screen started while this one
    // lives would join this task, and go when it does.
    override fun place(placement: Placement) {
        if (placement.roles.panels != displayId) close(announce = false)
    }

    // Closed with the table, this screen tells a table opened since to place itself again, as it may have read this
    // display as taken. Closed by a change of placement it says nothing: the table places itself from the same change,
    // and placing it from an older one would open panels where they no longer go.
    private fun close(announce: Boolean) {
        if (isFinishing) return
        if (app.shell.panelsOn.value == displayId) app.shell.panelsOn.value = null
        finishAndRemoveTask()
        if (announce) app.shell.panelsClosed.tryEmit(Unit)
    }

    // In the panels, the shoulders, Select, Start and B act on the view; A presses the focused control, and the
    // D-pad moves between controls.
    override fun pad(
        event: KeyEvent,
        button: PadButton,
        down: Boolean,
    ): Boolean =
        when {
            // The controller keyboard takes every button while it's open.
            button in VIEW_KEYS || app.libraryView.screen.value.keyboard != null -> super.pad(event, button, down)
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

    @Composable
    override fun Screen() {
        val screen by app.libraryView.screen.collectAsState()
        val jobs by app.shell.jobs.collectAsState()
        val overlay by app.shell.overlay.collectAsState()
        Panels(
            screen,
            jobs,
            overlay,
            app.shell.actions(),
            PanelsStyle.FULL,
            app,
            send = app.libraryView::send,
            onAction = app.shell::choose,
            onJob = { id, action -> app.shell.act(id, action, this) },
            modifier = Modifier.fillMaxSize().testTag("panels"),
        )
    }

    private companion object {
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
