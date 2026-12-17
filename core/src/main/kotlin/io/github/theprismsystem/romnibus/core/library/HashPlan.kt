package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.hash.HashMode
import io.github.theprismsystem.romnibus.core.hash.HashRules
import io.github.theprismsystem.romnibus.core.platform.PlatformKind
import io.github.theprismsystem.romnibus.core.platform.PlatformMap

/** How a scan hashes each platform's files, and the fingerprint that tells a stored hash's method apart. */
object HashPlan {
    /**
     * Arcade sets need only CRC32s, which zips store. Switch games and apps aren't hashed. Other platforms are hashed
     * in full when they have a DAT to match against, and not at all when they have none.
     */
    fun mode(platform: PlatformMap): HashMode =
        when (platform.kind) {
            PlatformKind.ARCADE -> HashMode.CRC_ONLY
            PlatformKind.SWITCH, PlatformKind.APPS -> HashMode.NONE
            else -> if (platform.dat != null || platform.datAliases.isNotEmpty()) HashMode.FULL else HashMode.NONE
        }

    /** A stored hash is reused only under the same fingerprint, so a change to the mode or rules hashes again. */
    fun fingerprint(
        mode: HashMode,
        rules: HashRules,
    ): String = "$mode;${rules.header?.name ?: "-"};n64=${rules.n64};gb=${rules.gb}"
}
