package io.github.theprismsystem.romnibus.core.identify

import io.github.theprismsystem.romnibus.core.disc.DiscMatch
import io.github.theprismsystem.romnibus.core.hash.AltKind

enum class MatchKind { HASH, NAME, UNKNOWN, ARCADE, UNHASHED }

enum class MisfileReason { OTHER_PLATFORM_DAT, EXCLUSIVE_EXTENSION, GBC_ONLY, CROSS_FOLDER_DUPLICATE, ARCADE_OVERLAP }

/** A file that looks like it belongs in [targetFolder]. */
data class Misfile(
    val targetFolder: String,
    val reason: MisfileReason,
)

/**
 * What a file was identified as. [exactContent] is true only when the file's own bytes matched; a match through
 * headerless or byte-swapped hashes has [altKind] instead, and a CHD's match is through the image it holds.
 */
data class Identity(
    val kind: MatchKind = MatchKind.UNKNOWN,
    val datGame: String? = null,
    val datRom: String? = null,
    val exactContent: Boolean = false,
    val altKind: AltKind? = null,
    val misfile: Misfile? = null,
    val arcade: ArcadeMatch? = null,
    val disc: DiscMatch? = null,
)
