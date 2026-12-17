package io.github.theprismsystem.romnibus.shell

import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.theprismsystem.romnibus.core.view.ScreenAssignment
import io.github.theprismsystem.romnibus.core.view.ScreenMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class DisplayScreensTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val screens = DisplayScreens(context)

    @Test
    fun theEmulatorHasATableAndAPanelScreen() =
        runBlocking {
            val found = screens.screens().first()
            val roles = ScreenAssignment.assign(found, ScreenMode.AUTO, swapped = false)
            val byId = found.associateBy { it.id }
            assertEquals(TOP_PIXELS, byId.getValue(roles.table).let { it.widthPx * it.heightPx })
            assertEquals(BOTTOM_PIXELS, byId.getValue(checkNotNull(roles.panels)).let { it.widthPx * it.heightPx })
        }

    @Test
    fun aNewDisplayIsReportedAndAPrivateOneIsMarked() =
        runBlocking {
            val reader = ImageReader.newInstance(VIRTUAL_SIZE, VIRTUAL_SIZE, PixelFormat.RGBA_8888, 2)
            val manager = context.getSystemService(DisplayManager::class.java)
            val display =
                manager.createVirtualDisplay(
                    "romnibus-test",
                    VIRTUAL_SIZE,
                    VIRTUAL_SIZE,
                    VIRTUAL_DPI,
                    reader.surface,
                    0,
                )
            try {
                val id = display.display.displayId
                val found = withTimeout(TIMEOUT_MILLIS) { screens.screens().first { list -> list.any { it.id == id } } }
                assertTrue(found.single { it.id == id }.isPrivate)
            } finally {
                display.release()
                reader.close()
            }
        }

    private companion object {
        const val TOP_PIXELS = 1920 * 1080
        const val BOTTOM_PIXELS = 1240 * 1080
        const val VIRTUAL_SIZE = 640
        const val VIRTUAL_DPI = 320
        const val TIMEOUT_MILLIS = 10_000L
    }
}
