package io.github.theprismsystem.romnibus.core.names

import java.util.Locale

/** The longest extension `parseName` strips, without its dot. */
private const val MAX_EXTENSION_LENGTH = 5

/** GoodTools packs up to four one-letter region codes into one tag, such as `(JUE)`. */
private const val MAX_GOODTOOLS_CODES = 4

private val TOKEN = Regex("""[(\[]([^)\]]*)[)\]]""")
private val LEADING_TOKENS = Regex("""^\s*(?:[(\[][^)\]]*[)\]]\s*)+""")
private val SCENE = Regex("""(?:([a-z0-9]{1,4})-)?([a-z0-9_]+?)(?:_v(\d+))?""")
private val REV = Regex("""rev ([0-9a-z.]+)""", RegexOption.IGNORE_CASE)
private val VER = Regex("""(?:v|version )(\d+(?:\.\d+)*)""", RegexOption.IGNORE_CASE)
private val BUILD = Regex("""build (\d+(?:\.\d+)*)""", RegexOption.IGNORE_CASE)
private val RING_CODE = Regex("""RE(\d+)""")
private const val YEAR = """((?:19|20)\d\d)"""
private const val MONTH = """(0[1-9]|1[0-2])"""
private const val DAY = """(0[1-9]|[12]\d|3[01])"""
private val DATE = Regex("""$YEAR-$MONTH(?:-$DAY)?|$YEAR$MONTH$DAY""")

/** The date TOSEC puts first after the title, such as `(1999)` or `(19xx)`: only TOSEC names have a title version. */
private val TOSEC_DATE = Regex("""\((?:19|20)[0-9x]{2}(?:-[0-9x]{2}(?:-[0-9x]{2})?)?\)""")
private val GOODTOOLS_VERSION = Regex("""V\d+(?:\.\d+)*""")
private val ALT = Regex("""Alt(?: \d+)?""")
private val TOSEC_VERSION = Regex("""^(.*\S)\s+v(\d+(?:\.\d+)+)$""")
private const val DISC_NUMBER = """([0-9]+|[A-H]|VIII|VII|VI|IV|V|I{1,3})"""
private val DISC = Regex("""(?:Disc|Disk|Disco|Disque|Dysk|CD) $DISC_NUMBER(?: of $DISC_NUMBER)?""")
private val PAREN_TAG = Regex("""\s*\(([^()]*)\)""")
private val PART_WORD = Regex("""\b(?:Disc|Disk|Side|Tape|Part)\b|^Side\d+$""", RegexOption.IGNORE_CASE)
private val ROMAN = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII")
private val REVISION_PART = Regex("[0-9]+|[A-Za-z]")
private val NDS_NUMBER = Regex("""\d{4}""")
private val LANGUAGE = Regex("[A-Z][a-z](-[A-Za-z]+)?")
private val TRANSLATION = Regex("^T[+-]([A-Za-z]{2,3})")
private val GOODTOOLS_FLAG = Regex("""([abfhopt])\d*[A-Za-z]?""")
private val TITLE_ID = Regex("[0-9A-Fa-f]{16}")
private val SWITCH_VERSION = Regex("""v(\d+)""")
private val HACK = Regex("""\bhack\b""", RegexOption.IGNORE_CASE)
private val WHITESPACE = Regex("""\s+""")

private val NO_INTRO_REGIONS: Map<String, Region> =
    mapOf(
        "USA" to Region.USA,
        "World" to Region.WORLD,
        "Europe" to Region.EUROPE,
        "UK" to Region.UK,
        "United Kingdom" to Region.UK,
        "Australia" to Region.AUSTRALIA,
        "Canada" to Region.CANADA,
        "Japan" to Region.JAPAN,
        "Korea" to Region.KOREA,
        "Asia" to Region.ASIA,
        "Brazil" to Region.BRAZIL,
        "China" to Region.CHINA,
        "France" to Region.FRANCE,
        "Germany" to Region.GERMANY,
        "Spain" to Region.SPAIN,
        "Italy" to Region.ITALY,
        "Netherlands" to Region.NETHERLANDS,
        "Sweden" to Region.SWEDEN,
    ) +
        listOf(
            "Taiwan",
            "Hong Kong",
            "Russia",
            "Scandinavia",
            "Latin America",
            "Mexico",
            "Portugal",
            "Greece",
            "Finland",
            "Norway",
            "Denmark",
            "Poland",
            "India",
            "Argentina",
            "New Zealand",
            "Belgium",
            "Austria",
            "Switzerland",
            "Ireland",
            "Croatia",
            "South Africa",
            "Unknown",
            "Singapore",
            "Thailand",
            "Peru",
            "Ukraine",
            "Estonia",
            "Latvia",
            "Lithuania",
            "Iceland",
            "Hungary",
            "Czech",
            "Macedonia",
            "Israel",
            "Slovakia",
            "Turkey",
            "Slovenia",
            "United Arab Emirates",
            "Bulgaria",
            "Romania",
            "Albania",
            "Serbia",
            "Indonesia",
        ).associateWith { Region(it) }

