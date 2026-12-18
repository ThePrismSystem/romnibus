package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.names.Region
import io.github.theprismsystem.romnibus.core.storage.Hashing
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What 1G1R does with a release in a category: keep it, rank it below the rest, remove it, or keep only such. */
@Serializable
enum class CategoryRule { KEEP, DEMOTE, DROP, ONLY }

/** Whether a region or language list only ranks releases or also removes those it doesn't list. */
@Serializable
enum class ListMode { PRIORITY, FILTER }

/** A tie-break among a game's releases, in the order a profile lists them. */
@Serializable
enum class Criterion { DUMP_QUALITY, RETAIL, LANGUAGE, REGION, EDITION, REVISION, CLONE_PRIORITY }

@Serializable
enum class RevisionPreference { NEWEST, OLDEST }

@Serializable
enum class Preset { ENGLISH_FIRST, EVERY_REGION, USA, EUROPE, JAPAN }

/** Region labels a World release counts as when a filter lists them. */
private val WORLD_PARTS = setOf(Region.USA, Region.EUROPE, Region.JAPAN).map { it.label }

private const val WILDCARD = "*"

/** The label No-Intro gives a release whose region nobody knows. */
private val UNKNOWN = Region("Unknown")

/**
 * The user's 1G1R choices. [preset] names the preset it came from, until the user changes anything. Regions are
 * labels as names give them, and `"*"` in [regions] stands for every region not listed.
 */
@Serializable
data class Profile(
    val preset: Preset?,
    val categories: Map<Category, CategoryRule>,
    val regions: List<String>,
    val regionMode: ListMode,
    val languages: List<String>,
    val languageMode: ListMode,
    val keepWithoutLanguage: Boolean,
    val criteria: List<Criterion>,
    val criteriaBySystem: Map<String, List<Criterion>>,
    val revisions: RevisionPreference,
    val preferRereleases: Boolean,
) {
    /** [category]'s rule, or the English-first rule for a category the profile doesn't list. */
    fun rule(category: Category): CategoryRule = categories[category] ?: Presets.defaultRule(category)

    /** The tie-breaks for [platform]: its own order when it has one. A criterion left out doesn't rank. */
    fun criteriaFor(platform: String): List<Criterion> = criteriaBySystem[platform] ?: criteria

    /** [region]'s position in [regions], else the wildcard's, else after every listed region. */
    fun regionRank(region: Region): Int =
        regions.indexOf(region.label).takeIf { it >= 0 }
            ?: regions.indexOf(WILDCARD).takeIf { it >= 0 }
            ?: regions.size

    /**
     * Whether a release from [regions] stays. A filter keeps a release from a listed region, every release when it
     * lists the wildcard, and one of unknown region: with none in its name, or `(Unknown)`. A World release counts as
     * USA, Europe and Japan.
     */
    fun passesRegions(regions: List<Region>): Boolean {
        val listed = this.regions
        return regionMode == ListMode.PRIORITY ||
            listed.isEmpty() ||
            regions.all { it == UNKNOWN } ||
            WILDCARD in listed ||
            regions.any { it.label in listed || (it == Region.WORLD && WORLD_PARTS.any(listed::contains)) }
    }

    /** The best position of [languages] in the profile's list, or after every listed language. */
    fun languageRank(languages: List<String>): Int = languages.minOfOrNull(::languagePosition) ?: this.languages.size

    private fun languagePosition(language: String): Int =
        this.languages.indexOfFirst { covers(it, language) }.takeIf { it >= 0 } ?: this.languages.size

    /** Whether a release in [languages] stays. A filter keeps one in a listed language and one of unknown language. */
    fun passesLanguages(languages: List<String>): Boolean =
        languageMode == ListMode.PRIORITY ||
            this.languages.isEmpty() ||
            languages.isEmpty() ||
            languages.any { language -> this.languages.any { covers(it, language) } }

    /** The SHA-256 of the profile's JSON, which changes whenever any choice does. */
    fun digest(): String = Hashing.sha256(Json.encodeToString(serializer(), this).byteInputStream())
}

/**
 * Whether [listed] covers [language]: the same tag, or the same language when either is bare, so `Zh` covers
 * `Zh-Hant` and `Pt-BR` covers a release tagged only `Pt`.
 */
private fun covers(
    listed: String,
    language: String,
) = listed.equals(language, ignoreCase = true) ||
    (
        ('-' !in listed || '-' !in language) &&
            language.substringBefore('-').equals(listed.substringBefore('-'), ignoreCase = true)
    )
