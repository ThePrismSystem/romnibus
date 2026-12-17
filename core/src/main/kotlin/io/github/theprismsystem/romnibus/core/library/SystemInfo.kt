package io.github.theprismsystem.romnibus.core.library

import java.util.Locale

/** Reads the `systeminfo.txt` ES-DE writes into each system folder. */
object SystemInfo {
    private const val EXTENSIONS_SECTION = "supported file extensions:"
    private val whitespace = Regex("\\s+")

    /**
     * The extensions in the "Supported file extensions" section, lowercased and each once, in file order. A section
     * runs from its heading line to the next blank line.
     */
    fun extensions(text: String): List<String> =
        text
            .lineSequence()
            .map(String::trim)
            .dropWhile { !it.equals(EXTENSIONS_SECTION, ignoreCase = true) }
            .drop(1)
            .takeWhile { it.isNotEmpty() }
            .flatMap { it.split(whitespace) }
            .filter { it.length > 1 && it.startsWith('.') }
            .map { it.lowercase(Locale.ROOT) }
            .distinct()
            .toList()
}
