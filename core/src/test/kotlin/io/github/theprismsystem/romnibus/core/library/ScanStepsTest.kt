package io.github.theprismsystem.romnibus.core.library

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.importText
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.jobs.CopyStep
import io.github.theprismsystem.romnibus.core.jobs.DeleteStep
import io.github.theprismsystem.romnibus.core.jobs.DownloadStep
import io.github.theprismsystem.romnibus.core.jobs.IdentifyStep
import io.github.theprismsystem.romnibus.core.jobs.ImportDatStep
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.MoveStep
import io.github.theprismsystem.romnibus.core.jobs.RenameStep
import io.github.theprismsystem.romnibus.core.jobs.ScanFolderStep
import io.github.theprismsystem.romnibus.core.jobs.StepContext
import io.github.theprismsystem.romnibus.core.jobs.sha1
import io.github.theprismsystem.romnibus.core.platform.Platforms
import io.github.theprismsystem.romnibus.core.storage.Entry
import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.StorageException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.InputStream
import java.nio.channels.SeekableByteChannel
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScanStepsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val db = openDatabase(driver)
    private val library = LibraryStore(db, TestClock())
    private val dats = DatStore(db, TestClock())
    private val storage = TestStorage(PathStorage())
    private val steps = ScanSteps(storage, library, dats)
    private val libDir by lazy { tmp.newFolder("lib") }
    private val root by lazy { library.roots.add(Ref(libDir.path), "primary") }
    private val context = StepContext(JobId.random(), 0)

    @After
    fun close() = driver.close()

    private fun file(
        path: String,
        bytes: ByteArray = path.toByteArray(),
        under: File = libDir,
    ) = File(under, path).apply {
        parentFile.mkdirs()
        writeBytes(bytes)
    }

    private suspend fun scan(
        vararg folders: String,
        rootId: Long = root.id,
    ): Long {
        val scanId = library.scans.start()
        val rootRef =
            library.roots
                .all()
                .single { it.id == rootId }
                .ref
        for (folder in folders) steps.run(context, ScanFolderStep(scanId, rootId, rootRef, folder))
        steps.run(context, IdentifyStep(scanId))
        return scanId
    }

    private fun rows(folder: String) = library.files.inFolder(root.id, folder)

    private fun row(
        folder: String,
        relPath: String,
    ) = assertNotNull(library.files.at(root.id, folder, relPath), "$folder/$relPath")

    private fun fingerprint(folder: String) =
        Platforms.all.getValue(folder).let { HashPlan.fingerprint(HashPlan.mode(it), it.hashRules) }

    @Test
    fun aFolderIsScannedIntoTheLibrary() =
        runTest {
            file("snes/a.sfc", A)
            file("snes/USA/b.sfc")
            val scanId = scan("snes")
            assertEquals(listOf("USA/b.sfc", "a.sfc"), rows("snes").map { it.relPath })
            val a = row("snes", "a.sfc")
            assertEquals(FileKind.ROM, a.kind)
            assertEquals("snes", a.platform)
            assertEquals(sha1(A), a.entries.single().sha1)
            assertEquals(fingerprint("snes"), a.fingerprint)
            assertNotNull(a.fileKey)
            assertEquals(FolderScan(scanId, 2, true, null), library.scans.folder(root.id, "snes"))
        }

    @Test
    fun anUnchangedFolderIsNotReadAgain() =
        runTest {
            file("snes/a.sfc")
            file("psx/Game.cue", cue("Game (Track 1).bin", "Game (Track 2).bin"))
            file("psx/Game (Track 1).bin")
            file("psx/Game (Track 2).bin")
            scan("psx", "snes")
            val before = library.files.all()
            storage.opened.clear()
            scan("psx", "snes")
            assertEquals(emptyList(), storage.opened)
            assertEquals(before, library.files.all())
        }

    @Test
    fun aChangedFileIsHashedAgain() =
        runTest {
            val a = file("snes/a.sfc", A)
            scan("snes")
            val id = row("snes", "a.sfc").id
            a.writeBytes(B)
            a.setLastModified(a.lastModified() + LATER)
            scan("snes")
            assertEquals(id, row("snes", "a.sfc").id)
            assertEquals(sha1(B), row("snes", "a.sfc").entries.single().sha1)
        }

    @Test
    fun aNewFingerprintOrAnEarlierErrorHashesAgain() =
        runTest {
            val a = file("snes/a.sfc", A)
            val b = file("snes/b.sfc", B)
            val old = library.scans.start()
            library.files.save(stored("a.sfc", a, fingerprint = "OLD", error = null), old)
            library.files.save(stored("b.sfc", b, fingerprint = fingerprint("snes"), error = "unreadable"), old)
            scan("snes")
            assertEquals(sha1(A), row("snes", "a.sfc").entries.single().sha1)
            assertEquals(fingerprint("snes"), row("snes", "a.sfc").fingerprint)
            assertNull(row("snes", "b.sfc").error)
            assertEquals(sha1(B), row("snes", "b.sfc").entries.single().sha1)
        }

    @Test
    fun aMovedFileKeepsItsRowReadingOnlyASample() =
        runTest {
            val a = file("snes/a.sfc")
            scan("snes")
            val id = row("snes", "a.sfc").id
            val identity = assertNotNull(library.identities.get(id))
            val moved = File(libDir, "snes/old/a.sfc").apply { parentFile.mkdirs() }
            assertTrue(a.renameTo(moved))
            storage.opened.clear()
            scan("snes")
            assertEquals(listOf("old/a.sfc"), rows("snes").map { it.relPath })
            assertEquals(id, row("snes", "old/a.sfc").id)
            assertEquals(identity, library.identities.get(id))
            assertEquals(listOf(moved.path), storage.opened)
        }

    @Test
    fun aNewFileGivenAReusedKeyIsHashedNotMoved() =
        runTest {
            val a = file("snes/a.sfc", A)
            scan("snes")
            val old = row("snes", "a.sfc")
            assertTrue(a.delete())
            val b = file("snes/b.sfc", A.reversedArray())
            b.setLastModified(old.modified)
            storage.keys["snes/b.sfc"] = checkNotNull(old.fileKey)
            scan("snes")
            assertNotEquals(old.id, row("snes", "b.sfc").id)
            assertEquals(sha1(A.reversedArray()), row("snes", "b.sfc").entries.single().sha1)
        }

    @Test
    fun aFileThatCantBeReadKeepsAnErrorAndNoSample() =
        runTest {
            file("snes/a.sfc")
            storage.failRead = "snes/a.sfc"
            scan("snes")
            assertNotNull(row("snes", "a.sfc").error)
            assertNull(row("snes", "a.sfc").sample)
        }

    @Test
    fun aRootLostDuringTheWalkPrunesNothing() =
        runTest {
            file("snes/a.sfc")
            file("snes/sub/b.sfc")
            scan("snes")
            storage.vanishOn = "snes/sub"
            val scanId = scan("snes")
            assertEquals(listOf("a.sfc", "sub/b.sfc"), rows("snes").map { it.relPath })
            assertEquals(false, library.scans.folder(root.id, "snes")?.complete)
            assertEquals(scanId, library.scans.folder(root.id, "snes")?.scanId)
        }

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

    @Test
    fun aFileMovedToAFolderWalkedLaterKeepsItsRow() =
        runTest {
            val a = file("snes/a.sfc")
            scan("snes")
            val id = row("snes", "a.sfc").id
            assertTrue(a.renameTo(File(libDir, "sfc/a.sfc").apply { parentFile.mkdirs() }))
            scan("snes", "sfc")
            assertEquals(emptyList(), rows("snes"))
            assertEquals(id, row("sfc", "a.sfc").id)
            assertEquals("sfc", row("sfc", "a.sfc").platform)
        }

    @Test
    fun aMovedFileWithoutAKeyIsHashedAgain() =
        runTest {
            storage.dropKeys = true
            val a = file("snes/a.sfc")
            scan("snes")
            val id = row("snes", "a.sfc").id
            assertTrue(a.renameTo(File(libDir, "snes/old/a.sfc").apply { parentFile.mkdirs() }))
            storage.opened.clear()
            scan("snes")
            assertEquals(listOf("old/a.sfc"), rows("snes").map { it.relPath })
            assertNotEquals(id, row("snes", "old/a.sfc").id)
            assertNull(row("snes", "old/a.sfc").fileKey)
            assertEquals(setOf(File(libDir, "snes/old/a.sfc").path), storage.opened.toSet())
        }

    @Test
    fun aChangedFileElsewhereIsNotTakenForAMove() =
        runTest {
            val a = file("snes/a.sfc", A)
            scan("snes")
            val id = row("snes", "a.sfc").id
            val moved = File(libDir, "snes/b.sfc")
            assertTrue(a.renameTo(moved))
            moved.writeBytes(B)
            moved.setLastModified(moved.lastModified() + LATER)
            scan("snes")
            assertNotEquals(id, row("snes", "b.sfc").id)
            assertEquals(sha1(B), row("snes", "b.sfc").entries.single().sha1)
        }

    @Test
    fun aDeletedFolderIsPruned() =
        runTest {
            file("snes/a.sfc")
            scan("snes")
            assertTrue(File(libDir, "snes").deleteRecursively())
            val scanId = scan("snes")
            assertEquals(emptyList(), rows("snes"))
            assertEquals(FolderScan(scanId, 0, true, null), library.scans.folder(root.id, "snes"))
        }

    @Test
    fun anUnreadableSubfolderPrunesNothing() =
        runTest {
            file("snes/a.sfc")
            file("snes/broken/b.sfc")
            scan("snes")
            File(libDir, "snes/a.sfc").delete()
            storage.failList = "snes/broken"
            val scanId = scan("snes")
            assertEquals(listOf("a.sfc", "broken/b.sfc"), rows("snes").map { it.relPath })
            assertEquals(FolderScan(scanId, 0, false, "broken: denied"), library.scans.folder(root.id, "snes"))
        }

    @Test
    fun anUnreachableRootPrunesNothing() =
        runTest {
            file("snes/a.sfc")
            scan("snes")
            assertTrue(libDir.deleteRecursively())
            scan("snes")
            assertEquals(listOf("a.sfc"), rows("snes").map { it.relPath })
            val folderScan = assertNotNull(library.scans.folder(root.id, "snes"))
            assertFalse(folderScan.complete)
            assertTrue(folderScan.error.orEmpty().contains("can't be reached"), folderScan.error)
        }

    @Test
    fun twoRootsKeepTheirOwnRows() =
        runTest {
            val sdDir = tmp.newFolder("sd")
            val sd = library.roots.add(Ref(sdDir.path), "sd")
            file("snes/c.sfc", under = sdDir)
            file("snes/a.sfc")
            scan("snes", rootId = sd.id)
            scan("snes")
            assertEquals(listOf("a.sfc"), rows("snes").map { it.relPath })
            assertEquals(listOf("c.sfc"), library.files.inFolder(sd.id, "snes").map { it.relPath })
        }

    @Test
    fun discTracksBelongToTheirSheet() =
        runTest {
            file("psx/Game.cue", cue("Game (Track 1).bin", "Game (Track 2).bin"))
            file("psx/Game (Track 1).bin")
            file("psx/Game (Track 2).bin")
            file("psx/Other.bin")
            scan("psx")
            val sheet = row("psx", "Game.cue")
            assertEquals(FileKind.DISC_SHEET, sheet.kind)
            for (track in listOf("Game (Track 1).bin", "Game (Track 2).bin")) {
                assertEquals(FileKind.TRACK, row("psx", track).kind)
                assertEquals(sheet.id, row("psx", track).discId)
            }
            assertEquals(FileKind.ROM, row("psx", "Other.bin").kind)
            assertNull(row("psx", "Other.bin").discId)
        }

    @Test
    fun aSheetThatDropsATrackUnlinksIt() =
        runTest {
            val sheet = file("psx/Game.cue", cue("Game (Track 1).bin", "Game (Track 2).bin"))
            file("psx/Game (Track 1).bin")
            file("psx/Game (Track 2).bin")
            scan("psx")
            sheet.writeBytes(cue("Game (Track 1).bin"))
            sheet.setLastModified(sheet.lastModified() + LATER)
            scan("psx")
            assertEquals(FileKind.TRACK, row("psx", "Game (Track 1).bin").kind)
            assertEquals(FileKind.ROM, row("psx", "Game (Track 2).bin").kind)
            assertNull(row("psx", "Game (Track 2).bin").discId)
        }

    @Test
    fun anUnreadableSheetKeepsItsTracksAndIsReadAgainLater() =
        runTest {
            file("psx/Game.cue", cue("Game (Track 1).bin"))
            file("psx/Game (Track 1).bin")
            scan("psx")
            file("psx/New.bin")
            storage.failRead = "psx/Game.cue"
            scan("psx")
            assertEquals(row("psx", "Game.cue").id, row("psx", "Game (Track 1).bin").discId)
            assertNotNull(row("psx", "Game.cue").error)
            storage.failRead = null
            scan("psx")
            assertNull(row("psx", "Game.cue").error)
            assertEquals(row("psx", "Game.cue").id, row("psx", "Game (Track 1).bin").discId)
        }

    @Test
    fun arcadeFoldersHashCrcsOnly() =
        runTest {
            File(libDir, "mame").mkdirs()
            ZipOutputStream(File(libDir, "mame/sf2.zip").outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("sf2.bin"))
                zip.write(A)
                zip.closeEntry()
            }
            scan("mame")
            val entry = row("mame", "sf2.zip").entries.single()
            assertEquals("sf2.bin", entry.name)
            assertNotNull(entry.crc32)
            assertNull(entry.sha1)
            assertEquals(Container.ZIP, row("mame", "sf2.zip").container)
        }

    @Test
    fun switchGamesGameFoldersAndPlaylistsAreNotRead() =
        runTest {
            file("switch/Game.nsp")
            file("ps3/Game (USA).ps3/PS3_GAME/x.bin")
            file("psx/Game.m3u", "Game (Disc 1).cue\n".toByteArray())
            scan("switch", "ps3", "psx")
            assertEquals(emptyList(), storage.opened)
            assertEquals(emptyList<EntryHash>(), row("switch", "Game.nsp").entries)
            assertEquals(FileKind.GAME_FOLDER, row("ps3", "Game (USA).ps3").kind)
            assertEquals(FileKind.PLAYLIST, row("psx", "Game.m3u").kind)
        }

    @Test
    fun aScanIdentifiesWhatItFound() =
        runTest {
            dats.importText(
                """clrmamepro ( name "Nintendo - Super Nintendo Entertainment System" )
                  game ( name "Game (USA)" rom ( name "Game (USA).sfc" size ${A.size} crc ${crc32(A)} ) )""",
                DatSource.IMPORTED,
            )
            file("snes/whatever.sfc", A)
            val scanId = scan("snes")
            assertEquals("Game (USA)", library.identities.get(row("snes", "whatever.sfc").id)?.datGame)
            assertEquals(scanId, library.scans.identified())
        }

    @Test
    fun aFolderRenamedOnlyInCaseIsWalkedOnce() =
        runTest {
            storage.caseInsensitive = true
            file("snes/a.sfc")
            scan("snes")
            assertTrue(File(libDir, "snes").renameTo(File(libDir, "SNES")))
            scan("SNES", "snes")
            assertEquals(emptyList(), rows("snes"))
            assertEquals(listOf("a.sfc"), rows("SNES").map { it.relPath })
        }

    @Test
    fun anOlderScanResumedLaterKeepsRowsANewerScanSaw() =
        runTest {
            file("snes/a.sfc")
            file("snes/b.sfc")
            val older = library.scans.start()
            steps.run(context, ScanFolderStep(older, root.id, root.ref, "snes"))
            // A newer scan sees a.sfc, then stops before recording the folder; the older scan's job resumes.
            val newer = library.scans.start()
            library.files.seen(row("snes", "a.sfc").id, newer)
            steps.run(context, IdentifyStep(older))
            assertEquals(listOf("a.sfc", "b.sfc"), rows("snes").map { it.relPath })
        }

    @Test
    fun anOlderScansStepsAreDoneOnceANewerScanRan() =
        runTest {
            file("snes/a.sfc")
            val older = library.scans.start()
            val newer = library.scans.start()
            steps.run(context, ScanFolderStep(newer, root.id, root.ref, "snes"))
            steps.run(context, IdentifyStep(newer))
            assertTrue(steps.isDone(ScanFolderStep(older, root.id, root.ref, "snes")))
            assertTrue(steps.isDone(IdentifyStep(older)))
        }

    @Test
    fun tracksAreLinkedAfterAStepThatFailedBeforeLinkingThem() =
        runTest {
            file("psx/Game.cue", cue("Game (Track 1).bin"))
            file("psx/Game (Track 1).bin")
            storage.crashOnSecondRead = "psx/Game.cue"
            val failed = library.scans.start()
            assertFailsWith<IllegalStateException> {
                steps.run(context, ScanFolderStep(failed, root.id, root.ref, "psx"))
            }
            storage.crashOnSecondRead = null
            scan("psx")
            assertEquals(FileKind.TRACK, row("psx", "Game (Track 1).bin").kind)
        }

    @Test
    fun aDeletedFolderIsPrunedEvenWithAFileInItsPlace() =
        runTest {
            file("snes/a.sfc")
            scan("snes")
            assertTrue(File(libDir, "snes").deleteRecursively())
            File(libDir, "snes").writeText("not a folder")
            scan("snes")
            assertEquals(emptyList(), rows("snes"))
        }

    @Test
    fun tracksThePlatformDoesNotListAreLinkedToTheirSheet() =
        runTest {
            file(
                "dreamcast/Game.gdi",
                "3\n1 0 4 2352 track01.bin 0\n2 600 0 2352 track02.raw 0\n3 45000 4 2352 track03.bin 0\n".toByteArray(),
            )
            file("dreamcast/track01.bin")
            file("dreamcast/track02.raw")
            file("dreamcast/track03.bin")
            file("pcenginecd/Game.cue", cue("Game.bin"))
            file("pcenginecd/Game.bin")
            scan("dreamcast", "pcenginecd")
            val sheet = row("dreamcast", "Game.gdi")
            assertEquals(
                listOf("track01.bin", "track02.raw", "track03.bin"),
                rows("dreamcast").filter { it.kind == FileKind.TRACK && it.discId == sheet.id }.map { it.relPath },
            )
            assertEquals(row("pcenginecd", "Game.cue").id, row("pcenginecd", "Game.bin").discId)
        }

    @Test
    fun aDiscMovedIntoADiscPlatformIsReadAsADisc() =
        runTest {
            val sheet = file("megadrive/Game.cue", cue("Game.bin"))
            val track = file("megadrive/Game.bin", ByteArray(5000) { it.toByte() })
            scan("megadrive")
            File(libDir, "segacd").mkdirs()
            assertTrue(sheet.renameTo(File(libDir, "segacd/Game.cue")))
            assertTrue(track.renameTo(File(libDir, "segacd/Game.bin")))
            scan("megadrive", "segacd")
            assertEquals(FileKind.DISC_SHEET, row("segacd", "Game.cue").kind)
            assertEquals(row("segacd", "Game.cue").id, row("segacd", "Game.bin").discId)
        }

    @Test
    fun anUnchangedRescanDoesNotIdentifyAgain() =
        runTest {
            file("snes/a.sfc", A)
            scan("snes")
            val id = row("snes", "a.sfc").id
            library.identities.set(id, Identity(MatchKind.NAME, datGame = "Kept"))
            scan("snes")
            assertEquals("Kept", library.identities.get(id)?.datGame)
        }

    @Test
    fun aNewDatOrAChangedFileIdentifiesAgain() =
        runTest {
            file("snes/a.sfc", A)
            scan("snes")
            val id = row("snes", "a.sfc").id
            library.identities.set(id, Identity(MatchKind.NAME, datGame = "Stale"))
            dats.importText(
                """clrmamepro ( name "Nintendo - Super Nintendo Entertainment System" )
                  game ( name "Game (USA)" rom ( name "Game (USA).sfc" size ${A.size} crc ${crc32(A)} ) )""",
                DatSource.IMPORTED,
            )
            scan("snes")
            assertEquals("Game (USA)", library.identities.get(id)?.datGame)
            library.identities.set(id, Identity(MatchKind.NAME, datGame = "Stale"))
            file("snes/b.sfc")
            scan("snes")
            assertEquals("Game (USA)", library.identities.get(id)?.datGame)
        }

    @Test
    fun aCancelledIdentifyStepStoresNothing() =
        runTest {
            file("snes/a.sfc", A)
            val scanId = library.scans.start()
            steps.run(context, ScanFolderStep(scanId, root.id, root.ref, "snes"))
            launch {
                currentCoroutineContext().job.cancel()
                steps.run(context, IdentifyStep(scanId))
            }.join()
            assertNull(library.identities.get(row("snes", "a.sfc").id))
            assertNull(library.scans.identified())
        }

    @Test
    fun aDoneStepIsDone() =
        runTest {
            file("snes/a.sfc")
            val scanId = library.scans.start()
            val step = ScanFolderStep(scanId, root.id, root.ref, "snes")
            assertFalse(steps.isDone(step))
            steps.run(context, step)
            assertTrue(steps.isDone(step))
            assertFalse(steps.isDone(step.copy(scanId = scanId + 1)))
            assertFalse(steps.isDone(IdentifyStep(scanId)))
            steps.run(context, IdentifyStep(scanId))
            assertTrue(steps.isDone(IdentifyStep(scanId)))
            steps.cleanUp(context, step)
        }

    @Test
    fun otherStepsAreRefused() =
        runTest {
            val dir = Ref(libDir.path)
            val others =
                listOf(
                    CopyStep(dir, "a", 1, "ab", dir, "b"),
                    RenameStep(dir, "a", "b"),
                    MoveStep(dir, "a", dir),
                    DeleteStep(dir, "a", 1, "ab"),
                    DownloadStep("https://example.invalid/a", 1, "ab", dir, "a"),
                    ImportDatStep(dir, "a", "ab", "A", DatSource.DATA_PACK),
                )
            for (step in others) {
                assertFailsWith<IllegalArgumentException> { steps.isDone(step) }
                assertFailsWith<IllegalArgumentException> { steps.run(context, step) }
            }
        }

    @Test
    fun aFolderThatIsNoLongerAPlatformIsPruned() =
        runTest {
            val old = library.scans.start()
            library.files.save(
                FileRecord(
                    root.id,
                    "retired",
                    "retired",
                    "a.bin",
                    Ref("/gone/a.bin"),
                    1,
                    1,
                    null,
                    FileKind.ROM,
                    Container.RAW,
                    "-",
                    emptyList(),
                    null,
                ),
                old,
            )
            scan("retired")
            assertEquals(emptyList(), rows("retired"))
        }

    private fun stored(
        name: String,
        file: File,
        fingerprint: String,
        error: String?,
    ) = FileRecord(
        root.id,
        "snes",
        "snes",
        name,
        Ref(file.path),
        file.length(),
        file.lastModified(),
        null,
        FileKind.ROM,
        Container.RAW,
        fingerprint,
        emptyList(),
        error,
    )

    private fun cue(vararg tracks: String) =
        tracks.joinToString("") { "FILE \"$it\" BINARY\n  TRACK 01 MODE2/2352\n" }.toByteArray()

    /** Records every file opened, and can fail one listing or read, or hide file keys. */
    private class TestStorage(
        private val inner: Storage,
    ) : Storage by inner {
        val opened = mutableListOf<String>()
        val keys = mutableMapOf<String, String>()
        var failList: String? = null
        var failRead: String? = null

        /** Crashes, as a full database or a provider bug would, the second time this file is opened for reading. */
        var crashOnSecondRead: String? = null
        private val reads = mutableMapOf<String, Int>()
        var dropKeys = false

        /** Finds a child whatever its case, as FAT cards and Android's shared storage do. */
        var caseInsensitive = false

        /** Lists this folder as empty, as a provider does once its card is pulled, and from then on nothing exists. */
        var vanishOn: String? = null
        private var gone = false

        /** Runs while a folder is listed, as something else the app does at that moment. */
        var onList: (Ref) -> Unit = {}

        override fun list(dir: Ref): List<Entry> {
            onList(dir)
            if (failList?.let { dir.id.endsWith("/$it") } == true) throw StorageException("denied")
            if (vanishOn?.let { dir.id.endsWith("/$it") } == true) gone = true
            if (gone) return emptyList()
            return inner.list(dir).map(::rekey)
        }

        override fun stat(ref: Ref): Entry? = if (gone) null else inner.stat(ref)?.let(::rekey)

        override fun child(
            dir: Ref,
            name: String,
        ): Ref? =
            if (caseInsensitive) {
                inner.list(dir).firstOrNull { it.name.equals(name, ignoreCase = true) }?.ref
            } else {
                inner.child(dir, name)
            }

        override fun openRead(ref: Ref): InputStream {
            fail(ref)
            val count = reads.merge(ref.id, 1, Int::plus)
            if (count == 2 && crashOnSecondRead?.let { ref.id.endsWith("/$it") } == true) error("crashed")
            opened += ref.id
            return inner.openRead(ref)
        }

        override fun openChannel(ref: Ref): SeekableByteChannel {
            fail(ref)
            opened += ref.id
            return inner.openChannel(ref)
        }

        private fun fail(ref: Ref) {
            if (failRead?.let { ref.id.endsWith("/$it") } == true) throw StorageException("denied")
        }

        private fun rekey(entry: Entry): Entry {
            val key = keys.entries.firstOrNull { entry.ref.id.endsWith("/${it.key}") }?.value
            return when {
                dropKeys -> entry.copy(fileKey = null)
                key != null -> entry.copy(fileKey = key)
                else -> entry
            }
        }
    }

    private companion object {
        val A = "first rom".toByteArray()
        val B = "second rom, longer".toByteArray()
        const val LATER = 10_000L
    }
}

private fun crc32(bytes: ByteArray) =
    "%08x".format(
        java.util.zip
            .CRC32()
            .apply { update(bytes) }
            .value,
    )
