package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.library.LibraryPools
import io.github.theprismsystem.romnibus.core.library.LibraryStore
import io.github.theprismsystem.romnibus.core.platform.Platforms

/** Reads the library a pool at a time, as 1G1R compares it: platforms that share hardware share a pool. */
class Candidates(
    private val library: LibraryStore,
) {
    /** The pools that have files, sorted. */
    fun pools(): List<String> =
        library.files
            .populated()
            .map { LibraryPools.poolOf(it.platform) }
            .distinct()
            .sorted()

    /** Every file in [pool]'s platforms but the tracks, which go with their disc sheets, in the library's order. */
    fun inPool(pool: String): List<Candidate> {
        val platforms = (Platforms.all.keys.filter { LibraryPools.poolOf(it) == pool } + pool).distinct()
        val identities = library.reads.identitiesIn(platforms)
        return library.reads
            .inPlatforms(platforms)
            .filter { it.kind != FileKind.TRACK }
            .map {
                Candidate(
                    fileId = it.id,
                    pool = pool,
                    folder = it.folder,
                    platform = it.platform,
                    relPath = it.relPath,
                    kind = it.kind,
                    size = it.size,
                    content = contentKey(it.hashed().mainEntry),
                    identity = identities[it.id],
                )
            }
    }
}
