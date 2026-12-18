package io.github.theprismsystem.romnibus.core.curation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PresetsTest {
    @Test
    fun englishFirstIsTheDesktopChain() {
        val profile = Presets.profile(Preset.ENGLISH_FIRST)
        assertEquals(Preset.ENGLISH_FIRST, profile.preset)
        assertEquals(listOf("USA", "World", "Europe", "UK", "Australia", "Canada", "*", "Japan"), profile.regions)
        assertEquals(ListMode.PRIORITY, profile.regionMode)
        assertEquals(listOf("En"), profile.languages)
        assertEquals(ListMode.PRIORITY, profile.languageMode)
        assertEquals(CategoryRule.KEEP, profile.rule(Category.GAME))
        assertEquals(CategoryRule.DEMOTE, profile.rule(Category.PROTO))
        assertEquals(CategoryRule.DEMOTE, profile.rule(Category.BAD_DUMP))
        assertEquals(CategoryRule.KEEP, profile.rule(Category.ADD_ON))
        assertEquals(CategoryRule.KEEP, profile.rule(Category.TRANSLATION))
    }

    @Test
    fun everyRegionDropsWhatPropeRDrops() {
        val profile = Presets.profile(Preset.EVERY_REGION)
        val dropped =
            setOf(
                Category.ADD_ON,
                Category.APPLICATION,
                Category.BAD_DUMP,
                Category.BIOS,
                Category.COVERDISC,
                Category.BONUS_DISC,
                Category.DEMO,
                Category.KIOSK,
                Category.SAMPLE,
                Category.MANUAL,
                Category.MULTIMEDIA,
                Category.PIRATE,
                Category.PROTO,
                Category.BETA,
                Category.PREPRODUCTION,
                Category.UNLICENSED,
                Category.VIDEO,
            )
        assertEquals(dropped, Category.entries.filter { profile.rule(it) == CategoryRule.DROP }.toSet())
        assertEquals(CategoryRule.DEMOTE, profile.rule(Category.AFTERMARKET))
        assertEquals(CategoryRule.KEEP, profile.rule(Category.AUDIO))
        val regions = "USA, World, Canada, Europe, UK, Australia, New Zealand, Singapore, Ireland, Japan, Asia, *"
        assertEquals(regions.split(", "), profile.regions)
        assertEquals(ListMode.PRIORITY, profile.regionMode)
        assertEquals(emptyList(), profile.languages)
    }

    @Test
    fun theRegionalPresetsListTheirRegions() {
        val usa = Presets.profile(Preset.USA)
        assertEquals(listOf("USA", "World"), usa.regions)
        assertEquals(ListMode.FILTER, usa.regionMode)
        assertEquals(listOf("En"), usa.languages)
        val europe = Presets.profile(Preset.EUROPE)
        val europeRegions = "Europe, UK, World, Germany, France, Spain, Italy, Netherlands, Sweden, Australia, *"
        assertEquals(europeRegions.split(", "), europe.regions)
        assertEquals(listOf("En", "De", "Fr", "Es", "It"), europe.languages)
        val japan = Presets.profile(Preset.JAPAN)
        assertEquals(listOf("Japan", "World", "Asia", "*"), japan.regions)
        assertEquals(listOf("Ja", "En"), japan.languages)
        listOf(europe, japan).forEach {
            assertEquals(ListMode.PRIORITY, it.regionMode)
            assertEquals(ListMode.PRIORITY, it.languageMode)
        }
    }

    @Test
    fun everyPresetListsEachCriterionOnce() {
        val order =
            listOf(
                Criterion.DUMP_QUALITY,
                Criterion.RETAIL,
                Criterion.LANGUAGE,
                Criterion.REGION,
                Criterion.EDITION,
                Criterion.REVISION,
                Criterion.CLONE_PRIORITY,
            )
        Preset.entries.forEach {
            val profile = Presets.profile(it)
            assertEquals(it, profile.preset)
            assertEquals(order, profile.criteria, "$it")
            assertEquals(emptyMap(), profile.criteriaBySystem)
            assertEquals(RevisionPreference.NEWEST, profile.revisions)
            assertFalse(profile.preferRereleases)
            assertTrue(profile.keepWithoutLanguage)
            assertEquals(Category.entries.toSet(), profile.categories.keys)
        }
    }
}
