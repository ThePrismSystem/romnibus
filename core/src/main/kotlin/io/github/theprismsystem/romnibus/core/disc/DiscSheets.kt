package io.github.theprismsystem.romnibus.core.disc

/** Reads the track files a CUE or GDI sheet names. */
object DiscSheets {
    private val CUE_FILE = Regex("""^\s*FILE\s+(?:"([^"]*)"|(\S+))""", RegexOption.IGNORE_CASE)

    // A track line: number, start sector, type, sector size, then the file name.
    private val GDI_TRACK = Regex("""^\s*\d+\s+\d+\s+\d+\s+\d+\s+(?:"([^"]*)"|(\S+))""")

    /** The files of a cue sheet's FILE lines, in order, whatever their type (BINARY, WAVE and so on). */
    fun cueFiles(text: String): List<String> = text.lineSequence().mapNotNull { CUE_FILE.find(it)?.fileName() }.toList()

    /** The file of each track line in a GDI sheet, after the line that counts them. */
    fun gdiFiles(text: String): List<String> =
        text
            .lineSequence()
            .filter { it.isNotBlank() }
            .drop(1)
            .mapNotNull { GDI_TRACK.find(it)?.fileName() }
            .toList()

    private fun MatchResult.fileName() = groupValues[1].ifEmpty { groupValues[2] }
}
