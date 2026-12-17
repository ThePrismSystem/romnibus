package io.github.theprismsystem.romnibus.core.names

import kotlin.test.Test
import kotlin.test.assertEquals

class TitlesTest {
    @Test
    fun normalization() {
        assertEquals("legend of zelda a link to the past", normalizeTitle("Legend of Zelda, The - A Link to the Past"))
        assertEquals(normalizeTitle("Hoshi no Kirby Super Deluxe"), normalizeTitle("Hoshi no Kirby - Super Deluxe"))
        assertEquals(normalizeTitle("Addams Family, The"), normalizeTitle("The Addams Family"))
        assertEquals("pokemon", normalizeTitle("Pokémon"))
        assertEquals("kirbys avalanche", normalizeTitle("Kirby's Avalanche"))
    }

    @Test
    fun plusAndAmpersandReadAsAnd() {
        val and = normalizeTitle("Super Mario All-Stars and Super Mario World")
        assertEquals(and, normalizeTitle("Super Mario All-Stars + Super Mario World"))
        assertEquals(and, normalizeTitle("Super Mario All-Stars & Super Mario World"))
        assertEquals("thrust platinum", normalizeTitle("Thrust+ Platinum"))
        assertEquals("inv", normalizeTitle("INV+"))
    }

    @Test
    fun defaultLanguageByRegion() {
        assertEquals(listOf("En"), defaultLanguages(listOf(Region.USA)))
        assertEquals(listOf("Ja"), defaultLanguages(listOf(Region.JAPAN)))
        assertEquals(listOf("En"), defaultLanguages(listOf(Region.EUROPE)))
        assertEquals(listOf("De"), defaultLanguages(listOf(Region.GERMANY)))
        assertEquals(listOf("En", "Ja"), defaultLanguages(listOf(Region.USA, Region.JAPAN)))
    }
}
