package io.github.theprismsystem.romnibus.core.disc

import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.RomHit
import io.github.theprismsystem.romnibus.core.dat.RomQuery
import io.github.theprismsystem.romnibus.core.hash.EntryHash

/**
 * The game a disc's tracks belong to. [unmatchedTracks] names tracks that game doesn't hold; [complete] means every
 * track is the game's and every one of its tracks is there.
 */
data class DiscMatch(
    val game: String,
    val complete: Boolean,
    val unmatchedTracks: List<String>,
)

/** Matches a disc's track files against a Redump DAT. */
class DiscIdentifier(
    private val dats: DatStore,
) {
    /**
     * Each track is looked up in [datName] by SHA-1, or by CRC32 and size. The game holding the most tracks wins, ties
     * going to DAT order, so an audio track two games share can't decide it. Null when no track matches.
     */
    fun identify(
        tracks: List<EntryHash>,
        datName: String,
    ): DiscMatch? {
        val hits: List<Pair<EntryHash, List<RomHit>>> =
            tracks.map { track ->
                track to
                    dats
                        .findRoms(RomQuery(sha1 = track.sha1, crc32 = track.crc32, size = track.size))
                        .filter { it.datName == datName }
            }
        val game =
            hits
                .flatMap { (_, roms) -> roms.map { it.gameId }.distinct() }
                .groupingBy { it }
                .eachCount()
                .entries
                .maxWithOrNull(compareBy({ it.value }, { -it.key }))
                ?.key ?: return null
        val unmatched = hits.filter { (_, roms) -> roms.none { it.gameId == game } }.map { (track, _) -> track.name }
        val matched = hits.flatMap { (_, roms) -> roms.filter { it.gameId == game }.map { it.romName } }.toSet()
        val wanted = dats.roms(game).map { it.name }.filterNot { isSheet(it) }
        return DiscMatch(dats.game(game).name, unmatched.isEmpty() && matched.containsAll(wanted), unmatched)
    }

    private fun isSheet(name: String) =
        name.endsWith(".cue", ignoreCase = true) || name.endsWith(".gdi", ignoreCase = true)
}