private val GOODTOOLS_WORDS =
    mapOf(
        "US" to Region.USA,
        "EU" to Region.EUROPE,
        "EUR" to Region.EUROPE,
        "JP" to Region.JAPAN,
        "JPN" to Region.JAPAN,
        "Sw" to Region.SWEDEN,
        "Ch" to Region.CHINA,
    )

private val GOODTOOLS_LETTERS =
    mapOf(
        'U' to Region.USA,
        'E' to Region.EUROPE,
        'J' to Region.JAPAN,
        'W' to Region.WORLD,
        'A' to Region.AUSTRALIA,
        'B' to Region.BRAZIL,
        'C' to Region.CHINA,
        'F' to Region.FRANCE,
        'G' to Region.GERMANY,
        'K' to Region.KOREA,
        'S' to Region.SPAIN,
        'I' to Region.ITALY,
        'H' to Region.NETHERLANDS,
    )

private val TRANSLATION_LANGUAGES =
    mapOf(
        "eng" to "En",
        "en" to "En",
        "fre" to "Fr",
        "fr" to "Fr",
        "ger" to "De",
        "de" to "De",
        "spa" to "Es",
        "es" to "Es",
        "ita" to "It",
        "it" to "It",
        "por" to "Pt",
        "pt" to "Pt",
        "bra" to "Pt",
        "rus" to "Ru",
        "ru" to "Ru",
        "chi" to "Zh",
        "zh" to "Zh",
        "kor" to "Ko",
        "ko" to "Ko",
        "dut" to "Nl",
        "nl" to "Nl",
        "swe" to "Sv",
        "sv" to "Sv",
    )

/** No-Intro tags in parentheses, by their first word in lowercase. */
private val PAREN_FLAGS: Map<String, (DumpFlags) -> DumpFlags> =
    mapOf(
        "proto" to { f -> f.copy(proto = true) },
        "prototype" to { f -> f.copy(proto = true) },
        "beta" to { f -> f.copy(beta = true) },
        "demo" to { f -> f.copy(demo = true) },
        "sample" to { f -> f.copy(sample = true) },
        "kiosk" to { f -> f.copy(kiosk = true) },
        "unl" to { f -> f.copy(unlicensed = true) },
        "pirate" to { f -> f.copy(pirate = true) },
        "pd" to { f -> f.copy(publicDomain = true) },
    )

/** GoodTools dump codes in brackets, such as `[b1]` or `[h2C]`, by their letter. */
private val BRACKET_FLAGS: Map<String, (DumpFlags) -> DumpFlags> =
    mapOf(
        "a" to { f -> f.copy(alternate = true) },
        "b" to { f -> f.copy(bad = true) },
        "f" to { f -> f.copy(fixed = true) },
        "h" to { f -> f.copy(hacked = true) },
        "o" to { f -> f.copy(overdump = true) },
        "p" to { f -> f.copy(pirate = true) },
        "t" to { f -> f.copy(trained = true) },
    )

/**
 * Parses No-Intro, GoodTools, NDS release-number, scene and bare file names. The title is the text before the first
 * tag, after any tags a name starts with, such as `[BIOS] Game Boy Advance (World)`.
 */
