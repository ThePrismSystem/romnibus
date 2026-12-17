package io.github.theprismsystem.romnibus.core.disc

import kotlin.test.Test
import kotlin.test.assertEquals

class DiscSheetsTest {
    @Test
    fun cueFilesListsEveryFileInOrder() {
        val cue =
            listOf(
                "FILE \"Game (USA) (Track 1).bin\" BINARY",
                "  TRACK 01 MODE2/2352",
                "    INDEX 01 00:00:00",
                "FILE track2.bin BINARY",
                "  TRACK 02 AUDIO",
                "file \"Game (USA) (Track 3).wav\" WAVE",
                "  TRACK 03 AUDIO",
            ).joinToString("\r\n")
        assertEquals(
            listOf("Game (USA) (Track 1).bin", "track2.bin", "Game (USA) (Track 3).wav"),
            DiscSheets.cueFiles(cue),
        )
    }

    @Test
    fun aByteOrderMarkDoesNotHideTheFirstFile() =
        assertEquals(listOf("x.bin"), DiscSheets.cueFiles("\uFEFFFILE \"x.bin\" BINARY\n  TRACK 01 MODE1/2352"))

    @Test
    fun anUnquotedNameWithSpacesIsWhole() =
        assertEquals(
            listOf("Game (USA) (Track 1).bin", "bare.bin"),
            DiscSheets.cueFiles("FILE Game (USA) (Track 1).bin BINARY\nFILE bare.bin\n"),
        )

    @Test
    fun gdiFilesListsTracks() {
        val gdi = "3\n1 0 4 2352 track01.bin 0\n2 600 0 2352 \"track 02.raw\" 0\n3 45000 4 2352 track03.bin 0"
        assertEquals(listOf("track01.bin", "track 02.raw", "track03.bin"), DiscSheets.gdiFiles(gdi))
    }
}
