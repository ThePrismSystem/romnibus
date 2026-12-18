package io.github.theprismsystem.romnibus.roots

import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.library.LibraryRoot
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.library.Phrase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RootsPagesTest {
    private val roms = LibraryRoot(1, Ref("/storage/emulated/0/Roms"), "primary")
    private val sd = LibraryRoot(2, Ref("/storage/1234-5678/Roms"), "1234-5678")

    @Test
    fun withNoRootsTheChoicesAreTheWaysIn() {
        assertEquals(
            listOf(RootLine.AllFiles, RootLine.Pick),
            RootsPage.Roots(emptyList(), Access(allFiles = false, canAsk = true)).lines,
        )
        assertEquals(
            listOf(RootLine.Pick),
            RootsPage.Roots(emptyList(), Access(allFiles = false, canAsk = false)).lines,
        )
        assertEquals(
            listOf(RootLine.Browse, RootLine.Pick),
            RootsPage.Roots(emptyList(), Access(allFiles = true, canAsk = true)).lines,
        )
    }

    @Test
    fun theRootsComeFirstThenAddingThenScanAndTheDataPack() =
        assertEquals(
            listOf(
                RootLine.Root(roms),
                RootLine.Root(sd),
                RootLine.Browse,
                RootLine.Pick,
                RootLine.Scan,
                RootLine.DataPack,
            ),
            RootsPage.Roots(listOf(roms, sd), Access(allFiles = true, canAsk = true)).lines,
        )

    @Test
    fun theBrowserListsItsFoldersAndUsesTheOneItsIn() {
        val from = RootsPage.Roots(emptyList(), Access(allFiles = true, canAsk = true))
        val volume = Folder("Internal storage", "/storage/emulated/0")
        val top = RootsPage.Browse(listOf(volume), emptyList(), listOf(volume), from)
        assertEquals(listOf(RootLine.Open(volume)), top.lines)
        assertNull(top.at)
        val roms = Folder("Roms", "/storage/emulated/0/Roms")
        val inside = RootsPage.Browse(listOf(volume), listOf(volume), listOf(roms), from)
        assertEquals(volume, inside.at)
        assertEquals(listOf(RootLine.Open(roms)), inside.lines)
    }

    @Test
    fun removingAsksFirst() =
        assertEquals(
            listOf(RootLine.Remove, RootLine.Keep),
            RootsPage.Remove(roms, RootsPage.Roots(listOf(roms), Access(allFiles = false, canAsk = false))).lines,
        )

    @Test
    fun aLineIsFoundWhereverItSits() {
        val page = RootsPage.Roots(listOf(roms), Access(allFiles = false, canAsk = false))
        assertEquals(2, page.indexOf(RootLine.Scan))
        assertEquals(3, page.indexOf(RootLine.DataPack))
        assertEquals(0, page.indexOf(RootLine.Browse))
    }

    @Test
    fun eachNoteReadsAsItsOwnSentence() {
        assertEquals(Phrase(R.string.note_added, "/Roms"), RootNote.Added("/Roms").phrase)
        assertEquals(Phrase(R.string.note_removed, "/Roms"), RootNote.Removed("/Roms").phrase)
        assertEquals(Phrase(R.string.note_inside, "/Roms"), RootNote.Overlaps("/Roms", inside = true).phrase)
        assertEquals(Phrase(R.string.note_holds, "/Roms"), RootNote.Overlaps("/Roms", inside = false).phrase)
        assertEquals(Phrase(R.string.note_not_kept), RootNote.NotKept.phrase)
        assertEquals(Phrase(R.string.note_scanning), RootNote.Scanning.phrase)
    }
}
