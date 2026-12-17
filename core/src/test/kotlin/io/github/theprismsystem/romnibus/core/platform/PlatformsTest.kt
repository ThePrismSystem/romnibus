package io.github.theprismsystem.romnibus.core.platform

import io.github.theprismsystem.romnibus.core.hash.HashRules
import io.github.theprismsystem.romnibus.core.hash.HeaderRule
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlatformsTest {
    private fun platform(folder: String) = checkNotNull(Platforms.all[folder]) { "no platform $folder" }

    @Test
    fun everyDesktopPlatformIsPresent() {
        val desktop =
            listOf(
                "snes",
                "sfc",
                "snesna",
                "nes",
                "famicom",
                "fds",
                "gb",
                "gbc",
                "gba",
                "n64",
                "nds",
                "n3ds",
                "tg16",
                "pcengine",
                "atari2600",
                "atari7800",
                "atarilynx",
                "mastersystem",
                "mark3",
                "gamegear",
                "sg-1000",
                "genesis",
                "megadrive",
                "megadrivejp",
                "sega32x",
                "sega32xjp",
                "sega32xna",
                "segacd",
                "megacd",
                "megacdjp",
                "ngp",
                "ngpc",
                "zxspectrum",
                "psp",
                "neogeo",
                "cps1",
                "cps2",
                "mame",
                "arcade",
                "fbneo",
                "switch",
                "switch2",
            )
        assertEquals(42, desktop.size)
        assertTrue(Platforms.all.keys.containsAll(desktop), "missing ${desktop - Platforms.all.keys}")
    }

    @Test
    fun snesUsesTheCopierHeaderRule() =
        assertEquals(HashRules(header = HeaderRule.COPIER_512), platform("snes").hashRules)

    @Test
    fun n64AndGameBoyRules() {
        assertEquals(HashRules(n64 = true), platform("n64").hashRules)
        assertEquals(HashRules(gb = true), platform("gb").hashRules)
        assertEquals(HashRules(gb = true), platform("gbc").hashRules)
        assertEquals(HashRules(), platform("gba").hashRules)
    }

    @Test
    fun poolMembersShareAPool() {
        assertTrue(platform("sfc").samePool(platform("snes")))
        assertTrue(platform("snesna").samePool(platform("snes")))
        assertTrue(platform("gb").samePool(platform("gb")))
        assertFalse(platform("gb").samePool(platform("gbc")))
    }

    @Test
    fun forDatPrefersThePoolHome() {
        assertEquals("snes", Platforms.forDat("Nintendo - Super Nintendo Entertainment System"))
        assertEquals("gbc", Platforms.forDat("Nintendo - Game Boy Color"))
        assertEquals("segacd", Platforms.forDat("Sega - Mega-CD - Sega CD"))
        assertNull(Platforms.forDat("Nope"))
    }

    @Test
    fun discPlatformsUseRedumpDats() {
        assertEquals(PlatformKind.DISC, platform("psx").kind)
        assertEquals("Sony - PlayStation", platform("psx").dat)
        assertEquals(PlatformKind.DISC, platform("segacd").kind)
        assertEquals("Sega - Mega-CD - Sega CD", platform("segacd").dat)
        for (folder in listOf(
            "psx",
            "ps2",
            "saturn",
            "dreamcast",
            "gc",
            "wii",
            "pcenginecd",
            "neogeocd",
            "3do",
            "psp",
        )) {
            assertEquals(PlatformKind.DISC, platform(folder).kind, folder)
        }
    }

    @Test
    fun arcadeFoldersListTheirDats() {
        assertEquals(PlatformKind.ARCADE, platform("neogeo").kind)
        assertEquals(listOf(ArcadeDatId.FBNEO_ARCADE, ArcadeDatId.MAME_CURRENT), platform("neogeo").arcadeDats)
    }

    @Test
    fun foldersAreUnique() {
        assertEquals(51, Platforms.all.size)
        val error =
            assertFailsWith<IllegalArgumentException> {
                parsePlatforms(
                    """{"_sources": {}, "platforms": [{"folder": "a", "kind": "other"}, """ +
                        """{"folder": "b", "kind": "other"}, {"folder": "a", "kind": "other"}]}""",
                )
            }
        assertEquals("Folders appear twice: [a]", error.message)
    }

    @Test
    fun anUnknownFieldIsRefused() {
        assertFailsWith<SerializationException> {
            parsePlatforms("""{"_sources": {}, "platforms": [{"folder": "a", "kind": "other", "nointro": "X"}]}""")
        }
    }
}
