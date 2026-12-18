package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.curation.retool.CloneMatch
import io.github.theprismsystem.romnibus.core.identify.ArcadeMatch
import io.github.theprismsystem.romnibus.core.names.DumpFlags
import io.github.theprismsystem.romnibus.core.names.ParsedName
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What a category tells: a plain game, how the dump went, what kind of release it is, what it holds, or a change. */
@Serializable
enum class CategoryGroup { GAME, DUMP, RELEASE, CONTENT, VARIANT }

/** A kind of release that a 1G1R profile keeps or leaves out. */
@Serializable
enum class Category(
    val group: CategoryGroup,
) {
    @SerialName("game")
    GAME(CategoryGroup.GAME),

    @SerialName("bad_dump")
    BAD_DUMP(CategoryGroup.DUMP),

    @SerialName("overdump")
    OVERDUMP(CategoryGroup.DUMP),

    @SerialName("alternate")
    ALTERNATE(CategoryGroup.DUMP),

    @SerialName("fixed")
    FIXED(CategoryGroup.DUMP),

    @SerialName("trained")
    TRAINED(CategoryGroup.DUMP),

    @SerialName("cracked")
    CRACKED(CategoryGroup.DUMP),

    @SerialName("demo")
    DEMO(CategoryGroup.RELEASE),

    @SerialName("kiosk")
    KIOSK(CategoryGroup.RELEASE),

    @SerialName("sample")
    SAMPLE(CategoryGroup.RELEASE),

    @SerialName("proto")
    PROTO(CategoryGroup.RELEASE),

    @SerialName("beta")
    BETA(CategoryGroup.RELEASE),

    @SerialName("preproduction")
    PREPRODUCTION(CategoryGroup.RELEASE),

    @SerialName("promo")
    PROMO(CategoryGroup.RELEASE),

    @SerialName("unlicensed")
    UNLICENSED(CategoryGroup.RELEASE),

    @SerialName("pirate")
    PIRATE(CategoryGroup.RELEASE),

    @SerialName("bootleg")
    BOOTLEG(CategoryGroup.RELEASE),

    @SerialName("aftermarket")
    AFTERMARKET(CategoryGroup.RELEASE),

    @SerialName("homebrew")
    HOMEBREW(CategoryGroup.RELEASE),

    @SerialName("public_domain")
    PUBLIC_DOMAIN(CategoryGroup.RELEASE),

    @SerialName("bios")
    BIOS(CategoryGroup.CONTENT),

    @SerialName("application")
    APPLICATION(CategoryGroup.CONTENT),

    @SerialName("add_on")
    ADD_ON(CategoryGroup.CONTENT),

    @SerialName("audio")
    AUDIO(CategoryGroup.CONTENT),

    @SerialName("video")
    VIDEO(CategoryGroup.CONTENT),

    @SerialName("multimedia")
    MULTIMEDIA(CategoryGroup.CONTENT),

    @SerialName("educational")
    EDUCATIONAL(CategoryGroup.CONTENT),

    @SerialName("manual")
    MANUAL(CategoryGroup.CONTENT),

    @SerialName("bonus_disc")
    BONUS_DISC(CategoryGroup.CONTENT),

    @SerialName("coverdisc")
    COVERDISC(CategoryGroup.CONTENT),

    @SerialName("hack")
    HACK(CategoryGroup.VARIANT),

    @SerialName("translation")
    TRANSLATION(CategoryGroup.VARIANT),
}

/** Dump codes, which describe the file's own bytes, so the file name's count as much as the DAT name's. */
private val DUMP_FLAGS: List<Pair<(DumpFlags) -> Boolean, Category>> =
    listOf(
        DumpFlags::bad to Category.BAD_DUMP,
        DumpFlags::overdump to Category.OVERDUMP,
        DumpFlags::alternate to Category.ALTERNATE,
        DumpFlags::fixed to Category.FIXED,
        DumpFlags::trained to Category.TRAINED,
        DumpFlags::pirate to Category.PIRATE,
    )

/** Tags the name parser reads as flags, by their first word: `(Demo 2)`, `(Proto)`, `(Unl)` and the like. */
private val RELEASE_FLAGS: List<Pair<(DumpFlags) -> Boolean, Category>> =
    listOf(
        DumpFlags::demo to Category.DEMO,
        DumpFlags::sample to Category.SAMPLE,
        DumpFlags::kiosk to Category.KIOSK,
        DumpFlags::proto to Category.PROTO,
        DumpFlags::beta to Category.BETA,
        DumpFlags::unlicensed to Category.UNLICENSED,
        DumpFlags::publicDomain to Category.PUBLIC_DOMAIN,
    )

private fun rules(vararg rules: Pair<String, Category>) =
    rules.map { (pattern, category) -> Regex(pattern, RegexOption.IGNORE_CASE) to category }

