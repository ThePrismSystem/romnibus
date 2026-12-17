package io.github.theprismsystem.romnibus

import android.hardware.display.DisplayManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class EmulatorDisplaysTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun thereAreTwoDisplays() =
        assertTrue(
            context.getSystemService(DisplayManager::class.java).displays.size >= 2,
            "Instrumented tests need two displays: start the romnibus-thor emulator or use the Thor",
        )
}
