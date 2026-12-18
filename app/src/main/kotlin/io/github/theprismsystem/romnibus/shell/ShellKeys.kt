@file:DeviceOnly

package io.github.theprismsystem.romnibus.shell

import android.app.ActivityOptions
import android.content.Intent
import androidx.activity.ComponentActivity
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.MainActivity
import io.github.theprismsystem.romnibus.PanelActivity
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.ViewInput
import kotlinx.coroutines.flow.StateFlow

/**
 * Hands the controller between the table and the panels. On two screens, the screen that's to have the keys starts
 * again on its display, which brings it to the front and gives that display the keys. On one screen, the window's
 * keys move to the other area, and hidden panels show.
 */
@DeviceOnly
class ShellKeys(
    private val app: RomnibusApp,
    private val panelsOn: StateFlow<Int?>,
) {
    /** The display the table last started on, where the panel screen and B hand it the keys back. */
    @Volatile
    var tableOn: Int? = null

    /** Gives the controller to the panels, or back to the table, as [area] says. */
    fun to(area: InputArea) {
        val panels = panelsOn.value
        if (panels != null) {
            if (area == InputArea.PANEL) toFront(PanelActivity::class.java, panels) else toTable()
        } else {
            if (area == InputArea.PANEL) app.libraryView.send(ViewInput.HidePanel(false))
            app.libraryView.send(ViewInput.Area(area))
        }
    }

    /** Gives the table the keys, on whichever display it's on. */
    fun toTable() {
        tableOn?.let { toFront(MainActivity::class.java, it) }
    }

    /**
     * Starts [activity] again on [display], where it's running, which brings it to the front and gives that display
     * the keys. Moving its task to the front doesn't: AppTask.moveToFront also brings the launcher up over the default
     * display, and ActivityManager.moveTaskToFront leaves the keys where they were.
     */
    private fun toFront(
        activity: Class<out ComponentActivity>,
        display: Int,
    ) = app.startActivity(
        Intent(app, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
        ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle(),
    )
}
