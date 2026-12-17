package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.platform.Platforms
import java.util.Locale

/** Points a misfile at the folder the user keeps that platform's games in, whatever the pool member's name. */
object LibraryPools {
    /**
     * The folder a file misfiled for [target], an ES-DE folder name, should go to. The candidates are the populated
     * folders of [target]'s pool (the platforms sharing its hardware) under root [rootId], else under any root. The
     * home is the one with the most files, then the one named like the pool, then the first alphabetically. With no
     * candidate it's [target], a folder the organizer can create.
     */
    fun home(
        target: String,
        rootId: Long,
        populated: List<PopulatedFolder>,
    ): String {
        val pool = poolOf(target)
        val members = populated.filter { poolOf(it.platform) == pool }
        return members
            .filter { it.rootId == rootId }
            .ifEmpty { members }
            .sortedWith(
                compareByDescending<PopulatedFolder> { it.files }
                    .thenByDescending { it.folder.equals(pool, ignoreCase = true) }
                    .thenBy { it.folder.lowercase(Locale.ROOT) },
            ).firstOrNull()
            ?.folder ?: target
    }

    /** The pool [folder] belongs to: its platform's pool, else the platform's own folder, else [folder]. */
    fun poolOf(folder: String) = Platforms.all[folder]?.let { it.pool ?: it.folder } ?: folder
}
