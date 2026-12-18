package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.names.Region
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileTest {
    private val englishFirst = Presets.profile(Preset.ENGLISH_FIRST)

    private fun regionFilter(vararg regions: String) =
        englishFirst.copy(regions = regions.toList(), regionMode = ListMode.FILTER)

    private fun languageFilter(vararg languages: String) =
        englishFirst.copy(languages = languages.toList(), languageMode = ListMode.FILTER)

    @Test
    fun unlistedRegionsRankAtTheWildcard() {
        assertEquals(0, englishFirst.regionRank(Region.USA))
        assertEquals(7, englishFirst.regionRank(Region.JAPAN))
        assertEquals(6, englishFirst.regionRank(Region.BRAZIL))
    }

    @Test
    fun withoutAWildcardUnlistedRegionsRankLast() {
        val usa = Presets.profile(Preset.USA)
        assertEquals(1, usa.regionRank(Region.WORLD))
        assertEquals(2, usa.regionRank(Region.JAPAN))
    }

    @Test
    fun worldPassesAFilterThatListsUsaEuropeOrJapan() {
        listOf(
            "USA",
            "Europe",
            "Japan",
        ).forEach { assertTrue(regionFilter(it).passesRegions(listOf(Region.WORLD)), it) }
        assertFalse(regionFilter("Brazil").passesRegions(listOf(Region.WORLD)))
        assertFalse(regionFilter("USA").passesRegions(listOf(Region.JAPAN)))
        assertTrue(regionFilter("USA").passesRegions(listOf(Region.JAPAN, Region.USA)))
        assertTrue(regionFilter("USA", "*").passesRegions(listOf(Region.JAPAN)))
        assertTrue(regionFilter().passesRegions(listOf(Region.JAPAN)))
        assertTrue(englishFirst.copy(regions = listOf("USA")).passesRegions(listOf(Region.JAPAN)))
    }

    @Test
    fun unknownRegionsPassTheFilter() {
        assertTrue(regionFilter("USA").passesRegions(emptyList()))
        assertTrue(regionFilter("USA").passesRegions(listOf(Region("Unknown"))))
    }

    @Test
    fun unknownLanguagesPassTheFilter() {
        assertTrue(languageFilter("En").passesLanguages(emptyList()))
        assertFalse(languageFilter("En").passesLanguages(listOf("Ja")))
        assertTrue(languageFilter("En").passesLanguages(listOf("Ja", "En")))
        assertTrue(languageFilter().passesLanguages(listOf("Ja")))
        assertTrue(englishFirst.passesLanguages(listOf("Ja")))
        assertTrue(languageFilter("Zh").passesLanguages(listOf("Zh-Hant")))
    }

    @Test
    fun languageRankTakesTheBestListedLanguage() {
        val japan = Presets.profile(Preset.JAPAN)
        assertEquals(0, japan.languageRank(listOf("En", "Ja")))
        assertEquals(1, japan.languageRank(listOf("En")))
        assertEquals(1, japan.languageRank(listOf("De", "En")))
        assertEquals(2, japan.languageRank(listOf("De")))
        assertEquals(2, japan.languageRank(emptyList()))
        val none = englishFirst.copy(languages = emptyList())
        assertEquals(none.languageRank(listOf("De")), none.languageRank(listOf("En")))
    }

    @Test
    fun aBareLanguageMatchesItWithAnyScriptOrRegion() {
        assertEquals(0, englishFirst.copy(languages = listOf("Zh")).languageRank(listOf("Zh-Hant")))
        assertEquals(1, englishFirst.copy(languages = listOf("Zh-Hans")).languageRank(listOf("Zh-Hant")))
        assertEquals(0, englishFirst.copy(languages = listOf("Zh-Hant")).languageRank(listOf("Zh")))
        assertTrue(languageFilter("Pt-BR").passesLanguages(listOf("Pt")))
        assertFalse(languageFilter("Pt-BR").passesLanguages(listOf("Pt-PT")))
    }

    @Test
    fun aSystemOrderReplacesTheDefault() {
        val profile =
            englishFirst.copy(
                criteriaBySystem = mapOf("snes" to listOf(Criterion.REGION, Criterion.LANGUAGE)),
            )
        assertEquals(listOf(Criterion.REGION, Criterion.LANGUAGE), profile.criteriaFor("snes"))
        assertEquals(englishFirst.criteria, profile.criteriaFor("nes"))
    }

    @Test
    fun aMissingCategoryTakesItsEnglishFirstRule() {
        val profile = englishFirst.copy(categories = mapOf(Category.GAME to CategoryRule.DROP))
        assertEquals(CategoryRule.DROP, profile.rule(Category.GAME))
        assertEquals(CategoryRule.DEMOTE, profile.rule(Category.BAD_DUMP))
        assertEquals(CategoryRule.DEMOTE, profile.rule(Category.DEMO))
        assertEquals(CategoryRule.KEEP, profile.rule(Category.BIOS))
        assertEquals(CategoryRule.KEEP, profile.rule(Category.HACK))
    }

    @Test
    fun theJsonFormatIsStable() {
        val json =
            listOf(
                """{"preset":"ENGLISH_FIRST","categories":{"game":"KEEP","bad_dump":"DEMOTE","overdump":"DEMOTE",""",
                """"alternate":"DEMOTE","fixed":"DEMOTE","trained":"DEMOTE","cracked":"DEMOTE","demo":"DEMOTE",""",
                """"kiosk":"DEMOTE","sample":"DEMOTE","proto":"DEMOTE","beta":"DEMOTE","preproduction":"DEMOTE",""",
                """"promo":"DEMOTE","unlicensed":"DEMOTE","pirate":"DEMOTE","bootleg":"DEMOTE",""",
                """"aftermarket":"DEMOTE","homebrew":"DEMOTE","public_domain":"DEMOTE","bios":"KEEP",""",
                """"application":"KEEP","add_on":"KEEP",""",
                """"audio":"KEEP","video":"KEEP","multimedia":"KEEP","educational":"KEEP","manual":"KEEP",""",
                """"bonus_disc":"KEEP","coverdisc":"KEEP","hack":"KEEP","translation":"KEEP"},""",
                """"regions":["USA","World","Europe","UK","Australia","Canada","*","Japan"],"regionMode":"PRIORITY",""",
                """"languages":["En"],"languageMode":"PRIORITY","keepWithoutLanguage":true,""",
                """"criteria":["DUMP_QUALITY","RETAIL","LANGUAGE","REGION","EDITION","REVISION","CLONE_PRIORITY"],""",
                """"criteriaBySystem":{},"revisions":"NEWEST","preferRereleases":false}""",
            ).joinToString("")
        assertEquals(json, Json.encodeToString(Profile.serializer(), englishFirst))
        assertEquals(englishFirst, Json.decodeFromString(Profile.serializer(), json))
    }
}
