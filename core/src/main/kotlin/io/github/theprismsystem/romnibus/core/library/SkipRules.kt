package io.github.theprismsystem.romnibus.core.library

import java.util.Locale

/** What a scan leaves alone in a platform folder: frontend and emulator data, sync leftovers and hidden files. */
object SkipRules {
    const val SYSTEM_INFO = "systeminfo.txt"
    const val NO_LOAD = "noload.txt"

    private val directories =
        setOf(
            "native-builds",
            "saves",
            "log",
            "logs",
            "images",
            "media",
            "videos",
            "manuals",
            "downloaded_media",
            "system",
            "romnibus quarantine",
        )

    // A leading dot covers hidden files, rsync and Syncthing temp files, macOS `._` files and Romnibus's own
    // `.romnibus-*.part` files.
    private val filePrefixes = listOf(".", "~syncthing~")
    private val fileMarkers = listOf(".sync-conflict-", " conflicted copy")
    private val fileNames = setOf(SYSTEM_INFO, NO_LOAD)

    fun skipsDirectory(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.startsWith('.') || lower in directories || lower.endsWith("-work")
    }

    fun skipsFile(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower in fileNames || filePrefixes.any(lower::startsWith) || fileMarkers.any { it in lower }
    }
}
