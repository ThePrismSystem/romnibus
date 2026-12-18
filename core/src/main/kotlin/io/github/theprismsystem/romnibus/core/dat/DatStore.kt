package io.github.theprismsystem.romnibus.core.dat

import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import java.io.InputStream
import java.time.Clock

enum class DatSource { DATA_PACK, IMPORTED }

data class DatInfo(
    val name: String,
    val version: String?,
    val source: DatSource,
    val importedAtMillis: Long,
    val games: Long,
    /** The SHA-256 of the DAT's bytes as imported. */
    val sha256: String,
)

/** Hashes to look a ROM up by. A CRC32 only counts together with a size. */
data class RomQuery(
    val sha1: String? = null,
    val md5: String? = null,
    val crc32: String? = null,
    val size: Long? = null,
)

/** A DAT game's own fields, as arcade matching reads them. */
data class DatGameRow(
    val id: Long,
    val name: String,
    val description: String?,
    val cloneof: String?,
    val romof: String?,
    val isBios: Boolean,
    val year: String?,
    val manufacturer: String?,
    val category: String?,
)

data class RomHit(
    val datName: String,
    val gameId: Long,
    val gameName: String,
    val romName: String,
)

/** DATs in the database, with their games and ROMs indexed by hash and title key. */
class DatStore(
    db: RomnibusDatabase,
    clock: Clock,
    chunkGames: Int = IMPORT_CHUNK_GAMES,
) {
    private val queries = db.datsQueries
    private val writer = DatWriter(db, clock, chunkGames)

    /**
     * Stores the DAT read from [input], whose bytes have the SHA-256 [sha256], under [name] or else its header's name.
     * Games are committed [IMPORT_CHUNK_GAMES] at a time to a staged copy, and lookups keep reading the previous
     * version until the new one swaps in at the end. If reading fails, importing the same bytes again resumes after
     * the last committed chunk. A data pack DAT never replaces one the user imported: it gives
     * [ImportResult.KeptImported]. A DAT with no name throws [IllegalArgumentException].
     */
    fun import(
        input: InputStream,
        source: DatSource,
        sha256: String,
        name: String? = null,
    ): ImportResult = writer.import(input, source, sha256, name)

    fun dats(): List<DatInfo> = queries.dats(::DatInfo).executeAsList()

    /** The DAT in use under [name], or null when there's none. */
    fun active(name: String): DatInfo? = queries.activeDat(name, ::DatInfo).executeAsOneOrNull()

    fun remove(name: String): Boolean = writer.retire(name)

    /**
     * Hits DAT by DAT, in DAT order. Each DAT gives the hits of the best hash that matched in it: SHA-1, else MD5, else
     * CRC32 with size (a CRC without a size never matches). A DAT that lists only CRCs, as FBNeo's does, still hits
     * when another DAT matches the same file by SHA-1.
     */
    fun findRoms(query: RomQuery): List<RomHit> {
        val crc = query.crc32
        val size = query.size
        val tiers =
            listOf(
                query.sha1?.let { queries.romsBySha1(it, ::DatHit).executeAsList() }.orEmpty(),
                query.md5?.let { queries.romsByMd5(it, ::DatHit).executeAsList() }.orEmpty(),
                if (crc != null &&
                    size != null
                ) {
                    queries.romsByCrc(crc, size, ::DatHit).executeAsList()
                } else {
                    emptyList()
                },
            )
        val bestTier = mutableMapOf<Long, Int>()
        tiers.forEachIndexed { tier, hits -> hits.forEach { bestTier.putIfAbsent(it.datId, tier) } }
        // Stable, so each DAT keeps its game and ROM order.
        return tiers
            .flatMapIndexed { tier, hits -> hits.filter { bestTier[it.datId] == tier } }
            .sortedBy { it.datId }
            .map { it.hit }
    }

    /**
     * Every game in [datName] with [titleKey], in DAT order. An empty key, from a name made only of tags, finds none.
     */
    fun gamesByTitle(
        datName: String,
        titleKey: String,
    ): List<String> = if (titleKey.isEmpty()) emptyList() else queries.gamesByTitle(datName, titleKey).executeAsList()

    /** The first game in [datName] named [name], ignoring ASCII case. */
    fun gameByName(
        datName: String,
        name: String,
    ): DatGameRow? = queries.gameByName(datName, name, ::DatGameRow).executeAsOneOrNull()

    fun game(gameId: Long): DatGameRow = queries.gameById(gameId, ::DatGameRow).executeAsOne()

    /** Games in [datName] that list a ROM of this CRC32 and size as their own (not merged), in DAT order. */
    fun gamesWithRom(
        datName: String,
        crc32: String,
        size: Long,
    ): List<Long> = queries.gamesWithRom(datName, crc32, size).executeAsList()

    fun roms(gameId: Long): List<DatRom> = queries.romsOf(gameId, ::DatRom).executeAsList()

    private class DatHit(
        val datId: Long,
        datName: String,
        gameId: Long,
        gameName: String,
        romName: String,
    ) {
        val hit = RomHit(datName, gameId, gameName, romName)
    }
}
