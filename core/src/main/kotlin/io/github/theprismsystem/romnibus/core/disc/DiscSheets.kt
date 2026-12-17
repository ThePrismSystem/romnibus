package io.github.theprismsystem.romnibus.core.disc

/** Reads the track files a CUE or GDI sheet names. */
object DiscSheets {
    // A name without quotes may hold spaces: it runs to the last word, which is the file type.
    private val CUE_FILE = Regex("""^\s*FILE\s+(?:"([^"]*)"|(.+?)(?:\s+\S+)?\s*$)""", RegexOption.IGNORE_CASE)

    // A track line: number, start sector, type, sector size, then the file name.
    private val GDI_TRACK = Regex("""^\s*\d+\s+\d+\s+\d+\s+\d+\s+(?:"([^"]*)"|(\S+))""")

    /** The files of a cue sheet's FILE lines, in order, whatever their type (BINARY, WAVE and so on). */
    fun cueFiles(text: String): List<String> =
        text
            .withoutBom()
            .lineSequence()
            .mapNotNull { CUE_FILE.find(it)?.fileName() }
            .toList()

    /** The file of each track line in a GDI sheet, after the line that counts them. */
    fun gdiFiles(text: String): List<String> =
        text
            .withoutBom()
            .lineSequence()
            .filter { it.isNotBlank() }
            .drop(1)
            .mapNotNull { GDI_TRACK.find(it)?.fileName() }
            .toList()

    // Editors on Windows often save sheets with a byte order mark, which isn't whitespace to a regex.
    private fun String.withoutBom() = removePrefix("\uFEFF")

    private fun MatchResult.fileName() = groupValues[1].ifEmpty { groupValues[2] }
}
