package io.github.theprismsystem.romnibus.core.identify

import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.hash.HashedFile
import kotlin.test.Test
import kotlin.test.assertEquals

class MisfilesTest {
    private fun gbFile(
        id: Long,
        name: String,
        cgbFlag: Int,
        datGame: String?,
    ) = Triple(
        id,
        HashedFile(name, Container.RAW, listOf(EntryHash(name, 4096, "00000000", cgbFlag = cgbFlag)), null),
        Identity(if (datGame == null) MatchKind.UNKNOWN else MatchKind.HASH, datGame),
    )

    @Test
    fun dualModeAlsoInGbcIsACrossFolderDuplicate() {
        val gb =
            listOf(
                gbFile(1, "gold.gb", 0x80, "Pokemon - Gold Version (USA, Europe)"),
                gbFile(2, "Tetris (World).gb", 0x00, "Tetris (World)"),
            )
        val gbc =
            listOf(
                gbFile(3, "gold.gbc", 0x80, "Pokemon - Gold Version (Germany)"),
                gbFile(4, "Tetris (World).gb", 0x00, "Tetris (World)"),
            )
        assertEquals(
            listOf(1L to Misfile("gbc", MisfileReason.CROSS_FOLDER_DUPLICATE)),
            crossFolderGbDuplicates(gb, gbc),
        )
    }

    @Test
    fun unidentifiedFilesCompareByFileName() {
        val gb = listOf(gbFile(1, "Pokemon - Gold Version (USA, Europe).gb", 0x80, null))
        val gbc = listOf(gbFile(2, "Pokemon - Gold Version (Germany).gbc", 0x80, null))
        assertEquals(
            listOf(1L to Misfile("gbc", MisfileReason.CROSS_FOLDER_DUPLICATE)),
            crossFolderGbDuplicates(gb, gbc),
        )
    }

    @Test
    fun emptyGameKeysNeverMatch() {
        // Names made only of tags have an empty title key, which says nothing about the game.
        val gb = listOf(gbFile(1, "(Proto).gb", 0x80, "(Proto)"))
        val gbc = listOf(gbFile(2, "[b].gbc", 0x80, "[b]"))
        assertEquals(emptyList(), crossFolderGbDuplicates(gb, gbc))
    }

    @Test
    fun arcadeOverlapIsFlaggedInBothFolders() {
        val sets = mapOf("mame" to listOf(1L to "ffight", 2L to "aof"), "cps1" to listOf(3L to "FFIGHT"))
        assertEquals(
            listOf(
                1L to Misfile("cps1", MisfileReason.ARCADE_OVERLAP),
                3L to Misfile("mame", MisfileReason.ARCADE_OVERLAP),
            ),
            arcadeOverlaps(sets),
        )
    }
}
