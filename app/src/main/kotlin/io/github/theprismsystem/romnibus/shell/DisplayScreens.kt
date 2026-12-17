package io.github.theprismsystem.romnibus.shell

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.core.view.ScreenInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** The displays the app can show its screens on, as they come and go. */
interface ScreenSource {
    fun screens(): Flow<List<ScreenInfo>>
}

/** Android's displays, read again whenever one is added, removed or changed. */
@DeviceOnly
class DisplayScreens(
    private val context: Context,
) : ScreenSource {
    private val manager = context.getSystemService(DisplayManager::class.java)

    override fun screens(): Flow<List<ScreenInfo>> =
        callbackFlow {
            val listener =
                object : DisplayManager.DisplayListener {
                    override fun onDisplayAdded(displayId: Int) {
                        trySend(current())
                    }

                    override fun onDisplayRemoved(displayId: Int) {
                        trySend(current())
                    }

                    override fun onDisplayChanged(displayId: Int) {
                        trySend(current())
                    }
                }
            manager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
            trySend(current())
            awaitClose { manager.unregisterDisplayListener(listener) }
        }.distinctUntilChanged()

    private fun current(): List<ScreenInfo> = manager.displays.map { it.toInfo() }

    private fun Display.toInfo() =
        ScreenInfo(
            id = displayId,
            widthPx = mode.physicalWidth,
            heightPx = mode.physicalHeight,
            densityDpi =
                context
                    .createDisplayContext(this)
                    .resources.displayMetrics.densityDpi,
            isDefault = displayId == Display.DEFAULT_DISPLAY,
            isOn = state == Display.STATE_ON,
            isPrivate = flags and Display.FLAG_PRIVATE != 0,
        )
}
