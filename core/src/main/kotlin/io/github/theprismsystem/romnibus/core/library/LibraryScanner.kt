package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.jobs.IdentifyStep
import io.github.theprismsystem.romnibus.core.jobs.ScanFolderStep
import io.github.theprismsystem.romnibus.core.jobs.StepSpec
import io.github.theprismsystem.romnibus.core.storage.Storage
import java.io.IOException

/** Plans a scan of every library root as job steps. */
class LibraryScanner(
    storage: Storage,
    private val library: LibraryStore,
    private val walker: LibraryWalker = LibraryWalker(storage),
) {
    /**
     * Starts a scan and gives its steps: one per platform folder of each root, whether on disk or only in the library
     * (so a deleted folder's rows are pruned), by name, then the step that prunes and identifies. A root that can't be
     * listed, such as an SD card that's out or a folder whose access was revoked, gets no steps and keeps its rows.
     */
    fun plan(): List<StepSpec> {
        val scanId = library.scans.start()
        val folders =
            library.roots.all().flatMap { root ->
                folders(root)?.map { ScanFolderStep(scanId, root.id, root.ref, it) }.orEmpty()
            }
        return folders + IdentifyStep(scanId)
    }

    private fun folders(root: LibraryRoot): List<String>? =
        onDisk(root)?.let { (it + library.scans.folders(root.id)).distinct().sorted() }

    private fun onDisk(root: LibraryRoot): List<String>? =
        try {
            walker.platformFolders(root.ref).folders.map { it.name }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
}
