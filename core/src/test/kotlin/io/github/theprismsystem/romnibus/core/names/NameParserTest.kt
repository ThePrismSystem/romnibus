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
        assertEquals(Revision.ORIGINAL, p.revision)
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
        assertEquals(Revision(listOf(listOf(1, 1))), p.revision)
    }

    @Test
    fun noIntroLanguagesAndRevision() {
        val p = parseName("Super Mario World 2 - Yoshi's Island (Europe) (En,Fr,De) (Rev A).sfc")
        assertEquals("Super Mario World 2 - Yoshi's Island", p.title)
        assertEquals(listOf("En", "Fr", "De"), p.languages)
        assertEquals(Revision(listOf(listOf(1))), p.revision)
    }

    @Test
    fun noIntroExtraTags() {
        val p = parseName("Dragon Quest Monsters - Terry no Wonderland (Japan) (Rev A) (SGB Enhanced).gbc")
        assertEquals(listOf(Region.JAPAN), p.regions)
        assertEquals(Revision(listOf(listOf(1))), p.revision)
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
        assertEquals(Revision(listOf(listOf(1))), q.revision)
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
        assertEquals("0400A3A01EE4C000", p.titleId)
        assertEquals(655360L, p.titleVersion)
        val s = parseName("v-dave_the_diver_v65536.nsp")
        assertEquals(65536L, s.titleVersion)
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
        assertNull(p.titleVersion)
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

    private fun key(name: String) = parseName(name).revision.keys

    @Test
    fun partTagsComeOffAName() {
        assertEquals("Final Fantasy VII (USA)", withoutPartTags("Final Fantasy VII (USA) (Disc 1)"))
        assertEquals("Game (Europe) (Rev 1)", withoutPartTags("Game (Europe) (Disc 2 of 3) (Rev 1)"))
        assertEquals("Mean 18 (Europe)", withoutPartTags("Mean 18 (Europe) (Program Disk)"))
        assertEquals("10 Top Classics (USA, Europe)", withoutPartTags("10 Top Classics (USA, Europe) (Side 3)"))
        assertEquals("Gundam (Japan)", withoutPartTags("Gundam (Japan) (Omake Disc)"))
        assertEquals("North & South (Europe)", withoutPartTags("North & South (Europe) (Tape 2 - Side 2)"))
        assertEquals("Game (USA) (CD Gioco)", withoutPartTags("Game (USA) (CD Gioco)"))
        assertEquals("Spare Parts (USA) (Partial)", withoutPartTags("Spare Parts (USA) (Partial)"))
    }

    @Test
    fun aNamesPartIsItsPartTags() {
        assertEquals("disc 1", partOf("Final Fantasy VII (USA) (Disc 1)"))
        assertEquals("disk 3 - data disk", partOf("HeroQuest II (Europe) (Disk 3 - Data Disk)"))
        assertEquals("side 2", partOf("Game (Europe) (Ocean) (Side 2)"))
        assertNull(partOf("Game (USA) (Rev 1)"))
    }

    @Test
    fun discNumbersInEveryForm() {
        val forms =
            mapOf(
                "Final Fantasy VII (USA) (Disc 2)" to (2 to null),
                "Final Fantasy VII (USA) (Disc 2 of 3)" to (2 to 3),
                "Riven (Europe) (Disk 4)" to (4 to null),
                "Blade Runner (Spain) (Disco 3)" to (3 to null),
                "Atlantis (France) (Disque B)" to (2 to null),
                "Gra (Poland) (Dysk 1)" to (1 to null),
                "Game (Japan) (CD 2)" to (2 to null),
                "Game (Japan) (Disc VIII)" to (8 to null),
                "Game (Japan) (Disc IV)" to (4 to null),
                "Game (Japan) (Disc H)" to (8 to null),
                "Game (Japan) (Disc VII of VIII)" to (7 to 8),
            )
        for ((name, disc) in forms) {
            val p = parseName(name)
            assertEquals(disc.first, p.disc, name)
            assertEquals(disc.second, p.discCount, name)
            assertTrue(p.extraTags.none { it.startsWith("Dis") || it.startsWith("CD") || it.startsWith("Dys") }, name)
        }
        assertNull(parseName("Final Fantasy VII (USA)").disc)
        assertNull(parseName("Game (Japan) (Disc Z)").disc)
    }

    @Test
    fun ringCodesDatesVersionsAndBuildsAreRevisions() {
        assertEquals(listOf(listOf(0, 1)), key("X (Japan) (Rev 0A)"))
        assertEquals(listOf(listOf(2)), key("X (Japan) (Rev B)"))
        assertEquals(listOf(listOf(1, 10)), key("X (USA) (v1.10)"))
        assertEquals(listOf(listOf(2, 1)), key("X (USA) (Version 2.1)"))
        assertEquals(listOf(listOf(1234)), key("X (USA) (Build 1234)"))
        assertEquals(listOf(listOf(125)), key("Sonic (Europe) (RE125)"))
        assertEquals(listOf(listOf(2001, 3, 14)), key("X (USA) (2001-03-14)"))
        assertEquals(listOf(listOf(2001, 3)), key("X (USA) (2001-03)"))
        assertEquals(listOf(listOf(2001, 3, 14)), key("X (USA) (20010314)"))
        assertEquals(listOf(listOf(1), listOf(1, 2)), key("X (USA) (Rev 1) (v1.2)"))
        val dated = parseName("X (USA) (Beta) (2001-03-14)")
        assertTrue(dated.flags.beta)
        assertEquals("2001-03-14", dated.revisionLabel)
        assertEquals("Rev 1 v1.2", parseName("X (USA) (Rev 1) (v1.2)").revisionLabel)
        assertTrue(parseName("X (USA) (2001-03-14)").extraTags.isEmpty())
    }

    @Test
    fun numbersThatArentDatesAreNoRevision() {
        for (name in listOf(
            "Xtreme Cheats (UK) (02091801)",
            "Mail Plane (USA) (Proto) (05838962)",
            "Americana (9131-01)",
            "Pit Boss Megastar (9244-00-01)",
            "Game (Japan) (2001-13)",
            "Game (Japan) (2001-02-32)",
        )) {
            assertEquals(Revision.ORIGINAL, parseName(name).revision, name)
        }
        assertEquals(listOf(listOf(1996, 8, 11)), key("BS Zelda no Densetsu (Japan) (1996-08-11)"))
    }

    @Test
    fun aVersionTagKeepsTheNoIntroStyle() {
        assertEquals(NameStyle.NO_INTRO, parseName("Bram Stoker's Dracula (USA) (Version 2.0)").style)
        assertEquals(NameStyle.NO_INTRO, parseName("Game (USA) (v1.1)").style)
        assertEquals(NameStyle.GOOD_TOOLS, parseName("Super Mario World (E) (V1.1)").style)
    }

    @Test
    fun aTosecVersionNeedsATosecDate() {
        val transmission = parseName("Namco Transmission v1.03 (USA)")
        assertEquals("Namco Transmission v1.03", transmission.title)
        assertEquals(Revision.ORIGINAL, transmission.revision)
        assertEquals("Elite", parseName("Elite v1.2 (19xx)(Acornsoft)").title)
    }

    @Test
    fun aTosecVersionInTheTitleIsARevision() {
        val p = parseName("F1 World Grand Prix v1.011 (1999)(Video System)(PAL)")
        assertEquals("F1 World Grand Prix", p.title)
        assertEquals(listOf(listOf(1, 11)), p.revision.keys)
        assertEquals("v1.011", p.revisionLabel)
        assertEquals("Street Fighter Alpha v2", parseName("Street Fighter Alpha v2 (USA)").title)
        assertEquals(Revision.ORIGINAL, parseName("Street Fighter Alpha v2 (USA)").revision)
    }

    @Test
    fun altTagsAreAlternates() {
        assertTrue(parseName("Game (USA) (Alt)").flags.alternate)
        assertTrue(parseName("Game (USA) (Alt 2)").flags.alternate)
        assertTrue(parseName("Game (USA) (Alternate Ending)").flags.alternate.not())
        assertTrue(parseName("Golden Tee 2K (v1.00) (alt protection)").flags.alternate.not())
        assertTrue(parseName("Trivia (Alt revision questions set 1)").flags.alternate.not())
    }

    @Test
    fun everyRetoolRegionIsARegion() {
        for (region in RETOOL_REGIONS) {
            assertEquals(listOf(Region(region)), parseName("Game ($region)").regions, region)
        }
        assertEquals(listOf(Region("Czech"), Region("Slovakia")), parseName("Game (Czech, Slovakia)").regions)
    }

    @Test
    fun threeDsTitleIdsAreRead() {
        val p = parseName("Pokemon X (USA) [0004000000055D00][v0].cia")
        assertEquals("0004000000055D00", p.titleId)
        assertEquals(0L, p.titleVersion)
    }

    private companion object {
        val RETOOL_REGIONS =
            listOf(
                "USA",
                "World",
                "Canada",
                "Europe",
                "UK",
                "Australia",
                "New Zealand",
                "Singapore",
                "Ireland",
                "Japan",
                "Asia",
                "Thailand",
                "Spain",
                "Mexico",
                "Argentina",
                "Peru",
                "Latin America",
                "Brazil",
                "Portugal",
                "France",
                "Belgium",
                "Netherlands",
                "Germany",
                "Austria",
                "Italy",
                "Switzerland",
                "Hong Kong",
                "China",
                "Taiwan",
                "Korea",
                "Russia",
                "Ukraine",
                "Estonia",
                "Poland",
                "Latvia",
                "Lithuania",
                "Denmark",
                "Norway",
                "Sweden",
                "Scandinavia",
                "Finland",
                "Iceland",
                "Hungary",
                "Czech",
                "Greece",
                "Macedonia",
                "India",
                "South Africa",
                "Israel",
                "Slovakia",
                "Turkey",
                "Croatia",
                "Slovenia",
                "United Arab Emirates",
                "Bulgaria",
                "Romania",
                "Albania",
                "Serbia",
                "Indonesia",
                "Unknown",
            )
    }
}