fun parseName(fileName: String): ParsedName {
    val stem = stripExtension(fileName)
    parseScene(stem)?.let { return it }
    val start = LEADING_TOKENS.find(stem)?.range?.let { it.last + 1 } ?: 0
    val cut = stem.indexOfAny(charArrayOf('(', '['), start).let { if (it < 0) stem.length else it }
    val name = NameBuilder(stem.substring(start, cut).trim())
    if (TOSEC_DATE.find(stem, cut)?.range?.first == cut) name.tosecVersion()
    val tokens = TOKEN.findAll(stem.substring(0, start)).toList() + TOKEN.findAll(stem, cut).toList()
    for (token in tokens) {
        val inner = token.groupValues[1].trim()
        if (token.value.startsWith('(')) name.paren(inner) else name.bracket(inner)
    }
    return name.build(anyToken = tokens.isNotEmpty())
}

/** Whether [tag], without its brackets, names one part of a release: a disc, disk, side, tape or part. */
private fun isPart(tag: String) = DISC.matches(tag) || PART_WORD.containsMatchIn(tag)

/**
 * [name] without the tags naming one part of a release, such as `(Disc 2 of 3)`, `(Side 2)`, `(Program Disk)` or
 * `(Omake Disc)`, so a release's parts share one name.
 */
fun withoutPartTags(name: String): String = name.replace(PAREN_TAG) { if (isPart(it.groupValues[1])) "" else it.value }

/** The tags of [name] that name one part of a release, lowercased and joined, or null when it has none. */
fun partOf(name: String): String? =
    PAREN_TAG
        .findAll(name)
        .map { it.groupValues[1] }
        .filter(::isPart)
        .joinToString(" ")
        .lowercase(Locale.ROOT)
        .ifEmpty { null }

private fun stripExtension(name: String): String {
    val dot = name.lastIndexOf('.')
    val extension = if (dot < 0) null else name.substring(dot + 1)
    val strip =
        extension != null &&
            extension.length <= MAX_EXTENSION_LENGTH &&
            extension.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
    return if (strip) name.substring(0, dot) else name
}

/** Scene names such as `v-dave_the_diver_v65536`: lowercase, underscores for spaces, an optional group prefix. */
private fun parseScene(stem: String): ParsedName? =
    SCENE
        .matchEntire(stem)
        ?.takeIf { it.groups[1] != null || '_' in stem }
        ?.let {
            ParsedName(
                title = it.groupValues[2].replace('_', ' '),
                titleVersion = it.groups[3]?.value?.toLongOrNull(),
            )
        }

private fun noIntroRegions(token: String): List<Region>? =
    token
        .split(", ")
        .map { NO_INTRO_REGIONS[it] }
        .takeIf { null !in it }
        ?.filterNotNull()

private fun goodToolsRegions(token: String): List<Region>? {
    val word = GOODTOOLS_WORDS[token]
    return when {
        word != null -> listOf(word)
        token.isEmpty() || token.length > MAX_GOODTOOLS_CODES -> null
        else -> token.map { GOODTOOLS_LETTERS[it] }.takeIf { null !in it }?.filterNotNull()
    }
}

/** Rev A is [1], Rev 0A is [0, 1] and 1.1 is [1, 1]: digit runs as numbers, letters as their place in the alphabet. */
private fun revisionKey(text: String): List<Int> =
    REVISION_PART
        .findAll(text)
        .map { part ->
            val first = part.value.first()
            if (first.isLetter()) first.lowercaseChar() - 'a' + 1 else part.value.toIntOrNull() ?: 0
        }.toList()

/** A disc number written as digits, a letter A to H or a Roman numeral I to VIII. */
private fun discNumber(text: String): Int =
    text.toIntOrNull() ?: ROMAN.indexOf(text).takeIf { it >= 0 }?.plus(1) ?: (text.single() - 'A' + 1)

