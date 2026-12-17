package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.platform.PlatformKind
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.platform.Platforms
import io.github.theprismsystem.romnibus.core.storage.Entry
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import java.io.IOException
import java.util.Locale

/** A root's subfolder named for a platform, by its ES-DE or RomM name in any case. */
data class PlatformFolder(
    val name: String,
    val ref: Ref,
    val platform: PlatformMap,
)

/** A root's platform folders, and the names of its other subfolders. */
data class RootListing(
    val folders: List<PlatformFolder>,
    val unknown: List<String>,
)

/** A file, or a folder ES-DE reads as one game, that a scan should look at. */
data class Candidate(
    val relPath: String,
    val ref: Ref,
    val size: Long,
    val modified: Long,
    val fileKey: String?,
    val isDirectory: Boolean,
    /** The directory holding it. */
    val dir: Ref,
)

/** What a walk of one platform folder found. Any [errors] mean part of it couldn't be read. */
data class FolderWalk(
    val candidates: List<Candidate>,
    val errors: List<String>,
) {
    val complete: Boolean get() = errors.isEmpty()
}

/** Finds the platform folders under a library root and the ROMs in each. It only lists and reads. */
class LibraryWalker(
    private val storage: Storage,
) {
    /** Throws what [Storage.list] throws, so a root that can't be reached is told apart from an empty one. */
    fun platformFolders(root: Ref): RootListing {
        val folders = mutableListOf<PlatformFolder>()
        val unknown = mutableListOf<String>()
        storage
            .list(root)
            .filter { it.isDirectory && !SkipRules.skipsDirectory(it.name) }
            .sortedBy { it.name }
            .forEach { dir ->
                val platform = Platforms.forFolder(dir.name)
                if (platform == null) {
                    unknown += dir.name
                } else if (platform.kind != PlatformKind.APPS) {
                    folders += PlatformFolder(dir.name, dir.ref, platform)
                }
            }
        return RootListing(folders, unknown)
    }

    /**
     * Every file below [folder] with one of its platform's extensions, or one its `systeminfo.txt` adds, by path. A
     * directory holding `noload.txt` is left out with everything in it. A directory named with one of those extensions,
     * which ES-DE shows as one game, is a candidate too, and is walked as well: it may hold a disc set's files. On a
     * platform that uses cue or GDI sheets, track files count too, since frontends launch the sheet and often leave its
     * tracks off the list. A
     * directory that can't be listed is noted in the errors, and the walk goes on.
     */
    fun walk(folder: PlatformFolder): FolderWalk {
        val errors = mutableListOf<String>()
        val top = list(folder.ref, "", errors)
        if (top == null || top.hasNoLoad()) return FolderWalk(emptyList(), errors)
        val sheets = folder.platform.kind == PlatformKind.DISC && SHEETS.any { it in folder.platform.extensions }
        val tracks = if (sheets) TRACK_EXTENSIONS else emptyList()
        val walk = Walk(folder.platform.extensions + systemInfoExtensions(top, errors) + tracks, errors)
        walk.visit("", folder.ref, top)
        return FolderWalk(walk.candidates.sortedBy { it.relPath }, errors)
    }

    private fun systemInfoExtensions(
        entries: List<Entry>,
        errors: MutableList<String>,
    ): List<String> {
        val info =
            entries.firstOrNull { !it.isDirectory && it.name.equals(SkipRules.SYSTEM_INFO, ignoreCase = true) }
                ?: return emptyList()
        return try {
            SystemInfo.extensions(storage.openRead(info.ref).use { it.readBytes().decodeToString() })
        } catch (e: IOException) {
            errors += "${info.name}: ${e.message}"
            emptyList()
        }
    }

    private fun list(
        dir: Ref,
        relPath: String,
        errors: MutableList<String>,
    ): List<Entry>? =
        try {
            storage.list(dir)
        } catch (e: IOException) {
            errors += "${relPath.ifEmpty { "." }}: ${e.message}"
            null
        }

    private fun List<Entry>.hasNoLoad() =
        any { !it.isDirectory && it.name.equals(SkipRules.NO_LOAD, ignoreCase = true) }

    private inner class Walk(
        extensions: List<String>,
        private val errors: MutableList<String>,
    ) {
        private val extensions = extensions.map { it.lowercase(Locale.ROOT) }.toSet()
        val candidates = mutableListOf<Candidate>()

        fun visit(
            dir: String,
            dirRef: Ref,
            entries: List<Entry>,
        ) {
            for (entry in entries) {
                val relPath = if (dir.isEmpty()) entry.name else "$dir/${entry.name}"
                if (entry.isDirectory) directory(entry, relPath, dirRef) else file(entry, relPath, dirRef)
            }
        }

        private fun directory(
            entry: Entry,
            relPath: String,
            dirRef: Ref,
        ) {
            if (SkipRules.skipsDirectory(entry.name)) return
            if (isGame(entry.name)) candidates += candidate(entry, relPath, dirRef)
            list(entry.ref, relPath, errors)?.takeUnless { it.hasNoLoad() }?.let { visit(relPath, entry.ref, it) }
        }

        private fun file(
            entry: Entry,
            relPath: String,
            dirRef: Ref,
        ) {
            if (!SkipRules.skipsFile(entry.name) && isGame(entry.name)) candidates += candidate(entry, relPath, dirRef)
        }

        private fun isGame(name: String) = name.lowercase(Locale.ROOT).let { lower -> extensions.any(lower::endsWith) }

        private fun candidate(
            entry: Entry,
            relPath: String,
            dirRef: Ref,
        ) = Candidate(relPath, entry.ref, entry.size, entry.modifiedMillis, entry.fileKey, entry.isDirectory, dirRef)
    }

    private companion object {
        val SHEETS = listOf(".cue", ".gdi")

        // What a cue or GDI sheet names as tracks.
        val TRACK_EXTENSIONS = listOf(".bin", ".raw", ".img", ".iso", ".wav")
    }
}
