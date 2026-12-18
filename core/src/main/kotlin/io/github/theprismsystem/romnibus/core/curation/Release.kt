package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.curation.retool.CloneMatch
import io.github.theprismsystem.romnibus.core.curation.retool.Edition
import io.github.theprismsystem.romnibus.core.names.ParsedName
import io.github.theprismsystem.romnibus.core.names.Region

/** How well a file is named, best first: as its DAT ROM, then by No-Intro's rules, then GoodTools', then not at all. */
enum class NameQuality { CANONICAL, NO_INTRO, GOOD_TOOLS, BARE }

/**
 * What 1G1R knows about a [candidate]: its [fullName], the name of the release it was identified as, with [name]
 * parsed from it and [fileName] from the file's own name, and the facts read from both and from Retool's data.
 */
data class Release(
    val candidate: Candidate,
    val fullName: String,
    val name: ParsedName,
    val fileName: ParsedName,
    val regions: List<Region>,
    val languages: List<String>,
    val categories: Set<Category>,
    val edition: Edition,
    val clone: CloneMatch?,
    /** A hash or arcade match, or a GoodTools `[!]`. */
    val verified: Boolean,
    val nameQuality: NameQuality,
)