/** Retool's exclusion patterns for a whole tag, without its brackets. */
private val TAGS =
    rules(
        """(?:\w[-.]?\s*)*Demo(?:(?:,?\s|-)[\w.]*)*""" to Category.DEMO,
        """(?:GameCube )?Preview|(?:Full )?Trial|@barai""" to Category.DEMO,
        """(?:[\w-]+\s+)*?Kiosk,?(?:\s\w+)*""" to Category.KIOSK,
        """(?:\w+\s)*Alpha(?:\s\d+)?|Pre-Production|Prerelease|Possible Proto|Review Code""" to Category.PREPRODUCTION,
        """DEV|DEBUG|Debug Build""" to Category.PREPRODUCTION,
        """Promo""" to Category.PROMO,
        """Aftermarket""" to Category.AFTERMARKET,
        """Homebrew""" to Category.HOMEBREW,
        """Bootleg""" to Category.BOOTLEG,
        """Cracked""" to Category.CRACKED,
        """BIOS|Enhancement Chip""" to Category.BIOS,
        """(?:Test )?Program""" to Category.APPLICATION,
        """Manual""" to Category.MANUAL,
        """Addon(?: for XBLA)?|DLC|Avatar|Theme""" to Category.ADD_ON,
        """Soundtrack""" to Category.AUDIO,
        """(?:\w*\s)*Trailer(?:s| Disc)?(?:\s\w*)*|(?:E3.*)?Video|Nintendo (?:3DS )?(?:Direct|Conference).*""" to
            Category.VIDEO,
        """Magazine""" to Category.MULTIMEDIA,
    )

/** Retool's exclusion patterns for words anywhere in the title or a tag. */
private val TEXTS =
    rules(
        """\b(?:Taikenban|Cheheompan)\b|\bTrial (?:Disc|Edition|Version|ver\.)""" to Category.DEMO,
        """Kiosk Demo Disc|(?:PSP System|PS2) Kiosk""" to Category.KIOSK,
        """\bEPK\b|\bPress Kit\b""" to Category.PROMO,
        """\b(?:Check|Sample) Program\b""" to Category.APPLICATION,
        """Game Boy Advance Video|- (?:Preview|Movie) Trailer""" to Category.VIDEO,
    )

/** DAT and clone-list categories by Retool's names, in lowercase. Games adds nothing. */
private val RETOOL_CATEGORIES =
    mapOf(
        "demos" to Category.DEMO,
        "preproduction" to Category.PREPRODUCTION,
        "applications" to Category.APPLICATION,
        "add-ons" to Category.ADD_ON,
        "audio" to Category.AUDIO,
        "bonus discs" to Category.BONUS_DISC,
        "coverdiscs" to Category.COVERDISC,
        "educational" to Category.EDUCATIONAL,
        "multimedia" to Category.MULTIMEDIA,
        "promotional" to Category.PROMO,
        "video" to Category.VIDEO,
        "console" to Category.BIOS,
        "bios" to Category.BIOS,
    )

object Categories {
    /**
     * The categories of a release named [name] whose file is named [fileName]. Dump codes come from either name; a hack
     * or translation from the file's own name, since a translation's DAT match is its original; the rest from [name],
     * the DAT's [datCategory], the [clone] list's categories and the [arcade] set. [fileName] is null for a file whose
     * bytes matched a DAT entry: it's that release, whatever it's called. A release with no release or content category
     * is a game.
     */
    fun of(
        name: ParsedName,
        fileName: ParsedName?,
        datCategory: String?,
        clone: CloneMatch?,
        arcade: ArcadeMatch?,
    ): Set<Category> {
        val found =
            flagged(name, fileName) +
                tagged(name) +
                (listOfNotNull(datCategory) + clone?.categories.orEmpty()).mapNotNull {
                    RETOOL_CATEGORIES[it.lowercase()]
                } +
                arcade(arcade) +
                variants(fileName)
        val kept = found.any { it.group == CategoryGroup.RELEASE || it.group == CategoryGroup.CONTENT }
        return if (kept) found else found + Category.GAME
    }

    private fun flagged(
        name: ParsedName,
        fileName: ParsedName?,
    ): Set<Category> =
        DUMP_FLAGS
            .filter { (flag, _) ->
                flag(name.flags) || fileName?.flags?.let(flag) == true
            }.map { it.second }
            .toSet() +
            RELEASE_FLAGS.filter { (flag, _) -> flag(name.flags) }.map { it.second }

    private fun tagged(name: ParsedName): Set<Category> {
        val texts = listOf(name.title) + name.extraTags
        return TAGS.filter { (tag, _) -> name.extraTags.any(tag::matches) }.map { it.second }.toSet() +
            TEXTS.filter { (text, _) -> texts.any(text::containsMatchIn) }.map { it.second }
    }

    private fun arcade(arcade: ArcadeMatch?): Set<Category> =
        setOfNotNull(
            Category.BIOS.takeIf { arcade?.isBios == true },
            Category.BOOTLEG.takeIf { arcade?.description?.contains("bootleg", ignoreCase = true) == true },
        )

    private fun variants(fileName: ParsedName?): Set<Category> =
        setOfNotNull(
            Category.HACK.takeIf { fileName != null && (fileName.isHack || fileName.flags.hacked) },
            Category.TRANSLATION.takeIf { fileName?.translation != null },
        )
}
