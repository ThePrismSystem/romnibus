package io.github.theprismsystem.romnibus.core.names

/** A release region as names label it. The constants have default languages; other regions keep just their label. */
@JvmInline
value class Region(
    val label: String,
) {
    companion object {
        val USA = Region("USA")
        val WORLD = Region("World")
        val EUROPE = Region("Europe")
        val UK = Region("UK")
        val AUSTRALIA = Region("Australia")
        val CANADA = Region("Canada")
        val JAPAN = Region("Japan")
        val KOREA = Region("Korea")
        val ASIA = Region("Asia")
        val BRAZIL = Region("Brazil")
        val CHINA = Region("China")
        val FRANCE = Region("France")
        val GERMANY = Region("Germany")
        val SPAIN = Region("Spain")
        val ITALY = Region("Italy")
        val NETHERLANDS = Region("Netherlands")
        val SWEDEN = Region("Sweden")
    }
}

private val DEFAULT_LANGUAGE =
    mapOf(
        Region.USA to "En",
        Region.WORLD to "En",
        Region.EUROPE to "En",
        Region.UK to "En",
        Region.AUSTRALIA to "En",
        Region.CANADA to "En",
        Region.ASIA to "En",
        Region.JAPAN to "Ja",
        Region.KOREA to "Ko",
        Region.CHINA to "Zh",
        Region.BRAZIL to "Pt",
        Region.FRANCE to "Fr",
        Region.GERMANY to "De",
        Region.SPAIN to "Es",
        Region.ITALY to "It",
        Region.NETHERLANDS to "Nl",
        Region.SWEDEN to "Sv",
    )

/** The languages a name's regions imply when it carries no language tag, in region order without repeats. */
fun defaultLanguages(regions: List<Region>): List<String> = regions.mapNotNull { DEFAULT_LANGUAGE[it] }.distinct()
