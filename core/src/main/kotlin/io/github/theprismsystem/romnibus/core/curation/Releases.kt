package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.names.NameStyle
import io.github.theprismsystem.romnibus.core.names.ParsedName
import io.github.theprismsystem.romnibus.core.names.Region
import io.github.theprismsystem.romnibus.core.names.defaultLanguages
import io.github.theprismsystem.romnibus.core.names.parseName
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import java.util.Locale

/** Matches by the file's own bytes. */
private val BY_BYTES = setOf(MatchKind.HASH, MatchKind.ARCADE)

private val TAG = Regex("""\([^)]*\)|\[[^\]]*\]""")
private val TRACK = Regex("""\s*\(Track \d+\)$""")

/** The first word of a parenthesised group in an arcade description, such as `(USA 940125)` or `(World, set 1)`. */
private val ARCADE_REGIONS =
    mapOf(
        "USA" to Region.USA,
        "US" to Region.USA,
        "World" to Region.WORLD,
        "Europe" to Region.EUROPE,
        "Euro" to Region.EUROPE,
        "Japan" to Region.JAPAN,
        "Asia" to Region.ASIA,
        "Korea" to Region.KOREA,
        "Brazil" to Region.BRAZIL,
        "China" to Region.CHINA,
        "Germany" to Region.GERMANY,
        "France" to Region.FRANCE,
        "Spain" to Region.SPAIN,
        "Italy" to Region.ITALY,
        "Taiwan" to Region("Taiwan"),
        "Hong" to Region("Hong Kong"),
        "Hispanic" to Region("Latin America"),
        "Oceania" to Region("Oceania"),
    )

/**
 * Turns candidates into releases, reading Retool's files from [data] and each DAT game's category through
 * [datCategory].
 */
class Releases(
    private val data: CurationData,
    private val datCategory: (datName: String, game: String) -> String?,
) {
    /** The release [candidate] is on [platform]; [regionRank] ranks regions for the clone list's filters. */
    fun of(
        candidate: Candidate,
        platform: PlatformMap,
        regionRank: (Region) -> Int,
    ): Release {
        val file = candidate.relPath.substringAfterLast('/')
        val fileName = parseName(file)
        val identity = candidate.identity
        val arcade = identity?.arcade
        val byBytes = identity?.kind in BY_BYTES
        val (fullName, datGame, official) = naming(identity, file, candidate.kind)
        val name = if (datGame == null) fileName else parseName(fullName)
        val regions = if (arcade == null) name.regions else arcadeRegions(arcade.description)
        val languages = languages(name, fileName, listOfNotNull(fullName, datGame).distinct(), regions, platform)
        val clone = data.cloneList(platform)?.match(fullName, name.title, regions, languages, regionRank)
        val category =
            if (datGame == null || arcade != null) null else categoryOf(platform, listOf(datGame, fullName).distinct())
        return Release(
            candidate = candidate,
            fullName = fullName,
            name = name,
            fileName = fileName,
            regions = regions,
            languages = if (clone?.englishFriendly == true && "En" !in languages) languages + "En" else languages,
            categories = Categories.of(name, fileName.takeUnless { byBytes }, category, clone, arcade),
            edition = data.editions().editionOf(fullName),
            clone = clone,
            verified = byBytes || fileName.flags.verified,
            nameQuality =
                nameQuality(
                    fileName,
                    identity?.datRom?.let { stem(it, FileKind.ROM) } ?: official,
                    stem(file, candidate.kind),
                ),
        )
    }

    /**
     * The first that's non-empty of [name]'s language tags, [fileName]'s, Retool's metadata for the first of [names]
     * it lists, and the languages [regions] imply. A fan translation's own language isn't among them: it keeps its
     * original's.
     */
    private fun languages(
        name: ParsedName,
        fileName: ParsedName,
        names: List<String>,
        regions: List<Region>,
        platform: PlatformMap,
    ): List<String> {
        val editions = data.editions()
        return name.languages
            .ifEmpty { fileName.languages }
            .ifEmpty { data.metadata(platform)?.let { m -> names.firstNotNullOfOrNull(m::languages) }.orEmpty() }
            .ifEmpty {
                regions.mapNotNull {
                    editions.impliedLanguage(
                        it,
                    ) ?: defaultLanguages(listOf(it)).firstOrNull()
                }
            }.distinct()
    }

    /** The category the platform's own DATs give any of [games], trying libretro's DAT before the official ones. */
    private fun categoryOf(
        platform: PlatformMap,
        games: List<String>,
    ): String? =
        (listOfNotNull(platform.dat) + platform.datAliases).firstNotNullOfOrNull { dat ->
            games.firstNotNullOfOrNull { datCategory(dat, it) }
        }
}

/**
 * The name the DAT's makers gave the file matched to [datGame], read from [named], the matched ROM's name or else the
 * file's own. libretro's DATs leave tags such as `(Unl)` and `(Alt)` off game names but keep the official name on the
 * ROM, where a disc's first track adds `(Track 01)`. [named] is used when it has the game's title and all its tags,
 * in order, among its own; otherwise the name is null.
 */
private fun officialName(
    datGame: String,
    named: String,
): String? {
    val name = stem(named, FileKind.ROM).replace(TRACK, "")
    val tags = TAG.findAll(name).map { it.value.lowercase(Locale.ROOT) }.iterator()
    val extends =
        name.substringBefore(" (").equals(datGame.substringBefore(" ("), ignoreCase = true) &&
            TAG.findAll(datGame).all { tag -> tags.asSequence().any { it == tag.value.lowercase(Locale.ROOT) } }
    return name.takeIf { extends }
}

/** A release's full name, the DAT game that names its release, and its official name, when there are such. */
private data class Naming(
    val fullName: String,
    val datGame: String?,
    val official: String?,
)

private fun naming(
    identity: Identity?,
    file: String,
    kind: FileKind,
): Naming {
    val arcade = identity?.arcade
    val official = identity?.datGame?.takeIf { arcade == null }?.let { officialName(it, identity.datRom ?: file) }
    // A name match by title alone names another release of the title, so the file keeps its own name.
    val datGame = identity?.datGame?.takeIf { identity.kind in BY_BYTES || official != null }
    val fullName =
        when {
            arcade != null -> arcade.description
            datGame != null -> official ?: datGame
            else -> stem(file, kind)
        }
    return Naming(fullName, datGame, official)
}

/** [path]'s last component without its extension; a game folder's name has none. */
private fun stem(
    path: String,
    kind: FileKind,
): String {
    val name = path.substringAfterLast('/')
    return if (kind == FileKind.GAME_FOLDER) name else name.substringBeforeLast('.')
}

private fun nameQuality(
    fileName: ParsedName,
    romStem: String?,
    fileStem: String,
): NameQuality =
    if (romStem == fileStem) {
        NameQuality.CANONICAL
    } else {
        when (fileName.style) {
            NameStyle.NO_INTRO -> NameQuality.NO_INTRO
            NameStyle.GOOD_TOOLS, NameStyle.NDS_RELEASE -> NameQuality.GOOD_TOOLS
            NameStyle.BARE -> NameQuality.BARE
        }
    }

/** Regions from an arcade description, such as World from `Final Fight (World, set 1)`, in order without repeats. */
internal fun arcadeRegions(description: String): List<Region> =
    description
        .split('(')
        .drop(1)
        .mapNotNull { ARCADE_REGIONS[it.split(' ', ',', ')').first()] }
        .distinct()
