package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.names.partOf
import kotlinx.serialization.Serializable

/** How sure a group is that its releases are one game: by their bytes, by their names, or not at all. */
@Serializable
enum class Confidence { HASH, NAME, UNKNOWN }

/**
 * One release of a game: all its parts (discs, disks or sides) and any copies of them. [key] is the full name without
 * its part tags, lowercased with spaces collapsed. It's [complete] when no numbered disc is missing.
 */
data class ReleaseSet(
    val key: String,
    val releases: List<Release>,
    val complete: Boolean,
) {
    /** The releases by part, each list the copies of one part, by disc number and then part name. */
    val parts: List<List<Release>>
        get() =
            releases
                .groupBy { partOf(it.fullName) }
                .entries
                .sortedWith(
                    compareBy({
                        it.value
                            .first()
                            .name.disc ?: 0
                    }, { it.key.orEmpty() }),
                ).map { it.value }
}

enum class AttachmentKind { UPDATE, DLC }

/**
 * One game in a pool. Its [sets] compete to be kept; [variants] (hacks and translations), [updates] (with what they
 * are) and [companions] (playlists and game folders) go with it and never compete.
 */
data class GameGroup(
    val key: String,
    val title: String,
    val confidence: Confidence,
    val sets: List<ReleaseSet>,
    val variants: List<Release>,
    val updates: List<Pair<Release, AttachmentKind>>,
    val companions: List<Release>,
)
