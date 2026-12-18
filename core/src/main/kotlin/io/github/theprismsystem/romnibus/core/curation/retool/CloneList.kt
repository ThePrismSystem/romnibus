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
    /** How many variants (games) the list has. */
    val variants: Int,
    private val full: Lookup,
    private val regionFree: Map<String, Entry>,
    private val short: Lookup,
    private val regexes: List<Pair<Regex, Entry>>,
) {
    /**
     * The group of the title with [fullName] and short [title], looked up by full name, then by the name without its
     * region and language tags, then by short name, then by the regex entries in file order. The entry's filters then
     * apply in order; `regionOrder` conditions read [regionRank], which ranks from 0 by the user's region order as
     * `Profile.regionRank` does.
     */
    fun match(
        fullName: String,
        title: String,
        regions: List<Region>,
        languages: List<String>,
        regionRank: (Region) -> Int,
    ): CloneMatch? {
        val entry =
            full.find(fullName)
                ?: regionFree[regionFreeName(fullName, regions, languages)]
                ?: short.find(title)
                ?: regexes.firstOrNull { (regex, _) -> regex.containsMatchIn(fullName) }?.second
                ?: return null
        val name = Name(fullName, regions.map { it.label }, languages, regionRank)
        var match = entry.match
        var moved = false
        for (filter in entry.filters.filter { it.holds(name) }) {
            match = filter.applyTo(match, moved)
            moved = moved || filter.movesGroup
        }
        return match
    }

    companion object {
        /** Reads a clone list. Bad JSON, a variant without a group, a key of the wrong shape or a bad regex throws. */
        fun parse(json: String): CloneList =
            readRetool("The clone list", json) { root ->
                val full = Lookup()
                val regionFree = mutableMapOf<String, Entry>()
                val short = Lookup()
                val regexes = mutableListOf<Pair<Regex, Entry>>()
                val variants = root.jsonObject.array("variants")
                variants.forEach { element ->
                    val variant = element.jsonObject
                    val group = requireNotNull(variant.text("group")) { "A variant has no group" }
                    (variant.array("titles") + variant.array("supersets")).forEach { term ->
                        val title = term.jsonObject
                        val text = requireNotNull(title.text("searchTerm")) { "A title in $group has no searchTerm" }
                        val entry = Entry(group, title, variant)
                        // Retool reads any other name type as short.
                        when (title.text("nameType")) {
                            "regex" -> regexes += retoolRegex(text, setOf(RegexOption.IGNORE_CASE)) to entry
                            "full" -> full.add(text, entry)
                            "regionFree" -> regionFree.putIfAbsent(text, entry)
                            else -> short.add(text, entry)
                        }
                    }
                }
                CloneList(variants.size, full, regionFree, short, regexes)
            }
    }
}

/**
 * Search terms by their lowercase text, as Retool compares them, and by [normalizeTitle] for names that spell a term
 * another way. A term listed in several variants, as Retool lists a superset in each group it holds, stays in the
 * first; a normalized key two groups share finds nothing, since it can't tell them apart.
 */
private class Lookup {
    private val exact = mutableMapOf<String, Entry>()
    private val loose = mutableMapOf<String, Entry?>()

    fun add(
        term: String,
        entry: Entry,
    ) {
        exact.putIfAbsent(term.lowercase(), entry)
        val key = normalizeTitle(term)
        val earlier = loose[key]
        when {
            key !in loose -> loose[key] = entry
            earlier != null && earlier.match.group != entry.match.group -> loose[key] = null
        }
    }

    fun find(name: String): Entry? = exact[name.lowercase()] ?: loose[normalizeTitle(name)]
}

private val TAG = Regex(""" \(([^()]+)\)""")

/**
 * [fullName] without the tags that hold only its [regions] or only its [languages], the name Retool's `regionFree` name
 * type compares.
 */
private fun regionFreeName(
    fullName: String,
    regions: List<Region>,
    languages: List<String>,
): String {
    val labels = regions.map { it.label }
    return TAG.replace(fullName) { tag ->
        val text = tag.groupValues[1]
        val tagged = text.split(", ").all { it in labels } || text.split(',', '+').all { it in languages }
        if (tagged) "" else tag.value
    }
}

private class Name(
    val full: String,
    val regions: List<String>,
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

    // Retool skips a filter that lacks either object.
    val filters =
        title
            .array("filters")
            .map { it.jsonObject }
            .filter { "conditions" in it && "results" in it }
            .map { Filter(it.obj("conditions"), it.obj("results")) }
}

private const val ALL_OTHER_REGIONS = "All other regions"

/**
 * A clone-list filter, read whole when the list is so a key of the wrong shape fails the parse. Every condition it
 * names must hold: a title has every region in `matchRegions` and every language in `matchLanguages`, its full name
 * matches `matchString`, and `regionOrder` holds.
 */
private class Filter(
    conditions: JsonObject,
    results: JsonObject,
) {
    private val regions = conditions.strings("matchRegions")
    private val languages = conditions.strings("matchLanguages")
    private val matchString = conditions.text("matchString")?.let(::retoolRegex)
    private val regionOrder = conditions["regionOrder"]?.let { RegionOrder(it.jsonObject) }
    private val group = results.text("group")
    private val priority = results.number("priority")
    private val categories = if ("categories" in results) results.strings("categories").toSet() else null
    private val englishFriendly = results.flag("englishFriendly") == true

    val movesGroup get() = group != null

    fun holds(name: Name): Boolean =
        name.regions.containsAll(regions) &&
            name.languages.containsAll(languages) &&
            matchString?.containsMatchIn(name.full) != false &&
            regionOrder?.holds(name.rank) != false

    /**
     * Applies the results to [match]. Only the first filter to move the group does, and `englishFriendly` only ever
     * adds English.
     */
    fun applyTo(
        match: CloneMatch,
        groupMoved: Boolean,
    ): CloneMatch =
        match.copy(
            group = if (groupMoved) match.group else group ?: match.group,
            priority = priority ?: match.priority,
            categories = categories ?: match.categories,
            englishFriendly = match.englishFriendly || englishFriendly,
        )
}

private class RegionOrder(
    order: JsonObject,
) {
    private val higher = order.strings("higherRegions")
    private val lower = order.strings("lowerRegions")

    /**
     * Whether some region in `higherRegions` ranks above every region in `lowerRegions`. "All other regions" stands for
     * every region the other array doesn't name: ranks are positions from 0, so the best of them is the first position
     * the other array's regions don't hold.
     */
    fun holds(rank: (Region) -> Int): Boolean = best(higher, lower, rank) < best(lower, higher, rank)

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
