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

    /** Hits by SHA-1 when given; if none, by MD5; if none, by CRC32 and size together. In DAT order. */
    fun findRoms(query: RomQuery): List<RomHit> =
        listOf(
            { query.sha1?.let { queries.romsBySha1(it, ::RomHit).executeAsList() } },
            { query.md5?.let { queries.romsByMd5(it, ::RomHit).executeAsList() } },
            {
                val crc = query.crc32
                val size = query.size
                if (crc != null && size != null) queries.romsByCrc(crc, size, ::RomHit).executeAsList() else null
            },
        ).firstNotNullOfOrNull { lookup -> lookup()?.takeIf { it.isNotEmpty() } }.orEmpty()

    /** The first game in [datName] with [titleKey]. An empty key, from a name made only of tags, finds none. */
    fun gameByTitle(
        datName: String,
        titleKey: String,
    ): String? = if (titleKey.isEmpty()) null else queries.gameByTitle(datName, titleKey).executeAsOneOrNull()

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
