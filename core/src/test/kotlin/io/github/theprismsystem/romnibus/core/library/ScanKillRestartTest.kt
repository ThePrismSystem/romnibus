package io.github.theprismsystem.romnibus.core.library

import app.cash.sqldelight.db.QueryResult
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.curation.CurationFiles
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.fileDriver
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.Fault
import io.github.theprismsystem.romnibus.core.jobs.FaultySqlDriver
import io.github.theprismsystem.romnibus.core.jobs.FaultyStorage
import io.github.theprismsystem.romnibus.core.jobs.FileSteps
import io.github.theprismsystem.romnibus.core.jobs.IdentifyStep
import io.github.theprismsystem.romnibus.core.jobs.JobEngine
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.jobs.Journal
import io.github.theprismsystem.romnibus.core.jobs.RoutingSteps
import io.github.theprismsystem.romnibus.core.jobs.ScanFolderStep
import io.github.theprismsystem.romnibus.core.jobs.SimulatedKill
import io.github.theprismsystem.romnibus.core.jobs.StepContext
import io.github.theprismsystem.romnibus.core.pack.FakeHttp
import io.github.theprismsystem.romnibus.core.pack.PackSteps
import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.InputStream
import java.nio.channels.SeekableByteChannel
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Kills a rescan at every storage call and database write, restarts it, and checks it ends as an uninterrupted
 * rescan does: the same rows with no duplicates, a moved file still on its row, a deleted file pruned, and nothing
 * hashed again that the killed run had already stored.
 */
class ScanKillRestartTest {
    @get:Rule
    val tmp = TemporaryFolder(File("/dev/shm").takeIf { it.isDirectory })

    @Test
    fun everyKillPointRecovers() {
        val expected = Scenario(tmp.newFolder().toPath()).also { check(!it.run(fault = null)) }.state()
        var point = 1
        while (true) {
            val scenario = Scenario(tmp.newFolder().toPath())
            if (!scenario.run(Fault(point) { throw SimulatedKill() })) break
            val stored = scenario.hashedByScan()
            val opened = mutableListOf<String>()
            check(!scenario.run(fault = null, opened = opened)) { "the recovery run was killed" }
            val where = "killed at operation $point"
            assertEquals(expected, scenario.state(), where)
            assertEquals(emptyList(), opened.filter { it in stored }, "$where: hashed again")
            scenario.assertMovedRowKept(where)
            point++
        }
        assertTrue(point > MIN_OPERATIONS, "only $point operations; the scenario isn't exercising the scan")
    }

    private class Scenario(
        root: Path,
    ) {
        private val lib = root.resolve("lib").toFile()
        private val database: File = root.resolve("romnibus.db").toFile()
        private val clock = TestClock()
        private val movedId: Long
        private val scanId: Long

        init {
            write("snes/a.sfc", "a")
            write("snes/b.sfc", "b")
            write("snes/gone.sfc", "gone")
            write("psx/Game.cue", "FILE \"Game (Track 1).bin\" BINARY\nFILE \"Game (Track 2).bin\" BINARY\n")
            write("psx/Game (Track 1).bin", "track 1")
            fileDriver(database).use { driver ->
                val db = openDatabase(driver)
                val library = LibraryStore(db, clock)
                val rootRow = library.roots.add(Ref(lib.path), "primary")
                val first = library.scans.start()
                val steps = ScanSteps(PathStorage(), library, DatStore(db, clock))
                val context = StepContext(JobId.random(), 0)
                runBlocking {
                    for (folder in FOLDERS) steps.run(context, ScanFolderStep(first, rootRow.id, rootRow.ref, folder))
                    steps.run(context, IdentifyStep(first))
                }
                movedId = checkNotNull(library.files.at(rootRow.id, "snes", "b.sfc")).id
                File(lib, "snes/gone.sfc").delete()
                check(File(lib, "snes/b.sfc").renameTo(File(lib, "snes/old/b.sfc").apply { parentFile.mkdirs() }))
                write("snes/c.sfc", "c")
                write("psx/Game (Track 2).bin", "track 2")
                scanId = library.scans.start()
                val specs = FOLDERS.map { ScanFolderStep(scanId, rootRow.id, rootRow.ref, it) } + IdentifyStep(scanId)
                engine(db, PathStorage()).enqueue("scan", BatchId.random(), specs)
            }
        }

        private fun write(
            path: String,
            text: String,
        ) = File(lib, path).apply {
            parentFile.mkdirs()
            writeText(text)
        }

        private fun engine(
            db: RomnibusDatabase,
            storage: Storage,
        ) = JobEngine(
            Journal(db, clock),
            RoutingSteps(
                FileSteps(storage),
                PackSteps(storage, FakeHttp(emptyMap()), DatStore(db, clock), CurationFiles(db, clock)),
                ScanSteps(storage, LibraryStore(db, clock), DatStore(db, clock)),
            ),
        )

        /** Reconciles and runs the queue as a fresh process would. Returns true when killed. */
        fun run(
            fault: Fault?,
            opened: MutableList<String> = mutableListOf(),
        ): Boolean {
            val driver = fileDriver(database)
            try {
                val db = openDatabase(fault?.let { FaultySqlDriver(driver, it) } ?: driver)
                val storage = Recording(PathStorage(), opened)
                val engine = engine(db, fault?.let { FaultyStorage(storage, it) } ?: storage)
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

        /** The files this scan has already hashed and stored, sheets aside: a resumed folder reads its sheets again. */
        fun hashedByScan(): Set<String> =
            fileDriver(database).use { driver ->
                driver
                    .executeQuery(
                        null,
                        "SELECT ref FROM library_file WHERE seen_scan = $scanId AND kind != 'DISC_SHEET'",
                        { cursor ->
                            QueryResult.Value(
                                generateSequence { if (cursor.next().value) cursor.getString(0) else null }.toSet(),
                            )
                        },
                        0,
                    ).value
                    .filterNotNull()
                    .toSet()
            }

        fun state(): List<Row> =
            fileDriver(database).use { driver ->
                val db = openDatabase(driver)
                val jobs = Journal(db, clock).jobs(*JobState.entries.toTypedArray())
                check(jobs.all { it.state == JobState.DONE }) { jobs }
                val files = LibraryStore(db, clock).files.all()
                val byId = files.associateBy { it.id }
                files.map {
                    Row(
                        it.folder,
                        it.relPath,
                        it.kind,
                        it.entries,
                        it.discId?.let { id ->
                            byId[id]?.relPath
                        },
                        it.error,
                    )
                }
            }

        fun assertMovedRowKept(where: String) =
            fileDriver(database).use { driver ->
                val library = LibraryStore(openDatabase(driver), clock)
                assertEquals(
                    movedId,
                    library.files
                        .all()
                        .single { it.relPath == "old/b.sfc" }
                        .id,
                    where,
                )
            }
    }

    data class Row(
        val folder: String,
        val relPath: String,
        val kind: FileKind,
        val entries: List<EntryHash>,
        val disc: String?,
        val error: String?,
    )

    /** Notes each file opened for reading. */
    private class Recording(
        private val inner: Storage,
        private val opened: MutableList<String>,
    ) : Storage by inner {
        override fun openRead(ref: Ref): InputStream = inner.openRead(ref).also { opened += ref.id }

        override fun openChannel(ref: Ref): SeekableByteChannel = inner.openChannel(ref).also { opened += ref.id }
    }

    private companion object {
        val FOLDERS = listOf("psx", "snes")
        const val MIN_OPERATIONS = 30
    }
}
