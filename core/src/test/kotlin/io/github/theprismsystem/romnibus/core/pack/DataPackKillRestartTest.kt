package io.github.theprismsystem.romnibus.core.pack

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.curation.CurationFileInfo
import io.github.theprismsystem.romnibus.core.curation.CurationFiles
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.sha256Of
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.fileDriver
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.Fault
import io.github.theprismsystem.romnibus.core.jobs.FaultySqlDriver
import io.github.theprismsystem.romnibus.core.jobs.FaultyStorage
import io.github.theprismsystem.romnibus.core.jobs.FileSteps
import io.github.theprismsystem.romnibus.core.jobs.JobEngine
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.jobs.Journal
import io.github.theprismsystem.romnibus.core.jobs.RoutingSteps
import io.github.theprismsystem.romnibus.core.jobs.SimulatedKill
import io.github.theprismsystem.romnibus.core.jobs.Volumes
import io.github.theprismsystem.romnibus.core.library.LibraryStore
import io.github.theprismsystem.romnibus.core.library.ScanSteps
import io.github.theprismsystem.romnibus.core.storage.Storage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Kills a data pack install at every storage call and database write, restarts it, and checks it ends as an
 * uninterrupted run does: both DATs active once with every game, both Retool files installed with the older clone list
 * gone, the job done and no download left behind.
 */
class DataPackKillRestartTest {
    // As in KillRestartTest: a tmpfs keeps the many scenario databases fast.
    @get:Rule
    val tmp = TemporaryFolder(File("/dev/shm").takeIf { it.isDirectory })

    @Test
    fun everyKillPointRecovers() {
        var point = 1
        while (true) {
            val scenario = Scenario(tmp.newFolder().toPath())
            if (!scenario.run(Fault(point) { throw SimulatedKill() })) break
            check(!scenario.run(fault = null)) { "the recovery run was killed" }
            scenario.assertFinished("killed at operation $point")
            point++
        }
        assertTrue(point > MIN_OPERATIONS, "only $point operations; the scenario isn't exercising the install")
    }

    private class Scenario(
        root: Path,
    ) {
        private val volumes = Volumes(root.resolve("volumes"))
        private val packsDir = volumes.dir("a", "packs")
        private val database: File = root.resolve("romnibus.db").toFile()
        private val clock = TestClock()

        init {
            fileDriver(database).use { driver ->
                val db = openDatabase(driver)
                val old =
                    volumes.write(
                        packsDir,
                        "curation-${OLD_LIST.file.contentSha256}.json",
                        OLD_LIST.text.toByteArray(),
                    )
                CurationFiles(db, clock).put(DataPacks.CLONE_LIST, LIST.file.name, OLD_LIST.file.contentSha256, old)
                engine(db, volumes.storage)
                    .enqueue("data pack", BatchId.random(), DataPackInstaller(packsDir).steps(RELEASE, FILES))
            }
        }

        private fun engine(
            db: RomnibusDatabase,
            storage: Storage,
        ) = JobEngine(
            Journal(db, clock),
            RoutingSteps(
                FileSteps(storage),
                PackSteps(storage, FakeHttp(ASSETS), DatStore(db, clock, chunkGames = CHUNK), CurationFiles(db, clock)),
                ScanSteps(storage, LibraryStore(db, clock), DatStore(db, clock)),
            ),
        )

        /** Reconciles and runs the queue as a fresh process would. Returns true when killed. */
        fun run(fault: Fault?): Boolean {
            val driver = fileDriver(database)
            try {
                val db = openDatabase(fault?.let { FaultySqlDriver(driver, it) } ?: driver)
                val engine = engine(db, fault?.let { FaultyStorage(volumes.storage, it) } ?: volumes.storage)
                runBlocking {
                    engine.reconcile()
                    engine.runQueued()
                }
                return false
            } catch (_: SimulatedKill) {
                return true
            } finally {
                driver.close()
            }
        }

        fun assertFinished(where: String) {
            val installed = CURATION.map { "curation-${it.file.contentSha256}.json" }.sorted()
            assertEquals(installed, volumes.names(packsDir), where)
            fileDriver(database).use { driver ->
                val db = openDatabase(driver)
                val jobs = Journal(db, clock).jobs(*JobState.entries.toTypedArray())
                assertEquals(listOf(JobState.DONE), jobs.map { it.state }, where)
                val dats = DatStore(db, clock)
                assertEquals(DATS.map { it.file.name }, dats.dats().map { it.name }.sorted(), where)
                for (dat in DATS) {
                    assertEquals(dat.file.contentSha256, dats.active(dat.file.name)?.sha256, where)
                    assertEquals(GAMES.toLong(), dats.active(dat.file.name)?.games, where)
                }
                assertEquals(DATS.size * GAMES.toLong(), count(driver, "dat_game"), where)
                val rows = CURATION.map { CurationFileInfo(it.file.kind, it.file.name, it.file.contentSha256) }
                assertEquals(rows.toSet(), CurationFiles(db, clock).installed().toSet(), where)
            }
        }

        private fun count(
            driver: SqlDriver,
            table: String,
        ) = driver
            .executeQuery(null, "SELECT count(*) FROM $table", { cursor ->
                cursor.next()
                QueryResult.Value(cursor.getLong(0))
            }, 0)
            .value
    }

    private companion object {
        const val GAMES = 3
        const val CHUNK = 2
        const val MIN_OPERATIONS = 40
        val DATS =
            listOf("Pack A", "Pack B").mapIndexed {
                i,
                name,
                ->
                PackedDat(datText(name, GAMES, crcBase = i * 16), name, GAMES)
            }
        val LIST =
            PackedCuration("""{"variants": [{"group": "A", "titles": [{"searchTerm": "A"}]}]}""", DataPacks.CLONE_LIST)
        val OLD_LIST = PackedCuration("""{"variants": []}""", DataPacks.CLONE_LIST)
        val CONFIG = PackedCuration("""{"budgetEditions": [["(Greatest Hits)", "string"]]}""", DataPacks.RETOOL_CONFIG)
        val CURATION = listOf(LIST, CONFIG)
        val FILES = DATS.map { it.file } + CURATION.map { it.file }
        val ASSETS =
            DATS.associate { "https://example.invalid/${it.file.asset}" to it.asset } +
                CURATION.associate { "https://example.invalid/${it.file.asset}" to it.asset }
        val RELEASE =
            PackRelease(
                "data-test",
                DataPackManifest(DataPacks.FORMAT, "test", emptyList(), FILES),
                FILES.associate { it.asset to "https://example.invalid/${it.asset}" },
            )
    }
}

/** A Retool file as the builder would describe it, named "Pack A", with the xz bytes its asset holds. */
private class PackedCuration(
    val text: String,
    kind: String,
) {
    val asset: ByteArray = xz(text.toByteArray())
    val file =
        PackFile(
            kind = kind,
            asset = "pack-a.$kind.xz",
            name = "Pack A",
            source = "retool",
            path = "clonelists/Pack A (No-Intro).json",
            size = asset.size.toLong(),
            sha256 = sha256Of(asset),
            contentSha256 = sha256Of(text.toByteArray()),
            games = 0,
        )
}
