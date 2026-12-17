package io.github.theprismsystem.romnibus.core.names

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NameParserTest {
    @Test
    fun noIntroBasic() {
        val p = parseName("Super Mario World (USA).sfc")
        assertEquals("Super Mario World", p.title)
        assertEquals(listOf(Region.USA), p.regions)
        assertEquals(NameStyle.NO_INTRO, p.style)
        assertNull(p.revision)
    }

    @Test
    fun goodToolsVerified() {
        val p = parseName("Super Mario World (U) [!].smc")
        assertEquals("Super Mario World", p.title)
        assertEquals(listOf(Region.USA), p.regions)
        assertTrue(p.flags.verified)
        assertEquals(NameStyle.GOOD_TOOLS, p.style)
    }

    @Test
    fun goodToolsVersion() {
        val p = parseName("Super Mario World (E) (V1.1) [!].smc")
        assertEquals(listOf(Region.EUROPE), p.regions)
        assertEquals("v1.1", p.revisionLabel)
        assertEquals(listOf(1, 1), p.revision)
    }

    @Test
    fun noIntroLanguagesAndRevision() {
        val p = parseName("Super Mario World 2 - Yoshi's Island (Europe) (En,Fr,De) (Rev A).sfc")
        assertEquals("Super Mario World 2 - Yoshi's Island", p.title)
        assertEquals(listOf("En", "Fr", "De"), p.languages)
        assertEquals(listOf(1), p.revision)
        assertEquals(listOf(2), parseName("X (Japan) (Rev B).sfc").revision)
        assertEquals(listOf(0, 1), parseName("X (Japan) (Rev 0A).sfc").revision)
        assertEquals(listOf(1), parseName("X (Japan) (Rev 1).sfc").revision)
    }

    @Test
    fun noIntroExtraTags() {
        val p = parseName("Dragon Quest Monsters - Terry no Wonderland (Japan) (Rev A) (SGB Enhanced).gbc")
        assertEquals(listOf(Region.JAPAN), p.regions)
        assertEquals(listOf(1), p.revision)
        assertTrue("SGB Enhanced" in p.extraTags)
    }

    @Test
    fun goodToolsTranslation() {
        val p = parseName("BS Zelda no Densetsu Remix (J) [T+Eng1.0_bumpus].smc")
        assertEquals(listOf(Region.JAPAN), p.regions)
        assertEquals("En", p.translation)
        assertEquals("BS Zelda no Densetsu Remix", p.title)
    }

    @Test
    fun badDumpFlag() = assertTrue(parseName("BS Zelda no Densetsu Map 2 - Dai-4-wa (Japan) [b].sfc").flags.bad)

    @Test
    fun ndsReleaseStyle() {
        val p = parseName("Chrono Trigger [b] (US)(M2) (3055).nds")
        assertEquals("Chrono Trigger", p.title)
        assertEquals(listOf(Region.USA), p.regions)
        assertTrue(p.flags.bad)
        assertEquals(NameStyle.NDS_RELEASE, p.style)
        val q = parseName("Animal Crossing - Wild World (v01) (US) (1479).nds")
        assertEquals(listOf(1), q.revision)
        assertEquals(NameStyle.NDS_RELEASE, q.style)
    }

    @Test
    fun unlicensedAndProto() {
        val unl = parseName("Brush Roller (Asia) (Unl).nes")
        assertEquals(listOf(Region.ASIA), unl.regions)
        assertTrue(unl.flags.unlicensed)
        assertTrue(parseName("Star Wars - Return of the Jedi - Ewok Adventure (USA) (Proto).a26").flags.proto)
    }

    @Test
    fun bareNames() {
        val hack = parseName("Super Mario World Hack.smc")
        assertEquals(NameStyle.BARE, hack.style)
        assertTrue(hack.isHack)
        val bare = parseName("Zelda.smc")
        assertEquals("Zelda", bare.title)
        assertEquals(NameStyle.BARE, bare.style)
        assertTrue(bare.regions.isEmpty())
    }

    @Test
    fun multiRegionGoodToolsCodes() {
        assertEquals(listOf(Region.USA, Region.EUROPE), parseName("Bust-A-Move Pocket (UE).zip").regions)
        val p = parseName("NeoGeo Cup '98 (JUE) [M][!].zip")
        assertEquals(listOf(Region.JAPAN, Region.USA, Region.EUROPE), p.regions)
        assertTrue(p.flags.verified)
        assertTrue(parseName("Columns by Thor (PD).zip").flags.publicDomain)
    }

    @Test
    fun sixLanguages() = assertEquals(6, parseName("Lady Sia (USA) (En,Fr,De,Es,It,Nl).gba").languages.size)

    @Test
    fun switchNames() {
        val p = parseName("Pokémon Pokopia [0400A3A01EE4C000][v655360].nup")
        assertEquals("Pokémon Pokopia", p.title)
        assertEquals("0400A3A01EE4C000", p.switchTitleId)
        assertEquals(655360L, p.switchVersion)
        val s = parseName("v-dave_the_diver_v65536.nsp")
        assertEquals(65536L, s.switchVersion)
        assertEquals("dave the diver", s.title)
    }

    @Test
    fun namesWithoutAnExtensionKeepTheirDots() {
        assertEquals("Dr. Mario", parseName("Dr. Mario (World) (Rev 1)").title)
        assertEquals("Super Mario Bros. 3", parseName("Super Mario Bros. 3").title)
    }

    @Test
    fun aLowercaseWordIsBareNotScene() {
        val p = parseName("zelda.smc")
        assertEquals("zelda", p.title)
        assertEquals(NameStyle.BARE, p.style)
    }

    @Test
    fun sceneNamesWithoutAVersion() {
        val p = parseName("v-dave_the_diver.nsp")
        assertEquals("dave the diver", p.title)
        assertNull(p.switchVersion)
    }

    @Test
    fun unknownTranslationCodesAreKept() = assertEquals("hun", parseName("Game (U) [T+Hun].nes").translation)

    @Test
    fun leadingTagsAreSkippedForTheTitle() {
        val bios = parseName("[BIOS] Game Boy Advance (World)")
        assertEquals("Game Boy Advance", bios.title)
        assertEquals(listOf(Region.WORLD), bios.regions)
        assertTrue("BIOS" in bios.extraTags)
        assertEquals("Super Mario World", parseName("[Hack] Super Mario World.smc").title)
        assertEquals("Foo", parseName("(Homebrew) Foo.sfc").title)
    }
}
