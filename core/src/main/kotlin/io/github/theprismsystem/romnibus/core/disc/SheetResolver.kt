package io.github.theprismsystem.romnibus.core.disc

import io.github.theprismsystem.romnibus.core.storage.Entry
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** A file a sheet names, and the file it resolved to, or null when there's none. */
data class SheetTrack(
    val name: String,
    val ref: Ref?,
)

data class ResolvedSheet(
    val tracks: List<SheetTrack>,
    val charset: Charset,
)

/** Finds the track files a CUE or GDI sheet names, beside the sheet or in a folder below it. */
class SheetResolver(
    private val storage: Storage,
) {
    private val listings = mutableMapOf<Ref, List<Entry>>()

    /**
     * Reads the sheet [sheetName] in [dir] from its [bytes]. They're UTF-8 when they decode as UTF-8. Otherwise they're
     * whichever of windows-1252 and Shift_JIS names more files that exist, windows-1252 on a tie, since sheets written
     * by older Windows tools use the system code page. A `\` in a name separates folders, and a name that doesn't match
     * exactly matches ignoring case. Each name resolves to the file's name as listed, even where the file system finds
     * a name in any case. A name leading out of [dir] with `..` resolves to null. Listings are kept for the resolver's
     * life, so use one per scan of a folder.
     */
    fun resolve(
        dir: Ref,
        sheetName: String,
        bytes: ByteArray,
    ): ResolvedSheet {
        val lookup = Lookup(dir)
        val utf8 = strictUtf8(bytes)
        if (utf8 != null) return ResolvedSheet(lookup.tracks(names(sheetName, utf8)), Charsets.UTF_8)
        return LEGACY_CHARSETS
            .map { charset -> ResolvedSheet(lookup.tracks(names(sheetName, String(bytes, charset))), charset) }
            .maxBy { sheet -> sheet.tracks.count { it.ref != null } }
    }

    private fun names(
        sheetName: String,
        text: String,
    ) = if (sheetName.endsWith(".gdi", ignoreCase = true)) DiscSheets.gdiFiles(text) else DiscSheets.cueFiles(text)

    private fun strictUtf8(bytes: ByteArray): String? =
        try {
            Charsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            null
        }

    private inner class Lookup(
        private val dir: Ref,
    ) {
        fun tracks(names: List<String>) = names.map { SheetTrack(it, find(it)) }

        private fun find(name: String): Ref? {
            val parts =
                name
                    .trim()
                    .replace('\\', '/')
                    .split('/')
                    .filter { it.isNotEmpty() && it != "." }
            if (parts.isEmpty() || ".." in parts) return null
            return parts.fold<String, Ref?>(dir) { at, part -> at?.let { child(it, part) } }
        }

        private fun child(
            at: Ref,
            name: String,
        ): Ref? {
            val listing = listings.getOrPut(at) { storage.list(at) }
            return (
                listing.firstOrNull { it.name == name }
                    ?: listing.firstOrNull { it.name.equals(name, ignoreCase = true) }
            )?.ref
        }
    }

    private companion object {
        val LEGACY_CHARSETS: List<Charset> = listOf(Charset.forName("windows-1252"), Charset.forName("Shift_JIS"))
    }
}
