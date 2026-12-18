package io.github.theprismsystem.romnibus

import android.app.Activity
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry

private const val TIMEOUT_MILLIS = 30_000L
private const val POLL_MILLIS = 50L
private const val CLOSE_EVERY_MILLIS = 2_000L

/**
 * Waits for [activity]'s window to have the keys. On a slow emulator the launcher or System UI can stop responding,
 * and the dialog that says so holds its display's focus, so the wait closes system dialogs every 2 seconds.
 */
fun awaitWindowFocus(activity: Activity) {
    val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
    var closed = 0L
    while (!activity.hasWindowFocus()) {
        val now = SystemClock.uptimeMillis()
        check(now < deadline) { "timed out waiting for ${activity::class.simpleName} to have the keys" }
        if (now - closed >= CLOSE_EVERY_MILLIS) {
            closeSystemDialogs()
            closed = now
        }
        SystemClock.sleep(POLL_MILLIS)
    }
}

/** Closes system dialogs, as the shell can and an app can't since Android 12. */
fun closeSystemDialogs() {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    ParcelFileDescriptor
        .AutoCloseInputStream(
            automation.executeShellCommand("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS"),
        ).use { it.readBytes() }
}
