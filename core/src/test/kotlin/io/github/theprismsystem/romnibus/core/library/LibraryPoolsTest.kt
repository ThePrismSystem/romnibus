package io.github.theprismsystem.romnibus.core.library

import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryPoolsTest {
    private fun folder(
        rootId: Long,
        name: String,
        platform: String,
        files: Int,
    ) = PopulatedFolder(rootId, name, platform, files)

    @Test
    fun theFolderWithMostFilesIsHome() =
        assertEquals(
            "sfc",
            LibraryPools.home("snes", 1, listOf(folder(1, "snes", "snes", 3), folder(1, "sfc", "sfc", 10))),
        )

    @Test
    fun aTieGoesToTheFolderNamedLikeThePool() =
        assertEquals(
            "SNES",
            LibraryPools.home("sfc", 1, listOf(folder(1, "sfc", "sfc", 5), folder(1, "SNES", "snes", 5))),
        )

    @Test
    fun aTieBetweenOtherNamesGoesToTheFirstAlphabetically() =
        assertEquals(
            "sfc",
            LibraryPools.home("snes", 1, listOf(folder(1, "snesna", "snesna", 5), folder(1, "sfc", "sfc", 5))),
        )

    @Test
    fun theSameRootComesFirst() =
        assertEquals(
            "sfc",
            LibraryPools.home("snes", 1, listOf(folder(2, "snes", "snes", 50), folder(1, "sfc", "sfc", 1))),
        )

    @Test
    fun anotherRootServesWhenTheFileRootHasNone() =
        assertEquals("sfc", LibraryPools.home("snes", 1, listOf(folder(2, "sfc", "sfc", 3))))

    @Test
    fun noPopulatedMemberKeepsTheTarget() {
        assertEquals("snes", LibraryPools.home("snes", 1, emptyList()))
        assertEquals("snes", LibraryPools.home("snes", 1, listOf(folder(1, "gba", "gba", 5))))
    }

    @Test
    fun aTargetOutsideAnyPoolIsItsOwnPool() {
        assertEquals("GBA", LibraryPools.home("gba", 1, listOf(folder(1, "GBA", "gba", 2), folder(1, "gb", "gb", 9))))
        assertEquals("unknown", LibraryPools.home("unknown", 1, listOf(folder(1, "gb", "gb", 9))))
    }
}
