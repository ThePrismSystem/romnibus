package io.github.theprismsystem.romnibus.core.curation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.AltHashes
import io.github.theprismsystem.romnibus.core.hash.AltKind
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.Hashes
import io.github.theprismsystem.romnibus.core.hash.HeaderRule
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.library.FileRecord
import io.github.theprismsystem.romnibus.core.library.LibraryStore
import io.github.theprismsystem.romnibus.core.storage.Ref
import org.junit.After
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CandidatesTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val store = LibraryStore(openDatabase(driver), TestClock())
    private val root by lazy { store.roots.add(Ref("/roms"), "primary") }
    private val candidates = Candidates(store)

    @After
    fun close() = driver.close()

    private fun save(
        platform: String,
        relPath: String,
        kind: FileKind = FileKind.ROM,
        entries: List<EntryHash> = listOf(EntryHash(relPath, 16, "0000000a")),
    ) = store.files.save(
        FileRecord(
            rootId = root.id,
            folder = platform,
            platform = platform,
            relPath = relPath,
            ref = Ref("/roms/$platform/$relPath"),
            size = entries.sumOf { it.size },
            modified = 1_000,
            fileKey = null,
            kind = kind,
            container = Container.RAW,
            fingerprint = "fingerprint",
            entries = entries,
            error = null,
        ),
        1,
    )

    @Test
    fun tracksAreLeftOut() {
        val sheet = save("psx", "Game (USA).cue", FileKind.DISC_SHEET)
        store.files.setDisc(save("psx", "Game (USA) (Track 1).bin"), sheet)
        assertEquals(listOf("Game (USA).cue"), candidates.inPool("psx").map { it.relPath })
    }

    @Test
    fun contentKeyUsesTheNormalizedBytes() {
        val headered =
            EntryHash(
                "a.smc",
                1024 + 512,
                "aaaaaaaa",
                alt = AltHashes(AltKind.Headerless(HeaderRule.COPIER_512), 1024, Hashes("bbbbbbbb", "md5", "sha1")),
            )
        save("snes", "a.smc", entries = listOf(EntryHash("readme.txt", 10, "cccccccc"), headered))
        save("snes", "b.sfc", entries = listOf(EntryHash("b.sfc", 1024, "bbbbbbbb")))
        assertEquals(listOf(ContentKey("bbbbbbbb", 1024)), candidates.inPool("snes").map { it.content }.distinct())
    }

    @Test
    fun anEmptyEntryHasNoContentKey() {
        save("snes", "empty.sfc", entries = listOf(EntryHash("empty.sfc", 0, "00000000")))
        save("snes", "unhashed.sfc", entries = listOf(EntryHash("unhashed.sfc", 16, null)))
        save("snes", "unread.sfc", entries = emptyList())
        assertEquals(listOf(null, null, null), candidates.inPool("snes").map { it.content })
    }

    @Test
    fun poolsGatherTheirPlatforms() {
        val pcengine = save("pcengine", "a.pce")
        save("tg16", "b.pce")
        save("snes", "c.sfc")
        val identity = Identity(MatchKind.HASH, "Game (Japan)", "Game (Japan).pce", exactContent = true)
        store.identities.set(pcengine, identity)
        assertEquals(listOf("snes", "tg16"), candidates.pools())
        val pool = candidates.inPool("tg16").associateBy { "${it.folder}/${it.relPath}" }
        assertEquals(setOf("pcengine/a.pce", "tg16/b.pce"), pool.keys)
        assertEquals(setOf("tg16"), pool.values.map { it.pool }.toSet())
        val a = pool.getValue("pcengine/a.pce")
        assertEquals(identity, a.identity)
        assertEquals(
            Candidate(pcengine, "tg16", "pcengine", "pcengine", "a.pce", FileKind.ROM, 16, a.content, identity),
            a,
        )
        assertNull(pool.getValue("tg16/b.pce").identity)
    }
}
