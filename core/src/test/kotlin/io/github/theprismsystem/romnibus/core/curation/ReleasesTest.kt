package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.curation.retool.Edition
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.names.Region
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.platform.Platforms
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReleasesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val curation by lazy { TestCuration(tmp.root.toPath()) }
    private val datCategories = mutableMapOf<Pair<String, String>, String>()
    private val releases by lazy { Releases(curation.data) { dat, game -> datCategories[dat to game] } }
    private val snes = Platforms.all.getValue("snes")
    private val order = listOf(Region.USA, Region.EUROPE, Region.JAPAN)

    @After
    fun close() = curation.close()

    private fun of(
        candidate: Candidate,
        platform: PlatformMap = Platforms.all.getValue(candidate.platform),
    ) = releases.of(candidate, platform) { order.indexOf(it).takeIf { i -> i >= 0 } ?: order.size }

    @Test
    fun theDatNameDecidesTheFactsOfAnIdentifiedFile() {
        val release = of(candidate("Super Mario World (U) [!].smc", "Super Mario World (USA)"))
        assertEquals("Super Mario World (USA)", release.fullName)
        assertEquals("Super Mario World", release.name.title)
        assertEquals(listOf(Region.USA), release.regions)
        assertEquals(listOf("En"), release.languages)
        assertEquals(setOf(Category.GAME), release.categories)
        assertEquals(Edition.ORIGINAL, release.edition)
        assertNull(release.clone)
        assertTrue(release.fileName.flags.verified)
        assertEquals(NameQuality.GOOD_TOOLS, release.nameQuality)

        val loose = of(candidate("Some Game (Europe) (Proto).sfc"))
        assertEquals("Some Game (Europe) (Proto)", loose.fullName)
        assertEquals(listOf(Region.EUROPE), loose.regions)
        assertEquals(setOf(Category.PROTO), loose.categories)
        assertEquals(NameQuality.NO_INTRO, loose.nameQuality)
        assertEquals(NameQuality.BARE, of(candidate("smw.sfc")).nameQuality)
        val canonical = candidate("Super Mario World (USA).zip", "Super Mario World (USA)")
        assertEquals(NameQuality.CANONICAL, of(canonical).nameQuality)
    }

    @Test
    fun theRomNameKeepsTheTagsLibretroLeavesOffGameNames() {
        val unlicensed = of(candidate("2048.sfc", "2048 (World)", "2048 (World) (Aftermarket) (Unl).sfc"))
        assertEquals("2048 (World) (Aftermarket) (Unl)", unlicensed.fullName)
        assertEquals(setOf(Category.AFTERMARKET, Category.UNLICENSED), unlicensed.categories)
        val disc = of(candidate("Game (Japan).chd", "Game (Japan)", "Game (Japan) (Track 01).bin", "psx"))
        assertEquals("Game (Japan)", disc.fullName)
        val disk = of(candidate("Game (Europe).adf", "Game (Europe)", "sub/Game (Europe) (Disk 2).adf", "amiga"))
        assertEquals("Game (Europe) (Disk 2)", disk.fullName)
        assertEquals(2, disk.name.disc)
        assertEquals("Game (USA)", of(candidate("x.sfc", "Game (USA)", "Another Name.sfc")).fullName)
        val mid = "Memory Manager Plus (USA) (Unl) (Version 1.3)"
        assertEquals(mid, of(candidate("m.bin", "Memory Manager Plus (USA) (Version 1.3)", "$mid.bin", "ps2")).fullName)
        assertEquals(
            "Game (USA) (Rev 1)",
            of(candidate("x.sfc", "Game (USA) (Rev 1)", "Game (USA) (Unl).sfc")).fullName,
        )
        assertEquals("Game (USA)", of(candidate("x.sfc", "Game (USA)", "Game Plus (USA) (Unl).sfc")).fullName)
        assertEquals("x", of(candidate("x.sfc", "Game (USA)", null, kind = MatchKind.NAME)).fullName)
    }

    @Test
    fun aMatchWithoutARomNameTakesTheOfficialNameFromItsFile() {
        val official = "Amoeba Jump (World) (NTSC) (Aftermarket) (Unl)"
        val named = of(candidate("$official.a26", "Amoeba Jump (World)", null, "atari2600", MatchKind.NAME))
        assertEquals(official, named.fullName)
        assertEquals(setOf(Category.AFTERMARKET, Category.UNLICENSED), named.categories)
        assertEquals(NameQuality.CANONICAL, named.nameQuality)
        val bare = of(candidate("amoeba.a26", "Amoeba Jump (World)", null, "atari2600", MatchKind.NAME))
        assertEquals("amoeba", bare.fullName)
        assertEquals(NameQuality.BARE, bare.nameQuality)
    }

    @Test
    fun aNameMatchToAnotherReleaseOfItsTitleKeepsItsOwnName() {
        val release = of(candidate("Agony (USA) (Disk 2).adf", "Agony (Europe)", null, "amiga", MatchKind.NAME))
        assertEquals("Agony (USA) (Disk 2)", release.fullName)
        assertEquals(listOf(Region.USA), release.regions)
        assertEquals(NameQuality.NO_INTRO, release.nameQuality)
        val hashed = of(candidate("Agony (USA) (Disk 2).adf", "Agony (Europe)", "Agony (Europe).adf", "amiga"))
        assertEquals("Agony (Europe)", hashed.fullName)
    }

    @Test
    fun metadataIsFoundUnderTheDatGameWhenNotUnderTheFullName() {
        curation.install(
            DataPacks.RETOOL_METADATA,
            "Commodore - Amiga",
            """{"Game (Europe)": {"languages": ["De"]}, "Other (World) (Unl)": {"languages": ["nolang"]}}""",
        )
        assertEquals(
            listOf("De"),
            of(candidate("g.adf", "Game (Europe)", "Game (Europe) (Disk 2).adf", "amiga")).languages,
        )
        assertEquals(
            listOf("En"),
            of(candidate("o.adf", "Other (World)", "Other (World) (Unl).adf", "amiga")).languages,
        )
    }

    @Test
    fun theDatCategoryComesFromThePlatformsDats() {
        datCategories["Atari - Atari 2600" to "Test Cart (USA) (Unl)"] = "Applications"
        val byRomName = of(candidate("t.a26", "Test Cart (USA)", "Test Cart (USA) (Unl).a26", "atari2600"))
        assertEquals(setOf(Category.APPLICATION, Category.UNLICENSED), byRomName.categories)
        datCategories[checkNotNull(snes.dat) to "Coverdisc (Europe)"] = "Coverdiscs"
        assertEquals(setOf(Category.COVERDISC), of(candidate("c.sfc", "Coverdisc (Europe)")).categories)
        datCategories["Another - DAT" to "Other (USA)"] = "Demos"
        assertEquals(setOf(Category.GAME), of(candidate("o.sfc", "Other (USA)")).categories)
    }

    @Test
    fun languagePrecedence() {
        curation.install(
            DataPacks.RETOOL_METADATA,
            checkNotNull(snes.retool),
            """{"Lagoon (Germany)": {"languages": ["De"]}, "Lagoon (Europe) (En,Fr)": {"languages": ["Fr"]}}""",
        )
        assertEquals(listOf("En", "Fr"), of(candidate("Lagoon (E) [!].smc", "Lagoon (Europe) (En,Fr)")).languages)
        assertEquals(listOf("En", "De"), of(candidate("Lagoon (Europe) (En,De).sfc")).languages)
        assertEquals(listOf("De"), of(candidate("Lagoon (Germany).sfc", "Lagoon (Germany)")).languages)
        assertEquals(listOf("En"), of(candidate("Game (USA).sfc")).languages)
        assertEquals(listOf("En", "Ja"), of(candidate("Game (USA, Japan).sfc")).languages)
        assertEquals(emptyList(), of(candidate("Game (Unknown Land).sfc")).languages)
    }

    @Test
    fun retoolsConfigImpliesLanguagesAndEditions() {
        curation.install(
            DataPacks.RETOOL_CONFIG,
            "internal-config",
            """{"budgetEditions": [["(Greatest Hits)", "string"]], "languages": {"French": "Fr"},
              "defaultRegionOrder": {"Canada": {"impliedLanguage": "French"}}}""",
        )
        assertEquals(listOf("Fr"), of(candidate("Game (Canada).sfc")).languages)
        assertEquals(listOf("En", "Fr"), of(candidate("Game (USA, Canada).sfc")).languages)
        assertEquals(Edition.BUDGET, of(candidate("Game (USA) (Greatest Hits).sfc")).edition)
    }

    @Test
    fun aFileMatchedByItsBytesIsItsReleaseWhateverItsName() {
        val dotHack = "Dot Hack Part 1 - Infection (USA)"
        assertEquals(
            setOf(Category.GAME),
            of(candidate("$dotHack.chd", dotHack, "$dotHack (Track 01).bin", "ps2")).categories,
        )
        assertEquals(setOf(Category.GAME), of(candidate("Game (U) [a1] [T+Fre].smc", "Game (USA)")).categories)
        assertEquals(setOf(Category.HACK, Category.GAME), of(candidate("Super Mario World Hack (USA).sfc")).categories)
        val named = of(candidate("Game (U) [b1].smc", "Game (USA)", kind = MatchKind.NAME))
        assertEquals(setOf(Category.BAD_DUMP, Category.GAME), named.categories)
    }

    @Test
    fun aTranslationKeepsItsOriginalsLanguages() {
        val matched = of(candidate("Game (Japan) [T+Eng1.0].sfc", "Game (Japan)", kind = MatchKind.NAME))
        assertEquals(listOf("Ja"), matched.languages)
        assertEquals(setOf(Category.TRANSLATION, Category.GAME), matched.categories)
        assertEquals(listOf("Ja"), of(candidate("Game (Japan) [T+Eng1.0].sfc")).languages)
    }

    @Test
    fun englishFriendlyAddsEnglish() {
        curation.install(
            DataPacks.CLONE_LIST,
            checkNotNull(snes.retool),
            """{"variants": [{"group": "Game", "englishFriendly": true, "categories": ["Demos"],
              "titles": [{"searchTerm": "Game"}]}]}""",
        )
        val japanese = of(candidate("g.sfc", "Game (Japan)"))
        assertEquals("Game", japanese.clone?.group)
        assertEquals(listOf("Ja", "En"), japanese.languages)
        assertEquals(setOf(Category.DEMO), japanese.categories)
        assertEquals(listOf("En"), of(candidate("g.sfc", "Game (USA)")).languages)
        assertEquals(listOf("Ja"), of(candidate("o.sfc", "Other (Japan)")).languages)
    }

    @Test
    fun arcadeRegionsComeFromTheDescription() {
        fun regions(description: String) = of(arcadeCandidate(arcadeMatch(description))).regions
        val ffight = of(arcadeCandidate(arcadeMatch("Final Fight (World, set 1)")))
        assertEquals("Final Fight (World, set 1)", ffight.fullName)
        assertEquals(listOf(Region.WORLD), ffight.regions)
        assertEquals(listOf("En"), ffight.languages)
        assertEquals(listOf(Region.USA), regions("Street Fighter II: The World Warrior (USA 910206)"))
        assertEquals(listOf(Region.JAPAN), regions("Puzzle Bobble (Japan, B-System)"))
        assertEquals(listOf(Region.EUROPE, Region.JAPAN), regions("Game (Euro) (Japan, set 2)"))
        assertEquals(listOf(Region("Hong Kong")), regions("Game (Hong Kong)"))
        assertEquals(listOf(Region("Latin America")), regions("Game (Hispanic)"))
        assertEquals(emptyList(), regions("Game (set 1)"))
    }

    @Test
    fun verifiedMeansAHashMatchOrABang() {
        assertTrue(of(candidate("a.sfc", "Game (USA)")).verified)
        assertTrue(of(arcadeCandidate(arcadeMatch("Final Fight (World)"))).verified)
        assertTrue(of(candidate("Game (U) [!].smc")).verified)
        assertFalse(of(candidate("Game (USA).sfc", "Game (USA)", kind = MatchKind.NAME)).verified)
        assertFalse(of(candidate("Game (USA).sfc")).verified)
    }
}
