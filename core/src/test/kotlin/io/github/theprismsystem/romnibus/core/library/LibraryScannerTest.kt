package io.github.theprismsystem.romnibus.core.library

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.curation.CurationFiles
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.FileSteps
import io.github.theprismsystem.romnibus.core.jobs.IdentifyStep
import io.github.theprismsystem.romnibus.core.jobs.JobEngine
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.jobs.Journal
import io.github.theprismsystem.romnibus.core.jobs.RoutingSteps
import io.github.theprismsystem.romnibus.core.jobs.ScanFolderStep
import io.github.theprismsystem.romnibus.core.pack.FakeHttp
import io.github.theprismsystem.romnibus.core.pack.PackSteps
import io.github.theprismsystem.romnibus.core.storage.Entry
import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryScannerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val db = openDatabase(driver)
    private val clock = TestClock()
    private val library = LibraryStore(db, clock)
    private val storage = PathStorage()

    @After
    fun close() = driver.close()

    private fun root(name: String) =
        File(tmp.root, name).let { dir ->
            dir.mkdirs()
            library.roots.add(Ref(dir.path), name)
        }

    private fun file(path: String) =
        File(tmp.root, path).apply {
            parentFile.mkdirs()
            writeText(path)
        }

    private fun saveRow(
        rootId: Long,
        folder: String,
    ) = library.files.save(
        FileRecord(
            rootId,
            folder,
            folder,
            "a.gb",
            Ref("/gone/$folder/a.gb"),
            1,
            1,
            null,
            FileKind.ROM,
            Container.RAW,
            "-",
            emptyList(),
            null,
        ),
        library.scans.start(),
    )

    @Test
    fun eachFolderGetsAStepThenOneIdentifyStep() {
        val lib = root("lib")
        file("lib/snes/a.sfc")
        file("lib/gba/b.gba")
        file("lib/notes/x.txt")
        val steps = LibraryScanner(storage, library).plan()
        val scanId = (steps.last() as IdentifyStep).scanId
        assertEquals(
            listOf(
                ScanFolderStep(scanId, lib.id, lib.ref, "gba"),
                ScanFolderStep(scanId, lib.id, lib.ref, "snes"),
                IdentifyStep(scanId),
            ),
            steps,
        )
    }

    @Test
    fun aFolderOnlyInTheLibraryIsScannedToPruneIt() {
        val lib = root("lib")
        file("lib/snes/a.sfc")
        saveRow(lib.id, "gb")
        val steps = LibraryScanner(storage, library).plan()
        assertEquals(listOf("gb", "snes"), steps.filterIsInstance<ScanFolderStep>().map { it.folder })
    }

    @Test
    fun anUnreachableRootGetsNoSteps() {
        val sd = root("sd")
        val lib = root("lib")
        file("lib/snes/a.sfc")
        saveRow(sd.id, "gb")
        assertEquals(true, File(tmp.root, "sd").deleteRecursively())
        val steps = LibraryScanner(storage, library).plan()
        assertEquals(listOf(lib.id), steps.filterIsInstance<ScanFolderStep>().map { it.rootId })
        assertEquals(listOf("a.gb"), library.files.inFolder(sd.id, "gb").map { it.relPath })
    }

    @Test
    fun aRootWhoseGrantWasRevokedGetsNoSteps() {
        root("revoked")
        val lib = root("lib")
        file("lib/snes/a.sfc")
        val revoked =
            object : Storage by storage {
                override fun list(dir: Ref): List<Entry> =
                    if (dir.id.endsWith("/revoked")) throw SecurityException("no grant") else storage.list(dir)
            }
        val steps = LibraryScanner(revoked, library).plan()
        assertEquals(listOf(lib.id), steps.filterIsInstance<ScanFolderStep>().map { it.rootId })
    }

    @Test
    fun aWholeScanRunsThroughTheEngine() =
        runTest {
            root("lib")
            file("lib/snes/a.sfc")
            file("lib/gba/b.gba")
            val dats = DatStore(db, clock)
            val journal = Journal(db, clock)
            val engine =
                JobEngine(
                    journal,
                    RoutingSteps(
                        FileSteps(storage),
                        PackSteps(storage, FakeHttp(emptyMap()), dats, CurationFiles(db, clock)),
                        ScanSteps(storage, library, dats),
                    ),
                )
            val steps = LibraryScanner(storage, library).plan()
            val id = engine.enqueue("scan", BatchId.random(), steps)
            engine.runQueued()
            assertEquals(JobState.DONE, journal.job(id)?.state)
            val files = library.files.all()
            assertEquals(listOf("b.gba", "a.sfc"), files.map { it.relPath })
            files.forEach { assertEquals(true, library.identities.get(it.id) != null, it.relPath) }
            assertEquals((steps.last() as IdentifyStep).scanId, library.scans.identified())
        }
}
