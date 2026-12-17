package io.github.theprismsystem.romnibus.core.library

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.disc.DiscMatch
import io.github.theprismsystem.romnibus.core.hash.AltHashes
import io.github.theprismsystem.romnibus.core.hash.AltKind
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.Hashes
import io.github.theprismsystem.romnibus.core.hash.HeaderRule
import io.github.theprismsystem.romnibus.core.identify.ArcadeMatch
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.identify.Misfile
import io.github.theprismsystem.romnibus.core.identify.MisfileReason
import io.github.theprismsystem.romnibus.core.identify.SetStatus
import io.github.theprismsystem.romnibus.core.storage.Ref
import org.junit.After
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryStoreTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val store = LibraryStore(openDatabase(driver), TestClock())
    private val root by lazy { store.roots.add(Ref("/roms"), "primary") }

    @After
    fun close() = driver.close()

    private fun record(
        folder: String,
        relPath: String,
        rootId: Long = root.id,
        kind: FileKind = FileKind.ROM,
        entries: List<EntryHash> = listOf(EntryHash(relPath, 16, "0000000a")),
    ) = FileRecord(
        rootId = rootId,
        folder = folder,
        platform = folder,
        relPath = relPath,
        ref = Ref("/roms/$folder/$relPath"),
        size = 16,
        modified = 1_000,
        fileKey = "(dev=1,ino=$relPath)",
        kind = kind,
        container = Container.RAW,
        fingerprint = FINGERPRINT,
        entries = entries,
        error = null,
    )

    private fun storedEntries(id: Long) =
        driver
            .executeQuery(null, "SELECT entries FROM library_file WHERE id = $id", { cursor ->
                cursor.next()
                QueryResult.Value(cursor.getString(0))
            }, 0)
            .value

    @Test
    fun aRemovedRootsIdIsNeverGivenToAnother() {
        val newest = store.roots.add(Ref("/games"), "primary")
        store.roots.remove(newest.id)
        // Steps queued for the removed root still carry its id, so another root mustn't answer to it.
        assertNotEquals(newest.id, store.roots.add(Ref("/more"), "primary").id)
    }

    @Test
    fun addingAnOverlappingRootIsRefused() {
        assertEquals(
            root,
            assertFailsWith<RootOverlapException> { store.roots.add(Ref("/roms/snes"), "primary") }.existing,
        )
        assertEquals(root, assertFailsWith<RootOverlapException> { store.roots.add(Ref("/"), "primary") }.existing)
        assertEquals(root, store.roots.add(Ref("/roms/"), "primary"))
        assertEquals(listOf(root), store.roots.all())
        assertEquals(
            "/roms2",
            store.roots
                .add(Ref("/roms2"), "primary")
                .ref.id,
        )
    }

    @Test
    fun addingARootTwiceGivesTheSameRoot() {
        assertEquals(root, store.roots.add(Ref("/roms"), "primary"))
        assertEquals(listOf(root), store.roots.all())
    }

    @Test
    fun saveKeepsTheRowIdForTheSamePath() {
        val id = store.files.save(record("snes", "a.sfc"), 1)
        val again = store.files.save(record("snes", "a.sfc", entries = listOf(EntryHash("a.sfc", 16, "0000000b"))), 2)
        assertEquals(id, again)
        assertEquals(
            "0000000b",
            store.files
                .at(root.id, "snes", "a.sfc")
                ?.entries
                ?.single()
                ?.crc32,
        )
        assertEquals(1, store.files.all().size)
    }

    @Test
    fun aFileIsFoundByItsKey() {
        val id = store.files.save(record("snes", "a.sfc"), 1)
        assertEquals(id, store.files.byKey("(dev=1,ino=a.sfc)")?.id)
        assertNull(store.files.byKey("(dev=1,ino=other)"))
    }

    @Test
    fun aFileHashesUnderItsOwnName() {
        val id = store.files.save(record("snes", "USA/a.sfc").copy(error = "unreadable"), 1)
        val hashed = assertNotNull(store.files.all().single { it.id == id }).hashed()
        assertEquals("a.sfc", hashed.name)
        assertEquals(Container.RAW, hashed.container)
        assertEquals("unreadable", hashed.error)
    }

    @Test
    fun relocateKeepsTheIdAndIdentity() {
        val id = store.files.save(record("snes", "a.sfc"), 1)
        val identity = Identity(MatchKind.HASH, datGame = "A", datRom = "a.sfc", exactContent = true)
        store.identities.set(id, identity)
        store.files.relocate(id, FilePlace(root.id, "sfc", "sfc", "b.sfc", Ref("/roms/sfc/b.sfc")), 2)
        val moved = assertNotNull(store.files.at(root.id, "sfc", "b.sfc"))
        assertEquals(id, moved.id)
        assertEquals("sfc", moved.platform)
        assertEquals(Ref("/roms/sfc/b.sfc"), moved.ref)
        assertNull(store.files.at(root.id, "snes", "a.sfc"))
        assertEquals(identity, store.identities.get(id))
    }

    @Test
    fun everyChangeToTheRowsMovesTheRevisionOn() {
        val start = store.revision()
        val id = store.files.save(record("snes", "a.sfc"), 1)
        val saved = store.revision()
        store.files.seen(id, 2)
        store.scans.finishFolder(root.id, "snes", 2, complete = true, error = null)
        store.scans.prune(2)
        assertEquals(saved, store.revision())
        store.files.relocate(id, FilePlace(root.id, "sfc", "snes", "a.sfc", Ref("/roms/sfc/a.sfc")), 3)
        val relocated = store.revision()
        store.scans.finishFolder(root.id, "sfc", 4, complete = true, error = null)
        store.scans.prune(4)
        val pruned = store.revision()
        val other = store.roots.add(Ref("/sd"), "sd")
        store.roots.remove(other.id)
        val revisions = listOf(start, saved, relocated, pruned, store.revision())
        assertEquals(revisions.distinct().sorted(), revisions)
    }

    @Test
    fun pruningDeletesOnlyUnseenRowsOfFoldersWalkedInFull() {
        val seen = store.files.save(record("snes", "seen.sfc"), 1)
        val gone = store.files.save(record("snes", "gone.sfc"), 1)
        val other = store.files.save(record("gba", "x.gba"), 1)
        store.identities.set(seen, Identity(MatchKind.NAME))
        store.identities.set(gone, Identity(MatchKind.NAME))
        store.files.seen(seen, 2)
        store.scans.finishFolder(root.id, "snes", 2, complete = true, error = null)
        assertEquals(3, store.files.all().size)
        assertEquals(2, store.scans.lastSeen(root.id, "snes"))
        store.scans.prune(2)
        assertEquals(
            listOf(seen, other).sorted(),
            store.files
                .all()
                .map { it.id }
                .sorted(),
        )
        assertEquals(Identity(MatchKind.NAME), store.identities.get(seen))
        assertNull(store.identities.get(gone))
        assertEquals(FolderScan(2, 1, true, null), store.scans.folder(root.id, "snes"))
    }

    @Test
    fun anIncompleteFolderPrunesNothing() {
        store.files.save(record("snes", "a.sfc"), 1)
        store.scans.finishFolder(root.id, "snes", 2, complete = false, error = "broken: denied")
        store.scans.prune(2)
        assertEquals(1, store.files.all().size)
        assertEquals(FolderScan(2, 0, false, "broken: denied"), store.scans.folder(root.id, "snes"))
    }

    @Test
    fun anotherRootIsUntouched() {
        val sd = store.roots.add(Ref("/sd/roms"), "sd")
        store.files.save(record("snes", "a.sfc"), 1)
        store.files.save(record("snes", "b.sfc", rootId = sd.id), 1)
        store.scans.finishFolder(root.id, "snes", 2, complete = true, error = null)
        store.scans.prune(2)
        assertEquals(listOf("b.sfc"), store.files.all().map { it.relPath })
        assertEquals(listOf("snes"), store.scans.folders(sd.id))
        assertEquals(emptyList(), store.files.inFolder(root.id, "snes"))
    }

    @Test
    fun removingARootRemovesItsFilesAndScans() {
        val id = store.files.save(record("snes", "a.sfc"), 1)
        store.identities.set(id, Identity(MatchKind.NAME))
        store.scans.finishFolder(root.id, "snes", 1, complete = true, error = null)
        store.roots.remove(root.id)
        assertEquals(emptyList(), store.roots.all())
        assertEquals(emptyList(), store.files.all())
        assertNull(store.scans.folder(root.id, "snes"))
        assertNull(store.identities.get(id))
    }

    @Test
    fun removingARootKeepsOtherRootsAndUnlinksTracksOfItsSheets() {
        val sd = store.roots.add(Ref("/sd/roms"), "sd")
        val sheet = store.files.save(record("psx", "g.cue", rootId = sd.id, kind = FileKind.DISC_SHEET), 1)
        val track = store.files.save(record("psx", "g1.bin", kind = FileKind.TRACK), 1)
        store.files.setDisc(track, sheet)
        store.identities.set(track, Identity(MatchKind.NAME))
        store.scans.finishFolder(root.id, "psx", 1, complete = true, error = null)
        store.roots.remove(sd.id)
        val kept = assertNotNull(store.files.at(root.id, "psx", "g1.bin"))
        assertNull(kept.discId)
        assertEquals(FileKind.ROM, kept.kind)
        assertEquals(Identity(MatchKind.NAME), store.identities.get(track))
        assertEquals(listOf(root), store.roots.all())
        assertNotNull(store.scans.folder(root.id, "psx"))
    }

    @Test
    fun scansAreNumberedAndIdentifiedInOrder() {
        val first = store.scans.start()
        val second = store.scans.start()
        assertTrue(second > first)
        assertNull(store.scans.identified())
        store.scans.markIdentified(first, IdentifyInputs(1, "a"))
        assertEquals(first, store.scans.identified())
        store.scans.markIdentified(second, IdentifyInputs(2, "b"))
        assertEquals(second, store.scans.identified())
        assertEquals(IdentifyInputs(2, "b"), store.scans.lastIdentification())
    }

    @Test
    fun entriesRoundTripAndKeepTheirJson() {
        val alt =
            AltHashes(
                AltKind.Headerless(HeaderRule.COPIER_512),
                512,
                Hashes("0000beef", "33".repeat(16), "44".repeat(20)),
            )
        val entry =
            EntryHash(
                "a.sfc",
                1024,
                "0000abcd",
                md5 = "11".repeat(16),
                sha1 = "22".repeat(20),
                alt = alt,
                cgbFlag = 128,
            )
        val id = store.files.save(record("snes", "a.sfc", entries = listOf(entry)), 1)
        assertEquals(listOf(entry), store.files.at(root.id, "snes", "a.sfc")?.entries)
        assertEquals(
            """[{"name":"a.sfc","size":1024,"crc32":"0000abcd","md5":"${"11".repeat(
                16,
            )}","sha1":"${"22".repeat(20)}",""" +
                """"alt":{"kind":{"type":"headerless","rule":"copier_512"},"size":512,""" +
                """"hashes":{"crc32":"0000beef","md5":"${"33".repeat(
                    16,
                )}","sha1":"${"44".repeat(20)}"}},"cgbFlag":128}]""",
            storedEntries(id),
        )
    }

    @Test
    fun identityRoundTrips() {
        val set =
            ArcadeMatch("sf2", null, null, false, "Street Fighter II", "1991", "Capcom", SetStatus.Incomplete(2), true)
        val identities =
            listOf(
                Identity(
                    MatchKind.ARCADE,
                    datGame = "sf2",
                    arcade = set,
                    misfile = Misfile("cps1", MisfileReason.ARCADE_OVERLAP),
                ),
                Identity(
                    MatchKind.HASH,
                    datGame = "Game (USA)",
                    disc = DiscMatch("Game (USA)", false, listOf("x.bin")),
                ),
                Identity(MatchKind.HASH, datGame = "N", altKind = AltKind.Headerless(HeaderRule.INES)),
                Identity(MatchKind.HASH, datGame = "M", altKind = AltKind.N64Normalized),
            )
        identities.forEachIndexed { i, identity ->
            val id = store.files.save(record("x", "$i.bin"), 1)
            store.identities.set(id, identity)
            assertEquals(identity, store.identities.get(id))
        }
    }

    @Test
    fun populatedCountsGamesNotTracks() {
        val sheet = store.files.save(record("psx", "g.cue", kind = FileKind.DISC_SHEET), 1)
        for (track in listOf(
            "g1.bin",
            "g2.bin",
        )) {
            store.files.setDisc(store.files.save(record("psx", track, kind = FileKind.TRACK), 1), sheet)
        }
        store.files.save(record("psx", "h.chd"), 1)
        store.files.save(record("gb", "list.m3u", kind = FileKind.PLAYLIST), 1)
        assertEquals(listOf(PopulatedFolder(root.id, "psx", "psx", 2)), store.files.populated())
    }

    @Test
    fun aPrunedSheetLeavesItsTracksUnlinked() {
        val sheet = store.files.save(record("psx", "g.cue", kind = FileKind.DISC_SHEET), 1)
        val track = store.files.save(record("psx", "g1.bin", kind = FileKind.TRACK), 1)
        store.files.setDisc(track, sheet)
        assertEquals(sheet, store.files.at(root.id, "psx", "g1.bin")?.discId)
        store.files.seen(track, 2)
        store.scans.finishFolder(root.id, "psx", 2, complete = true, error = null)
        store.scans.prune(2)
        val unlinked = assertNotNull(store.files.at(root.id, "psx", "g1.bin"))
        assertNull(unlinked.discId)
        assertEquals(FileKind.ROM, unlinked.kind)
    }

    private companion object {
        const val FINGERPRINT = "FULL;-;n64=false;gb=false"
    }
}
