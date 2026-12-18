package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.dat.DatStore
import io.github.theprismsystem.romnibus.core.hash.FileHasher
import io.github.theprismsystem.romnibus.core.jobs.CopyStep
import io.github.theprismsystem.romnibus.core.jobs.DeleteStep
import io.github.theprismsystem.romnibus.core.jobs.DownloadStep
import io.github.theprismsystem.romnibus.core.jobs.IdentifyStep
import io.github.theprismsystem.romnibus.core.jobs.ImportDatStep
import io.github.theprismsystem.romnibus.core.jobs.InstallCurationStep
import io.github.theprismsystem.romnibus.core.jobs.MoveStep
import io.github.theprismsystem.romnibus.core.jobs.RenameStep
import io.github.theprismsystem.romnibus.core.jobs.ScanFolderStep
import io.github.theprismsystem.romnibus.core.jobs.StepContext
import io.github.theprismsystem.romnibus.core.jobs.StepExecutor
import io.github.theprismsystem.romnibus.core.jobs.StepSpec
import io.github.theprismsystem.romnibus.core.platform.Platforms
import io.github.theprismsystem.romnibus.core.storage.Storage
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Runs a scan's steps. A folder step is done once its folder records the step's scan; the scan's last step is done
 * once the scan is marked identified.
 */
class ScanSteps(
    private val storage: Storage,
    private val library: LibraryStore,
    dats: DatStore,
    private val walker: LibraryWalker = LibraryWalker(storage),
    private val hasher: FileHasher = FileHasher(storage),
) : StepExecutor {
    private val identifier = LibraryIdentifier(library, dats)

    override fun isDone(spec: StepSpec): Boolean =
        when (spec) {
            // A newer scan's walk or identification makes an older scan's step moot,
            // so a resumed older job can't undo it.
            is ScanFolderStep -> (library.scans.folder(spec.rootId, spec.folder)?.scanId ?: 0) >= spec.scanId
            is IdentifyStep -> (library.scans.identified() ?: 0) >= spec.scanId
            is CopyStep,
            is RenameStep,
            is MoveStep,
            is DeleteStep,
            is DownloadStep,
            is ImportDatStep,
            is InstallCurationStep,
            -> refuse(spec)
        }

    override fun cleanUp(
        context: StepContext,
        spec: StepSpec,
    ) {
        // A scan writes only the database, in transactions, so an interrupted one leaves nothing behind.
    }

    override suspend fun run(
        context: StepContext,
        spec: StepSpec,
    ) {
        when (spec) {
            is ScanFolderStep -> scanFolder(spec)
            is IdentifyStep -> {
                library.scans.prune(spec.scanId)
                val active = currentCoroutineContext()
                val inputs = identifier.update(library.scans.lastIdentification()) { active.ensureActive() }
                library.scans.markIdentified(spec.scanId, inputs)
            }
            is CopyStep,
            is RenameStep,
            is MoveStep,
            is DeleteStep,
            is DownloadStep,
            is ImportDatStep,
            is InstallCurationStep,
            -> refuse(spec)
        }
    }

    // A folder whose name no longer maps to a platform holds nothing a scan looks for, so its rows go. A root removed
    // before the step keeps no rows, including any a step killed after the removal wrote, and one removed while its
    // folder was read loses what the step wrote meanwhile.
    private suspend fun scanFolder(step: ScanFolderStep) {
        val platform = Platforms.forFolder(step.folder)
        when {
            !rootExists(step.rootId) -> library.roots.remove(step.rootId)
            platform == null ->
                library.scans.finishFolder(step.rootId, step.folder, step.scanId, complete = true, error = null)
            else -> {
                try {
                    FolderScanner(storage, library, walker, hasher, ScanTarget(step, platform)).scan()
                } catch (e: SecurityException) {
                    // Removing a picked folder gives back its grant, so its provider can refuse the rest of the walk.
                    if (rootExists(step.rootId)) throw e
                }
                if (!rootExists(step.rootId)) library.roots.remove(step.rootId)
            }
        }
    }

    private fun rootExists(id: Long) = library.roots.all().any { it.id == id }

    private fun refuse(spec: StepSpec): Nothing =
        throw IllegalArgumentException("${spec::class.simpleName} isn't a scan step")
}
