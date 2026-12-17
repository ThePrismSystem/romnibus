package io.github.theprismsystem.romnibus.core.disc

import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.RomHit
import io.github.theprismsystem.romnibus.core.dat.RomQuery
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import kotlinx.serialization.Serializable

/**
 * The game a disc's tracks belong to. [unmatchedTracks] names tracks that game doesn't hold, a second copy of a track
 * included; [complete] means every track is the game's and every one of its tracks is there. When the DAT lists only
 * the game's data track, with no cue or GDI sheet, as libretro's Redump DATs do, [complete] is null and only tracks
 * that belong to another game are unmatched.
 */
@Serializable
data class DiscMatch(
    val game: String,
    val complete: Boolean?,
    val unmatchedTracks: List<String>,
)

/** Matches a disc's track files against a Redump DAT. */
class DiscIdentifier(
    private val dats: DatStore,
) {
    /**
     * Each track is looked up in [datName] by SHA-1, or by CRC32 and size. The game holding the most tracks wins, ties
     * going to DAT order. A track found in more than one game, such as a silent audio track, counts for none, so it
     * can't decide the game. Null when no track points at a single game.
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
                .map { (_, roms) -> roms.map { it.gameId }.distinct() }
                .filter { it.size == 1 }
                .groupingBy { it.single() }
                .eachCount()
                .entries
                .maxWithOrNull(compareBy({ it.value }, { -it.key }))
                ?.key ?: return null
        val roms = dats.roms(game).map { it.name }
        val name = dats.game(game).name
        return if (roms.any(::isSheet)) wholeDisc(name, game, hits, roms) else dataTrackOnly(name, game, hits)
    }

    private fun wholeDisc(
        name: String,
        game: Long,
        hits: List<Pair<EntryHash, List<RomHit>>>,
        roms: List<String>,
    ): DiscMatch {
        // Each track stands for one ROM of the game, so a track can't also fill a byte-identical twin.
        val taken = mutableSetOf<String>()
        val unmatched = mutableListOf<String>()
        for ((track, trackRoms) in hits) {
            val rom = trackRoms.firstOrNull { it.gameId == game && it.romName !in taken }
            if (rom == null) unmatched += track.name else taken += rom.romName
        }
        val wanted = roms.filterNot(::isSheet)
        return DiscMatch(name, unmatched.isEmpty() && taken.containsAll(wanted), unmatched)
    }

    private fun dataTrackOnly(
        name: String,
        game: Long,
        hits: List<Pair<EntryHash, List<RomHit>>>,
    ): DiscMatch {
        val stray = hits.filter { (_, roms) -> roms.isNotEmpty() && roms.none { it.gameId == game } }
        return DiscMatch(name, complete = null, unmatchedTracks = stray.map { (track, _) -> track.name })
    }

    private fun isSheet(name: String) =
        name.endsWith(".cue", ignoreCase = true) || name.endsWith(".gdi", ignoreCase = true)
}
