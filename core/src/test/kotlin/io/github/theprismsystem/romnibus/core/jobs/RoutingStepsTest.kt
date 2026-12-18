package io.github.theprismsystem.romnibus.core.jobs

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.curation.CurationFiles
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.library.LibraryStore
import io.github.theprismsystem.romnibus.core.library.ScanSteps
import io.github.theprismsystem.romnibus.core.pack.FakeHttp
import io.github.theprismsystem.romnibus.core.pack.PackSteps
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoutingStepsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val volumes by lazy { Volumes(tmp.root.toPath()) }
    private val content = bytes(100)
    private val http = FakeHttp(mapOf(URL to content))
    private val steps by lazy {
        RoutingSteps(
            FileSteps(volumes.storage),
            PackSteps(
                volumes.storage,
                http,
                DatStore(openDatabase(driver), TestClock()),
                CurationFiles(openDatabase(driver), TestClock()),
            ),
            ScanSteps(volumes.storage, library, DatStore(openDatabase(driver), TestClock())),
        )
    }
    private val library by lazy { LibraryStore(openDatabase(driver), TestClock()) }
    private val context = StepContext(JobId.random(), 0)

    @After
    fun close() = driver.close()

    @Test
    fun fileStepsGoToFileSteps() =
        runTest {
            val dir = volumes.dir()
            volumes.write(dir, "a", content)
            val rename = RenameStep(dir, "a", "b")
            assertFalse(steps.isDone(rename))
            steps.run(context, rename)
            assertTrue(steps.isDone(rename))
            val copy = CopyStep(dir, "b", 100, sha1(content), dir, "c")
            volumes.write(dir, tempName(context), byteArrayOf(1))
            steps.cleanUp(context, copy)
            assertEquals(listOf("b"), volumes.names(dir))
        }

    @Test
    fun packStepsGoToPackSteps() =
        runTest {
            val dir = volumes.dir()
            val download = DownloadStep(URL, 100, sha256(content), dir, "p.dat.xz")
            assertFalse(steps.isDone(download))
            steps.run(context, download)
            assertTrue(steps.isDone(download))
            assertContentEquals(content, volumes.read(dir, "p.dat.xz"))
            volumes.write(dir, tempName(context), byteArrayOf(1))
            steps.cleanUp(context, download)
            assertEquals(listOf("p.dat.xz"), volumes.names(dir))
        }

    @Test
    fun everyStepHasAnExecutor() {
        val dir = volumes.dir()
        val done =
            listOf(
                CopyStep(dir, "a", 1, "ab", dir, "b"),
                RenameStep(dir, "a", "b"),
                MoveStep(dir, "a", volumes.dir()),
                DeleteStep(dir, "a", 1, "ab"),
                DownloadStep(URL, 1, "ab", dir, "a"),
                ImportDatStep(dir, "a", "ab", "A", DatSource.DATA_PACK),
                InstallCurationStep(dir, "a", "ab", "clone_list", "A"),
                ScanFolderStep(1, 1, dir, "snes"),
                IdentifyStep(1),
            ).map { steps.isDone(it) }
        assertEquals(listOf(false, false, false, true, false, false, false, false, false), done)
    }

    @Test
    fun scanStepsGoToScanSteps() =
        runTest {
            val scanId = library.scans.start()
            assertFalse(steps.isDone(IdentifyStep(scanId)))
            steps.run(context, IdentifyStep(scanId))
            assertTrue(steps.isDone(IdentifyStep(scanId)))
            steps.cleanUp(context, IdentifyStep(scanId))
        }

    private fun sha256(bytes: ByteArray) =
        io.github.theprismsystem.romnibus.core.dat
            .sha256Of(bytes)

    private companion object {
        const val URL = "https://example.invalid/p.dat.xz"
    }
}
