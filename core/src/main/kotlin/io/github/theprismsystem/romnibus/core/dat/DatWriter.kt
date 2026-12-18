package io.github.theprismsystem.romnibus.core.dat

import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.names.normalizeTitle
import io.github.theprismsystem.romnibus.core.names.parseName
import io.github.theprismsystem.romnibus.core.platform.Platforms
import java.io.InputStream
import java.time.Clock

/** How many games an import commits per transaction, so the job journal never waits long for the write lock. */
const val IMPORT_CHUNK_GAMES = 500

/** How many rows a sweep deletes per statement. */
private const val SWEEP_BATCH = 5_000L

enum class DatState { STAGING, ACTIVE, RETIRED }

sealed interface ImportResult {
    data class Imported(
        val info: DatInfo,
    ) : ImportResult

    /** A data pack DAT left out because the user imported a DAT for the same platforms, under this or another name. */
    data class KeptImported(
        val name: String,
    ) : ImportResult
}

/** Writes DATs: staged imports in chunks, the swap to the new version, and the sweep of retired versions. */
internal class DatWriter(
    private val db: RomnibusDatabase,
    private val clock: Clock,
    private val chunkGames: Int,
) {
    private val queries = db.datsQueries

    fun import(
        input: InputStream,
        source: DatSource,
        sha256: String,
        name: String?,
    ): ImportResult {
        sweep()
        val importer = Importer(source, sha256, name)
        try {
            DatParser.parse(input, importer)
        } catch (kept: KeptImportedSignal) {
            return ImportResult.KeptImported(kept.name)
        }
        return ImportResult.Imported(importer.finish())
    }

    /** Retires the active DAT named [name] and sweeps it away. Returns false when there was none. */
    fun retire(name: String): Boolean {
        val retired =
            db.transactionWithResult {
                queries.retireActive(name)
                queries.changes().executeAsOne() > 0
            }
        sweep()
        return retired
    }

    /** Deletes retired DATs' ROMs, games and rows in batches, finishing any sweep a kill cut short. */
    fun sweep() {
        while (true) {
            val id = queries.retiredDat().executeAsOneOrNull() ?: return
            deleteInBatches { queries.deleteRomBatch(id, SWEEP_BATCH) }
            deleteInBatches { queries.deleteGameBatch(id, SWEEP_BATCH) }
            queries.deleteDat(id)
        }
    }

    private fun deleteInBatches(delete: () -> Unit) {
        do {
            val deleted =
                db.transactionWithResult {
                    delete()
                    queries.changes().executeAsOne()
                }
        } while (deleted > 0)
    }

    private class KeptImportedSignal(
        val name: String,
    ) : RuntimeException(null, null, false, false)

    private inner class Importer(
        private val source: DatSource,
        private val sha256: String,
        private val nameOverride: String?,
    ) : DatSink {
        private val importedAt = clock.millis()
        private val buffer = ArrayList<DatGame>(chunkGames)
        private var header: DatHeader? = null
        private var name = ""
        private var datId = 0L
        private var skip = 0L
        private var seen = 0L
        private var done = 0L

        override fun header(header: DatHeader) {
            name = nameOverride ?: header.name
            require(name.isNotEmpty()) { "A DAT without a name can't be stored" }
            if (source == DatSource.DATA_PACK &&
                Platforms
                    .datNames(
                        name,
                    ).any { queries.activeDat(it).executeAsOneOrNull()?.source == DatSource.IMPORTED }
            ) {
                queries.retireStaging(name, DatSource.DATA_PACK)
                throw KeptImportedSignal(name)
            }
            val staged = queries.stagingDat(name, source, sha256).executeAsOneOrNull()
            // One transaction, so last_insert_rowid() reads the connection that inserted.
            datId =
                staged?.id ?: db.transactionWithResult {
                    queries.insertDat(name, header.version, source, importedAt, sha256)
                    queries.lastInsertRowId().executeAsOne()
                }
            skip = staged?.games_done ?: 0L
            done = skip
            queries.retireOtherStaging(name, source, datId)
            this.header = header
        }

        override fun game(game: DatGame) {
            seen++
            if (seen <= skip) return
            buffer += game
            if (buffer.size == chunkGames) flush()
        }

        /** Commits the last chunk, then swaps the new version in as the active one in one short transaction. */
        fun finish(): DatInfo {
            checkNotNull(header) { "DatParser always sends a header" }
            flush()
            db.transaction {
                queries.retireActive(name)
                queries.activate(datId)
                // The user's DAT replaces the pack's for its platforms, whichever of their names either is under, and
                // a pack import staged before it arrived would never finish now.
                if (source == DatSource.IMPORTED) {
                    for (other in Platforms.datNames(name)) {
                        if (other != name) queries.retireActiveFrom(other, DatSource.DATA_PACK)
                        queries.retireStaging(other, DatSource.DATA_PACK)
                    }
                }
            }
            sweep()
            return checkNotNull(queries.activeDat(name).executeAsOneOrNull()).let {
                DatInfo(it.name, it.version, it.source, it.imported_at, it.games, it.sha256)
            }
        }

        private fun flush() {
            if (buffer.isEmpty()) return
            db.transaction {
                buffer.forEach(::insert)
                queries.setGamesDone(done + buffer.size, datId)
            }
            done += buffer.size
            buffer.clear()
        }

        private fun insert(game: DatGame) {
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
                category = game.category,
            )
            val gameId = queries.lastInsertRowId().executeAsOne()
            for (rom in game.roms) {
                queries.insertRom(gameId, rom.name, rom.size, rom.crc32, rom.md5, rom.sha1, rom.merge)
            }
        }
    }
}
