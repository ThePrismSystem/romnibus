package io.github.theprismsystem.romnibus.core.curation.retool

import io.github.theprismsystem.romnibus.core.names.Region
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private const val CLONES = """{"variants": [
  {"group": "Kirby Super Star", "titles": [
    {"searchTerm": "Hoshi no Kirby - Super Deluxe"}, {"searchTerm": "Kirby Super Star"},
    {"searchTerm": "Kirby's Fun Pak"}]},
  {"group": "Alien Cat 2", "titles": [{"searchTerm": "Alien Cat 2"}],
   "supersets": [{"searchTerm": "Alien Cat 2 - Enhanced Edition"}],
   "compilations": [{"searchTerm": "Big Compilation Pack"}]},
  {"group": "Full Name Game", "titles": [{"searchTerm": "Full Name Game (Europe) (Beta)", "nameType": "full"}]},
  {"group": "Regex Test Game", "titles": [{"searchTerm": "^Regex Test Game - .* \\(Japan\\)$", "nameType": "regex"}]}
]}"""

/** Ranks regions by their place in [order], and every other region after them. */
private fun rank(order: List<Region>): (Region) -> Int =
    { region ->
        order.indexOf(region).takeIf { it >= 0 }
            ?: order.size
    }

private val ANY = rank(listOf(Region.USA))

private fun CloneList.group(
    fullName: String,
    title: String,
    regions: List<Region> = emptyList(),
    languages: List<String> = emptyList(),
    regionRank: (Region) -> Int = ANY,
) = match(fullName, title, regions, languages, regionRank)?.group

class CloneListTest {
    private val clones = CloneList.parse(CLONES)

    @Test
    fun kirbyVariantsShareAGroup() {
        listOf(
            "Hoshi no Kirby - Super Deluxe (Japan)" to "Hoshi no Kirby - Super Deluxe",
            "Kirby's Fun Pak (Europe)" to "Kirby's Fun Pak",
            "Kirby Super Star (USA)" to "Kirby Super Star",
        ).forEach { (full, title) -> assertEquals("Kirby Super Star", clones.group(full, title), full) }
    }

    @Test
    fun anUnknownTitleHasNoGroup() {
        assertNull(clones.match("Super Metroid (USA)", "Super Metroid", emptyList(), emptyList(), ANY))
    }

    @Test
    fun supersetsJoinTheGroupButCompilationsDoNot() {
        assertEquals(
            "Alien Cat 2",
            clones.group("Alien Cat 2 - Enhanced Edition (World)", "Alien Cat 2 - Enhanced Edition"),
        )
        assertNull(clones.group("Big Compilation Pack (USA)", "Big Compilation Pack"))
    }

    @Test
    fun aFullNameEntryMatchesOnlyTheFullName() {
        assertEquals("Full Name Game", clones.group("Full Name Game (Europe) (Beta)", "Full Name Game"))
        assertNull(clones.group("Full Name Game (USA)", "Full Name Game"))
    }

    @Test
    fun aRegexEntryMatchesTheFullName() {
        assertEquals("Regex Test Game", clones.group("Regex Test Game - Special (Japan)", "Regex Test Game - Special"))
        assertNull(clones.group("Regex Test Game (USA)", "Regex Test Game"))
    }

    @Test
    fun lookAroundRegexesWork() {
        val list =
            CloneList.parse(
                """{"variants": [
                  {"group": "Blockage", "titles": [
                    {"searchTerm": "^Blockage \\((?:(?!NESDev .*).)*$", "nameType": "regex"}]},
                  {"group": "Kirby Super Star", "titles": [{"searchTerm": "Kirby's Fun Pak"}]}
                ]}""",
            )
        assertEquals("Blockage", list.group("Blockage (World) (Proto)", "Blockage"))
        assertNull(list.group("Blockage (World) (NESDev Compo 2020)", "Blockage"))
        assertEquals("Kirby Super Star", list.group("Kirby's Fun Pak (Europe)", "Kirby's Fun Pak"))
    }

    @Test
    fun aRegionFilterMovesATitle() {
        val list =
            CloneList.parse(
                """{"variants": [{"group": "Casper", "titles": [{"searchTerm": "Casper", "filters": [
                  {"conditions": {"matchRegions": ["Japan"]}, "results": {"group": "Casper (Japan)"}}]}]}]}""",
            )
        assertEquals("Casper (Japan)", list.group("Casper (Japan)", "Casper", listOf(Region.JAPAN)))
        assertEquals("Casper", list.group("Casper (USA)", "Casper", listOf(Region.USA)))
    }

    @Test
    fun everyConditionOfAFilterMustHold() {
        val list =
            CloneList.parse(
                """{"variants": [{"group": "Game", "titles": [{"searchTerm": "Game", "filters": [
                  {"conditions": {"matchLanguages": ["Fr"], "matchString": "\\(Special\\)"},
                   "results": {"group": "Game Special"}}]}]}]}""",
            )
        assertEquals("Game", list.group("Game (France)", "Game", languages = listOf("Fr")))
        assertEquals("Game", list.group("Game (USA) (Special)", "Game", languages = listOf("En")))
        assertEquals("Game Special", list.group("Game (France) (Special)", "Game", languages = listOf("Fr")))
    }

