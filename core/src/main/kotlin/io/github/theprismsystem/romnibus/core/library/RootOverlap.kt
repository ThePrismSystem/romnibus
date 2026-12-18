package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.storage.Ref
import java.net.URI
import java.net.URLDecoder

/** Library roots that would hold one another, so the same files would be scanned twice. */
object RootOverlap {
    /**
     * The root that holds [ref] or that [ref] holds, comparing whole folder names, or null when none does. Document
     * trees compare with trees of the same provider, and those of Android's shared storage and cards with paths too.
     */
    fun of(
        ref: Ref,
        roots: List<LibraryRoot>,
    ): LibraryRoot? {
        val place = Place.of(ref).onDisk()
        return roots.firstOrNull { Place.of(it.ref).onDisk().overlaps(place) }
    }

    /** Whether [outer] is [inner] or a folder above it. */
    fun holds(
        outer: Ref,
        inner: Ref,
    ): Boolean = Place.of(outer).onDisk().holds(Place.of(inner).onDisk())

    /** Whether [a] and [b] name the same folder, such as a path with and without its trailing slash. */
    fun same(
        a: Ref,
        b: Ref,
    ): Boolean = Place.of(a).onDisk() == Place.of(b).onDisk()

    /** The folder's path on its volume: a path as it is, or the path in a document id such as `primary:Roms`. */
    fun path(ref: Ref): String = Place.of(ref).folders.joinToString("/", prefix = "/")

    /**
     * Where a ref points: a provider's documents or the file system, the volume within it, and the folder names from
     * there down. ExternalStorageProvider's document ids are a volume and a path, as in `primary:Roms/snes`.
     */
    private data class Place(
        val space: String,
        val volume: String,
        val folders: List<String>,
    ) {
        fun overlaps(other: Place) = holds(other) || other.holds(this)

        fun holds(other: Place) =
            space == other.space && volume == other.volume && other.folders.take(folders.size) == folders

        // The folder on the file system that a shared storage or card document is, as the folder browser gives it:
        // `primary:Roms` is /storage/emulated/0/Roms and `1234-ABCD:Roms` is /storage/1234-ABCD/Roms.
        fun onDisk(): Place =
            when {
                space != CONTENT + EXTERNAL -> this
                volume == PRIMARY -> Place(FILES, "", SHARED + folders)
                volume.isNotEmpty() -> Place(FILES, "", listOf(STORAGE, volume) + folders)
                else -> this
            }

        companion object {
            fun of(ref: Ref): Place =
                if (ref.id.startsWith(CONTENT)) document(URI(ref.id)) else Place(FILES, "", names(ref.id))

            // A tree URI names its folder in the tree segment; one with a document segment names that document.
            private fun document(uri: URI): Place {
                val segments = uri.rawPath.split('/').filter { it.isNotEmpty() }
                val at = segments.indexOf(DOCUMENT).takeIf { it >= 0 } ?: segments.indexOf(TREE)
                val id = URLDecoder.decode(segments.getOrElse(at + 1) { "" }.replace("+", "%2B"), "UTF-8")
                val volume = id.substringBefore(':', "")
                return Place(CONTENT + uri.rawAuthority, volume, names(id.substringAfter(':')))
            }

            private fun names(path: String) = path.split('/').filter { it.isNotEmpty() }

            private const val CONTENT = "content://"
            private const val EXTERNAL = "com.android.externalstorage.documents"
            private const val PRIMARY = "primary"
            private const val STORAGE = "storage"
            private val SHARED = listOf(STORAGE, "emulated", "0")
            private const val FILES = "file"
            private const val TREE = "tree"
            private const val DOCUMENT = "document"
        }
    }
}

/** A new root would hold [existing] or sit inside it. */
class RootOverlapException(
    val existing: LibraryRoot,
) : IllegalArgumentException("${existing.ref.id} is already a library root that overlaps this folder")
