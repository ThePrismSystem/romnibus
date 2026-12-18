package io.github.theprismsystem.romnibus.core.curation.retool

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RetoolMetadataTest {
    private val metadata =
        RetoolMetadata.parse(
            """{
              "Lagoon (Germany)": {"languages": ["De"]},
              "Lagoon (USA)": {"languages": ["En"], "localName": "Lagoon"},
              "Nameless (Japan)": {"localName": "Nameless"},
              "Empty (Japan)": {"languages": []},
              "Unknown (World)": {"languages": ["nolang"]}
            }""",
        )

    @Test
    fun languagesByFullName() {
        assertEquals(listOf("De"), metadata.languages("Lagoon (Germany)"))
        assertEquals(listOf("En"), metadata.languages("Lagoon (USA)"))
        assertNull(metadata.languages("Nope (USA)"))
    }

    @Test
    fun entriesCountEveryName() {
        assertEquals(5, metadata.entries)
    }

    @Test
    fun anEntryWithoutLanguagesIsAbsent() {
        assertNull(metadata.languages("Nameless (Japan)"))
        assertNull(metadata.languages("Empty (Japan)"))
        assertNull(metadata.languages("Unknown (World)"))
    }

    @Test
    fun badJsonIsAFormatError() {
        assertFailsWith<RetoolFormatException> { RetoolMetadata.parse("[1, 2]") }
        assertFailsWith<RetoolFormatException> { RetoolMetadata.parse("{not json") }
    }
}
