package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.curation.Category.ADD_ON
import io.github.theprismsystem.romnibus.core.curation.Category.AFTERMARKET
import io.github.theprismsystem.romnibus.core.curation.Category.ALTERNATE
import io.github.theprismsystem.romnibus.core.curation.Category.APPLICATION
import io.github.theprismsystem.romnibus.core.curation.Category.AUDIO
import io.github.theprismsystem.romnibus.core.curation.Category.BAD_DUMP
import io.github.theprismsystem.romnibus.core.curation.Category.BETA
import io.github.theprismsystem.romnibus.core.curation.Category.BIOS
import io.github.theprismsystem.romnibus.core.curation.Category.BONUS_DISC
import io.github.theprismsystem.romnibus.core.curation.Category.BOOTLEG
import io.github.theprismsystem.romnibus.core.curation.Category.COVERDISC
import io.github.theprismsystem.romnibus.core.curation.Category.CRACKED
import io.github.theprismsystem.romnibus.core.curation.Category.DEMO
import io.github.theprismsystem.romnibus.core.curation.Category.EDUCATIONAL
import io.github.theprismsystem.romnibus.core.curation.Category.FIXED
import io.github.theprismsystem.romnibus.core.curation.Category.GAME
import io.github.theprismsystem.romnibus.core.curation.Category.HACK
import io.github.theprismsystem.romnibus.core.curation.Category.HOMEBREW
import io.github.theprismsystem.romnibus.core.curation.Category.KIOSK
import io.github.theprismsystem.romnibus.core.curation.Category.MANUAL
import io.github.theprismsystem.romnibus.core.curation.Category.MULTIMEDIA
import io.github.theprismsystem.romnibus.core.curation.Category.OVERDUMP
import io.github.theprismsystem.romnibus.core.curation.Category.PIRATE
import io.github.theprismsystem.romnibus.core.curation.Category.PREPRODUCTION
import io.github.theprismsystem.romnibus.core.curation.Category.PROMO
import io.github.theprismsystem.romnibus.core.curation.Category.PROTO
import io.github.theprismsystem.romnibus.core.curation.Category.PUBLIC_DOMAIN
import io.github.theprismsystem.romnibus.core.curation.Category.SAMPLE
import io.github.theprismsystem.romnibus.core.curation.Category.TRAINED
import io.github.theprismsystem.romnibus.core.curation.Category.TRANSLATION
import io.github.theprismsystem.romnibus.core.curation.Category.UNLICENSED
import io.github.theprismsystem.romnibus.core.curation.Category.VIDEO
import io.github.theprismsystem.romnibus.core.curation.retool.CloneMatch
import io.github.theprismsystem.romnibus.core.identify.ArcadeMatch
import io.github.theprismsystem.romnibus.core.names.parseName
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class CategoryTest {
    private fun of(
        fullName: String,
        fileName: String = "$fullName.sfc",
        datCategory: String? = null,
        clone: CloneMatch? = null,
        arcade: ArcadeMatch? = null,
    ) = Categories.of(parseName(fullName), parseName(fileName), datCategory, clone, arcade)

    @Test
    fun eachTagGivesItsCategory() {
        for ((name, category) in TAGS) {
            assertEquals(true, category in of(name), "$name gives $category, not ${of(name)}")
        }
    }

    @Test
    fun wordsInsideOtherWordsGiveNothing() {
        for (name in listOf(
            "Demolition Man (USA)",
            "Pepkid (USA)",
            "Programmer's Revenge (USA)",
            "Alpha Mission (USA)",
            "Themes of Beta (Europe)",
            "Bootleg Hunter (USA)",
        )) {
            assertEquals(setOf(GAME), of(name), name)
        }
    }

    @Test
    fun datAndCloneListCategoriesAdd() {
        assertEquals(setOf(APPLICATION), of("Game (USA)", datCategory = "Applications"))
        assertEquals(setOf(DEMO), of("Game (USA)", clone = CloneMatch("Game", categories = setOf("Games", "Demos"))))
        assertEquals(
            setOf(EDUCATIONAL, COVERDISC),
            of("Game (USA)", datCategory = "Educational", clone = CloneMatch("Game", categories = setOf("Coverdiscs"))),
        )
        val retoolNames =
            mapOf(
                "Demos" to DEMO,
                "Preproduction" to PREPRODUCTION,
                "Applications" to APPLICATION,
                "Add-Ons" to ADD_ON,
                "Audio" to AUDIO,
                "Bonus Discs" to BONUS_DISC,
                "Coverdiscs" to COVERDISC,
                "Educational" to EDUCATIONAL,
                "Multimedia" to MULTIMEDIA,
                "Promotional" to PROMO,
                "Video" to VIDEO,
                "Console" to BIOS,
                "BIOS" to BIOS,
            )
        for ((name, category) in retoolNames) assertEquals(setOf(category), of("Game (USA)", datCategory = name), name)
        assertEquals(setOf(GAME), of("Game (USA)", datCategory = "Games"))
        assertEquals(setOf(GAME), of("Game (USA)", datCategory = "Something New"))
    }

    @Test
    fun anArcadeSetsBiosAndBootlegsAreSo() {
        assertEquals(setOf(BIOS), of("neogeo", arcade = arcadeMatch("Neo-Geo MV-6F", isBios = true)))
        assertEquals(setOf(BOOTLEG), of("sf2b", arcade = arcadeMatch("Street Fighter II (Bootleg, set 2)")))
        assertEquals(setOf(GAME), of("ffight", arcade = arcadeMatch("Final Fight (World, set 1)")))
    }

    @Test
    fun aGameIsAGameUnlessItHasAReleaseOrContentCategory() {
        assertEquals(setOf(GAME), of("Game (USA)"))
        assertEquals(setOf(ALTERNATE, GAME), of("Game (USA) (Alt)"))
        assertEquals(setOf(PROTO), of("Game (USA) (Proto)"))
        assertEquals(setOf(MANUAL), of("Game (USA) (Manual)"))
        assertEquals(setOf(HACK, GAME), of("Game (USA)", "Game (USA) [h1].sfc"))
    }

    @Test
    fun aBadDumpOfADemoIsBoth() {
        assertEquals(setOf(BAD_DUMP, DEMO), of("Game (USA) (Demo) [b1]"))
        assertEquals(setOf(BAD_DUMP, DEMO), of("Game (USA) (Demo)", "Game (U) (Demo) [b1].smc"))
    }

    @Test
    fun withoutTheFileNameOnlyTheReleaseCounts() {
        assertEquals(setOf(GAME), Categories.of(parseName("Dot Hack (USA)"), null, null, null, null))
        assertEquals(setOf(ALTERNATE, GAME), Categories.of(parseName("Game (USA) (Alt)"), null, null, null, null))
    }

    @Test
    fun translationsAndHacksComeFromTheFileName() {
        assertEquals(setOf(TRANSLATION, GAME), of("Game (Japan)", "Game (Japan) [T+Eng1.0].sfc"))
        assertEquals(setOf(HACK, GAME), of("Game (USA)", "Game Hack (USA).sfc"))
        assertEquals(setOf(GAME), of("Game Hack (USA) [T+Eng]", "Game (USA).sfc"))
    }

    @Test
    fun categoriesSerializeInSnakeCase() {
        assertEquals("\"bad_dump\"", Json.encodeToString(Category.serializer(), BAD_DUMP))
        assertEquals(PUBLIC_DOMAIN, Json.decodeFromString(Category.serializer(), "\"public_domain\""))
        assertEquals(32, Category.entries.size)
        assertEquals(CategoryGroup.CONTENT, BONUS_DISC.group)
    }

    private companion object {
        val TAGS =
            listOf(
                "Game (USA) [b1]" to BAD_DUMP,
                "Game (USA) [o1]" to OVERDUMP,
                "Game (USA) [a1]" to ALTERNATE,
                "Game (USA) (Alt)" to ALTERNATE,
                "Game (USA) (Alt 2)" to ALTERNATE,
                "Game (USA) [f1]" to FIXED,
                "Game (USA) [t1]" to TRAINED,
                "Game (USA) (Cracked)" to CRACKED,
                "Game (USA) [p1]" to PIRATE,
                "Game (USA) (Pirate)" to PIRATE,
                "Game (USA) (Demo)" to DEMO,
                "Game (USA) (Demo 2)" to DEMO,
                "Game (USA) (Demo-CD)" to DEMO,
                "Game (USA) (Trade Demo)" to DEMO,
                "Game (USA) (Demo, Promo)" to DEMO,
                "Game (USA) (Preview)" to DEMO,
                "Game (USA) (GameCube Preview)" to DEMO,
                "Game (USA) (Trial)" to DEMO,
                "Game (Japan) (@barai)" to DEMO,
                "Game (Japan) (Taikenban)" to DEMO,
                "Game (Japan) (Tentou Taikenban)" to DEMO,
                "Game Trial Edition (Japan)" to DEMO,
                "Game (USA) (Kiosk)" to KIOSK,
                "Game (USA) (Wi-Fi Kiosk)" to KIOSK,
                "PSP System Kiosk (USA)" to KIOSK,
                "Kiosk Demo Disc (USA)" to KIOSK,
                "Game (USA) (Sample)" to SAMPLE,
                "Game (USA) (Proto)" to PROTO,
                "Game (USA) (Proto 2)" to PROTO,
                "Game (USA) (Beta)" to BETA,
                "Game (USA) (Beta 3)" to BETA,
                "Game (USA) (Alpha)" to PREPRODUCTION,
                "Game (USA) (Pre-Production)" to PREPRODUCTION,
                "Game (USA) (Prerelease)" to PREPRODUCTION,
                "Game (USA) (Possible Proto)" to PREPRODUCTION,
                "Game (USA) (Review Code)" to PREPRODUCTION,
                "Game (USA) (Debug)" to PREPRODUCTION,
                "Game (USA) (Promo)" to PROMO,
                "Game EPK (USA)" to PROMO,
                "Game Press Kit (USA)" to PROMO,
                "Game (USA) (Unl)" to UNLICENSED,
                "Game (World) (Aftermarket) (Unl)" to AFTERMARKET,
                "Game (World) (Homebrew)" to HOMEBREW,
                "Game (PD)" to PUBLIC_DOMAIN,
                "Game (USA) (Bootleg)" to BOOTLEG,
                "[BIOS] Game Boy Advance (World)" to BIOS,
                "Super FX (USA) (Enhancement Chip)" to BIOS,
                "Game (USA) (Program)" to APPLICATION,
                "Game (USA) (Test Program)" to APPLICATION,
                "Game Check Program (Japan)" to APPLICATION,
                "Game Sample Program (Japan)" to APPLICATION,
                "Game (USA) (Manual)" to MANUAL,
                "Game (USA) (Addon)" to ADD_ON,
                "Game (USA) (Addon for XBLA)" to ADD_ON,
                "Game (USA) (DLC)" to ADD_ON,
                "Game (USA) (Avatar)" to ADD_ON,
                "Game (USA) (Theme)" to ADD_ON,
                "Game (USA) (Soundtrack)" to AUDIO,
                "Game (USA) (Trailer)" to VIDEO,
                "Game (USA) (Movie Trailer)" to VIDEO,
                "Game (USA) (Game Boy Advance Video)" to VIDEO,
                "Game (Japan) (Magazine)" to MULTIMEDIA,
            )
    }
}
