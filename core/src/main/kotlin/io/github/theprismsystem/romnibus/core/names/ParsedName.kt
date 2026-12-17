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
    /** A comparable revision key: Rev A is [1], Rev 0A is [0, 1], v1.1 is [1, 1]. */
    val revision: List<Int>? = null,
    val revisionLabel: String? = null,
    val flags: DumpFlags = DumpFlags(),
    val style: NameStyle = NameStyle.BARE,
    /** The target language of a fan translation, such as "En". */
    val translation: String? = null,
    val isHack: Boolean = false,
    val switchTitleId: String? = null,
    val switchVersion: Long? = null,
    val extraTags: List<String> = emptyList(),
)
