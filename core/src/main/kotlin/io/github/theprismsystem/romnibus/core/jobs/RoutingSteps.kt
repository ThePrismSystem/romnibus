package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.library.ScanSteps
import io.github.theprismsystem.romnibus.core.pack.PackSteps

/** Sends each step to the executor that runs its kind, so one job engine runs them all. */
class RoutingSteps(
    private val files: FileSteps,
    private val packs: PackSteps,
    private val scans: ScanSteps,
) : StepExecutor {
    override fun isDone(spec: StepSpec): Boolean = executorFor(spec).isDone(spec)

    override fun cleanUp(
        context: StepContext,
        spec: StepSpec,
    ) = executorFor(spec).cleanUp(context, spec)

    override suspend fun run(
        context: StepContext,
        spec: StepSpec,
    ) = executorFor(spec).run(context, spec)

    private fun executorFor(spec: StepSpec): StepExecutor =
        when (spec) {
            is CopyStep, is RenameStep, is MoveStep, is DeleteStep -> files
            is DownloadStep, is ImportDatStep, is InstallCurationStep -> packs
            is ScanFolderStep, is IdentifyStep -> scans
        }
}
