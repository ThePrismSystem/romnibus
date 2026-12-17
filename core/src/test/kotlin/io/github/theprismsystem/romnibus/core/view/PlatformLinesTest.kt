package io.github.theprismsystem.romnibus.core.view

import io.github.theprismsystem.romnibus.core.platform.Platforms
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlatformLinesTest {
    @Test
    fun theCompsPlatformsHaveTheirLinesAndLabels() {
        val expected =
            mapOf(
                "gb" to (Line.HANDHELD to "GB"),
                "gba" to (Line.HANDHELD to "GBA"),
                "nes" to (Line.NINTENDO to "NES"),
                "snes" to (Line.NINTENDO to "SNES"),
                "n64" to (Line.NINTENDO to "N64"),
                "megadrive" to (Line.SEGA to "MD"),
                "psx" to (Line.PLAYSTATION to "PS1"),
            )
        expected.forEach { (pool, lineAndLabel) ->
            assertEquals(lineAndLabel, PlatformLines.lineOf(pool) to PlatformLines.label(pool), pool)
        }
    }

    @Test
    fun anUnlistedPlatformIsOther() {
        assertEquals(Line.OTHER, PlatformLines.lineOf("dos"))
        assertEquals("DOS", PlatformLines.label("dos"))
        assertEquals("MYSTE", PlatformLines.label("my-stery folder"))
    }

    @Test
    fun everyLabelIsAtMostFiveCapitals() =
        Platforms.all.keys.forEach { folder ->
            val label = PlatformLines.label(folder)
            assertTrue(label.length in 1..MAX_LABEL && label == label.uppercase(), "$folder gives $label")
        }

    private companion object {
        const val MAX_LABEL = 5
    }
}
