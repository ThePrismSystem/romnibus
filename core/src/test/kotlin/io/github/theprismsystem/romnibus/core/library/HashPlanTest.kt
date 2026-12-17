package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.hash.HashMode
import io.github.theprismsystem.romnibus.core.platform.Platforms
import kotlin.test.Test
import kotlin.test.assertEquals

class HashPlanTest {
    private fun mode(folder: String) = HashPlan.mode(Platforms.all.getValue(folder))

    @Test
    fun eachKindOfPlatformGetsItsMode() {
        assertEquals(HashMode.FULL, mode("snes"))
        assertEquals(HashMode.FULL, mode("psx"))
        assertEquals(HashMode.CRC_ONLY, mode("mame"))
        assertEquals(HashMode.NONE, mode("switch"))
        assertEquals(HashMode.NONE, mode("androidapps"))
        assertEquals(HashMode.NONE, mode("zxspectrum"))
    }

    @Test
    fun theFingerprintNamesTheModeAndRules() {
        assertEquals("FULL;-;n64=false;gb=true", fingerprint("gb"))
        assertEquals("FULL;INES;n64=false;gb=false", fingerprint("nes"))
    }

    private fun fingerprint(folder: String): String {
        val platform = Platforms.all.getValue(folder)
        return HashPlan.fingerprint(HashPlan.mode(platform), platform.hashRules)
    }
}
