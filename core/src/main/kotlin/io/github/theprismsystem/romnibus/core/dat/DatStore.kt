package io.github.theprismsystem.romnibus.core.dat

import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.names.normalizeTitle
import io.github.theprismsystem.romnibus.core.names.parseName
import java.io.InputStream
import java.time.Clock

enum class DatSource { DATA_PACK, IMPORTED }

data class DatInfo(
    val name: String,
    val version: String?,
    val source: DatSource,
    val importedAtMillis: Long,
    val games: Long,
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
)

data class RomHit(
    val datName: String,
    val gameId: Long,
    val gameName: String,
    val romName: String,
)

/** DATs in the database, with their games and ROMs indexed by hash and title key. */
class DatStore(
    private val db: RomnibusDatabase,
    private val clock: Clock,
) {
    private val queries = db.datsQueries

    /**
     * Stores the DAT read from [input] in one transaction, replacing any DAT with the same name. If reading fails, the
     * previous version stays. A DAT with an empty name throws [IllegalArgumentException].
     */
    fun import(
        input: InputStream,
        source: DatSource,
    ): DatInfo =
        db.transactionWithResult {
            val importer = Importer(source)
            DatParser.parse(input, importer)
            importer.info()
        }

    fun dats(): List<DatInfo> =
        queries
            .dats { name, version, source, importedAt, games -> DatInfo(name, version, source, importedAt, games) }
            .executeAsList()

    fun remove(name: String): Boolean =
        db.transactionWithResult {
            val id = queries.datId(name).executeAsOneOrNull()
            if (id != null) delete(id)
            id != null
        }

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

    /** The first game in [datName] with [titleKey]. An empty key, from a name made only of tags, finds none. */
    fun gameByTitle(
        datName: String,
        titleKey: String,
    ): String? = if (titleKey.isEmpty()) null else queries.gameByTitle(datName, titleKey).executeAsOneOrNull()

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

    private fun delete(datId: Long) {
        queries.deleteRomsOf(datId)
        queries.deleteGamesOf(datId)
        queries.deleteDat(datId)
    }

    private inner class Importer(
        private val source: DatSource,
    ) : DatSink {
        private val importedAt = clock.millis()
        private var header: DatHeader? = null
        private var datId = 0L
        private var games = 0L

        override fun header(header: DatHeader) {
            require(header.name.isNotEmpty()) { "A DAT without a name can't be stored" }
            queries.datId(header.name).executeAsOneOrNull()?.let(::delete)
            queries.insertDat(header.name, header.version, source, importedAt)
            datId = queries.lastInsertRowId().executeAsOne()
            this.header = header
        }

        override fun game(game: DatGame) {
            queries.insertGame(
                dat_id = datId,
                name = game.name,
                title_key = normalizeTitle(parseName(game.name).title),
                description = game.description,
                cloneof = game.cloneof,
                romof = game.romof,
                is_bios = game.isBios,
                is_device = game.isDevice,
                year = game.year,
                manufacturer = game.manufacturer,
                region = game.region,
            )
            val gameId = queries.lastInsertRowId().executeAsOne()
            for (rom in game.roms) {
                queries.insertRom(
                    gameId,
                    rom.name,
                    rom.size,
                    rom.crc32,
                    rom.md5,
                    rom.sha1,
                    rom.merge,
                )
            }
            games++
        }

        fun info(): DatInfo {
            val header = checkNotNull(header) { "DatParser always sends a header" }
            return DatInfo(header.name, header.version, source, importedAt, games)
        }
    }
}
