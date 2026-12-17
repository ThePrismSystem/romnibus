package io.github.theprismsystem.romnibus.core.disc

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.dat.importText
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.MultiHasher
import org.junit.After
import java.util.Properties
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiscIdentifierTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val dats = DatStore(openDatabase(driver), TestClock())
    private val discs = DiscIdentifier(dats)

    @After
    fun close() = driver.close()

    private fun bytes(seed: Int) = Random(seed).nextBytes(2352 * 4)

    private val tracks = listOf(bytes(1), bytes(2), bytes(3))
    private val otherTrack1 = bytes(4)

    private fun track(
        name: String,
        bytes: ByteArray,
    ): EntryHash {
        val hashes = MultiHasher().apply { update(bytes, 0, bytes.size) }.finish()
        return EntryHash(name, bytes.size.toLong(), hashes.crc32, hashes.md5, hashes.sha1)
    }

    private fun rom(
        name: String,
        bytes: ByteArray,
    ): String {
        val hashes = MultiHasher().apply { update(bytes, 0, bytes.size) }.finish()
        return """rom ( name "$name" size ${bytes.size} crc ${hashes.crc32} md5 ${hashes.md5} sha1 ${hashes.sha1} )"""
    }

    private fun importRedump(vararg games: String) =
        dats.importText("""clrmamepro ( name "$PSX" ) ${games.joinToString(" ")}""", DatSource.IMPORTED)

    private fun game(
        name: String,
        vararg roms: String,
    ) = """game ( name "$name" ${roms.joinToString(" ")} )"""

    private val cue = """rom ( name "Game (USA).cue" size 300 crc 0000c0e5 )"""

    private fun usa() =
        game(
            "Game (USA)",
            cue,
            rom("Game (USA) (Track 1).bin", tracks[0]),
            rom("Game (USA) (Track 2).bin", tracks[1]),
            rom("Game (USA) (Track 3).bin", tracks[2]),
        )

    private fun dumped(vararg indices: Int) = indices.map { track("Track ${it + 1}.bin", tracks[it]) }

    @Test
    fun threeTracksMatchTheirGame() {
        importRedump(usa())
        assertEquals(
            DiscMatch("Game (USA)", complete = true, unmatchedTracks = emptyList()),
            discs.identify(dumped(0, 1, 2), PSX),
        )
    }

    @Test
    fun aMissingTrackIsIncomplete() {
        importRedump(usa())
        assertEquals(
            DiscMatch("Game (USA)", complete = false, unmatchedTracks = emptyList()),
            discs.identify(dumped(0, 1), PSX),
        )
    }

    @Test
    fun aTrackFromAnotherGameIsReported() {
        importRedump(usa(), game("Other (Europe)", rom("Other (Europe).bin", otherTrack1)))
        val match = discs.identify(dumped(0, 1, 2) + track("Stray.bin", otherTrack1), PSX)
        assertEquals(DiscMatch("Game (USA)", complete = false, unmatchedTracks = listOf("Stray.bin")), match)
    }

    @Test
    fun aSharedAudioTrackDoesNotDecideTheGame() {
        // Both games list an identical Track 2; the Europe game comes first in DAT order.
        val europe =
            game(
                "Game (Europe)",
                rom("Game (Europe) (Track 1).bin", otherTrack1),
                rom("Game (Europe) (Track 2).bin", tracks[1]),
            )
        importRedump(europe, usa())
        assertEquals("Game (USA)", discs.identify(dumped(0, 1), PSX)?.game)
    }

    @Test
    fun aSharedTrackAloneDecidesNothing() {
        val europe =
            game(
                "Game (Europe)",
                rom("Game (Europe) (Track 1).bin", otherTrack1),
                rom("Game (Europe) (Track 2).bin", tracks[1]),
            )
        importRedump(europe, usa())
        assertNull(discs.identify(listOf(track("Track 1.bin", bytes(9)), track("Track 2.bin", tracks[1])), PSX))
    }

    @Test
    fun aTwinTrackIsNotCountedTwice() {
        // Track 3 is a byte-for-byte copy of Track 2, as silent or repeated data tracks can be.
        importRedump(
            game(
                "Twin (Japan)",
                """rom ( name "Twin (Japan).cue" size 300 crc 0000c0e6 )""",
                rom("Twin (Japan) (Track 1).bin", tracks[0]),
                rom("Twin (Japan) (Track 2).bin", tracks[1]),
                rom("Twin (Japan) (Track 3).bin", tracks[1]),
            ),
        )
        assertEquals(
            DiscMatch("Twin (Japan)", complete = false, unmatchedTracks = emptyList()),
            discs.identify(dumped(0, 1), PSX),
        )
        val all = dumped(0, 1) + track("Track 3.bin", tracks[1])
        assertEquals(
            DiscMatch("Twin (Japan)", complete = true, unmatchedTracks = emptyList()),
            discs.identify(all, PSX),
        )
    }

    @Test
    fun aDatListingOnlyTheDataTrackCannotTellCompleteness() {
        // libretro's Redump DATs list each disc's data track and nothing else, no sheet and no audio tracks.
        importRedump(
            game("Game (USA)", rom("Game (USA) (Track 1).bin", tracks[0])),
            game("Other (Europe)", rom("Other (Europe).bin", otherTrack1)),
        )
        assertEquals(
            DiscMatch("Game (USA)", complete = null, unmatchedTracks = emptyList()),
            discs.identify(dumped(0, 1, 2), PSX),
        )
        val stray = discs.identify(dumped(0, 1, 2) + track("Stray.bin", otherTrack1), PSX)
        assertEquals(DiscMatch("Game (USA)", complete = null, unmatchedTracks = listOf("Stray.bin")), stray)
    }

    @Test
    fun noMatchingTrackGivesNull() {
        importRedump(usa())
        assertNull(discs.identify(listOf(track("x.bin", bytes(9))), PSX))
    }

    private companion object {
        const val PSX = "Sony - PlayStation"
    }
}
