package io.github.theprismsystem.romnibus.core.curation.retool

import io.github.theprismsystem.romnibus.core.names.Region
import io.github.theprismsystem.romnibus.core.names.normalizeTitle
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The group a clone list puts a title in, with the title's priority (1 is highest) and categories. */
data class CloneMatch(
    val group: String,
    val priority: Int = 1,
    val categories: Set<String> = emptySet(),
    val englishFriendly: Boolean = false,
)

/**
 * One of Retool's clone lists: which titles are the same game under other names. Titles and supersets join their
 * variant's group; compilations are games of their own, so they're left out.
 */
class CloneList private constructor(
    private val byFull: Map<String, Entry>,
    private val byShort: Map<String, Entry>,
    private val regexes: List<Pair<Regex, Entry>>,
) {
    /**
     * The group of the title with [fullName] and short [title], looked up by full name, then short name, then the
     * regex entries in file order. The entry's filters then apply in order; `regionOrder` conditions read
     * [regionRank], which ranks from 0 by the user's region order as `Profile.regionRank` does.
     */
    fun match(
        fullName: String,
        title: String,
        regions: List<Region>,
        languages: List<String>,
        regionRank: (Region) -> Int,
    ): CloneMatch? {
        val entry =
            byFull[normalizeTitle(fullName)]
                ?: byShort[normalizeTitle(title)]
                ?: regexes.firstOrNull { (regex, _) -> regex.containsMatchIn(fullName) }?.second
                ?: return null
        val name = Name(fullName, regions, languages, regionRank)
        return entry.filters.fold(entry.match) { match, filter ->
            if (filter.holds(name)) filter.applyTo(match) else match
        }
    }

    companion object {
        /** Reads a clone list. A JSON error, a variant without a group or a regex Java rejects throws. */
        fun parse(json: String): CloneList =
            readRetool("The clone list", json) { root ->
                val byFull = mutableMapOf<String, Entry>()
                val byShort = mutableMapOf<String, Entry>()
                val regexes = mutableListOf<Pair<Regex, Entry>>()
                root.jsonObject.array("variants").forEach { element ->
                    val variant = element.jsonObject
                    val group = requireNotNull(variant.text("group")) { "A variant has no group" }
                    (variant.array("titles") + variant.array("supersets")).forEach { term ->
                        val title = term.jsonObject
                        val text = requireNotNull(title.text("searchTerm")) { "A title in $group has no searchTerm" }
                        val entry = Entry(group, title, variant)
                        when (title.text("nameType")) {
                            "regex" -> regexes += retoolRegex(text) to entry
                            "full" -> byFull.putIfAbsent(normalizeTitle(text), entry)
                            else -> byShort.putIfAbsent(normalizeTitle(text), entry)
                        }
                    }
                }
                CloneList(byFull, byShort, regexes)
            }
    }
}

private class Name(
    val full: String,
    val regions: List<Region>,
    val languages: List<String>,
    val rank: (Region) -> Int,
)

private class Entry(
    group: String,
    title: JsonObject,
    variant: JsonObject,
) {
    val match =
        CloneMatch(
            group,
            title.number("priority") ?: variant.number("priority") ?: 1,
            (if ("categories" in title) title.strings("categories") else variant.strings("categories")).toSet(),
            title.flag("englishFriendly") ?: variant.flag("englishFriendly") ?: false,
        )
    val filters = title.array("filters").map { Filter(it.jsonObject) }
}

private const val ALL_OTHER_REGIONS = "All other regions"

private class Filter(
    filter: JsonObject,
) {
    private val conditions = filter.obj("conditions")
    private val results = filter.obj("results")
    private val matchString = conditions.text("matchString")?.let(::retoolRegex)
    private val regionOrder = conditions["regionOrder"]?.jsonObject

    fun holds(name: Name): Boolean {
        val regions = conditions.strings("matchRegions")
        val languages = conditions.strings("matchLanguages")
        return ("matchRegions" !in conditions || name.regions.any { it.label in regions }) &&
            ("matchLanguages" !in conditions || name.languages.any { it in languages }) &&
            (matchString == null || matchString.containsMatchIn(name.full)) &&
            (regionOrder == null || ordered(regionOrder, name.rank))
    }

    fun applyTo(match: CloneMatch): CloneMatch =
        match.copy(
            group = results.text("group") ?: match.group,
            priority = results.number("priority") ?: match.priority,
            categories = if ("categories" in results) results.strings("categories").toSet() else match.categories,
            englishFriendly = results.flag("englishFriendly") ?: match.englishFriendly,
        )

    /**
     * Whether some region in `higherRegions` ranks above every region in `lowerRegions`. "All other regions" stands for
     * every region the other array doesn't name: ranks are positions from 0, so the best of them is the first position
     * the other array's regions don't hold.
     */
    private fun ordered(
        order: JsonObject,
        rank: (Region) -> Int,
    ): Boolean {
        val higher = order.strings("higherRegions")
        val lower = order.strings("lowerRegions")
        val bestHigher = best(higher, lower, rank)
        val bestLower = best(lower, higher, rank)
        return bestHigher < bestLower
    }

    private fun best(
        side: List<String>,
        other: List<String>,
        rank: (Region) -> Int,
    ): Int {
        if (side != listOf(ALL_OTHER_REGIONS)) return side.minOfOrNull { rank(Region(it)) } ?: Int.MAX_VALUE
        val taken = other.map { rank(Region(it)) }.toSet()
        return generateSequence(0) { it + 1 }.first { it !in taken }
    }
}
