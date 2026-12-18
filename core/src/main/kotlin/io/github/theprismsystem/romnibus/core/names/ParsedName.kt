package io.github.theprismsystem.romnibus.core.names

enum class NameStyle { NO_INTRO, GOOD_TOOLS, NDS_RELEASE, BARE }

data class DumpFlags(
    val verified: Boolean = false,
    val bad: Boolean = false,
    val overdump: Boolean = false,
    val pirate: Boolean = false,
    val hacked: Boolean = false,
    val trained: Boolean = false,
    val fixed: Boolean = false,
    val alternate: Boolean = false,
    val proto: Boolean = false,
    val beta: Boolean = false,
    val demo: Boolean = false,
    val sample: Boolean = false,
    val kiosk: Boolean = false,
    val unlicensed: Boolean = false,
    val publicDomain: Boolean = false,
)

data class ParsedName(
    val title: String,
    val regions: List<Region> = emptyList(),
    /** Language codes from explicit tags only, such as "En" or "Fr". */
    val languages: List<String> = emptyList(),
    val revision: Revision = Revision.ORIGINAL,
    /** The revision tags as the name writes them, in order, such as "Rev 1 v1.2". */
    val revisionLabel: String? = null,
    /** The disc number from a tag such as `(Disc 2 of 3)`, and the count when the tag gives one. */
    val disc: Int? = null,
    val discCount: Int? = null,
    val flags: DumpFlags = DumpFlags(),
    val style: NameStyle = NameStyle.BARE,
    /** The target language of a fan translation, such as "En". */
    val translation: String? = null,
    val isHack: Boolean = false,
    /** A Switch or 3DS title id in brackets, in uppercase, and the title version from a `[vN]` tag. */
    val titleId: String? = null,
    val titleVersion: Long? = null,
    val extraTags: List<String> = emptyList(),
)
