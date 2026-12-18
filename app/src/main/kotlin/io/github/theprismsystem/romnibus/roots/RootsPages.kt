package io.github.theprismsystem.romnibus.roots

import androidx.annotation.StringRes
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.library.LibraryRoot

/** A folder the browser lists: a storage volume at the top, or a folder on one. */
data class Folder(
    val name: String,
    val path: String,
)

/** Whether Romnibus has all-files access, and whether this Android version can grant it. */
data class Access(
    val allFiles: Boolean,
    val canAsk: Boolean,
)

/** What adding or removing a folder last did, said above the roots. */
sealed interface RootNote {
    data class Added(
        val path: String,
    ) : RootNote

    data class Removed(
        val path: String,
    ) : RootNote

    /** The folder would sit inside the root at [path], or hold it when [inside] is false. */
    data class Overlaps(
        val path: String,
        val inside: Boolean,
    ) : RootNote

    /** Android gave no lasting access to the folder picked. */
    data object NotKept : RootNote

    data object Scanning : RootNote
}

/** A string resource [id] and the value it's filled with, if it takes one. */
data class Phrase(
    @param:StringRes val id: Int,
    val arg: String? = null,
)

/** What the note says above the roots. */
val RootNote.phrase: Phrase
    get() =
        when (this) {
            is RootNote.Added -> Phrase(R.string.note_added, path)
            is RootNote.Removed -> Phrase(R.string.note_removed, path)
            is RootNote.Overlaps -> Phrase(if (inside) R.string.note_inside else R.string.note_holds, path)
            RootNote.NotKept -> Phrase(R.string.note_not_kept)
            RootNote.Scanning -> Phrase(R.string.note_scanning)
        }

/** A line of the roots screen, which A acts on. */
sealed interface RootLine {
    data object AllFiles : RootLine

    data object Pick : RootLine

    data object Browse : RootLine

    data class Root(
        val root: LibraryRoot,
    ) : RootLine

    data object Scan : RootLine

    data object DataPack : RootLine

    data class Open(
        val folder: Folder,
    ) : RootLine

    data object Remove : RootLine

    data object Keep : RootLine
}

/** Where the roots screen is, and the lines it lists there. */
sealed interface RootsPage {
    val lines: List<RootLine>

    /**
     * The library's roots, then the ways to add one, then the scan and the data pack once there's a root. With no
     * roots, it's the first-run choice of how Romnibus reaches the games.
     */
    data class Roots(
        val roots: List<LibraryRoot>,
        val access: Access,
        val note: RootNote? = null,
    ) : RootsPage {
        override val lines: List<RootLine>
            get() =
                buildList {
                    roots.forEach { add(RootLine.Root(it)) }
                    when {
                        access.allFiles -> add(RootLine.Browse)
                        access.canAsk -> add(RootLine.AllFiles)
                    }
                    add(RootLine.Pick)
                    if (roots.isNotEmpty()) {
                        add(RootLine.Scan)
                        add(RootLine.DataPack)
                    }
                }
    }

    /**
     * The folder browser inside the last folder of [trail], listing [folders]. With an empty trail it lists the
     * storage volumes, [volumes]. B goes back up the trail, and from the volumes to [from].
     */
    data class Browse(
        val volumes: List<Folder>,
        val trail: List<Folder>,
        val folders: List<Folder>,
        val from: Roots,
    ) : RootsPage {
        val at: Folder? get() = trail.lastOrNull()
        override val lines: List<RootLine> get() = folders.map(RootLine::Open)
    }

    /** Asks before [root] leaves the library, then goes back to [from]. */
    data class Remove(
        val root: LibraryRoot,
        val from: Roots,
    ) : RootsPage {
        override val lines: List<RootLine> = listOf(RootLine.Remove, RootLine.Keep)
    }
}

/** Where [line] sits on this page, or the first line when it isn't there. */
fun RootsPage.indexOf(line: RootLine): Int = lines.indexOf(line).coerceAtLeast(0)
