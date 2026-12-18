package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.names.NameStyle
import io.github.theprismsystem.romnibus.core.names.ParsedName
import io.github.theprismsystem.romnibus.core.names.Region
import io.github.theprismsystem.romnibus.core.names.defaultLanguages
import io.github.theprismsystem.romnibus.core.names.parseName
import io.github.theprismsystem.romnibus.core.platform.PlatformMap

/** Matches by the file's own bytes. */
private val BY_BYTES = setOf(MatchKind.HASH, MatchKind.ARCADE)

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
        val datGame = identity?.datGame
        val fullName =
            when {
                arcade != null -> arcade.description
                datGame != null -> officialName(datGame, identity.datRom)
                else -> stem(file, candidate.kind)
            }
        val name = if (datGame == null) fileName else parseName(fullName)
        val byBytes = identity?.kind in BY_BYTES
        val regions = if (arcade == null) name.regions else arcadeRegions(arcade.description)
        val languages = languages(name, fileName, fullName, regions, platform)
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
                    identity?.datRom?.let { stem(it, FileKind.ROM) },
                    stem(file, candidate.kind),
                ),
        )
    }

    /**
     * The first that's non-empty of [name]'s language tags, [fileName]'s, Retool's metadata for [fullName], and the
     * languages [regions] imply. A fan translation's own language isn't among them: it keeps its original's.
     */
    private fun languages(
        name: ParsedName,
        fileName: ParsedName,
        fullName: String,
        regions: List<Region>,
        platform: PlatformMap,
    ): List<String> {
        val editions = data.editions()
        return name.languages
            .ifEmpty { fileName.languages }
            .ifEmpty { data.metadata(platform)?.languages(fullName).orEmpty() }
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
 * The name the DAT's makers gave [datGame]. libretro's DATs leave tags such as `(Unl)` and `(Alt)` off game names but
 * keep the official name on the ROM, where a disc's first track adds `(Track 01)`.
 */
private fun officialName(
    datGame: String,
    datRom: String?,
): String {
    val rom = datRom?.let { stem(it, FileKind.ROM) }?.replace(TRACK, "")
    return rom?.takeIf { it == datGame || it.startsWith("$datGame ") } ?: datGame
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