    @Test
    fun aRegionOrderFilterFollowsTheRanking() {
        val list =
            CloneList.parse(
                """{"variants": [{"group": "Game", "titles": [{"searchTerm": "Game", "filters": [
                  {"conditions": {"regionOrder": {"higherRegions": ["Japan"], "lowerRegions": ["All other regions"]}},
                   "results": {"group": "Game (Japan first)"}}]}]}]}""",
            )
        val japanFirst = rank(listOf(Region.JAPAN, Region.USA, Region.EUROPE))
        val usaFirst = rank(listOf(Region.USA, Region.JAPAN, Region.EUROPE))
        assertEquals("Game (Japan first)", list.group("Game (USA)", "Game", regionRank = japanFirst))
        assertEquals("Game", list.group("Game (USA)", "Game", regionRank = usaFirst))
    }

    @Test
    fun priorityCategoriesAndEnglishFriendlyComeFromTheTitle() {
        val list =
            CloneList.parse(
                """{"variants": [{"group": "Game", "categories": ["Games"], "titles": [
                  {"searchTerm": "Game Demo", "priority": 2, "categories": ["Demos"], "englishFriendly": true},
                  {"searchTerm": "Game"}]}]}""",
            )
        assertEquals(
            CloneMatch("Game", priority = 2, categories = setOf("Demos"), englishFriendly = true),
            list.match("Game Demo (Japan)", "Game Demo", emptyList(), emptyList(), ANY),
        )
        assertEquals(
            CloneMatch("Game", categories = setOf("Games")),
            list.match("Game (USA)", "Game", emptyList(), emptyList(), ANY),
        )
    }

    @Test
    fun priorityAndEnglishFriendlyCanComeFromTheVariant() {
        val list =
            CloneList.parse(
                """{"variants": [{"group": "Other", "priority": 4, "englishFriendly": true,
                  "titles": [{"searchTerm": "Other"}]}]}""",
            )
        assertEquals(
            CloneMatch("Other", priority = 4, englishFriendly = true),
            list.match("Other (Japan)", "Other", emptyList(), emptyList(), ANY),
        )
    }

    @Test
    fun aRegionOrderFilterComparesTheRegionsItNames() {
        val list =
            CloneList.parse(
                """{"variants": [{"group": "Game", "titles": [{"searchTerm": "Game", "filters": [
                  {"conditions": {"regionOrder": {"higherRegions": ["Europe"], "lowerRegions": ["Spain"]}},
                   "results": {"group": "Game (Europe first)"}},
                  {"conditions": {"regionOrder": {"higherRegions": ["All other regions"], "lowerRegions": ["Japan"]}},
                   "results": {"englishFriendly": true}},
                  {"conditions": {"regionOrder": {"higherRegions": [], "lowerRegions": ["Japan"]}},
                   "results": {"group": "Never"}}]}]}]}""",
            )
        val europeFirst = rank(listOf(Region.EUROPE, Region.SPAIN, Region.JAPAN))
        val spainFirst = rank(listOf(Region.SPAIN, Region.EUROPE))
        val japanFirst = rank(listOf(Region.JAPAN, Region.EUROPE, Region.SPAIN))
        assertEquals(
            CloneMatch("Game (Europe first)", englishFriendly = true),
            list.match("Game (Spain)", "Game", emptyList(), emptyList(), europeFirst),
        )
        assertEquals(
            CloneMatch("Game", englishFriendly = true),
            list.match("Game (Spain)", "Game", emptyList(), emptyList(), spainFirst),
        )
        assertEquals(
            CloneMatch("Game (Europe first)"),
            list.match("Game (Spain)", "Game", emptyList(), emptyList(), japanFirst),
        )
    }

    @Test
    fun aFilterWithoutConditionsAlwaysApplies() {
        val list =
            CloneList.parse(
                """{"variants": [{"group": "Game", "titles": [
                  {"searchTerm": "Game", "filters": [{"results": {}}]}]}]}""",
            )
        assertEquals(CloneMatch("Game"), list.match("Game (USA)", "Game", emptyList(), emptyList(), ANY))
    }

    @Test
    fun aFilterCanSetPriorityAndCategories() {
        val list =
            CloneList.parse(
                """{"variants": [{"group": "Game", "titles": [{"searchTerm": "Game", "filters": [
                  {"conditions": {"matchRegions": ["Japan"]},
                   "results": {"priority": 3, "categories": ["Promotional"]}}]}]}]}""",
            )
        assertEquals(
            CloneMatch("Game", priority = 3, categories = setOf("Promotional")),
            list.match("Game (Japan)", "Game", listOf(Region.JAPAN), emptyList(), ANY),
        )
    }

    @Test
    fun badJsonOrABadRegexIsAFormatError() {
        assertFailsWith<RetoolFormatException> { CloneList.parse("{not json") }
        assertFailsWith<RetoolFormatException> { CloneList.parse("""{"variants": [{"titles": []}]}""") }
        assertFailsWith<RetoolFormatException> { CloneList.parse("""{"variants": [{"group": "G", "titles": [{}]}]}""") }
        assertFailsWith<RetoolFormatException> {
            CloneList.parse(
                """{"variants": [{"group": "G", "titles": [{"searchTerm": "G", "englishFriendly": "yes"}]}]}""",
            )
        }
        assertEquals(null, RetoolFormatException("No cause").cause)
        val error =
            assertFailsWith<RetoolFormatException> {
                CloneList.parse(
                    """{"variants": [{"group": "G", "titles": [{"searchTerm": "(unclosed", "nameType": "regex"}]}]}""",
                )
            }
        assertEquals(true, error.message?.contains("(unclosed"))
    }
}
