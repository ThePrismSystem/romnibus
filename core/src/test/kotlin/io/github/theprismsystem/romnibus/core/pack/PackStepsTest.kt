package io.github.theprismsystem.romnibus.core.pack

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.curation.CurationFileInfo
import io.github.theprismsystem.romnibus.core.curation.CurationFiles
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.importText
import io.github.theprismsystem.romnibus.core.dat.sha256Of
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.jobs.CopyStep
import io.github.theprismsystem.romnibus.core.jobs.DeleteStep
import io.github.theprismsystem.romnibus.core.jobs.DownloadStep
import io.github.theprismsystem.romnibus.core.jobs.IdentifyStep
import io.github.theprismsystem.romnibus.core.jobs.ImportDatStep
import io.github.theprismsystem.romnibus.core.jobs.InstallCurationStep
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.MoveStep
import io.github.theprismsystem.romnibus.core.jobs.RenameStep
import io.github.theprismsystem.romnibus.core.jobs.ScanFolderStep
import io.github.theprismsystem.romnibus.core.jobs.StepContext
import io.github.theprismsystem.romnibus.core.jobs.Volumes
import io.github.theprismsystem.romnibus.core.jobs.tempName
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.VerificationException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PackStepsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val dats = DatStore(openDatabase(driver), TestClock())
    private val curation = CurationFiles(openDatabase(driver), TestClock())
    private val volumes by lazy { Volumes(tmp.root.toPath()) }
    private val dir by lazy { volumes.dir() }
    private val dat = PackedDat(datText(NAME, 3), NAME, 3)
    private val http = FakeHttp(mapOf(URL to dat.asset, SHORT_URL to dat.asset.copyOf(dat.asset.size - 1)))
    private val steps by lazy { PackSteps(volumes.storage, http, dats, curation) }
    private val context = StepContext(JobId.random(), 0)

    @After
    fun close() = driver.close()

    private fun download(
        url: String = URL,
        sha256: String = dat.file.sha256,
    ) = DownloadStep(url, dat.file.size, sha256, dir, FILE)

    private val import by lazy { ImportDatStep(dir, FILE, dat.file.contentSha256, NAME, DatSource.DATA_PACK) }

    @Test
    fun aDownloadLandsUnderItsName() =
        runTest {
            assertFalse(steps.isDone(download()))
            steps.run(context, download())
            assertTrue(steps.isDone(download()))
            assertEquals(listOf(FILE), volumes.names(dir))
            assertContentEquals(dat.asset, volumes.read(dir, FILE))
        }

    @Test
    fun aDownloadWithTheWrongHashFails() =
        runTest {
            assertFailsWith<VerificationException> { steps.run(context, download(sha256 = "0".repeat(64))) }
            assertEquals(emptyList(), volumes.names(dir))
        }

    @Test
    fun aShortDownloadFails() =
        runTest {
            assertFailsWith<VerificationException> { steps.run(context, download(url = SHORT_URL)) }
            assertEquals(emptyList(), volumes.names(dir))
        }

    @Test
    fun aMissingAssetFails() =
        runTest {
            val error =
                assertFailsWith<DataPackException> {
                    steps.run(
                        context,
                        download(url = "https://example.invalid/gone"),
                    )
                }
            assertTrue("404" in error.message.orEmpty(), error.message)
            assertEquals(emptyList(), volumes.names(dir))
        }

    @Test
    fun anInterruptedDownloadIsCleanedUp() =
        runTest {
            http.failAfter = 10
            assertFailsWith<IOException> { steps.run(context, download()) }
            assertEquals(emptyList(), volumes.names(dir))
            // A kill leaves the temp file; clean-up removes it.
            volumes.write(dir, tempName(context), byteArrayOf(1, 2))
            steps.cleanUp(context, download())
            assertEquals(emptyList(), volumes.names(dir))
        }

    @Test
    fun aStaleFileIsReplaced() =
        runTest {
            volumes.write(dir, FILE, byteArrayOf(1, 2, 3))
            assertFalse(steps.isDone(download()))
            steps.run(context, download())
            assertContentEquals(dat.asset, volumes.read(dir, FILE))
        }

    @Test
    fun anImportStoresTheDatAndDeletesTheDownload() =
        runTest {
            steps.run(context, download())
            assertFalse(steps.isDone(import))
            steps.run(context, import)
            assertEquals(dat.file.contentSha256, dats.active(NAME)?.sha256)
            assertEquals(3L, dats.active(NAME)?.games)
            assertEquals(DatSource.DATA_PACK, dats.active(NAME)?.source)
            assertEquals(emptyList(), volumes.names(dir))
            assertTrue(steps.isDone(import))
        }

    @Test
    fun anImportKilledBeforeTheDeleteOnlyDeletes() =
        runTest {
            steps.run(context, download())
            steps.run(context, import)
            volumes.write(dir, FILE, byteArrayOf(1))
            assertFalse(steps.isDone(import))
            steps.run(context, import)
            assertEquals(emptyList(), volumes.names(dir))
            assertEquals(dat.file.contentSha256, dats.active(NAME)?.sha256)
        }

    @Test
    fun anImportIsDoneWhenTheUserImportedTheDat() =
        runTest {
            val user = dats.importText(datText(NAME, 1, crcBase = 0x100), DatSource.IMPORTED)
            assertTrue(steps.isDone(import))
            steps.run(context, download())
            steps.run(context, import)
            assertEquals(user, dats.active(NAME))
            assertEquals(emptyList(), volumes.names(dir))
            assertFalse(steps.isDone(import.copy(source = DatSource.IMPORTED)))
        }

    @Test
    fun anOfficialDatUnderAnotherNameSettlesThePackImport() =
        runTest {
            val pce = PackedDat(datText(LIBRETRO_PCE, 2), LIBRETRO_PCE, 2)
            dats.importText(datText(OFFICIAL_PCE, 1, crcBase = 0x100), DatSource.IMPORTED)
            val step = ImportDatStep(dir, FILE, pce.file.contentSha256, LIBRETRO_PCE, DatSource.DATA_PACK)
            assertTrue(steps.isDone(step))
            volumes.write(dir, FILE, pce.asset)
            steps.run(context, step)
            assertEquals(emptyList(), volumes.names(dir))
            assertEquals(listOf(OFFICIAL_PCE), dats.dats().map { it.name })
        }

    @Test
    fun anImportWithoutItsDownloadFails() =
        runTest {
            assertFailsWith<IOException> { steps.run(context, import) }
        }

    private fun install(text: String): InstallCurationStep {
        val sha256 = sha256Of(text.toByteArray())
        return InstallCurationStep(dir, "$sha256.clone_list.xz", sha256, DataPacks.CLONE_LIST, NAME)
    }

    private fun downloaded(
        step: InstallCurationStep,
        text: String,
    ) = volumes.write(dir, step.name, xz(text.toByteArray()))

    private fun installedName(step: InstallCurationStep) = "curation-${step.sha256}.json"

    @Test
    fun installingACurationFileDecompressesAndRecordsIt() =
        runTest {
            val step = install(LIST)
            downloaded(step, LIST)
            assertFalse(steps.isDone(step))
            steps.run(context, step)
            assertTrue(steps.isDone(step))
            assertEquals(listOf(installedName(step)), volumes.names(dir))
            assertEquals(LIST, volumes.read(dir, installedName(step))?.decodeToString())
            assertEquals(listOf(CurationFileInfo(DataPacks.CLONE_LIST, NAME, step.sha256)), curation.installed())
            assertEquals(
                volumes.storage.child(dir, installedName(step)),
                curation.refOf(DataPacks.CLONE_LIST, NAME),
            )
        }

    @Test
    fun aFileThatDoesNotMatchItsHashIsRefused() =
        runTest {
            val step = install(LIST).copy(sha256 = "0".repeat(64))
            downloaded(step, LIST)
            assertFailsWith<VerificationException> { steps.run(context, step) }
            assertEquals(listOf(step.name), volumes.names(dir))
            assertEquals(emptyList(), curation.installed())
        }

    @Test
    fun aNewVersionReplacesAndDeletesTheOldFile() =
        runTest {
            val first = install(LIST)
            downloaded(first, LIST)
            steps.run(context, first)
            val second = install(NEWER_LIST)
            downloaded(second, NEWER_LIST)
            assertFalse(steps.isDone(second))
            steps.run(context, second)
            assertEquals(listOf(installedName(second)), volumes.names(dir))
            assertEquals(listOf(CurationFileInfo(DataPacks.CLONE_LIST, NAME, second.sha256)), curation.installed())
        }

    @Test
    fun aFileAnotherNameStillUsesStays() =
        runTest {
            val first = install(LIST)
            downloaded(first, LIST)
            steps.run(context, first)
            val twin = first.copy(fileName = "Other")
            steps.run(context, twin)
            assertTrue(steps.isDone(twin))
            val newer = install(NEWER_LIST)
            downloaded(newer, NEWER_LIST)
            steps.run(context, newer)
            assertEquals(listOf(installedName(first), installedName(newer)).sorted(), volumes.names(dir))
        }

    @Test
    fun aDamagedInstalledFileIsWrittenAgain() =
        runTest {
            val step = install(LIST)
            downloaded(step, LIST)
            volumes.write(dir, installedName(step), byteArrayOf(1, 2, 3))
            steps.run(context, step)
            assertEquals(LIST, volumes.read(dir, installedName(step))?.decodeToString())
        }

    @Test
    fun anInstallKilledBeforeItsDeleteOnlyDeletes() =
        runTest {
            val step = install(LIST)
            downloaded(step, LIST)
            steps.run(context, step)
            downloaded(step, LIST)
            assertFalse(steps.isDone(step))
            steps.run(context, step)
            assertEquals(listOf(installedName(step)), volumes.names(dir))
        }

    @Test
    fun aResumedInstallCleansItsTempFile() =
        runTest {
            val step = install(LIST)
            volumes.write(dir, tempName(context), byteArrayOf(1, 2))
            steps.cleanUp(context, step)
            assertEquals(emptyList(), volumes.names(dir))
        }

    @Test
    fun anInstallWithoutItsDownloadFails() =
        runTest {
            assertFailsWith<IOException> { steps.run(context, install(LIST)) }
        }

    @Test
    fun fileStepsAreRefused() =
        runTest {
            val dir = Ref("/r")
            val fileSteps =
                listOf(
                    CopyStep(dir, "a", 1, "ab", dir, "b"),
                    RenameStep(dir, "a", "b"),
                    MoveStep(dir, "a", Ref("/t")),
                    DeleteStep(dir, "a", 1, "ab"),
                    ScanFolderStep(1, 1, dir, "snes"),
                    IdentifyStep(1),
                )
            for (step in fileSteps) {
                assertFailsWith<IllegalArgumentException> { steps.isDone(step) }
                assertFailsWith<IllegalArgumentException> { steps.run(context, step) }
                steps.cleanUp(context, step)
            }
        }

    private companion object {
        const val NAME = "Nintendo - Game Boy"
        const val LIBRETRO_PCE = "NEC - PC Engine - TurboGrafx 16"
        const val OFFICIAL_PCE = "NEC - PC Engine - TurboGrafx-16"
        const val FILE = "abc.dat.xz"
        const val URL = "https://example.invalid/gb.dat.xz"
        const val SHORT_URL = "https://example.invalid/short.dat.xz"
        const val LIST = """{"variants": [{"group": "Game", "titles": [{"searchTerm": "Game"}]}]}"""
        const val NEWER_LIST = """{"variants": [{"group": "Game II", "titles": [{"searchTerm": "Game II"}]}]}"""
    }
}
