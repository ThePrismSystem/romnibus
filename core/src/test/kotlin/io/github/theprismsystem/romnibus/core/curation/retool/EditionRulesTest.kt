package io.github.theprismsystem.romnibus.core.curation.retool

import io.github.theprismsystem.romnibus.core.names.Region
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private const val CONFIG = """{
  "budgetEditions": [["(Greatest Hits)", "string"], ["\\s?\\(Best \\d+\\)", "regex"]],
  "modernEditions": [["\\s?\\((?:\\w*?,?\\s)*Switch Online(?:,?\\s\\w*?)*\\)", "regex"]],
  "promoteEditions": [["(SGB Enhanced)", "string"]],
  "demoteEditions": [["(Aftermarket)", "string"]],
  "languages": {"English": "En(?:-[A-Z][A-Z])?", "Japanese": "Ja", "Chinese (Simplified)": "Zh-Hans|Zh"},
  "defaultRegionOrder": {
    "USA": {"impliedLanguage": "English"},
    "Japan": {"impliedLanguage": "Japanese"},
    "China": {"impliedLanguage": "Chinese (Simplified)"},
    "Asia": {"impliedLanguage": ""}
  }
}"""

class EditionRulesTest {
    private val rules = EditionRules.parse(CONFIG)

    @Test
    fun eachListGivesItsEdition() {
        assertEquals(Edition.BUDGET, rules.editionOf("Game (USA) (Greatest Hits)"))
        assertEquals(Edition.BUDGET, rules.editionOf("Game (Japan) (Best 2)"))
        assertEquals(Edition.MODERN, rules.editionOf("Game (USA) (Switch Online)"))
        assertEquals(Edition.PROMOTED, rules.editionOf("Game (USA) (SGB Enhanced)"))
        assertEquals(Edition.DEMOTED, rules.editionOf("Game (World) (Aftermarket)"))
        assertEquals(Edition.ORIGINAL, rules.editionOf("Game (USA)"))
    }

    @Test
    fun aDemotedTagOutweighsAPromotedOne() {
        assertEquals(Edition.DEMOTED, rules.editionOf("Game (World) (SGB Enhanced) (Aftermarket)"))
        assertEquals(Edition.MODERN, rules.editionOf("Game (USA) (Greatest Hits) (Switch Online)"))
        assertEquals(Edition.BUDGET, rules.editionOf("Game (USA) (SGB Enhanced) (Greatest Hits)"))
    }

    @Test
    fun impliedLanguagesComeFromTheRegionOrder() {
        assertEquals("En", rules.impliedLanguage(Region.USA))
        assertEquals("Ja", rules.impliedLanguage(Region.JAPAN))
        assertEquals("Zh-Hans", rules.impliedLanguage(Region.CHINA))
        assertNull(rules.impliedLanguage(Region.ASIA))
        assertNull(rules.impliedLanguage(Region("Atlantis")))
    }

    @Test
    fun aConfigWithoutTablesHasNoEditionsOrLanguages() {
        val empty = EditionRules.parse("{}")
        assertEquals(Edition.ORIGINAL, empty.editionOf("Game (USA) (Greatest Hits)"))
        assertNull(empty.impliedLanguage(Region.USA))
    }

    @Test
    fun aRegionWithoutAKnownLanguageImpliesNone() {
        val rules =
            EditionRules.parse(
                """{"languages": {"Weird": "(?:x)"},
                  "defaultRegionOrder": {
                    "Narnia": {}, "Oz": {"impliedLanguage": "Klingon"}, "Lilliput": {"impliedLanguage": "Weird"}}}""",
            )
        assertNull(rules.impliedLanguage(Region("Narnia")))
        assertNull(rules.impliedLanguage(Region("Oz")))
        assertNull(rules.impliedLanguage(Region("Lilliput")))
    }

    @Test
    fun noneLeavesEveryNameOriginal() {
        assertEquals(Edition.ORIGINAL, EditionRules.NONE.editionOf("Game (USA) (Greatest Hits)"))
        assertNull(EditionRules.NONE.impliedLanguage(Region.USA))
    }

    @Test
    fun badJsonIsAFormatError() {
        assertFailsWith<RetoolFormatException> { EditionRules.parse("{not json") }
        assertFailsWith<RetoolFormatException> { EditionRules.parse("""{"budgetEditions": [["(", "regex"]]}""") }
        assertFailsWith<RetoolFormatException> { EditionRules.parse("""{"budgetEditions": [["only a pattern"]]}""") }
    }
}