private class NameBuilder(
    private var title: String,
) {
    private val regions = mutableListOf<Region>()
    private val languages = mutableListOf<String>()
    private val revisions = mutableListOf<List<Int>>()
    private val revisionLabels = mutableListOf<String>()
    private var disc: Int? = null
    private var discCount: Int? = null
    private var flags = DumpFlags()
    private var translation: String? = null
    private var titleId: String? = null
    private var titleVersion: Long? = null
    private val extraTags = mutableListOf<String>()
    private var noIntro = false
    private var goodTools = false
    private var nds = false

    fun paren(tag: String) {
        val noIntroRegions = noIntroRegions(tag)
        val goodToolsRegions = goodToolsRegions(tag)
        when {
            NDS_NUMBER.matches(tag) -> nds = true
            noIntroRegions != null -> {
                regions += noIntroRegions
                noIntro = true
            }
            goodToolsRegions != null -> {
                regions += goodToolsRegions
                goodTools = true
            }
            tag.split(',').all { LANGUAGE.matches(it) } -> languages += tag.split(',')
            else -> revisionOrFlag(tag)
        }
    }

    /** A TOSEC version that ends the title, such as `F1 World Grand Prix v1.011`, is a revision. */
    fun tosecVersion() {
        val version = TOSEC_VERSION.matchEntire(title) ?: return
        title = version.groupValues[1]
        revision(revisionKey(version.groupValues[2]), "v${version.groupValues[2]}")
    }

    private fun revision(
        key: List<Int>,
        label: String,
    ) {
        revisions += key
        revisionLabels += label
    }

    private fun revisionOrFlag(tag: String) {
        val rev = REV.matchEntire(tag)
        val ver = VER.matchEntire(tag) ?: BUILD.matchEntire(tag) ?: RING_CODE.matchEntire(tag)
        val date = DATE.matchEntire(tag)
        val discTag = DISC.matchEntire(tag)
        when {
            rev != null -> revision(revisionKey(rev.groupValues[1]), tag)
            ver != null -> {
                revision(
                    revisionKey(ver.groupValues[1]),
                    if (tag.startsWith('v', ignoreCase = true)) "v${ver.groupValues[1]}" else tag,
                )
                goodTools = goodTools || GOODTOOLS_VERSION.matches(tag)
            }
            date != null ->
                revision(
                    date.groupValues
                        .drop(1)
                        .filter { it.isNotEmpty() }
                        .map { it.toInt() },
                    tag,
                )
            discTag != null -> {
                disc = discNumber(discTag.groupValues[1])
                discCount = discTag.groups[2]?.value?.let(::discNumber)
            }
            ALT.matches(tag) -> flags = flags.copy(alternate = true)
            else -> parenFlag(tag)
        }
    }

    private fun parenFlag(tag: String) {
        val first = tag.lowercase().split(WHITESPACE).first()
        val flag = PAREN_FLAGS[first]
        if (flag == null) {
            extraTags += tag
        } else {
            flags = flag(flags)
            goodTools = goodTools || first == "pd"
        }
    }

    fun bracket(tag: String) {
        val translationTag = TRANSLATION.find(tag)
        val flagTag = GOODTOOLS_FLAG.matchEntire(tag)
        val versionTag = SWITCH_VERSION.matchEntire(tag)
        when {
            tag == "!" -> {
                flags = flags.copy(verified = true)
                goodTools = true
            }
            translationTag != null -> {
                val code = translationTag.groupValues[1].lowercase()
                translation = TRANSLATION_LANGUAGES[code] ?: code
                goodTools = true
            }
            flagTag != null -> {
                flags = BRACKET_FLAGS.getValue(flagTag.groupValues[1])(flags)
                goodTools = true
            }
            TITLE_ID.matches(tag) -> titleId = tag.uppercase()
            versionTag != null -> titleVersion = versionTag.groupValues[1].toLongOrNull()
            else -> extraTags += tag
        }
    }

    fun build(anyToken: Boolean) =
        ParsedName(
            title = title,
            regions = regions.toList(),
            languages = languages.toList(),
            revision = Revision(revisions.toList()),
            revisionLabel = revisionLabels.joinToString(" ").ifEmpty { null },
            disc = disc,
            discCount = discCount,
            flags = flags,
            style =
                when {
                    nds -> NameStyle.NDS_RELEASE
                    goodTools -> NameStyle.GOOD_TOOLS
                    noIntro || anyToken -> NameStyle.NO_INTRO
                    else -> NameStyle.BARE
                },
            translation = translation,
            isHack = HACK.containsMatchIn(title),
            titleId = titleId,
            titleVersion = titleVersion,
            extraTags = extraTags.toList(),
        )
}
