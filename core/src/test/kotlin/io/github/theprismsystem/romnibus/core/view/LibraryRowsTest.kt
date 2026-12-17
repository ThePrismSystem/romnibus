package io.github.theprismsystem.romnibus.core.view

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.AltKind
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.HeaderRule
import io.github.theprismsystem.romnibus.core.identify.ArcadeMatch
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.identify.Misfile
import io.github.theprismsystem.romnibus.core.identify.MisfileReason
import io.github.theprismsystem.romnibus.core.identify.SetStatus
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.library.FileRecord
import io.github.theprismsystem.romnibus.core.library.LibraryStore
import io.github.theprismsystem.romnibus.core.storage.Ref
import org.junit.After
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LibraryRowsTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val store = LibraryStore(openDatabase(driver), TestClock())
    private val root by lazy { store.roots.add(Ref("/roms"), "primary") }
    private val rows = LibraryRows(store)

    @After
    fun close() = driver.close()

    private fun record(
        folder: String,
        relPath: String,
        kind: FileKind,
        size: Long,
    ) = FileRecord(
        rootId = root.id,
        folder = folder,
        platform = folder,
        relPath = relPath,
        ref = Ref("/roms/$folder/$relPath"),
        size = size,
        modified = 1_000,
        fileKey = null,
        kind = kind,
        container = Container.RAW,
        fingerprint = "f",
        entries = listOf(EntryHash(relPath.substringAfterLast('/'), size, "0000000a")),
        error = null,
    )

    private fun save(
        record: FileRecord,
        identity: Identity?,
    ): Long {
        val id = store.files.save(record, 1)
        identity?.let { store.identities.set(id, it) }
        return id
    }

    private fun file(
        folder: String,
        relPath: String,
        kind: FileKind = FileKind.ROM,
        size: Long = 16,
        identity: Identity? = null,
    ) = save(record(folder, relPath, kind, size), identity)

    private fun matched(game: String) =
        Identity(MatchKind.HASH, datGame = game, datRom = "$game.sfc", exactContent = true)

    private fun remarkOf(
        identity: Identity?,
        error: String? = null,
    ): Remark? {
        save(record("snes", "a.sfc", FileKind.ROM, 16).copy(error = error), identity)
        return rows.rows("snes").single().remark
    }

    private fun arcade(status: SetStatus) =
        Identity(
            MatchKind.ARCADE,
            datGame = "sf2",
            arcade = ArcadeMatch("sf2", null, null, false, "Street Fighter II", "1991", "Capcom", status, false),
        )

    @Test
    fun aMatchedRowShowsItsGameAndRegion() {
        val id = file("snes", "Game (USA).sfc", identity = matched("Game (USA)"))
        val row = rows.rows("snes").single()
        assertEquals(id, row.fileId)
        assertEquals("Game (USA)", row.title)
        assertEquals(true, row.matched)
        assertEquals(listOf("USA"), row.regions)
        assertEquals(listOf("En"), row.languages)
        assertEquals("Game (USA).sfc", row.hashes?.name)
        assertNull(row.remark)
    }

    @Test
    fun anArcadeRowShowsTheSetsDescription() {
        file("mame", "sf2.zip", identity = arcade(SetStatus.Complete))
        assertEquals("Street Fighter II", rows.rows("mame").single().title)
        assertEquals(1, LibraryTable.apply(rows.rows("mame"), emptyList(), emptySet(), "street fighter").size)
    }

    @Test
    fun anUnmatchedRowShowsItsFileName() {
        file("snes", "super mario world.zip", identity = Identity(MatchKind.UNKNOWN))
        val row = rows.rows("snes").single()
        assertEquals("super mario world.zip", row.title)
        assertEquals(false, row.matched)
        assertEquals(emptyList(), row.regions)
    }

    @Test
    fun aSheetRowCarriesItsTracksSizes() {
        val sheet = file("psx", "Disc (USA).cue", FileKind.DISC_SHEET, size = 100)
        file("psx", "Disc (USA) (Track 1).bin", size = 1_000).also { store.files.setDisc(it, sheet) }
        file("psx", "Disc (USA) (Track 2).bin", size = 500).also { store.files.setDisc(it, sheet) }
        assertEquals(1_600, rows.rows("psx").single().size)
    }

    @Test
    fun tracksGetNoRowOfTheirOwn() {
        val sheet = file("psx", "Disc (USA).cue", FileKind.DISC_SHEET)
        file("psx", "Disc (USA).bin").also { store.files.setDisc(it, sheet) }
        file("psx", "Other (USA).m3u", FileKind.PLAYLIST)
        file("psx", "Folder Game", FileKind.GAME_FOLDER)
        assertEquals(listOf(sheet), rows.rows("psx").filter { it.kind == FileKind.DISC_SHEET }.map { it.fileId })
        assertEquals(3, rows.rows("psx").size)
    }

    @Test
    fun aSheetsTracksAreListed() {
        val sheet = file("psx", "Disc (USA).cue", FileKind.DISC_SHEET)
        file("psx", "Disc (USA) (Track 2).bin").also { store.files.setDisc(it, sheet) }
        file("psx", "Disc (USA) (Track 1).bin").also { store.files.setDisc(it, sheet) }
        assertEquals(
            listOf("Disc (USA) (Track 1).bin", "Disc (USA) (Track 2).bin"),
            rows.tracks(sheet).map { it.relPath },
        )
    }

    @Test
    fun aPoolGathersItsFolders() {
        file("snes", "a.sfc")
        file("sfc", "b.sfc")
        assertEquals(setOf("a.sfc", "b.sfc"), rows.rows("snes").map { it.relPath }.toSet())
        assertEquals(listOf("snes"), rows.platforms().map { it.pool })
    }

    @Test
    fun gamesCountDistinctTitlesAndUnmatchedFiles() {
        file("snes", "a1.sfc", identity = matched("A (USA)"))
        file("sfc", "a2.sfc", identity = matched("A (USA)"))
        file("snes", "b.sfc", identity = Identity(MatchKind.NAME, datGame = "B (USA)"))
        file("snes", "x.sfc", identity = Identity(MatchKind.UNKNOWN))
        file("snes", "y.sfc")
        val sheet = file("psx", "Disc.cue", FileKind.DISC_SHEET)
        file("psx", "Disc (Track 1).bin").also { store.files.setDisc(it, sheet) }
        file("psx", "Disc (Track 2).bin").also { store.files.setDisc(it, sheet) }
        val tabs = rows.platforms().associateBy { it.pool }
        assertEquals(4, tabs.getValue("snes").games)
        assertEquals(5, tabs.getValue("snes").files)
        assertEquals(1, tabs.getValue("psx").games)
        assertEquals(3, tabs.getValue("psx").files)
    }

    @Test
    fun tabsFollowLineThenPlatformOrder() {
        listOf("dos", "psx", "snes", "gba", "megadrive", "atari2600", "gb", "nes").forEach { file(it, "a.bin") }
        val tabs = rows.platforms()
        assertEquals(listOf("gb", "gba", "nes", "snes", "genesis", "psx", "atari2600", "dos"), tabs.map { it.pool })
        assertEquals(listOf("GB", "GBA", "NES", "SNES", "MD", "PS1"), tabs.take(6).map { it.label })
        assertEquals(Line.SEGA, tabs[4].line)
        assertEquals(Line.OTHER, tabs[7].line)
    }

    @Test
    fun aPoolTakesTheLabelOfItsLargestFolder() {
        file("genesis", "a.md")
        file("genesis", "b.md")
        file("megadrive", "c.md")
        assertEquals("GEN", rows.platforms().single().label)
    }

    @Test
    fun anUnreadableFileSaysWhy() = assertEquals(Remark.Unreadable("Can't read"), remarkOf(null, error = "Can't read"))

    @Test
    fun aMisfiledFileNamesItsFolder() =
        assertEquals(
            Remark.Misfiled("gba"),
            remarkOf(matched("A").copy(misfile = Misfile("gba", MisfileReason.OTHER_PLATFORM_DAT))),
        )

    @Test
    fun anUnmatchedFileHasNoMatch() = assertEquals(Remark.NoMatch, remarkOf(Identity(MatchKind.UNKNOWN)))

    @Test
    fun anUnhashedFileIsNotChecked() = assertEquals(Remark.NotChecked, remarkOf(Identity(MatchKind.UNHASHED)))

    @Test
    fun aNameMatchIsNameOnly() = assertEquals(Remark.NameOnly, remarkOf(Identity(MatchKind.NAME, datGame = "A")))

    @Test
    fun anIncompleteSetSaysSo() = assertEquals(Remark.SetIncomplete, remarkOf(arcade(SetStatus.Incomplete(2))))

    @Test
    fun aSplitCloneNeedsItsParent() = assertEquals(Remark.NeedsParent, remarkOf(arcade(SetStatus.SplitNeedsParent)))

    @Test
    fun anArcadeSetMatchedByNameIsNameOnly() = assertEquals(Remark.NameOnly, remarkOf(arcade(SetStatus.Unknown)))

    @Test
    fun aCompleteSetHasNoRemark() = assertNull(remarkOf(arcade(SetStatus.Complete)))

    @Test
    fun aHeaderlessMatchSaysSo() =
        assertEquals(
            Remark.Headerless,
            remarkOf(matched("A").copy(altKind = AltKind.Headerless(HeaderRule.COPIER_512))),
        )

    @Test
    fun aByteSwappedMatchSaysSo() =
        assertEquals(Remark.ByteOrder, remarkOf(matched("A").copy(altKind = AltKind.N64Normalized)))

    @Test
    fun aFileNotYetIdentifiedHasNoRemark() = assertNull(remarkOf(null))

    @Test
    fun remarksFollowTheirPrecedence() =
        assertEquals(
            Remark.Unreadable("Can't read"),
            remarkOf(
                matched("A").copy(misfile = Misfile("gba", MisfileReason.OTHER_PLATFORM_DAT)),
                error = "Can't read",
            ),
        )
}
