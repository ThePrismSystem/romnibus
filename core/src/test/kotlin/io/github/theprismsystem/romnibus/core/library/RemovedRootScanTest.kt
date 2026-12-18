package io.github.theprismsystem.romnibus.core.library

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.ScanFolderStep
import io.github.theprismsystem.romnibus.core.jobs.StepContext
import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Scan steps whose library folder is removed before, during or after their walk. */
class RemovedRootScanTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val db = openDatabase(driver)
    private val library = LibraryStore(db, TestClock())
    private val storage = TestStorage(PathStorage())
    private val steps = ScanSteps(storage, library, DatStore(db, TestClock()))
    private val libDir by lazy { tmp.newFolder("lib") }
    private val root by lazy { library.roots.add(Ref(libDir.path), "primary") }
    private val context = StepContext(JobId.random(), 0)

    @After
    fun close() = driver.close()

    private fun file(path: String) =
        File(libDir, path).apply {
            parentFile.mkdirs()
            writeBytes(path.toByteArray())
        }

    private fun rows(folder: String) = library.files.inFolder(root.id, folder)

    @Test
    fun aStepForARemovedRootWritesNothing() =
        runTest {
            file("snes/a.sfc")
            val scanId = library.scans.start()
            library.roots.remove(root.id)
            steps.run(context, ScanFolderStep(scanId, root.id, root.ref, "snes"))
            assertEquals(emptyList(), storage.opened)
            assertEquals(emptyList(), rows("snes"))
            assertNull(library.scans.folder(root.id, "snes"))
        }

    @Test
    fun aRootRemovedDuringItsScanKeepsNoRows() =
        runTest {
            file("snes/a.sfc")
            file("snes/sub/b.sfc")
            val scanId = library.scans.start()
            storage.onList = { if (it.id.endsWith("/snes/sub")) library.roots.remove(root.id) }
            steps.run(context, ScanFolderStep(scanId, root.id, root.ref, "snes"))
            assertEquals(emptyList(), rows("snes"))
            assertNull(library.scans.folder(root.id, "snes"))
        }

    @Test
    fun aStepResumedAfterItsRootWentClearsWhatItWrote() =
        runTest {
            val scanId = library.scans.start()
            library.roots.remove(root.id)
            // What a step killed after the root went, before it could clear its rows, leaves behind.
            library.files.save(
                FileRecord(
                    root.id,
                    "snes",
                    "snes",
                    "a.sfc",
                    Ref(File(libDir, "snes/a.sfc").path),
                    1,
                    1,
                    null,
                    FileKind.ROM,
                    Container.RAW,
                    "-",
                    emptyList(),
                    null,
                ),
                scanId,
            )
            steps.run(context, ScanFolderStep(scanId, root.id, root.ref, "snes"))
            assertEquals(emptyList(), rows("snes"))
        }

    @Test
    fun aPickedFolderRemovedMidWalkEndsTheStepQuietly() =
        runTest {
            file("snes/a.sfc")
            file("snes/sub/b.sfc")
            val scanId = library.scans.start()
            // Removing a picked folder gives back its grant, and the provider then refuses to list it.
            storage.onList = {
                if (it.id.endsWith("/snes/sub")) {
                    library.roots.remove(root.id)
                    throw SecurityException("no grant")
                }
            }
            steps.run(context, ScanFolderStep(scanId, root.id, root.ref, "snes"))
            assertEquals(emptyList(), rows("snes"))
            assertNull(library.scans.folder(root.id, "snes"))
        }

    @Test
    fun aKeptFolderThatRefusesTheWalkFailsTheStep() =
        runTest {
            file("snes/a.sfc")
            val scanId = library.scans.start()
            storage.onList = { if (it.id.endsWith("/snes")) throw SecurityException("no grant") }
            assertFailsWith<SecurityException> {
                steps.run(context, ScanFolderStep(scanId, root.id, root.ref, "snes"))
            }
        }
}
